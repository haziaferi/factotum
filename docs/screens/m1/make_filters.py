"""Candidate placements for Habits' two filters (energy, labels), drawn from the approved Habits mockup.

Writes filters-{A,B,C,D}.html (light), each with the same 12 habits so rows in view can be counted.
A  one row: energy chips, a divider, then the label chips; the row scrolls sideways
B  two rows: energy chips, then the label chips (the label row as on Today)
C  energy chips and a "Labels" chip that opens the label filter
D  the label row as on Today, with energy as its first chip, a menu (High, Mid, Low)
Run: python docs/screens/m1/make_filters.py
"""
from pathlib import Path

from make_today import SCHEMES
from make_t2 import BASE, NAV, HEADER, row
from make_habits import CSS as HABITS_CSS

HERE = Path(__file__).parent
DOTS = {"Health": "#2E7D32", "Home": "#8E4B10", "Work": "#1565C0", "Errands": "#6A1B9A"}
TICK = '<span aria-hidden="true">&#10003; </span>'

EXTRA = """
.bar{display:flex;gap:8px;padding:4px 16px 8px;overflow-x:auto;align-items:center}
.bar.wrap{flex-wrap:wrap;overflow-x:visible;row-gap:16px}
.bar .chip{white-space:nowrap;flex:none}
.sep{width:1px;align-self:stretch;margin:6px 4px;background:var(--outline);flex:none}
.d{width:8px;height:8px;border-radius:50%;display:inline-block;margin-right:8px}
"""


def label_chips():
    return "".join(f'<button class="chip"><span class="d" style="background:{c}" aria-hidden="true"></span>{n}</button>' for n, c in sorted(DOTS.items()))


ENERGY = f'<button class="chip" aria-pressed="true">{TICK}High</button><button class="chip">Mid</button><button class="chip">Low</button>'

FILTERS = {
    "A": f'<div class="bar" role="toolbar" aria-label="Filters">{ENERGY}<span class="sep" aria-hidden="true"></span>{label_chips()}</div>',
    "B": (f'<div class="bar wrap" role="toolbar" aria-label="Energy">{ENERGY}</div>'
          f'<div class="bar" role="toolbar" aria-label="Filter by label">{label_chips()}</div>'),
    "E": (f'<div class="bar" role="toolbar" aria-label="Filter by label">{label_chips()}</div>'
          f'<div class="bar wrap" role="toolbar" aria-label="Energy" style="padding-top:8px">{ENERGY}</div>'),
    "C": f'<div class="bar wrap" role="toolbar" aria-label="Filters">{ENERGY}<button class="chip" aria-haspopup="dialog">Labels &#9662;</button></div>',
    "D": (f'<div class="bar" role="toolbar" aria-label="Filters"><button class="chip" aria-haspopup="menu" aria-pressed="true">{TICK}Energy: High &#9662;</button>'
          f'{label_chips()}</div>'),
}

HABITS = [("06:45", "Open the curtains"), ("07:00", "Drink a glass of water"), ("07:05", "Stretch"),
          ("07:15", "Make the bed"), ("08:30", "Take vitamins"), ("09:00", "Plan the day"),
          ("12:30", "Walk after lunch"), ("15:00", "Tidy the desk"), ("18:00", "Cook dinner"),
          ("19:30", "Call a friend"), ("21:30", "Lay out tomorrow's clothes"), ("22:00", "Read 10 pages")]


def page(key):
    c = SCHEMES["light"]
    rows = "".join(row(t, n) for t, n in HABITS)
    body = HEADER.format(h="Habits") + "<main>" + FILTERS[key] + "<ul>" + rows + "</ul></main>" + NAV.format(today="")
    return BASE.format(title=f"Habits filters {key}", extra=HABITS_CSS + EXTRA, body=body, **c)


for k in FILTERS:
    (HERE / f"filters-{k}.html").write_text(page(k), encoding="utf-8", newline="\n")
print("wrote filters A to D")
