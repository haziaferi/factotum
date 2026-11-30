"""Writes M1's remaining mockups in light and dark, from the approved October parts:
- hub-m3:        the Hub sheet (T1.4 A0) with M1's screens only; ⚙'s screens stay behind ⚙ (R191)
- toast-m3:      an Undo toast anchored above the bar (T1.8: 7 s, merged, swipe to free) and a failure banner (T1.9)
- empty-m3:      Today with nothing to show ("Nothing here.", T1.9)
- trash-m3:      Trash grouped by kind, a selection in the header with Restore and Delete forever (held), Empty Trash
                 held, fixed top right (T1.8)
- notify-m3:     the alarm while the phone is in use (Snooze and Open, owner 2026-11-30) and the upcoming notification
                 with Skip for today (T2)
- colour-m3:     a label's guided colour picker: named swatches kept apart for colour-blind vision, then Custom
Run: python docs/screens/m1/make_rest.py
"""
from pathlib import Path

from make_today import SCHEMES
from make_t2 import BASE, NAV, HEADER, row, label_row, CHIPS_CSS

HERE = Path(__file__).parent

CSS = CHIPS_CSS + """
.scrim{position:absolute;inset:0;background:rgba(0,0,0,.32)}
.stage{position:relative;flex:1;display:flex;flex-direction:column;min-height:0}
.sheet{position:absolute;left:0;right:0;bottom:0;background:var(--low);border-top:1px solid var(--outlinev);border-radius:28px 28px 0 0;padding:8px 16px 16px}
.handle{width:32px;height:4px;border-radius:2px;background:var(--onv);margin:8px auto 16px}
.capline{display:flex;align-items:center;gap:4px}
.capfield{flex:1;background:var(--field);border:0;border-bottom:1px solid var(--onv);border-radius:4px 4px 0 0;padding:12px;color:var(--onv);font:inherit;text-align:left}
.card{background:var(--surface);border:1px solid var(--outlinev);border-radius:12px;margin-top:16px;padding:4px 0}
.cardh{font-size:14px;font-weight:500;color:var(--onv);margin:8px 16px 0}
.link{display:flex;align-items:center;min-height:48px;padding:0 16px;width:100%;background:none;border:0;font:inherit;color:var(--on);text-align:left}
.toast{position:absolute;left:16px;right:16px;bottom:8px;background:var(--on);color:var(--surface);border-radius:8px;display:flex;align-items:center;gap:8px;padding:4px 4px 4px 16px;min-height:48px}
.toast span{flex:1;font-size:14px}
.toast button{font:inherit;font-size:14px;font-weight:500;color:var(--surface);background:none;border:0;min-height:48px;padding:0 12px;text-decoration:underline}
.banner{display:flex;align-items:center;gap:8px;background:var(--sc);color:var(--onsc);padding:8px 4px 8px 16px;min-height:56px}
.banner span{flex:1;font-size:14px}
.banner button{font:inherit;font-size:14px;font-weight:500;color:var(--onsc);background:none;border:1px solid var(--onsc);border-radius:20px;min-height:40px;padding:0 16px}
.empty{flex:1;display:flex;flex-direction:column;align-items:center;justify-content:center;gap:16px;color:var(--onv);font-size:16px}
.sel{height:64px;display:flex;align-items:center;gap:4px;padding:0 4px;background:var(--sc);color:var(--onsc)}
.sel h1{flex:1;font-size:18px;font-weight:500;margin:0}
.held{font:inherit;font-size:14px;font-weight:500;color:var(--onsc);background:none;border:1px solid var(--onsc);border-radius:20px;min-height:40px;padding:0 14px}
.group{font-size:14px;font-weight:500;color:var(--onv);margin:24px 0 0;padding:0 16px}
.check{width:20px;height:20px;border:2px solid var(--onv);border-radius:3px;flex:none;margin-right:16px}
.check.on{background:var(--primary);border-color:var(--primary)}
.bar-top{height:64px;display:flex;align-items:center;padding:0 4px}
.bar-top h1{flex:1;font-size:22px;font-weight:400;margin:0}
.emptytrash{font:inherit;font-size:14px;font-weight:500;color:var(--primary);background:none;border:0;min-height:48px;padding:0 12px}
.notif{background:var(--container);color:var(--on);border-radius:20px;margin:8px;padding:12px 16px;border:1px solid var(--outlinev)}
.notif .app{font-size:12px;color:var(--onv)}
.notif .what{font-size:16px;font-weight:500;margin:4px 0 0}
.notif .when{font-size:14px;color:var(--onv)}
.acts{display:flex;gap:8px;margin-top:8px}
.acts button{font:inherit;font-size:14px;font-weight:500;color:var(--primary);background:none;border:0;min-height:48px;padding:0 12px}
.sw{display:grid;grid-template-columns:repeat(4,1fr);gap:16px 8px;margin:4px 0 16px}
.swatch{display:flex;flex-direction:column;align-items:center;gap:4px;background:none;border:0;font:inherit;font-size:12px;color:var(--on);min-height:48px;padding:4px 0}
.swatch i{width:28px;height:28px;border-radius:50%;display:block}
.swatch[aria-pressed=true] i{outline:3px solid var(--on);outline-offset:3px}
.swatch[aria-pressed=true]{font-weight:500}
.used{font-size:12px;color:var(--onv)}
.custom{font:inherit;font-size:14px;font-weight:500;color:var(--primary);background:none;border:1px solid var(--outline);border-radius:20px;min-height:40px;padding:0 24px}
"""

# Named swatches, fitted to 3:1 against each surface, spaced for colour-blind vision (the sample set).
SWATCHES = {
    "light": [("Green", "#2E7D32"), ("Brown", "#8E4B10"), ("Blue", "#1565C0"), ("Purple", "#6A1B9A"),
              ("Teal", "#00695C"), ("Red", "#C62828"), ("Orange", "#B34700"), ("Grey", "#5F5E5A")],
    "dark": [("Green", "#81C784"), ("Brown", "#E0A060"), ("Blue", "#90CAF9"), ("Purple", "#CE93D8"),
             ("Teal", "#80CBC4"), ("Red", "#EF9A9A"), ("Orange", "#FFB74D"), ("Grey", "#BDBDBD")],
}


def today_rows():
    return '<ul>' + row("10:30", "Call the bank") + row("&#8211;", "Buy stamps") + row("18:00", "Stretch") + '</ul>'


def hub(mode):
    cards = ('<div class="card"><h2 class="cardh">Daily basics</h2><button class="link">Habits</button><button class="link">Reminders</button></div>')
    sheet = ('<section class="sheet" aria-label="Hub"><div class="handle"></div>'
             '<div class="capline"><button class="capfield">Add anything…</button><button class="icon" aria-label="More">&#8943;</button></div>'
             + cards + '</section>')
    return HEADER.format(h="Today") + '<div class="stage"><main>' + today_rows() + '</main><div class="scrim"></div>' + sheet + '</div>' + NAV.format(today="")


def toast(mode):
    banner = '<div class="banner" role="status"><span>Sync folder unreachable.</span><button>Fix</button></div>'
    t = '<div class="toast" role="status"><span>2 done</span><button>Undo</button></div>'
    return HEADER.format(h="Today") + banner + '<div class="stage"><main>' + label_row(mode) + today_rows() + '</main>' + t + '</div>' + NAV.format(today=' aria-current="page"')


def empty(mode):
    return (HEADER.format(h="Today") + '<main style="display:flex;flex-direction:column">' + label_row(mode)
            + '<div class="empty"><p style="margin:0">Nothing here.</p></div></main>' + NAV.format(today=' aria-current="page"'))


def trash(mode):
    def trow(name, on=False):
        return f'<li class="row"><span class="check{" on" if on else ""}" aria-hidden="true"></span><button class="title">{name}</button></li>'
    head = ('<header class="sel" data-text-scale="fixed"><button class="icon" aria-label="Clear selection" style="color:inherit">&#10005;</button>'
            '<h1>1 selected</h1><button class="held">Restore</button><button class="held">Delete forever</button></header>')
    return (head + '<main><h2 class="group">Items</h2><ul>' + trow("Call the plumber", True) + trow("Return the library book") + '</ul>'
            '<h2 class="group">Habits</h2><ul>' + trow("Floss") + '</ul></main>' + NAV.format(today=""))


def notify(mode):
    alarm = ('<div class="notif" role="alert"><div class="app">Factotum · now</div><div class="what">Call the bank</div><div class="when">10:30</div>'
             '<div class="acts"><button>Snooze 10 min</button><button>Open</button></div></div>')
    upcoming = ('<div class="notif"><div class="app">Factotum · in 1 h</div><div class="what">Take vitamins</div><div class="when">Alarm at 08:30</div>'
                '<div class="acts"><button>Skip for today</button></div></div>')
    # The alarm is a heads-up over whatever is open (Android draws it; a swipe up hides it). The upcoming
    # notification is quiet (T2): it never pops up, it waits in the notification shade, drawn here as the shade.
    heads_up = '<div style="position:absolute;left:0;right:0;top:0;z-index:2">' + alarm + '</div>'
    shade = ('<div style="background:var(--low);border-bottom:1px solid var(--outlinev);padding:8px 0 16px">'
             '<p style="font-size:14px;color:var(--onv);margin:8px 16px 0">Notification shade</p>' + upcoming + '</div>')
    rest = HEADER.format(h="Today") + '<main>' + today_rows() + '</main>' + NAV.format(today=' aria-current="page"')
    return (heads_up + rest) if PART == "alarm" else (shade + rest)


def colour(mode):
    used = {"Green": "Health", "Brown": "Home", "Blue": "Work"}
    sw = "".join(
        f'<button class="swatch" aria-pressed="{"true" if n == "Green" else "false"}"><i style="background:{c}" aria-hidden="true"></i>{n}'
        f'{"<span class=used>" + used[n] + "</span>" if n in used else ""}</button>'
        for n, c in SWATCHES[mode])
    sheet = ('<section class="sheet" aria-labelledby="col-title"><div class="handle"></div>'
             '<h2 id="col-title" style="font-size:16px;font-weight:500;margin:0 0 0">Colour for Health</h2>'
             f'<div class="sw">{sw}</div><button class="custom">Custom colour</button></section>')
    return HEADER.format(h="Health") + '<div class="stage"><main></main><div class="scrim"></div>' + sheet + '</div>' + NAV.format(today="")


PART = "alarm"


def notify_shade(mode):
    global PART
    PART = "shade"
    try:
        return notify(mode)
    finally:
        PART = "alarm"


for mode, c in SCHEMES.items():
    for name, fn in (("hub", hub), ("toast", toast), ("empty", empty), ("trash", trash), ("notify", notify),
                     ("notify-shade", notify_shade), ("colour", colour)):
        html = BASE.format(title=f"{name} in Material 3 ({mode})", extra=CSS, body=fn(mode), **c)
        (HERE / f"{name}-m3-{mode}.html").write_text(html, encoding="utf-8", newline="\n")
print("wrote hub, toast, empty, trash, notify and colour, light and dark")
