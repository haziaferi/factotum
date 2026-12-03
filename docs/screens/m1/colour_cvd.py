"""Checks a label palette for M1's guided colour picker, in light and dark.

For each mode, every swatch is shown at the colour the build will draw (R109's one stored colour, its lightness
moved, hue kept, until the dot reaches 3:1 against the screen; docs/m1-phone-app.md, labels). Then the smallest
distance between any two swatches is measured (CIEDE2000) for normal vision and for the three colour-blind types
(Machado 2009, full severity). Two dots closer than about 10 read as the same at 8 dp.

Run: python docs/screens/m1/colour_cvd.py            (prints both palettes and writes colour-cvd.json)
"""
import itertools
import json
import math
from pathlib import Path

HERE = Path(__file__).parent
SURFACE = {"light": "#FEF7FF", "dark": "#141218"}

# The draft's swatches (make_rest.py before this batch): light values, and the hand-picked dark tints.
DRAFT = {"light": [("Green", "#2E7D32"), ("Brown", "#8E4B10"), ("Blue", "#1565C0"), ("Purple", "#6A1B9A"),
                   ("Teal", "#00695C"), ("Red", "#C62828"), ("Orange", "#B34700"), ("Grey", "#5F5E5A")],
         "dark": [("Green", "#81C784"), ("Brown", "#E0A060"), ("Blue", "#90CAF9"), ("Purple", "#CE93D8"),
                  ("Teal", "#80CBC4"), ("Red", "#EF9A9A"), ("Orange", "#FFB74D"), ("Grey", "#BDBDBD")]}

# Okabe and Ito's set (2008), made for colour-blind readers, with its black as Grey.
OKABE_ITO = [("Orange", "#E69F00"), ("Sky", "#56B4E9"), ("Green", "#009E73"), ("Yellow", "#F0E442"),
             ("Blue", "#0072B2"), ("Vermilion", "#D55E00"), ("Pink", "#CC79A7"), ("Grey", "#7F7F7F")]

MACHADO = {  # severity 1.0, linear RGB
    "protan": ((0.152286, 1.052583, -0.204868), (0.114503, 0.786281, 0.099216), (-0.003882, -0.048116, 1.051998)),
    "deutan": ((0.367322, 0.860646, -0.227968), (0.280085, 0.672501, 0.047413), (-0.011820, 0.042940, 0.968881)),
    "tritan": ((1.255528, -0.076749, -0.178779), (-0.078411, 0.930809, 0.147602), (0.004733, 0.691367, 0.303900)),
}


def hex_rgb(h):
    return tuple(int(h[i:i + 2], 16) / 255 for i in (1, 3, 5))


def rgb_hex(c):
    return "#" + "".join(f"{round(max(0, min(1, v)) * 255):02X}" for v in c)


def lin(v):
    return v / 12.92 if v <= 0.04045 else ((v + 0.055) / 1.055) ** 2.4


def gam(v):
    v = max(0.0, min(1.0, v))
    return 12.92 * v if v <= 0.0031308 else 1.055 * v ** (1 / 2.4) - 0.055


def lum(c):
    r, g, b = (lin(v) for v in c)
    return 0.2126 * r + 0.7152 * g + 0.0722 * b


def contrast(a, b):
    la, lb = sorted((lum(a), lum(b)), reverse=True)
    return (la + 0.05) / (lb + 0.05)


# OKLab / OKLCh, to move lightness and keep hue.
def to_oklab(c):
    r, g, b = (lin(v) for v in c)
    l_ = (0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b) ** (1 / 3)
    m_ = (0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b) ** (1 / 3)
    s_ = (0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b) ** (1 / 3)
    return (0.2104542553 * l_ + 0.7936177850 * m_ - 0.0040720468 * s_,
            1.9779984951 * l_ - 2.4285922050 * m_ + 0.4505937099 * s_,
            0.0259040371 * l_ + 0.7827717662 * m_ - 0.8086757660 * s_)


def from_oklab(L, a, b):
    l_ = (L + 0.3963377774 * a + 0.2158037573 * b) ** 3
    m_ = (L - 0.1055613458 * a - 0.0638541728 * b) ** 3
    s_ = (L - 0.0894841775 * a - 1.2914855480 * b) ** 3
    r = 4.0767416621 * l_ - 3.3077115913 * m_ + 0.2309699292 * s_
    g = -1.2684380046 * l_ + 2.6097574011 * m_ - 0.3413193965 * s_
    bb = -0.0041960863 * l_ - 0.7034186147 * m_ + 1.7076147010 * s_
    return r, g, bb


def in_gamut(lrgb):
    return all(-1e-4 <= v <= 1 + 1e-4 for v in lrgb)


def at_lightness(c, L):
    """The colour at OKLab lightness L, hue kept, chroma cut until it fits sRGB."""
    _, a, b = to_oklab(c)
    k = 1.0
    while k > 0:
        lrgb = from_oklab(L, a * k, b * k)
        if in_gamut(lrgb):
            return tuple(gam(v) for v in lrgb)
        k -= 0.01
    return tuple(gam(v) for v in from_oklab(L, 0, 0))


def shown(stored_hex, mode):
    """R109's colour as drawn in a mode: unchanged if it reaches 3:1, else lightness moved just far enough."""
    c, surf = hex_rgb(stored_hex), hex_rgb(SURFACE[mode])
    if contrast(c, surf) >= 3:
        return c
    L = to_oklab(c)[0]
    step = -0.005 if mode == "light" else 0.005
    while 0 < L < 1:
        L += step
        d = at_lightness(c, L)
        if contrast(d, surf) >= 3.0:
            return d
    return c


def simulate(c, kind):
    if kind == "normal":
        return c
    r, g, b = (lin(v) for v in c)
    m = MACHADO[kind]
    return tuple(gam(row[0] * r + row[1] * g + row[2] * b) for row in m)


def to_lab(c):
    r, g, b = (lin(v) for v in c)
    x = (0.4124 * r + 0.3576 * g + 0.1805 * b) / 0.95047
    y = 0.2126 * r + 0.7152 * g + 0.0722 * b
    z = (0.0193 * r + 0.1192 * g + 0.9505 * b) / 1.08883
    f = lambda t: t ** (1 / 3) if t > 0.008856 else 7.787 * t + 16 / 116
    fx, fy, fz = f(x), f(y), f(z)
    return 116 * fy - 16, 500 * (fx - fy), 200 * (fy - fz)


def de2000(c1, c2):
    return _de(to_lab(c1), to_lab(c2))


def _de(lab1, lab2):
    L1, a1, b1 = lab1
    L2, a2, b2 = lab2
    C1, C2 = math.hypot(a1, b1), math.hypot(a2, b2)
    Cm = (C1 + C2) / 2
    G = 0.5 * (1 - math.sqrt(Cm ** 7 / (Cm ** 7 + 25 ** 7)))
    a1p, a2p = a1 * (1 + G), a2 * (1 + G)
    C1p, C2p = math.hypot(a1p, b1), math.hypot(a2p, b2)
    h1p = math.degrees(math.atan2(b1, a1p)) % 360
    h2p = math.degrees(math.atan2(b2, a2p)) % 360
    dLp, dCp = L2 - L1, C2p - C1p
    dh = h2p - h1p
    if C1p * C2p == 0:
        dh = 0
    elif dh > 180:
        dh -= 360
    elif dh < -180:
        dh += 360
    dHp = 2 * math.sqrt(C1p * C2p) * math.sin(math.radians(dh / 2))
    Lpm, Cpm = (L1 + L2) / 2, (C1p + C2p) / 2
    hs = h1p + h2p
    if C1p * C2p == 0:
        hpm = hs
    elif abs(h1p - h2p) <= 180:
        hpm = hs / 2
    else:
        hpm = (hs + 360) / 2 if hs < 360 else (hs - 360) / 2
    T = (1 - 0.17 * math.cos(math.radians(hpm - 30)) + 0.24 * math.cos(math.radians(2 * hpm))
         + 0.32 * math.cos(math.radians(3 * hpm + 6)) - 0.20 * math.cos(math.radians(4 * hpm - 63)))
    dtheta = 30 * math.exp(-(((hpm - 275) / 25) ** 2))
    Rc = 2 * math.sqrt(Cpm ** 7 / (Cpm ** 7 + 25 ** 7))
    Sl = 1 + 0.015 * (Lpm - 50) ** 2 / math.sqrt(20 + (Lpm - 50) ** 2)
    Sc, Sh = 1 + 0.045 * Cpm, 1 + 0.015 * Cpm * T
    Rt = -math.sin(math.radians(2 * dtheta)) * Rc
    return math.sqrt((dLp / Sl) ** 2 + (dCp / Sc) ** 2 + (dHp / Sh) ** 2 + Rt * (dCp / Sc) * (dHp / Sh))


def report(named):
    """named: [(name, rgb)] as drawn in one mode."""
    out = {}
    for kind in ("normal", "protan", "deutan", "tritan"):
        sims = [(n, simulate(c, kind)) for n, c in named]
        worst = min(((de2000(a[1], b[1]), a[0], b[0]) for a, b in itertools.combinations(sims, 2)))
        out[kind] = {"min_dE": round(worst[0], 1), "pair": f"{worst[1]}/{worst[2]}"}
    return out


def palette(stored, mode):
    return [(n, shown(h, mode)) for n, h in stored]


KINDS = ("normal", "protan", "deutan", "tritan")
MODES = ("light", "dark")


def search(k, seed_names=()):
    """Picks k stored colours whose drawn forms stay furthest apart in both modes and all four visions:
    farthest-point selection over an OKLCh grid, then swaps until no swap raises the worst pair."""
    pool = []
    for L in [x / 100 for x in range(35, 81, 5)]:
        for C in (0.0, 0.06, 0.10, 0.14, 0.18):
            for h in range(0, 360, 15 if C else 360):
                a, b = C * math.cos(math.radians(h)), C * math.sin(math.radians(h))
                lrgb = from_oklab(L, a, b)
                if not in_gamut(lrgb):
                    continue
                stored = rgb_hex(tuple(gam(v) for v in lrgb))
                labs = [to_lab(simulate(shown(stored, m), kd)) for m in MODES for kd in KINDS]
                pool.append((stored, labs))

    def d(i, j):
        return min(de2000_lab(pool[i][1][t], pool[j][1][t]) for t in range(8))

    cache = {}

    def dist(i, j):
        key = (i, j) if i < j else (j, i)
        if key not in cache:
            cache[key] = d(i, j)
        return cache[key]

    n = len(pool)
    best = max(((dist(i, j), i, j) for i in range(0, n, 3) for j in range(i + 1, n, 3)))
    chosen = [best[1], best[2]]
    while len(chosen) < k:
        nxt = max((i for i in range(n) if i not in chosen), key=lambda i: min(dist(i, c) for c in chosen))
        chosen.append(nxt)

    def worst(sel):
        return min(dist(a, b) for a, b in itertools.combinations(sel, 2))

    improved = True
    while improved:
        improved = False
        cur = worst(chosen)
        for pos in range(k):
            for cand in range(n):
                if cand in chosen:
                    continue
                trial = chosen[:pos] + [cand] + chosen[pos + 1:]
                w = worst(trial)
                if w > cur + 0.05:
                    chosen, cur, improved = trial, w, True
    return [pool[i][0] for i in chosen], round(worst(chosen), 1)


def de2000_lab(l1, l2):
    return _de(l1, l2)


def main():
    result = {}
    # The draft as drawn: its own light values, its own (hand-picked) dark tints.
    result["draft as drawn"] = {m: report([(n, hex_rgb(h)) for n, h in DRAFT[m]]) for m in ("light", "dark")}
    # The draft under the approved rule: the light values stored, moved per mode.
    result["draft under R109's rule"] = {m: report(palette(DRAFT["light"], m)) for m in ("light", "dark")}
    result["Okabe-Ito under R109's rule"] = {m: report(palette(OKABE_ITO, m)) for m in ("light", "dark")}
    result["Okabe-Ito colours"] = {m: [(n, rgb_hex(c), round(contrast(c, hex_rgb(SURFACE[m])), 2)) for n, c in palette(OKABE_ITO, m)]
                                   for m in ("light", "dark")}
    result["draft contrast"] = {m: [(n, h, round(contrast(hex_rgb(h), hex_rgb(SURFACE[m])), 2)) for n, h in DRAFT[m]]
                                for m in ("light", "dark")}
    for k in (6, 7, 8):
        stored, w = search(k)
        result[f"searched, {k} swatches"] = {"worst_dE_any_mode_any_vision": w, "stored": stored,
                                             "report": {m: report([(h, shown(h, m)) for h in stored]) for m in MODES},
                                             "drawn": {m: [rgb_hex(shown(h, m)) for h in stored] for m in MODES}}
    (HERE / "colour-cvd.json").write_text(json.dumps(result, indent=1), encoding="utf-8", newline="\n")
    print(json.dumps(result, indent=1))


if __name__ == "__main__":
    main()
