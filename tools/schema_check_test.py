"""SPEC:R14: tools/schema_check.py on a small repository made for each case: what is a change of a
committed schema file, and what is not. Exits 1 when a case gives the wrong answer.

    python tools/schema_check_test.py
"""
import os
import shutil
import subprocess
import sys
import tempfile

CHECK = os.path.join(os.path.dirname(os.path.abspath(__file__)), "schema_check.py")
DIR = "data/schemas/app"


def case(steps):
    """What the check exits with after [steps] on a branch of a main that holds 36.json. A step is the files it writes, None for one removed, and whether it is committed."""
    with tempfile.TemporaryDirectory(ignore_cleanup_errors=True) as root:
        def git(*args):
            subprocess.run(["git", "-c", "user.name=t", "-c", "user.email=t@example.com", "-c", "commit.gpgsign=false", "-c", "core.autocrlf=false",
                            *args], cwd=root, check=True, capture_output=True)

        def step(files, commit=True):
            for name, text in files.items():
                path = os.path.join(root, name)
                if text is None:
                    os.remove(path)
                    continue
                os.makedirs(os.path.dirname(path), exist_ok=True)
                with open(path, "w", newline="\n") as f:
                    f.write(text)
            if commit:
                git("add", "-A")
                git("commit", "-q", "-m", "step")

        os.makedirs(os.path.join(root, "tools"))
        shutil.copy(CHECK, os.path.join(root, "tools"))
        git("init", "-q", "-b", "main")
        step({DIR + "/36.json": "thirty-six"})
        git("checkout", "-q", "-b", "work")
        for args in steps:
            step(*args)
        return subprocess.run([sys.executable, os.path.join(root, "tools", "schema_check.py")], capture_output=True, text=True).returncode


new = ({DIR + "/37.json": "thirty-seven"},)
other = ({"notes.txt": "a commit of something else"},)
CASES = [
    ("nothing changed", [other], 0),
    ("main's file rewritten by a build", [other, ({DIR + "/36.json": "again"}, False)], 1),
    ("main's file rewritten and committed", [({DIR + "/36.json": "again"},), other], 1),
    ("a version new on the branch", [new, other], 0),
    ("a new version not committed yet", [other, new + (False,)], 0),
    ("a new version rewritten and committed", [new, other, ({DIR + "/37.json": "again"},)], 1),
    ("a new version taken away again", [new, ({DIR + "/37.json": None},)], 1),
    ("a version after a new one", [new, ({DIR + "/38.json": "thirty-eight"},)], 0),
    ("a new version moved with its bytes", [new, ({DIR + "/37.json": None, "data/schemas/renamed/37.json": "thirty-seven"},)], 0),
]
wrong = [name for name, steps, expected in CASES if case(steps) != expected]
for name in wrong:
    print("wrong answer: %s" % name)
if wrong:
    sys.exit(1)
print("schema check: %d cases right" % len(CASES))
