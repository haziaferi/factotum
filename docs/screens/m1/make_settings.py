"""Writes the M1 Settings mockups in light and dark: Settings (R189's two sections, M1's settings only),
Settings › Labels (the legend list, T1.7 D) and a label's page.

Which settings appear: R120's keys that M1's jobs use, in R189's sections by R118's scopes. A DEVICE_STATE or SECRET
value of this device sits under "On this device". Order on a page: a setting before what depends on it (the backup
folder before its passphrase, the passphrase before a backup), and a restore last.
Run: python docs/screens/m1/make_settings.py
"""
from pathlib import Path

from make_today import SCHEMES
from make_t2 import BASE, NAV

HERE = Path(__file__).parent
DOTS = {"light": {"Health": "#2E7D32", "Home": "#8E4B10", "Work": "#1565C0"},
        "dark": {"Health": "#81C784", "Home": "#E0A060", "Work": "#90CAF9"}}

CSS = """
.bar-top{height:64px;display:flex;align-items:center;padding:0 4px}
.bar-top h1{flex:1;min-width:0;font-size:22px;line-height:1.25;font-weight:400;margin:0}
.sec{font-size:14px;font-weight:500;color:var(--primary);margin:24px 0 0;padding:0 16px}
.set{display:flex;align-items:center;gap:16px;min-height:72px;padding:8px 16px;width:100%;background:none;border:0;font:inherit;color:var(--on);text-align:left}
.set .t{flex:1;min-width:0}
.set .k{display:block}
.set .v{display:block;font-size:14px;color:var(--onv);overflow-wrap:anywhere}
.chev{color:var(--onv);font-size:20px}
.divider{height:1px;background:var(--outlinev);margin:8px 16px 0}
.dot{width:12px;height:12px;border-radius:50%;flex:none}
.danger{color:var(--on)}
.field{display:flex;flex-direction:column;justify-content:center;min-height:72px;padding:8px 16px;border-bottom:1px solid var(--outlinev)}
.field .k{font-size:12px;color:var(--onv)}
.btn-del{font:inherit;font-size:14px;font-weight:500;color:var(--primary);background:none;border:1px solid var(--outline);border-radius:20px;min-height:40px;padding:0 24px;margin:24px 16px;position:relative}
.btn-del::before{content:"";position:absolute;left:0;right:0;top:-4px;bottom:-4px}
"""

BACK = '<button class="icon" aria-label="Back">&#8592;</button>'
# R191: the header's top right holds Search, edit and Settings in fixed places on every screen; on Settings and the
# screens behind it the Settings glyph marks where you are.
GLYPHS = ('<button class="icon" aria-label="Search">&#9906;</button><button class="icon" aria-label="Edit">&#9998;</button>'
          '<button class="icon" aria-label="Settings" aria-current="page">&#9881;</button>')


def set_row(key, value, chevron=True):
    chev = '<span class="chev" aria-hidden="true">&#8250;</span>' if chevron else ""
    return f'<button class="set"><span class="t"><span class="k">{key}</span><span class="v">{value}</span></span>{chev}</button>'


def settings(mode):
    # R191: the Settings glyph's other screens are two taps from Today, so they lead the page (most used first).
    body = (f'<header class="bar-top" data-text-scale="fixed">{BACK}<h1>Settings</h1>{GLYPHS}</header><main>'
            + set_row("Labels", "3 labels, and what each colour means")
            + set_row("Trash", "2 items, kept until you empty it")
            + set_row("About", "Version, licences")
            + '<div class="divider"></div><h2 class="sec">On every device</h2>'
            + set_row("Day starts at", "Midnight. Today and habits roll over then.")
            + '<div class="divider"></div><h2 class="sec">On this device</h2>'
            + set_row("Theme", "System")
            + set_row("New reminders", "Alarm at the set time")
            + set_row("Sync folder", "Phone › Sync › Factotum")
            + set_row("Backup folder", "Phone › Backups › Factotum")
            + set_row("Backup passphrase", "Set. Backups on this device open with it.")
            + set_row("Back up now", "Last backup: today, 07:02 · 7 kept", chevron=False)
            + set_row("Restore from a backup", "Merges a backup into what this device holds")
            + '</main>' + NAV.format(today=""))
    return body


def labels(mode):
    rows = "".join(
        f'<button class="set"><span class="dot" style="background:{c}" aria-hidden="true"></span>'
        f'<span class="t"><span class="k">{n}</span><span class="v">{s}</span></span><span class="chev" aria-hidden="true">&#8250;</span></button>'
        for (n, c), s in zip(sorted(DOTS[mode].items()), ("Items and habits · 6", "Items · 3", "Items and pages · 4")))
    return (f'<header class="bar-top" data-text-scale="fixed">{BACK}<h1>Labels</h1>{GLYPHS}</header>'
            f'<main>{rows}</main>' + NAV.format(today=""))


def label_page(mode):
    c = DOTS[mode]["Health"]
    return (f'<header class="bar-top" data-text-scale="fixed">{BACK}<h1>Health</h1>{GLYPHS}</header><main>'
            '<div class="field"><span class="k">Name</span><span>Health</span></div>'
            f'<div class="field"><span class="k">Colour</span><span style="display:flex;align-items:center;gap:8px"><span class="dot" style="background:{c}" aria-hidden="true"></span>Green</span></div>'
            '<div class="field"><span class="k">Carried by</span><span>Dentist, Water, Stretch and 3 more</span></div>'
            '<button class="btn-del">Delete</button>'
            '</main>' + NAV.format(today=""))


for mode, c in SCHEMES.items():
    for name, fn in (("settings", settings), ("labels-list", labels), ("label-page", label_page)):
        html = BASE.format(title=f"{name} in Material 3 ({mode})", extra=CSS, body=fn(mode), **c)
        (HERE / f"{name}-m3-{mode}.html").write_text(html, encoding="utf-8", newline="\n")
print("wrote settings, labels-list and label-page, light and dark")
