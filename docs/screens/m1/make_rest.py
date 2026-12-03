"""Writes M1's remaining mockups in light and dark (the 2026-12-03 batch), from the approved October parts:
- hub-m3:          the Hub sheet (T1.4 A0) with M1's screens only, grouped by the purpose map (P2 What's next,
                   P3 Daily basics); ⚙'s screens stay behind ⚙ (R191) - question B1
- toast-m3:        an Undo toast anchored above the bar (T1.8: 7 s, merged, swipe to free) and the failure banner (T1.9)
- perm-m3:         the banner for an alarm permission turned off (R207, R208; T1.8 F's banner)
- clash-m3:        a sync clash as a card on Today, versions stacked, in words (T1.8 D; R24's three answers)
- empty-m3:        Today on a new phone: no labels yet, so no label row; "Nothing here." (T1.9)
- empty-done-m3:   Today with everything done: "Nothing here." and each zone's own "Done today · n" (decision 15)
- filtered-m3:     Today filtered to nothing, naming the filter, with no button (T1.9)
- later-m3:        a tab M1 does not build: "Coming in a later version." (owner, 2026-11-30)
- trash-m3:        Trash at rest: grouped by kind, Empty Trash held, the header's glyphs in their places (R191)
- trash-select-m3: Trash with a selection: "n selected" with ✕, Restore and Delete forever (held) in the header (T1.8)
- notify-m3:       the alarm while the phone is in use (Snooze and Open, owner 2026-11-30)
- notify-shade-m3: the upcoming notification an hour before, in the shade, with Skip for today (T2)
- colour-m3:       a label's guided colour picker: eight swatches kept apart for every vision (colour_cvd.py)
Run: python docs/screens/m1/make_rest.py
"""
from pathlib import Path

from make_today import SCHEMES
from make_t2 import BASE, NAV, HEADER, label_row, CHIPS_CSS
from make_today_m1 import CAPTURE, CSS as TODAY_CSS, zones
from make_settings import BACK, GLYPHS
from colour_cvd import shown, rgb_hex

HERE = Path(__file__).parent

CSS = TODAY_CSS + """
.scrim{position:absolute;inset:0;background:rgba(0,0,0,.32)}
.stage{position:relative;flex:1;display:flex;flex-direction:column;min-height:0}
.sheet{position:absolute;left:0;right:0;bottom:0;background:var(--low);border-top:1px solid var(--outlinev);border-radius:28px 28px 0 0;padding:8px 16px 16px;max-height:100%;overflow-y:auto}
.handle{width:32px;height:4px;border-radius:2px;background:var(--onv);margin:8px auto 16px}
.sheet .capline{padding:0}
.card{background:var(--surface);border:1px solid var(--outlinev);border-radius:12px;margin-top:16px;padding:4px 0}
.cardh{font-size:14px;font-weight:500;color:var(--onv);margin:8px 16px 0}
.link{display:flex;align-items:center;min-height:48px;padding:0 16px;width:100%;background:none;border:0;font:inherit;color:var(--on);text-align:left}
.toast{position:absolute;left:16px;right:16px;bottom:8px;background:var(--on);color:var(--surface);border-radius:8px;display:flex;align-items:center;gap:8px;padding:4px 4px 4px 16px;min-height:48px}
.toast span{flex:1;font-size:14px}
.toast button{font:inherit;font-size:14px;font-weight:500;color:var(--surface);background:none;border:0;min-height:48px;padding:0 12px;text-decoration:underline}
.banner{display:flex;align-items:center;flex-wrap:wrap;gap:4px 8px;background:var(--sc);color:var(--onsc);padding:8px 8px 8px 16px;min-height:56px}
.banner span{flex:1 1 12em;font-size:14px}
.banner button{font:inherit;font-size:14px;font-weight:500;color:var(--onsc);background:none;border:1px solid var(--onsc);border-radius:20px;min-height:40px;padding:0 16px;margin-left:auto;position:relative}
.banner button::before{content:"";position:absolute;left:0;right:0;top:-4px;bottom:-4px}
.empty{flex:1;display:flex;flex-direction:column;align-items:center;justify-content:center;gap:16px;color:var(--onv);font-size:16px;text-align:center;padding:24px 16px}
.empty p{margin:0}
.sel{min-height:64px;display:flex;align-items:center;gap:4px;padding:0 4px;background:var(--sc);color:var(--onsc)}
.sel h1{flex:1;min-width:0;font-size:18px;font-weight:500;margin:0}
.held{font:inherit;font-size:14px;font-weight:500;color:var(--onsc);background:none;border:1px solid var(--onsc);border-radius:20px;min-height:40px;padding:0 12px;position:relative;display:flex;align-items:center;gap:6px;white-space:nowrap}
.held::before{content:"";position:absolute;left:0;right:0;top:-4px;bottom:-4px}
.held .g{font-size:16px}
.group{font-size:14px;font-weight:500;color:var(--onv);margin:24px 0 0;padding:0 16px}
.check{width:20px;height:20px;border:2px solid var(--onv);border-radius:3px;flex:none;margin-right:16px;display:grid;place-items:center;color:var(--onp);font-size:14px;line-height:1}
.check.on{background:var(--primary);border-color:var(--primary)}
.bar-top{height:64px;display:flex;align-items:center;padding:0 4px}
.bar-top h1{flex:1;min-width:0;font-size:22px;line-height:1.25;font-weight:400;margin:0}
.tools{display:flex;justify-content:flex-end;padding:0 4px}
.emptytrash{font:inherit;font-size:14px;font-weight:500;color:var(--primary);background:none;border:1px solid var(--outline);border-radius:20px;min-height:40px;padding:0 16px;margin:4px 0;position:relative}
.emptytrash::before{content:"";position:absolute;left:0;right:0;top:-4px;bottom:-4px}
.kept{font-size:14px;color:var(--onv);padding:0 16px;margin:4px 0 0}
.notif{background:var(--container);color:var(--on);border-radius:20px;margin:8px;padding:12px 16px;border:1px solid var(--outlinev)}
.notif .app{font-size:12px;color:var(--onv)}
.notif .what{font-size:16px;font-weight:500;margin:4px 0 0}
.notif .when{font-size:14px;color:var(--onv)}
.acts{display:flex;flex-wrap:wrap;gap:0 8px;margin-top:8px}
.acts button{font:inherit;font-size:14px;font-weight:500;color:var(--primary);background:none;border:0;min-height:48px;padding:0 12px}
.sw{display:grid;grid-template-columns:repeat(auto-fill,minmax(72px,1fr));gap:8px;margin:4px 0 16px}
.swatch{display:flex;flex-direction:column;align-items:center;gap:4px;background:none;border:0;font:inherit;font-size:12px;color:var(--on);min-height:48px;padding:4px 0}
.swatch i{width:28px;height:28px;border-radius:50%;display:block}
.swatch[aria-pressed=true] i{outline:3px solid var(--on);outline-offset:3px}
.swatch[aria-pressed=true]{font-weight:500}
.used{font-size:12px;color:var(--onv)}
.hint{font-size:14px;color:var(--onv);margin:0 0 8px}
.custom{font:inherit;font-size:14px;font-weight:500;color:var(--primary);background:none;border:1px solid var(--outline);border-radius:20px;min-height:40px;padding:0 24px;position:relative}
.custom::before{content:"";position:absolute;left:0;right:0;top:-4px;bottom:-4px}
.clash{margin:8px 16px 0;border:1px solid var(--outline);border-radius:12px;padding:12px 16px 4px;background:var(--low)}
.clash h2{font-size:16px;font-weight:500;margin:0}
.clash p{font-size:14px;color:var(--onv);margin:2px 0 8px}
.ver{border-top:1px solid var(--outlinev);padding:8px 0}
.ver .k{font-size:12px;color:var(--onv);display:block}
.answers{display:flex;flex-wrap:wrap;gap:0 4px;margin:0 -12px}
.answers button{font:inherit;font-size:14px;font-weight:500;color:var(--primary);background:none;border:0;min-height:48px;padding:0 12px;text-align:left}
"""

# The guided picker's swatches: stored colours found by colour_cvd.py's search (8 swatches, the smallest distance
# between any two is 12.1 in both modes, for normal vision and the three colour-blind types). Drawn per mode by
# R109's rule (lightness moved, hue kept, to 3:1), the same function the check uses.
SWATCHES = [("Navy", "#212F82"), ("Orange", "#FFA659"), ("Sky", "#90C9D3"), ("Brown", "#54301F"),
            ("Lilac", "#B180FC"), ("Grey", "#717171"), ("Sage", "#8FA782"), ("Rust", "#A14206")]


def today(mode, top="", rows=None, labels=True):
    """The approved Today (decision 15's zones, capture at the top), with something put above it."""
    return (HEADER.format(h="Today") + top + '<main>' + (label_row(mode) if labels else "") + CAPTURE
            + (zones() if rows is None else rows) + '</main>')


def hub(mode):
    # The purpose map decides the Hub's groups (docs/screens/purpose-map.md): the Reminders list is P2 What's next,
    # Habits is P3 Daily basics. The draft put both under Daily basics.
    cards = ('<div class="card"><h2 class="cardh">What\'s next</h2><button class="link">Reminders</button></div>'
             '<div class="card"><h2 class="cardh">Daily basics</h2><button class="link">Habits</button></div>')
    sheet = ('<section class="sheet" aria-label="Hub"><div class="handle"></div>' + CAPTURE + cards + '</section>')
    return (HEADER.format(h="Today") + '<div class="stage"><main>' + label_row(mode) + CAPTURE + zones()
            + '</main><div class="scrim"></div>' + sheet + '</div>' + NAV.format(today=""))


def toast(mode):
    banner = '<div class="banner" role="status"><span>Sync folder unreachable.</span><button>Fix</button></div>'
    t = '<div class="toast" role="status"><span>2 done</span><button>Undo all</button></div>'
    # The toast lies over the last row in view (measured: its Done at every size). While it shows, the list gets
    # room at its foot, so that row can be scrolled clear instead of waiting 7 s or swiping the toast away.
    body = today(mode, top=banner).replace('<main>', '<main style="padding-bottom:64px">', 1)
    return ('<div class="stage">' + body + t + '</div>' + NAV.format(today=' aria-current="page"'))


def perm(mode):
    # T1.9's banner says what is wrong, in its words ("Sync folder unreachable." with Fix); R208 names which is off.
    banner = ('<div class="banner" role="status"><span>Notifications are off.</span><button>Fix</button></div>')
    return today(mode, top=banner) + NAV.format(today=' aria-current="page"')


def clash_folded(mode):
    # The card folded to one row, opening in place (as a row does, T2) into clash-m3's stacked versions (question B8).
    card = ('<section class="clash" aria-label="Changed on two devices" style="padding:4px 4px 4px 16px;display:flex;align-items:center;gap:8px">'
            '<span style="flex:1;min-width:0"><span style="display:block;font-weight:500">Call the bank</span>'
            '<span style="display:block;font-size:14px;color:var(--onv)">Changed on two devices</span></span>'
            '<button class="txt" style="padding:0 12px">Answer</button></section>')
    return (HEADER.format(h="Today") + '<main>' + label_row(mode) + CAPTURE + card + zones() + '</main>'
            + NAV.format(today=' aria-current="page"'))


def clash(mode):
    card = ('<section class="clash" aria-labelledby="clash-h"><h2 id="clash-h">Call the bank</h2>'
            '<p>Changed on two devices.</p>'
            '<div class="ver"><span class="k">This phone</span>Once on Tue 1 Dec at 10:30</div>'
            '<div class="ver"><span class="k">The other device</span>Once on Wed 2 Dec at 09:00</div>'
            # R24's answers (keep mine, take theirs, keep both) in plain words; the data layer holds no device names.
            '<div class="answers"><button>Keep this phone\'s</button><button>Keep the other\'s</button><button>Keep both</button></div>'
            '</section>')
    return (HEADER.format(h="Today") + '<main>' + label_row(mode) + CAPTURE + card + zones() + '</main>'
            + NAV.format(today=' aria-current="page"'))


def empty(mode):
    # A new phone: no label exists yet, so the label row is not drawn (question B7).
    return (HEADER.format(h="Today") + '<main style="display:flex;flex-direction:column">' + CAPTURE
            + '<div class="empty"><p>Nothing here.</p></div></main>' + NAV.format(today=' aria-current="page"'))


def empty_done(mode):
    # Everything done: one sentence, and each zone keeps its own fold (decision 15; question B6).
    folds = ('<h2 class="zone">Agenda</h2><div class="fold">Done today · 3 &#9662;</div>'
             '<h2 class="zone">Routines</h2><div class="fold">Done today · 4 &#9662;</div>')
    return (HEADER.format(h="Today") + '<main style="display:flex;flex-direction:column">' + label_row(mode) + CAPTURE
            + '<div class="empty" style="flex:none;padding:48px 16px"><p>Nothing here.</p></div>' + folds + '</main>'
            + NAV.format(today=' aria-current="page"'))


def filtered(mode):
    chips = label_row(mode).replace('<button class="chip" style="white-space:nowrap;flex:none"><span class="dot" style="background:'
                                    + ("#2E7D32" if mode == "light" else "#81C784"),
                                    '<button class="chip" aria-pressed="true" style="white-space:nowrap;flex:none"><span class="dot" style="background:'
                                    + ("#2E7D32" if mode == "light" else "#81C784"), 1)
    chips = chips.replace('aria-pressed="true" style="white-space:nowrap;flex:none"><span class="dot"',
                          'aria-pressed="true" style="white-space:nowrap;flex:none"><span aria-hidden="true" style="margin-right:6px">&#10003;</span><span class="dot"', 1)
    return (HEADER.format(h="Today") + '<main style="display:flex;flex-direction:column">' + chips + CAPTURE
            + '<div class="empty"><p>Nothing labelled Health today.</p></div></main>' + NAV.format(today=' aria-current="page"'))


def later(mode):
    nav = NAV.format(today="").replace('<button class="tab"><span class="pill" aria-hidden="true">&#9638;</span>Calendar',
                                       '<button class="tab" aria-current="page"><span class="pill" aria-hidden="true">&#9638;</span>Calendar')
    return (HEADER.format(h="Calendar") + '<main style="display:flex;flex-direction:column">'
            '<div class="empty"><p>Coming in a later version.</p></div></main>' + nav)


def trow(name, sub, on=None):
    # A checkbox is drawn at a fixed size, like Android's; its tick is sized to fit the box at the 1.3x cap.
    box = "" if on is None else (f'<span class="check{" on" if on else ""}" aria-hidden="true" data-text-scale="fixed" style="font-size:11px">'
                                 f'{"&#10003;" if on else ""}</span>')
    return (f'<li class="row">{box}<button class="title" style="display:flex;flex-direction:column;justify-content:center">'
            f'<span>{name}</span><span style="font-size:14px;color:var(--onv)">{sub}</span></button></li>')


TRASH = [("Items", [("Call the plumber", "Deleted today"), ("Return the library book", "Deleted yesterday")]),
         ("Habits", [("Floss", "Deleted 28 Nov")]),
         ("Labels", [("Errands", "Deleted 27 Nov")])]


def trash_list(selecting):
    out = ""
    for g, rows in TRASH:
        out += f'<h2 class="group">{g}</h2><ul>' + "".join(
            trow(n, s, on=(None if not selecting else (i == 0 and g == "Items"))) for i, (n, s) in enumerate(rows)) + '</ul>'
    return out


def trash(mode):
    # R191: ⌕ ✎ ⚙ keep their places, ⚙ marking where you are (Trash is behind it). T1.8 put Empty Trash "fixed top
    # right"; with the glyphs there, it sits at the top right of the list instead (question B2).
    return (f'<header class="bar-top" data-text-scale="fixed">{BACK}<h1>Trash</h1>{GLYPHS}</header><main>'
            '<div class="tools"><button class="emptytrash">Hold to empty Trash</button></div>'
            '<p class="kept">Kept until you empty it. Restore or delete forever from a selection: press and hold a row, or ✎.</p>'
            + trash_list(False) + '</main>' + NAV.format(today=""))


def trash_select(mode):
    # T1.8: the selection's actions show in the header, "n selected" with ✕; Delete forever is held. At 320 dp the
    # three don't fit on one line ("1 selected" was squeezed to 21 of the 87 dp it needs), and shortening "Delete
    # forever" to "Delete" would say "to Trash" in T1.8's vocabulary. So when they don't fit, the actions drop to a
    # second line of the header, words kept (question B3).
    head = ('<header class="sel" data-text-scale="fixed" style="flex-wrap:wrap;padding-bottom:4px"><button class="icon" aria-label="Clear selection" style="color:inherit">&#10005;</button>'
            '<h1 style="flex:1 0 auto;min-width:max-content">1 selected</h1><span style="display:flex;gap:8px;margin-left:auto;padding:4px">'
            '<button class="held">Restore</button><button class="held" aria-label="Delete forever, press and hold">Delete forever</button></span></header>')
    return head + '<main>' + trash_list(True) + '</main>' + NAV.format(today="")


def notify(mode):
    alarm = ('<div class="notif" role="alert"><div class="app">Factotum · now</div><div class="what">Call the bank</div><div class="when">10:30</div>'
             '<div class="acts"><button>Snooze 10 min</button><button>Open</button></div></div>')
    # The alarm is a heads-up over whatever is open (Android draws it; a swipe up hides it).
    return ('<div class="stage">' + today(mode) + '<div style="position:absolute;left:0;right:0;top:0;z-index:2">' + alarm + '</div></div>'
            + NAV.format(today=' aria-current="page"'))


def notify_shade(mode):
    upcoming = ('<div class="notif"><div class="app">Factotum · in 1 h</div><div class="what">Take vitamins</div><div class="when">Alarm at 08:30 · every day</div>'
                '<div class="acts"><button>Skip for today</button></div></div>')
    # The upcoming notification is quiet (T2): it never pops up; it waits in the shade, drawn here as the shade.
    shade = ('<div style="background:var(--low);border-bottom:1px solid var(--outlinev);padding:8px 0 16px">'
             '<p style="font-size:14px;color:var(--onv);margin:8px 16px 0">Notification shade</p>' + upcoming + '</div>')
    return shade + today(mode) + NAV.format(today=' aria-current="page"')


def colour(mode):
    used = {"Sage": "Health", "Brown": "Home", "Navy": "Work"}
    sw = "".join(
        f'<button class="swatch" aria-pressed="{"true" if n == "Sage" else "false"}"><i style="background:{rgb_hex(shown(h, mode))}" aria-hidden="true"></i>{n}'
        f'{"<span class=used>" + used[n] + "</span>" if n in used else ""}</button>'
        for n, h in SWATCHES)
    sheet = ('<section class="sheet" aria-labelledby="col-title"><div class="handle"></div>'
             '<h2 id="col-title" style="font-size:16px;font-weight:500;margin:0 0 4px">Colour for Health</h2>'
             '<p class="hint">These eight stay apart for colour-blind eyes too.</p>'
             f'<div class="sw">{sw}</div><button class="custom">Custom colour</button></section>')
    return (f'<header class="bar-top" data-text-scale="fixed">{BACK}<h1>Health</h1>{GLYPHS}</header>'
            '<div class="stage"><main></main><div class="scrim"></div>' + sheet + '</div>' + NAV.format(today=""))


PAGES = (("hub", hub), ("toast", toast), ("perm", perm), ("clash", clash), ("clash-folded", clash_folded),("empty", empty), ("empty-done", empty_done),
         ("filtered", filtered), ("later", later), ("trash", trash), ("trash-select", trash_select), ("notify", notify),
         ("notify-shade", notify_shade), ("colour", colour))

if __name__ == "__main__":
    for mode, c in SCHEMES.items():
        for name, fn in PAGES:
            html = BASE.format(title=f"{name} in Material 3 ({mode})", extra=CHIPS_CSS + CSS, body=fn(mode), **c)
            (HERE / f"{name}-m3-{mode}.html").write_text(html, encoding="utf-8", newline="\n")
    print("wrote", ", ".join(n for n, _ in PAGES), "in light and dark")
