"""Screenshots the 2026-12-03 batch's mockups at the 9 Pro's 412 x 915, light and dark, through one kept-open browser.
Run: python docs/screens/m1/shoot_batch.py
"""
import sys
from pathlib import Path

sys.path.insert(0, str(Path.home() / ".claude" / "tools"))
import headless_browser as hb  # noqa: E402
from measure_batch import PAGES  # noqa: E402

HERE = Path(__file__).parent
for page in PAGES:
    for mode in ("light", "dark"):
        hb.screenshot(str(HERE / f"{page}-m3-{mode}.html"), str(HERE / f"{page}-m3-{mode}-412.png"), 412, 915)
hb.close_all()
print("shot", len(PAGES) * 2, "pages")
