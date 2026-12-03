"""Today for M1, in decision 15's zones, with only M1's modules: two placements of the capture line, light and dark.

today-top-{mode}.html     the capture line at the top (decision 15's zone 1), under the label filter row
today-bottom-{mode}.html  the capture line docked above the bar (the earlier M1 mockup)
Zones, top to bottom (decision 15): still open from earlier days (folded, neutral), the agenda, routines due;
each ends with its own "Done today · n". Running timers, check-in with the ledger, the journal with pinned pages,
and the goals row (T3b.5b) belong to modules M1 does not build, so they are left out until those modules arrive.
Run: python docs/screens/m1/make_today_m1.py
"""
from pathlib import Path

from make_today import SCHEMES
from make_t2 import BASE, NAV, HEADER, row, label_row, CHIPS_CSS

HERE = Path(__file__).parent

CSS = CHIPS_CSS + """
.zone{font-size:14px;font-weight:500;color:var(--onv);margin:24px 0 0;padding:0 16px}
.earlier{display:flex;align-items:center;min-height:48px;padding:0 16px;font-size:14px;color:var(--onv);background:none;border:0;width:100%;font-family:inherit;text-align:left}
.capline{display:flex;align-items:center;gap:4px;padding:4px 4px 4px 16px}
.capfield{flex:1;background:var(--field);border-radius:4px 4px 0 0;border-bottom:1px solid var(--onv);padding:12px;color:var(--onv);font:inherit;text-align:left;border-top:0;border-left:0;border-right:0}
.dock{background:var(--low);border-top:1px solid var(--outlinev);padding:8px 0}
.txt2{font:inherit;font-size:14px;font-weight:500;color:var(--primary);background:none;border:0;min-width:48px;min-height:48px;padding:0 13px 0 8px;text-align:right}
"""

CAPTURE = ('<div class="capline"><button class="capfield" data-primary>Add anything…</button>'
           '<button class="icon" aria-label="More">&#8943;</button></div>')


def zones():
    return ('<button class="earlier">Still open from earlier · 2 &#9662;</button>'
            '<h2 class="zone">Agenda</h2><ul>'
            + row("09:00<br>09:45", "Dentist", done=False) + row("10:30", "Call the bank") + row("&#8211;", "Buy stamps")
            + '</ul><div class="fold">Done today · 1 &#9662;</div>'
            '<h2 class="zone">Routines</h2><ul>'
            + row("07:00", "Drink a glass of water") + row("07:05", "Stretch")
            + '<li class="row"><span class="lead"><span>14:00</span></span><button class="title">Water <span style="font-size:14px;color:var(--onv)">· 3 glasses today</span></button><button class="txt2">Log</button></li>'
            + row("22:00<br>23:00", "Read 10 pages")
            + '</ul><div class="fold">Done today · 2 &#9662;</div>')


def page(mode, where):
    head = HEADER.format(h="Today")
    if where == "top":
        body = head + '<main>' + label_row(mode) + CAPTURE + zones() + '</main>' + NAV.format(today=' aria-current="page"')
    else:
        body = head + '<main>' + label_row(mode) + zones() + '</main><div class="dock">' + CAPTURE + '</div>' + NAV.format(today=' aria-current="page"')
    return BASE.format(title=f"Today, capture at the {where} ({mode})", extra=CSS, body=body, **SCHEMES[mode])


for mode in SCHEMES:
    for where in ("top", "bottom"):
        (HERE / f"today-{where}-{mode}.html").write_text(page(mode, where), encoding="utf-8", newline="\n")
print("wrote today-top and today-bottom, light and dark")
