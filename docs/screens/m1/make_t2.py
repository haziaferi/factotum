"""Writes the M1 T2 mockups in light and dark: an item's page (in place), the Reminders list, the alarm ringing.

Uses make_today.py's schemes and row styles, so the rows match the approved item rows.
Run: python docs/screens/m1/make_t2.py
"""
from pathlib import Path

from make_today import SCHEMES

HERE = Path(__file__).parent
DOT = {"light": "#8E4B10", "dark": "#E0A060"}  # the sample label Home, as in make_labels.py

BASE = """<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>{title}</title>
<style>
:root{{--surface:{surface};--container:{container};--low:{low};--field:{field};--on:{on};--onv:{onv};--primary:{primary};--onp:{onp};--sc:{sc};--onsc:{onsc};--pc:{pc};--onpc:{onpc};--outline:{outline};--outlinev:{outlinev}}}
*{{box-sizing:border-box}}
body{{margin:0;background:var(--surface);color:var(--on);font:16px/1.5 Roboto,"Segoe UI",system-ui,sans-serif;height:100vh;display:flex;flex-direction:column}}
header{{height:64px;display:flex;align-items:center;padding:0 4px 0 16px}}
header h1{{flex:1;min-width:0;font-size:22px;line-height:1.25;font-weight:400;margin:0}}
.icon{{font:inherit;font-size:20px;color:var(--on);background:none;border:0;width:48px;height:48px;border-radius:50%}}
main{{flex:1;min-height:0;overflow-y:auto}}
ul{{list-style:none;margin:0;padding:0}}
.row{{display:flex;align-items:center;min-height:56px;padding:0 4px 0 16px}}
.lead{{min-width:52px;width:4.4em;flex:none;padding-right:8px;font-size:12px;line-height:1.2;color:var(--onv);display:flex;flex-direction:column;gap:4px}}
.dot{{width:8px;height:8px;border-radius:50%;display:inline-block}}
.title{{flex:1;min-width:0;overflow-wrap:break-word;font:inherit;color:var(--on);background:none;border:0;text-align:left;padding:0;min-height:48px}}
.done{{width:48px;height:48px;background:none;border:0;position:relative;flex:none}}
.done::after{{content:"";position:absolute;left:13px;top:13px;width:22px;height:22px;border:2px solid var(--onv);border-radius:50%;box-sizing:border-box}}
.open{{background:var(--low);border-top:1px solid var(--outlinev);border-bottom:1px solid var(--outlinev)}}
.fields{{padding:0 16px 8px calc(16px + min(4.4em, 72px))}}
.field{{display:flex;flex-direction:column;justify-content:center;min-height:56px;border-top:1px solid var(--outlinev)}}
.field .k{{font-size:12px;color:var(--onv)}}
.field .v{{font:inherit;color:var(--on);background:none;border:0;padding:0;text-align:left}}
.field .unset{{color:var(--primary);font-weight:500;font-size:14px}}
.word{{color:var(--primary);border-bottom:2px solid var(--primary)}}
.txt{{font:inherit;font-size:14px;font-weight:500;color:var(--primary);background:none;border:0;min-height:48px;padding:0 12px 0 0;text-align:left}}
.day{{font-size:14px;font-weight:500;color:var(--onv);margin:32px 0 0;padding:0 16px}}
.fold{{display:flex;align-items:center;min-height:48px;padding:0 16px;font-size:14px;color:var(--onv);border-top:1px solid var(--outlinev)}}
nav{{flex:none;height:80px;background:var(--container);display:flex;justify-content:space-around;align-items:center}}
.tab{{font:inherit;font-size:12px;color:var(--onv);background:none;border:0;display:flex;flex-direction:column;align-items:center;gap:4px;min-width:56px;flex:1;padding:0}}
.tab .pill{{width:56px;height:32px;display:grid;place-items:center;border-radius:16px;font-size:18px}}
.tab[aria-current=page]{{color:var(--on);font-weight:500}}
.tab[aria-current=page] .pill{{background:var(--sc);color:var(--onsc);border:1.5px solid var(--onsc)}}
.hub .pill{{width:44px;height:44px;border-radius:50%;background:var(--primary);color:var(--onp);margin:-6px 0}}
{extra}
</style>
</head>
<body>
{body}
</body>
</html>
"""

NAV = """<nav aria-label="Main" data-text-scale="fixed">
<button class="tab"{today}><span class="pill" aria-hidden="true">&#9745;</span>Today</button>
<button class="tab"><span class="pill" aria-hidden="true">&#9638;</span>Calendar</button>
<button class="tab hub"><span class="pill" aria-hidden="true">&#11041;</span>Hub</button>
<button class="tab"><span class="pill" aria-hidden="true">&#9636;</span>Pages</button>
<button class="tab"><span class="pill" aria-hidden="true">&#9786;</span>Check-in</button>
</nav>"""

HEADER = """<header data-text-scale="fixed"><h1>{h}</h1><button class="icon" aria-label="Search">&#9906;</button><button class="icon" aria-label="Edit">&#9998;</button><button class="icon" aria-label="Settings">&#9881;</button></header>"""


LABEL_DOTS = {"light": {"Health": "#2E7D32", "Home": "#8E4B10", "Work": "#1565C0"},
              "dark": {"Health": "#81C784", "Home": "#E0A060", "Work": "#90CAF9"}}


CHIPS_CSS = """
.chips{display:flex;flex-wrap:wrap;gap:16px 8px;padding:4px 16px 8px}
.chip{font:inherit;font-size:14px;color:var(--on);background:none;border:1px solid var(--outline);border-radius:8px;min-height:32px;padding:4px 16px;position:relative}
.chip::before{content:"";position:absolute;left:0;right:0;top:-8px;bottom:-8px}
.chip[aria-pressed=true]{background:var(--pc);color:var(--onpc);border-color:var(--pc);font-weight:500}
"""


def label_row(mode):
    """The label filter row, in the place and form Today has it (T1.7; E, owner 2026-11-30)."""
    chips = "".join(f'<button class="chip" style="white-space:nowrap;flex:none"><span class="dot" style="background:{c};margin-right:8px" aria-hidden="true"></span>{n}</button>'
                    for n, c in sorted(LABEL_DOTS[mode].items()))
    return f'<div class="chips" role="toolbar" aria-label="Filter by label" style="flex-wrap:nowrap;overflow-x:auto;margin-bottom:4px">{chips}</div>'


def row(time, title, dot=None, done=True):
    d = f'<span class="dot" style="background:{dot}" aria-hidden="true"></span>' if dot else ""
    act = '<button class="done" aria-label="Done"></button>' if done else '<span style="width:48px"></span>'
    return f'<li class="row"><span class="lead"><span>{time}</span>{d}</span><button class="title">{title}</button>{act}</li>'


def open_row(time, title, dot, extra_field=""):
    return ('<li class="open">'
            f'<div class="row"><span class="lead"><span>{time}</span><span class="dot" style="background:{dot}" aria-hidden="true"></span></span>'
            f'<button class="title" aria-expanded="true" style="font-weight:500">{title}</button><button class="done" aria-label="Done"></button></div>'
            '<div class="fields">'
            '<div class="field"><span class="k">When</span><span class="v">Once on <span class="word">Tue 1 Dec</span> at <span class="word">10:30</span></span></div>'
            f'{extra_field}'
            '<div class="field"><span class="k">Reminder</span><button class="v unset">Add a reminder</button></div>'
            f'<div class="field"><span class="k">Label</span><span class="v"><span class="dot" style="background:{dot}" aria-hidden="true"></span> Home</span></div>'
            '<div class="field"><span class="k">Notes</span><button class="v unset">Add a note</button></div>'
            '</div></li>')


def item_page(mode):
    dot = DOT[mode]
    body = (HEADER.format(h="Today") + '<main><ul>'
            + row("09:00<br>09:45", "Dentist", done=False)
            + open_row("10:30", "Call the bank", dot)
            + row("&#8211;", "Buy stamps")
            + row("18:00", "Stretch")
            + '</ul><div class="fold">Done today · 2 &#9662;</div></main>' + NAV.format(today=' aria-current="page"'))
    return body, ""


def reminders(mode):
    dot = DOT[mode]
    skip = '<button class="txt">Skip for today</button>'
    body = (HEADER.format(h="Reminders") + '<main>' + label_row(mode)
            + '<h2 class="day">Today</h2><ul>' + open_row("10:30", "Call the bank", dot, extra_field=f'<div class="field" style="border-top:0">{skip}</div>')
            + row("18:00", "Stretch") + '</ul><div class="fold">Done today · 1 &#9662;</div>'
            + '<h2 class="day">Tomorrow</h2><ul>' + row("08:00", "Take vitamins") + '</ul>'
            + '<h2 class="day">This week</h2><ul>' + row("Thu<br>09:00", "Pay the fine") + '</ul>'
            + '</main>' + NAV.format(today=""))
    return body, CHIPS_CSS


ALARM_CSS = """
.alarm{flex:1;display:flex;flex-direction:column;align-items:center;justify-content:space-between;padding:96px 24px 48px;text-align:center}
.clock{font-size:57px;line-height:1.1;margin:0}
.what{font-size:24px;margin:16px 0 0}
.snooze{font:inherit;font-size:18px;font-weight:500;color:var(--onsc);background:var(--sc);border:0;border-radius:28px;width:100%;max-width:320px;min-height:96px}
.slide{position:relative;width:100%;max-width:320px;height:64px;border-radius:32px;border:1px solid var(--outlinev);display:flex;align-items:center;justify-content:center;font-size:16px;color:var(--onv)}
.knob{position:absolute;left:6px;top:6px;width:50px;height:50px;border-radius:50%;background:var(--onv);}
.stack{width:100%;display:flex;flex-direction:column;align-items:center;gap:32px}
"""


def alarm(mode):
    body = ('<main class="alarm" aria-label="Alarm"><div><p class="clock">10:30</p><p class="what">Call the bank</p></div>'
            '<div class="stack"><button class="snooze" data-primary>Snooze 10 min</button>'
            '<div class="slide" role="slider" aria-label="Slide to dismiss" aria-valuemin="0" aria-valuemax="100" aria-valuenow="0" tabindex="0"><span class="knob" aria-hidden="true"></span>Slide to dismiss</div></div></main>')
    return body, ALARM_CSS


for mode, c in SCHEMES.items():
    for name, fn in (("item-page", item_page), ("reminders", reminders), ("alarm", alarm)):
        body, extra = fn(mode)
        html = BASE.format(title=f"{name} in Material 3 ({mode})", extra=extra, body=body, **c)
        (HERE / f"{name}-m3-{mode}.html").write_text(html, encoding="utf-8", newline="\n")
print("wrote item-page, reminders and alarm, light and dark")
