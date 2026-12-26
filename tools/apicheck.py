"""Fails when our Android code calls a platform API that the app's minSdk does not have.

Android lint (a CI job of its own) checks the app's own sources, but not the code the data layer
shares with the desktop (jvmCommon, commonMain): there a Java 11 call such as
Files.writeString compiled, passed every test on a recent phone, and crashed the app at its first
start on Android 11, a OnePlus 6T (2026-12-01). So this reads the bytecode the APK is built from instead.

Every member our classes reference is followed to the class that declares it: through our own
classes and the libraries' (androidx, Kotlin) by reading their class files, so a call an Activity
makes on itself (`registerReceiver`) or through an androidx class reaches the platform class that
declares it. A platform member is looked up in the SDK's api-versions.xml, and the level that counts
is the later of its own and its class's. It fails on:
- a platform member above minSdk, unless allowed below;
- a java, javax or android class or member Android does not have at all;
- a call it cannot follow, its class being on no classpath: such a call has not been checked.

A call kept behind a Build.VERSION.SDK_INT check is listed in tools/apicheck-allowed.txt with the
class that makes it, so the same call made anywhere else still fails. Run after
`./gradlew :android:assembleDebug :android:apicheckClasspath`:

    python tools/apicheck.py
"""
import glob
import os
import re
import subprocess
import sys
import xml.etree.ElementTree as ET  # the SDK's own file, read locally

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
# The class directories of our own code that the debug APK is dexed from.
SOURCES = [
    "data/build/intermediates/runtime_library_classes_dir/androidMain/bundleLibRuntimeToDirAndroidMain",
    "core/build/intermediates/runtime_library_classes_dir/androidMain/bundleLibRuntimeToDirAndroidMain",
    "android/build/intermediates/built_in_kotlinc/debug/compileDebugKotlin/classes",
]
# Every class jar of the debug APK, written by :android:apicheckClasspath.
CLASSPATH = "android/build/apicheck-classpath.txt"
PLATFORM = ("java/", "javax/", "android/")
LIBRARY, MISSING, UNKNOWN = "library", "missing", "unknown"
# A reference, with or without its owner (javap leaves the owner out when a class names itself).
REF = re.compile(r"// (Method|InterfaceMethod|Field) (?:([\w/$]+)\.)?\"?([\w<>$]+)\"?:(\S+)")
CLASS_REF = re.compile(r"// class ([\w/$]+)\s*$")
# Type arguments may name arrays (a lambda's `Continuation<? super byte[]>`).
HEADER = re.compile(r"^(?:[\w ]+ )?(class|interface) ([\w.$]+)(?:<.*?>)?(?: extends ([\w.$, <>?\[\]]+?))?(?: implements ([\w.$, <>?\[\]]+?))?\s*\{$")
LOOKS_LIKE_HEADER = re.compile(r"^(?:[\w ]+ )?(?:class|interface) \S.*\{$")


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


def batches(items, limit=20000):
    """[items] in groups whose command line stays under Windows' 32,767 characters."""
    batch, size = [], 0
    for p in items:
        if batch and size + len(p) + 1 > limit:
            yield batch
            batch, size = [], 0
        batch.append(p)
        size += len(p) + 1
    if batch:
        yield batch


def javap(args, items):
    for batch in batches(items):
        run = subprocess.run(["javap"] + args + batch, capture_output=True, text=True, encoding="utf-8", errors="replace")
        yield run.stdout, run.stderr


def internal(dotted):
    return dotted.split("<")[0].strip().replace(".", "/")


def parse_header(line):
    """(internal name, [supertypes]) of a javap class header line, or None."""
    m = HEADER.match(line.strip())
    if not m:
        # A header not read would charge its class's calls to the class before it: stop instead.
        if LOOKS_LIKE_HEADER.match(line.strip()):
            sys.exit(f"apicheck: a class header this check cannot read: {line.strip()[:300]}")
        return None
    kind, name, extends, implements = m.groups()
    supers = [internal(s) for s in re.split(r",\s*(?![^<]*>)", extends or "") if s.strip()]
    supers += [internal(s) for s in re.split(r",\s*(?![^<]*>)", implements or "") if s.strip()]
    if kind == "class" and not supers and internal(name) != "java/lang/Object":
        supers = ["java/lang/Object"]
    if kind == "interface":
        supers.append("java/lang/Object")  # an interface call may name Object's members
    return internal(name), supers


class Hierarchy:
    """Declared members and supertypes of non-platform classes, read with javap from the classpath."""

    def __init__(self, classpath):
        self.classpath = os.pathsep.join(classpath)
        self.known = {}  # name -> (set of declared member keys, [supertypes]) or None when not found

    def load(self, names):
        names = [n for n in names if n not in self.known]
        if not names:
            return
        for out, _ in javap(["-p", "-s", "-cp", self.classpath], [n.replace("/", ".") for n in names]):
            current, members, pending = None, set(), None
            for line in out.splitlines():
                header = parse_header(line) if not line.startswith(" ") else None
                if header:
                    current, supers = header
                    members = set()
                    self.known[current] = (members, supers)
                    continue
                s = line.strip()
                if s.startswith("descriptor:") and pending is not None and current:
                    desc = s.split(":", 1)[1].strip()
                    members.add(f"{pending}{desc}" if desc.startswith("(") else pending)
                    pending = None
                elif s.endswith(";") and current:
                    head = s[:-1]
                    if head == "static {}":
                        pending = "<clinit>"
                    elif "(" in head:
                        name = head[:head.index("(")].split()[-1]
                        pending = "<init>" if name.replace(".", "/") == current else name
                    else:
                        pending = head.split("=")[0].split()[-1]
        for n in names:
            self.known.setdefault(n, None)


def main():
    floor = min_sdk()
    db = api_database()
    allowed = {}
    for line in open(os.path.join(ROOT, "tools/apicheck-allowed.txt"), encoding="utf-8"):
        line = line.strip()
        if line and not line.startswith("#"):
            member, caller = line.split()[:2]
            allowed.setdefault(member, set()).add(caller)

    ours = []
    for src in SOURCES:
        full = os.path.join(ROOT, src)
        if not os.path.isdir(full):
            sys.exit(f"apicheck: {src} is missing; build with ./gradlew :android:assembleDebug first")
        for root, _, files in os.walk(full):
            ours += [os.path.join(root, f) for f in files if f.endswith(".class")]
    cp_file = os.path.join(ROOT, CLASSPATH)
    if not os.path.exists(cp_file):
        sys.exit(f"apicheck: {CLASSPATH} is missing; run ./gradlew :android:apicheckClasspath first")
    jars = [p for p in open(cp_file, encoding="utf-8").read().splitlines() if p]
    gone = [p for p in jars if not os.path.exists(p)]
    if gone:
        sys.exit(f"apicheck: {len(gone)} of the {len(jars)} files {CLASSPATH} lists are gone ({gone[0]}); run ./gradlew :android:apicheckClasspath again")
    classpath = [os.path.join(ROOT, s) for s in SOURCES] + jars

    # Every (owner, member, caller) our classes reference.
    refs = set()
    for out, err in javap(["-c", "-p"], ours):
        if err.strip():
            sys.exit(f"apicheck: javap failed: {err[:500]}")
        current = None
        for line in out.splitlines():
            header = parse_header(line) if not line.startswith(" ") else None
            if header:
                current = header[0]
                continue
            m = REF.search(line)
            if m:
                kind, owner, name, desc = m.groups()
                refs.add((owner or current, name + desc if desc.startswith("(") else name, current))
                continue
            m = CLASS_REF.search(line)
            if m and m.group(1).startswith(PLATFORM):
                refs.add((m.group(1), None, current))

    hierarchy = Hierarchy(classpath)

    def resolve(owner, member, seen):
        """Where [member], reached from [owner], is declared: (level, platform class); LIBRARY when in
        our code or a library's; MISSING when a platform class and its supertypes lack it; UNKNOWN
        when the class, or a supertype it may come from, is on no classpath."""
        if owner in seen:
            return UNKNOWN
        seen.add(owner)
        if owner in db:
            since, members, supers = db[owner]
            if member is None:
                return since, owner
            if member in members:
                return max(since, members[member]), owner
            for s in supers + (["java/lang/Object"] if owner != "java/lang/Object" else []):
                found = resolve(s, member, seen)
                if isinstance(found, tuple):
                    return max(since, found[0]), found[1]
            return MISSING
        if owner.startswith(PLATFORM):
            return MISSING
        hierarchy.load([owner])
        entry = hierarchy.known.get(owner)
        if entry is None:
            return UNKNOWN
        members, supers = entry
        if member is None or member in members:
            return LIBRARY
        hierarchy.load(supers)
        results = [resolve(s, member, seen) for s in supers]
        for found in results:
            if found == LIBRARY or isinstance(found, tuple):
                return found
        return MISSING if MISSING in results else UNKNOWN

    # Load every non-platform owner in a few javap calls before resolving one by one.
    pending = {o for o, _, _ in refs if not o.startswith(PLATFORM)}
    while pending:
        hierarchy.load(sorted(pending))
        pending = {s for n in pending if hierarchy.known.get(n) for s in hierarchy.known[n][1] if not s.startswith(PLATFORM) and s not in hierarchy.known}

    above, missing, unknown = {}, {}, {}
    for owner, member, caller in refs:
        found = resolve(owner, member, set())
        key = owner if member is None else f"{owner}.{member}"
        if found == MISSING:
            missing.setdefault(key, set()).add(caller)
        elif found == UNKNOWN:
            unknown.setdefault(key, set()).add(caller)
        elif isinstance(found, tuple) and found[0] > floor:
            # Named by the platform class called, or, through our or a library's class, the one declaring it.
            named = owner if owner.startswith(PLATFORM) else found[1]
            key = named if member is None else f"{named}.{member}"
            above.setdefault(key, [found[0], set()])[1].add(caller)

    bad = 0
    for key, callers in sorted(missing.items()):
        bad += 1
        print(f"not on Android: {key}\n    called in {', '.join(sorted(c.replace('/', '.') for c in callers)[:5])}")
    for key, callers in sorted(unknown.items()):
        bad += 1
        print(f"not followed, its class is on no classpath: {key}\n    called in {', '.join(sorted(c.replace('/', '.') for c in callers)[:5])}")
    for key, (level, callers) in sorted(above.items(), key=lambda kv: -kv[1][0]):
        unallowed = {c.replace("/", ".") for c in callers} - allowed.get(key, set())
        if unallowed:
            bad += 1
            print(f"API {level:g} > minSdk {floor}: {key}\n    called in {', '.join(sorted(unallowed)[:5])}")
    stale = [(k, c) for k, cs in allowed.items() for c in cs if c not in {x.replace("/", ".") for x in above.get(k, [0, set()])[1]}]
    for key, caller in stale:
        print(f"allowed but no longer called above minSdk {floor}: {key} in {caller} (remove it from tools/apicheck-allowed.txt)")
    print(f"apicheck: {len(ours)} classes, {len(refs)} references, {len(above)} members above minSdk {floor}, {len(unknown)} not followed, {bad} failing, {len(stale)} stale allowances")
    return 1 if bad or stale else 0


if __name__ == "__main__":
    sys.exit(main())
