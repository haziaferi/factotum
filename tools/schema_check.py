"""SPEC:R14: fails when a committed Room schema file has changed: an exported schema is what installed
databases were made from, and a build that rewrites one (KSP run before SCHEMA_VERSION was bumped)
makes the next AutoMigration skip the columns it should add, so upgrades crash.

The files are compared with HEAD, which finds one a build has just rewritten, and with the commit
where this branch left main, which finds one rewritten and then committed. A new version's file is
not a change, nor is one moved with its bytes and its version unchanged (the package rename).

    python tools/schema_check.py [--built]

`--built` is for CI, after a build: a schema file the build made that is not committed fails too.
"""
import os
import subprocess
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SCHEMAS = "data/schemas"


def git(*args):
    return subprocess.run(["git", *args], cwd=ROOT, capture_output=True, text=True)


def lines(*args):
    run = git(*args)
    if run.returncode:
        sys.exit("schema files: git %s failed: %s" % (args[0], run.stderr.strip()))
    return run.stdout.splitlines()


def branch_point():
    """The commit where this branch left main. With none to be found the check cannot be made, which is a failure."""
    for main in ("origin/main", "main"):
        base = git("merge-base", main, "HEAD")
        if base.returncode == 0:
            return base.stdout.strip()
    sys.exit("schema files: no commit shared with main was found; fetch main with its history")


def is_change(line):
    status, *paths = line.split("\t")
    moved = status == "R100" and os.path.basename(paths[0]) == os.path.basename(paths[1])
    return status != "A" and not moved


if sys.argv[1:] not in ([], ["--built"]):
    sys.exit(__doc__)
bad = {}
for name, commit in (("HEAD", "HEAD"), ("where this branch left main", branch_point())):
    for line in lines("diff", "--name-status", "-M100%", commit, "--", SCHEMAS):
        if is_change(line):
            bad.setdefault(line, name)
for line, name in bad.items():
    print("a committed schema file differs from %s: %s" % (name, line.replace("\t", " ")))
missing = lines("ls-files", "--others", "--exclude-standard", "--", SCHEMAS) if sys.argv[1:] else []
for path in missing:
    print("the build made a schema file that is not committed: %s" % path)
if bad or missing:
    sys.exit(1)
print("schema files: committed ones unchanged")
