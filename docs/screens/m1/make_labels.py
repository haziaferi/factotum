"""Writes the M1 labels mockups (T1.7) on top of the approved Today mockup, in light and dark.

- labels-m3-{mode}.html: Today with a label dot under each time or kind mark, the filter bar of
  named dots, and the # suggestions as chips above the capture line.
- picker-m3-{mode}.html: the picker sheet, every label in a grid, alphabetical, the search-and-create box below.
Run after make_today.py: python docs/screens/m1/make_labels.py
"""
from pathlib import Path

HERE = Path(__file__).parent

# Sample label colours (the person picks them; these are fitted to 3:1 against the surface in each mode).
DOTS = {
    "light": {"Health": "#2E7D32", "Home": "#8E4B10", "Work": "#1565C0"},
    "dark": {"Health": "#81C784", "Home": "#E0A060", "Work": "#90CAF9"},
}

# Row title -> its label (one per item, R111), with a count when an item would show more.
ROW_LABELS = {"Dentist": "Health", "Call the bank": "Home", "Water ": "Health", "Stretch": "Health",
              "Packing": "Home", "Weight": "Health"}

CSS = """
.lead{display:flex;flex-direction:column;align-items:flex-start;justify-content:center;gap:4px}
.dot{width:8px;height:8px;border-radius:50%;display:inline-block}
.filters{display:flex;gap:8px;padding:4px 16px 8px;overflow-x:auto}
.fchip{font:inherit;font-size:14px;color:var(--on);background:none;border:1px solid var(--outline);border-radius:8px;min-height:32px;padding:4px 12px;display:flex;align-items:center;gap:8px;position:relative;white-space:nowrap}
.fchip::before{content:"";position:absolute;left:0;right:0;top:-8px;bottom:-8px}
.fchip[aria-pressed=true]{background:var(--pc);color:var(--onpc);border-color:var(--pc);font-weight:500}
.hashes{display:flex;gap:8px;padding:0 0 8px;flex-wrap:wrap}
.picker{background:var(--low);border-top:1px solid var(--outlinev);border-radius:28px 28px 0 0;padding:8px 16px 16px}
.grid{display:grid;grid-template-columns:repeat(auto-fill,minmax(120px,1fr));gap:16px 8px;margin:8px 0 16px}
.search{background:var(--field);border-radius:4px 4px 0 0;border-bottom:2px solid var(--primary);padding:12px;color:var(--onv)}
.pick-head{display:flex;align-items:center;justify-content:space-between;min-height:48px}
.pick-head h2{font-size:16px;font-weight:500;margin:0}
"""


def dot(colour):
    return f'<span class="dot" style="background:{colour}" aria-hidden="true"></span>'


def chip(name, colour, on=False):
    pressed = ' aria-pressed="true"' if on else ""
    tick = '<span aria-hidden="true">&#10003;</span>' if on else ""
    return f'<button class="fchip"{pressed}>{tick}{dot(colour)}{name}</button>'


def labels_page(mode):
    html = (HERE / f"today-m3-{mode}.html").read_text(encoding="utf-8")
    colours = DOTS[mode]
    html = html.replace("</style>", CSS + "</style>")
    html = html.replace("<title>Today in Material 3", "<title>Labels on Today in Material 3")
    for title, label in ROW_LABELS.items():
        marker = f'<span class="title">{title}'
        start = html.index(marker)
        lead_open = html.rindex('<span class="lead">', 0, start)
        lead_close = html.index("</span>", lead_open + len('<span class="lead">'))
        # A kind mark is itself a span: close after it.
        if html[lead_open:lead_close].count("<span") > 1:
            lead_close = html.index("</span>", lead_close + 7)
        inner = html[lead_open + len('<span class="lead">'):lead_close]
        new = f'<span class="lead"><span>{inner}</span>{dot(colours[label])}'
        html = html[:lead_open] + new + html[lead_close:]
    filters = "".join(chip(n, colours[n]) for n in sorted(colours))
    html = html.replace("<main>", f'<main>\n<div class="filters" role="toolbar" aria-label="Filter by label">{filters}</div>', 1)
    hashes = chip("Health", colours["Health"]) + chip("Home", colours["Home"])
    html = html.replace('<div class="line">', f'<div class="hashes" aria-label="Label suggestions">{hashes}</div>\n<div class="line">', 1)
    return html


def picker_page(mode):
    html = (HERE / f"today-m3-{mode}.html").read_text(encoding="utf-8")
    colours = DOTS[mode]
    html = html.replace("</style>", CSS + "</style>")
    html = html.replace("<title>Today in Material 3", "<title>Label picker in Material 3")
    names = sorted(list(colours) + ["Errands", "Family", "Reading"])
    extra = {"light": "#49454F", "dark": "#CAC4D0"}[mode]
    grid = "".join(chip(n, colours.get(n, extra), on=(n == "Health")) for n in names)
    start = html.index('<section class="sheet"')
    end = html.index("</section>", start) + len("</section>")
    sheet = ('<section class="picker" aria-labelledby="pick-title"><div class="handle"></div>'
             '<div class="pick-head"><h2 id="pick-title">Label</h2></div>'
             f'<div class="grid">{grid}</div>'
             '<div class="search">Search or create a label</div></section>')
    return html[:start] + sheet + html[end:]


for mode in DOTS:
    (HERE / f"labels-m3-{mode}.html").write_text(labels_page(mode), encoding="utf-8", newline="\n")
    (HERE / f"picker-m3-{mode}.html").write_text(picker_page(mode), encoding="utf-8", newline="\n")
print("wrote labels-m3 and picker-m3, light and dark")
