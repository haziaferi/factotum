"""Writes the M1 Habits mockups (T3a) in light and dark: the Habits list and the New habit sheet.

Reuses make_t2.py's page frame, rows and bar, so habits read like item rows (the consistency rule).
Run: python docs/screens/m1/make_habits.py
"""
from pathlib import Path

from make_today import SCHEMES
from make_t2 import BASE, NAV, HEADER, row, label_row

HERE = Path(__file__).parent

CSS = """
.chips{display:flex;flex-wrap:wrap;gap:16px 8px;padding:4px 16px 8px}
.chip{font:inherit;font-size:14px;color:var(--on);background:none;border:1px solid var(--outline);border-radius:8px;min-height:32px;padding:4px 16px;position:relative}
.chip::before{content:"";position:absolute;left:0;right:0;top:-8px;bottom:-8px}
.chip[aria-pressed=true]{background:var(--pc);color:var(--onpc);border-color:var(--pc);font-weight:500}
.block{font-size:14px;font-weight:500;color:var(--onv);margin:32px 0 0;padding:0 16px}
.routine{margin:16px 0 0;padding:0 16px 0 calc(16px + min(4.4em, 72px))}
.routine .name{font-size:16px;font-weight:500;margin:0}
.routine .cue{font-size:12px;color:var(--onv);margin:0}
.cue-line{display:block;font-size:12px;color:var(--onv);line-height:1.3}
.sheet{background:var(--low);border-top:1px solid var(--outlinev);border-radius:28px 28px 0 0;padding:8px 16px 16px}
.handle{width:32px;height:4px;border-radius:2px;background:var(--onv);margin:8px auto 8px}
.head{display:flex;align-items:center;justify-content:space-between;min-height:48px}
.head h2{font-size:16px;font-weight:500;margin:0}
.btn{font:inherit;font-size:14px;font-weight:500;color:var(--primary);background:none;border:0;min-width:48px;min-height:48px;padding:0 12px;border-radius:20px}
.btn.filled{background:var(--primary);color:var(--onp);min-height:40px;padding:0 24px;margin:4px 0;position:relative}
.btn.filled::before{content:"";position:absolute;left:0;right:0;top:-4px;bottom:-4px}
.chooser{margin-top:32px;padding-bottom:8px}
.chooser h3{font-size:14px;font-weight:500;color:var(--onv);margin:0 0 12px}
.pinned{border-top:1px solid var(--outline);padding-top:8px}
.sentence{font-size:20px;line-height:2.4;margin:8px 0}
.wordb{font:inherit;line-height:1.2;color:var(--primary);background:none;border:0;padding:0 2px;border-bottom:2px solid var(--primary);border-radius:0;position:relative}
.wordb::before{content:"";position:absolute;left:0;right:0;top:-0.35em;bottom:-0.35em}
.blank{font:inherit;line-height:1.2;color:var(--onv);background:var(--field);border:0;border-bottom:2px solid var(--onv);border-radius:4px 4px 0 0;padding:2px 8px;width:7.5em;max-width:100%}
.foot{display:flex;align-items:center;justify-content:space-between;gap:8px;flex-wrap:wrap}
.next{font-size:14px;color:var(--onv);margin:0}
"""


def habits_list(mode):
    tick = '<span aria-hidden="true">&#10003; </span>'
    body = (HEADER.format(h="Habits") + '<main>' + label_row(mode)
            + f'<div class="chips" role="toolbar" aria-label="Energy"><button class="chip" aria-pressed="true">{tick}High</button><button class="chip">Mid</button><button class="chip">Low</button></div>'
            + '<h2 class="block">Morning</h2>'
            + '<div class="routine"><p class="name">Morning routine</p><p class="cue">After waking</p></div><ul>'
            + row("07:00", "Drink a glass of water") + row("07:05", "Stretch") + '</ul><ul>'
            + row("08:30", '<span class="cue-line">After the walk</span>Take vitamins') + '</ul>'
            + '<h2 class="block">Afternoon</h2><ul>'
            + '<li class="row"><span class="lead"><span>14:00</span></span><button class="title">Water <span style="font-size:14px;color:var(--onv)">· 3 glasses today</span></button><button class="txt" style="padding:0 13px 0 8px;text-align:right">Log</button></li></ul>'
            + '<h2 class="block">Evening</h2><ul>'
            + row("22:00<br>23:00", '<span class="cue-line">Before bed</span>Read 10 pages') + '</ul>'
            + '<div class="fold">Done today · 1 &#9662;</div></main>' + NAV.format(today=""))
    return body


def new_habit(mode):
    ifs = "".join(f'<button class="chip">{n}</button>' for n in ("After waking", "After the walk", "After lunch", "Before bed", "When I get home"))
    sheet = ('<section class="sheet" aria-labelledby="nh-title"><div class="handle"></div>'
             '<div class="head"><button class="btn">Cancel</button><h2 id="nh-title">New habit</h2><button class="btn filled" data-primary>Add</button></div>'
             f'<div class="chooser"><h3>Available ifs · 5</h3><div class="chips" style="padding:0">{ifs}</div></div>'
             '<div class="pinned"><p class="sentence"><button class="wordb">If</button> <input class="blank" aria-label="The if" placeholder="something"> then '
             '<input class="blank" aria-label="The habit" placeholder="the habit">, <button class="wordb">every day</button>, '
             '<button class="wordb">no set time</button>, <button class="wordb">energy</button>.</p>'
             '<div class="foot"><p class="next">Next: tomorrow, any time</p><div><button class="icon" aria-label="Undo">&#8630;</button><button class="icon" aria-label="Redo">&#8631;</button></div></div></div>'
             '</section>')
    body = (HEADER.format(h="Habits") + '<main><ul>' + row("07:00", "Drink a glass of water") + row("07:05", "Stretch") + '</ul></main>' + sheet)
    return body


for mode, c in SCHEMES.items():
    for name, fn in (("habits", habits_list), ("new-habit", new_habit)):
        html = BASE.format(title=f"{name} in Material 3 ({mode})", extra=CSS, body=fn(mode), **c)
        (HERE / f"{name}-m3-{mode}.html").write_text(html, encoding="utf-8", newline="\n")
print("wrote habits and new-habit, light and dark")
