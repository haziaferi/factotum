"""Counts the habit rows fully in view above the bar, and the label chips visible without scrolling,
for each filter candidate, at the 9 Pro (412 x 915) and a small phone (360 x 740).
Run: python docs/screens/m1/measure_filters.py
"""
import json
import sys
from pathlib import Path

sys.path.insert(0, str(Path.home() / ".claude" / "tools"))
import headless_browser as hb  # noqa: E402

HERE = Path(__file__).parent
JS = """(() => {
  const nav = Math.min(document.querySelector('nav').getBoundingClientRect().top, window.innerHeight - 80);
  const rows = [...document.querySelectorAll('main li.row')].filter(r => r.getBoundingClientRect().bottom <= nav).length;
  const vw = document.documentElement.clientWidth;
  const labels = [...document.querySelectorAll('.chip')].filter(c => c.querySelector('.d'));
  const seen = labels.filter(c => { const b = c.getBoundingClientRect(); return b.left >= 0 && b.right <= vw && b.bottom <= nav; }).length;
  const first = document.querySelector('main li.row').getBoundingClientRect().top;
  return JSON.stringify({rows, labels_seen: seen, labels: labels.length, filter_height: Math.round(first - 64)});
})()"""

out = {}
for key in "ABCDE":
    page = HERE / f"filters-{key}.html"
    out[key] = {f"{w}x{h}": json.loads(hb.evaluate(str(page), JS, w, h)) for w, h in ((412, 915), (360, 740))}
hb.close_all()
print(json.dumps(out, indent=1))
