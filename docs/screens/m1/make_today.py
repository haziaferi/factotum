"""Writes the M1 Today mockup (header and bar B, item rows D, capture sheet v4) in light and dark.

Material 3 baseline scheme, with primary text at tone 30 in light (docs/m1-phone-app.md).
Run: python docs/screens/m1/make_today.py
"""
from pathlib import Path

HERE = Path(__file__).parent

SCHEMES = {
    "light": dict(surface="#FEF7FF", container="#F3EDF7", low="#F7F2FA", field="#E6E0E9", on="#1D1B20",
                  onv="#49454F", primary="#4F378B", onp="#FFFFFF", sc="#E8DEF8", onsc="#4A4458",
                  pc="#EADDFF", onpc="#21005D", outline="#79747E", outlinev="#CAC4D0"),
    "dark": dict(surface="#141218", container="#211F26", low="#1D1B20", field="#36343B", on="#E6E0E9",
                 onv="#CAC4D0", primary="#D0BCFF", onp="#381E72", sc="#4A4458", onsc="#E8DEF8",
                 pc="#4F378B", onpc="#EADDFF", outline="#938F99", outlinev="#49454F"),
}

ROWS = [
    ("09:00<br>09:45", "Dentist", ""),
    ("10:30", "Call the bank", "done"),
    ("task", "Buy stamps", "done"),
    ("14:00", "Water <span class=\"q\">· 3 glasses today</span>", "Log"),
    ("18:00", "Stretch", "done"),
    ("list", "Packing", "Open"),
    ("ruler", "Weight", "Add"),
]

# A task's mark is a dash, never a dot: dots are labels (owner, 2026-11-30).
MARKS = {"task": "&#8211;", "list": "&#9776;", "ruler": "&#8597;"}


def row(lead, title, action):
    lead_html = f'<span class="mark" aria-hidden="true">{MARKS[lead]}</span>' if lead in MARKS else lead
    if action == "done":
        act = '<button class="done" aria-label="Done"></button>'
    elif action:
        act = f'<button class="txt">{action}</button>'
    else:
        act = '<span class="slot"></span>'
    return f'<li class="row"><span class="lead">{lead_html}</span><span class="title">{title}</span>{act}</li>'


def page(mode, c):
    rows = "\n".join(row(*r) for r in ROWS)
    return f"""<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>Today in Material 3 ({mode})</title>
<style>
:root{{--surface:{c['surface']};--container:{c['container']};--low:{c['low']};--field:{c['field']};--on:{c['on']};--onv:{c['onv']};--primary:{c['primary']};--onp:{c['onp']};--sc:{c['sc']};--onsc:{c['onsc']};--pc:{c['pc']};--onpc:{c['onpc']};--outline:{c['outline']};--outlinev:{c['outlinev']}}}
*{{box-sizing:border-box}}
body{{margin:0;background:var(--surface);color:var(--on);font:16px/1.5 Roboto,"Segoe UI",system-ui,sans-serif;height:100vh;display:flex;flex-direction:column}}
header{{height:64px;display:flex;align-items:center;padding:0 4px 0 16px}}
header h1{{flex:1;min-width:0;font-size:22px;line-height:1.25;font-weight:400;margin:0}}
.icon{{font:inherit;font-size:20px;color:var(--on);background:none;border:0;width:48px;height:48px;border-radius:50%}}
main{{flex:1;min-height:0;overflow-y:auto}}
ul{{list-style:none;margin:0;padding:0}}
.row{{display:flex;align-items:center;min-height:56px;padding:0 4px 0 16px}}
.lead{{min-width:52px;width:4.4em;flex:none;padding-right:8px;font-size:12px;line-height:1.2;color:var(--onv)}}
.mark{{font-size:16px}}
.title{{flex:1;min-width:0;overflow-wrap:break-word}}
.q{{font-size:14px;color:var(--onv)}}
.done{{width:48px;height:48px;background:none;border:0;position:relative}}
.done::after{{content:"";position:absolute;left:13px;top:13px;width:22px;height:22px;border:2px solid var(--onv);border-radius:50%;box-sizing:border-box}}
.txt{{font:inherit;font-size:14px;font-weight:500;color:var(--primary);background:none;border:0;min-width:48px;min-height:48px;padding:0 13px 0 8px;border-radius:20px;text-align:right}}
.slot{{width:48px}}
.fold{{display:flex;align-items:center;min-height:48px;padding:0 16px;font-size:14px;color:var(--onv);border-top:1px solid var(--outlinev);background:none;border-left:0;border-right:0;border-bottom:0;width:100%;font-family:inherit;text-align:left}}
.sheet{{background:var(--low);border-top:1px solid var(--outlinev);border-radius:28px 28px 0 0;padding:8px 4px 8px 16px}}
.handle{{width:32px;height:4px;border-radius:2px;background:var(--onv);margin:8px auto 12px}}
.line{{display:flex;align-items:center;gap:4px}}
.field{{flex:1;background:var(--field);border-radius:4px 4px 0 0;border-bottom:2px solid var(--primary);padding:12px;font-size:16px}}
.hl{{background:var(--pc);color:var(--onpc);border-bottom:2px solid var(--primary)}}
.hint{{font-size:12px;color:var(--onv);margin:6px 0 0;padding-right:12px}}
nav{{flex:none;height:80px;background:var(--container);display:flex;justify-content:space-around;align-items:center}}
.tab{{font:inherit;font-size:12px;color:var(--onv);background:none;border:0;display:flex;flex-direction:column;align-items:center;gap:4px;min-width:56px;flex:1;padding:0}}
.tab .pill{{width:56px;height:32px;display:grid;place-items:center;border-radius:16px;font-size:18px}}
.tab[aria-current=page]{{color:var(--on);font-weight:500}}
.tab[aria-current=page] .pill{{background:var(--sc);color:var(--onsc);border:1.5px solid var(--onsc)}}
.hub .pill{{width:44px;height:44px;border-radius:50%;background:var(--primary);color:var(--onp);margin:-6px 0}}
</style>
</head>
<body>
<header data-text-scale="fixed"><h1>Today</h1><button class="icon" aria-label="Search">&#9906;</button><button class="icon" aria-label="Edit">&#9998;</button><button class="icon" aria-label="Settings">&#9881;</button></header>
<main>
<ul>
{rows}
</ul>
<button class="fold">Done today · 2 &#9662;</button>
</main>
<section class="sheet" aria-label="Capture">
<div class="handle"></div>
<div class="line"><div class="field"><span class="hl">ev</span> Dentist <span class="hl">tomorrow 9</span> <span class="hl">#health</span></div><button class="icon" aria-label="More">&#8943;</button></div>
<p class="hint">Event · ! reminder · @ calendar · * repeat</p>
</section>
<nav aria-label="Main" data-text-scale="fixed">
<button class="tab" aria-current="page"><span class="pill" aria-hidden="true">&#9745;</span>Today</button>
<button class="tab"><span class="pill" aria-hidden="true">&#9638;</span>Calendar</button>
<button class="tab hub"><span class="pill" aria-hidden="true">&#11041;</span>Hub</button>
<button class="tab"><span class="pill" aria-hidden="true">&#9636;</span>Pages</button>
<button class="tab"><span class="pill" aria-hidden="true">&#9786;</span>Check-in</button>
</nav>
</body>
</html>
"""


for mode, colours in SCHEMES.items():
    (HERE / f"today-m3-{mode}.html").write_text(page(mode, colours), encoding="utf-8", newline="\n")
print("wrote", ", ".join(f"today-m3-{m}.html" for m in SCHEMES))
