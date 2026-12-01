"""Fails when our Android code calls a platform API that the app's minSdk does not have.

Android lint checks the app's own sources and the data layer's androidMain, but not the code the data
layer shares with the desktop (jvmCommon, commonMain): there a Java 11 call such as
Files.writeString compiled, passed every test on a recent phone, and crashed the app at its first
start on Android 11 (2026-12-01). So this reads the bytecode the APK is built from instead: javap on
our own classes, each referenced java, javax or android member looked up in the SDK's
api-versions.xml, through superclasses for inherited members.

A call kept behind a Build.VERSION.SDK_INT check is listed in tools/apicheck-allowed.txt with where
the check is. Run after `./gradlew :android:assembleDebug`:

    python tools/apicheck.py
"""
import glob
import os
import re
import subprocess
import sys
import tempfile
import xml.etree.ElementTree as ET  # the SDK's own file, read locally
import zipfile

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
# The class directories the debug APK is dexed from.
SOURCES = [
    "data/build/intermediates/runtime_library_classes_dir/androidMain/bundleLibRuntimeToDirAndroidMain",
    "core/build/intermediates/runtime_library_classes_dir/androidMain/bundleLibRuntimeToDirAndroidMain",
    "android/build/intermediates/built_in_kotlinc/debug/compileDebugKotlin/classes",
]
REF = re.compile(r"// (Method|InterfaceMethod|Field|class) ((?:java|javax|android)/[\w/$]+)(?:\.\"?([\w<>$]+)\"?:(\S+))?")


def min_sdk():
    text = open(os.path.join(ROOT, "gradle/libs.versions.toml"), encoding="utf-8").read()
    return int(re.search(r'^minSdk\s*=\s*"(\d+)"', text, re.M).group(1))


def sdk_dir():
    for key in ("ANDROID_HOME", "ANDROID_SDK_ROOT"):
        if os.environ.get(key):
            return os.environ[key]
    props = os.path.join(ROOT, "local.properties")
    if os.path.exists(props):
        for line in open(props, encoding="utf-8"):
            if line.startswith("sdk.dir="):
                return line.split("=", 1)[1].strip().replace("\\:", ":").replace("\\\\", "/")
    sys.exit("apicheck: no Android SDK (ANDROID_HOME or local.properties)")


def api_database():
    """The newest platform's api-versions.xml: {class: (since, {member: since}, [supertypes])}."""
    found = glob.glob(os.path.join(sdk_dir(), "platforms", "*", "data", "api-versions.xml"))
    if not found:
        sys.exit("apicheck: no platforms/*/data/api-versions.xml in the SDK")
    newest = max(found, key=lambda p: [float(n) for n in re.findall(r"\d+(?:\.\d+)?", os.path.basename(os.path.dirname(os.path.dirname(p))))] or [0])
    classes = {}
    for c in ET.parse(newest).getroot().iter("class"):
        members = {m.get("name"): float(m.get("since", c.get("since", "1"))) for m in list(c.iter("method")) + list(c.iter("field"))}
        supers = [e.get("name") for e in c.iter("extends")] + [e.get("name") for e in c.iter("implements")]
        classes[c.get("name")] = (float(c.get("since", "1")), members, supers)
    return classes


def since(classes, owner, member, seen=None):
    """The API level [member] of [owner] came in, looking through supertypes; None when unknown."""
    seen = seen if seen is not None else set()
    if owner in seen or owner not in classes:
        return None
    seen.add(owner)
    _, members, supers = classes[owner]
    if member in members:
        return members[member]
    for s in supers:
        level = since(classes, s, member, seen)
        if level is not None:
            return level
    return None


def class_files(work):
    paths = []
    for src in SOURCES:
        full = os.path.join(ROOT, src)
        if not os.path.exists(full):
            sys.exit(f"apicheck: {src} is missing; build with ./gradlew :android:assembleDebug first")
        if src.endswith(".jar"):
            out = os.path.join(work, src.split("/")[0])
            with zipfile.ZipFile(full) as z:
                for name in z.namelist():
                    if name.endswith(".class"):
                        paths.append(z.extract(name, out))
        else:
            for root, _, files in os.walk(full):
                paths += [os.path.join(root, f) for f in files if f.endswith(".class")]
    return paths


def batches(paths, limit=24000):
    """[paths] in groups whose command line stays under Windows' 32,767 characters."""
    batch, size = [], 0
    for p in paths:
        if batch and size + len(p) + 1 > limit:
            yield batch
            batch, size = [], 0
        batch.append(p)
        size += len(p) + 1
    if batch:
        yield batch


def references(paths):
    """{member key: set of our classes referencing it}."""
    found = {}
    for batch in batches(paths):
        run = subprocess.run(["javap", "-c", "-p"] + batch, capture_output=True, text=True, encoding="utf-8", errors="replace")
        if run.returncode != 0:
            sys.exit(f"apicheck: javap failed: {run.stderr[:500]}")
        out = run.stdout
        current = "?"
        for line in out.splitlines():
            if line.startswith("Compiled from"):
                current = "?"
            elif not line.startswith(" ") and ("class " in line or "interface " in line):
                current = re.sub(r"\s+(extends|implements)\s.*|\s*\{$", "", line).split()[-1]
            m = REF.search(line)
            if m:
                kind, owner, name, desc = m.groups()
                key = owner if kind == "class" or name is None else f"{owner}.{name}{desc if desc.startswith('(') else ''}"
                found.setdefault(key, set()).add(current)
    return found


def main():
    floor = min_sdk()
    classes = api_database()
    allowed = {}
    for line in open(os.path.join(ROOT, "tools/apicheck-allowed.txt"), encoding="utf-8"):
        line = line.strip()
        if line and not line.startswith("#"):
            allowed[line.split()[0]] = line
    with tempfile.TemporaryDirectory() as work:
        paths = class_files(work)
        refs = references(paths)
    above = {}
    for key, users in refs.items():
        owner, _, member = key.partition(".")
        level = classes.get(owner, (None,))[0] if not member else since(classes, owner, member)
        if level is not None and level > floor:
            above[key] = (level, users)
    bad = {k: v for k, v in above.items() if k not in allowed}
    for key, (level, users) in sorted(bad.items(), key=lambda kv: -kv[1][0]):
        print(f"API {level:g} > minSdk {floor}: {key}\n    called in {', '.join(sorted(users)[:5])}")
    stale = sorted(set(allowed) - set(above))
    for key in stale:
        print(f"allowed but no longer called above minSdk {floor}: {key} (remove it from tools/apicheck-allowed.txt)")
    print(f"apicheck: {len(paths)} classes, {len(above)} calls above minSdk {floor}, {len(bad)} not allowed, {len(stale)} stale allowances")
    return 1 if bad or stale else 0


if __name__ == "__main__":
    sys.exit(main())
