"""Counts the JUnit XML results under every module, and prints each failure. Clear the
test-results directories before the build, or a stale green run is counted. It exits 1 when a test
failed or none ran.

    python tools/test_summary.py
"""
import glob
import os
import re
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

total = failed = skipped = 0
for path in sorted(glob.glob(os.path.join(glob.escape(ROOT), "*/build/test-results/**/*.xml"), recursive=True)):
    text = open(path, encoding="utf-8").read()
    # The suite's own counts, so a failure the lines below cannot name still fails.
    tests, passed_over, *broken = [int(re.search(r'<testsuite [^>]*\b%s="(\d+)"' % count, text).group(1))
                                   for count in ("tests", "skipped", "failures", "errors")]
    total += tests
    skipped += passed_over
    failed += sum(broken)
    print("%-80s %d%s" % (path.replace(os.sep, "/").split("test-results/")[1], tests,
                          ", skipped %d" % passed_over if passed_over else ""))
    for name, message in re.findall(r'<testcase name="([^"]+)"[^>]*>\s*<(?:failure|error) message="([^"]*)', text):
        print("  FAIL %s: %s" % (name, message[:400]))
print("total %d, failed %d, skipped %d" % (total, failed, skipped))
sys.exit(1 if failed or total == skipped else 0)
