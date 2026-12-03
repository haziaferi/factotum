"""Measures the 2026-12-03 batch's mockups (make_rest.py), the way the approved screens were checked:
at 320 x 690 and 412 x 915 (the 9 Pro), at 100% and 200% text, in light and dark, with the lists filled to a
realistic count (40 rows in the first list).

200% text: every font size is doubled, except inside [data-text-scale=fixed] (the header and the bar), which grows
to the approved cap of 1.3x. Per page and size it reports:
- overflow:  elements past the right edge (outside a sideways-scrolling row), and page-wide sideways scroll;
- squeezed:  a text box narrower than its longest word (the word broken or cut);
- contrast:  every visible text below 7:1 (glyphs marked aria-hidden: below 3:1), against the colour actually
             behind it; text under a scrim, toast or sheet is counted as covered, not measured;
- targets:   tap targets under 48 x 48 dp (drawn 32-40 dp chips and pills count their invisible ::before area)
             and pairs of targets that overlap;
- fold:      the rows fully in view above the bar, toast or sheet, and what covers the last of them.
Run: python docs/screens/m1/measure_batch.py   (writes measure-batch.json; one kept-open browser)
"""
import json
import sys
from pathlib import Path

sys.path.insert(0, str(Path.home() / ".claude" / "tools"))
import headless_browser as hb  # noqa: E402

HERE = Path(__file__).parent
PAGES = ["hub", "toast", "perm", "clash", "clash-folded", "empty", "empty-done", "filtered", "later", "trash", "trash-select",
         "notify", "notify-shade", "colour"]
SIZES = [(320, 690), (412, 915)]

JS = r"""(() => {
const SCALE = __SCALE__, FILL = 40;
// Realistic counts: fill the first list in main to FILL rows by repeating its rows.
const ul = document.querySelector('main ul');
if (ul) { const src = [...ul.children]; let i = 0; while (ul.children.length < FILL && src.length) ul.appendChild(src[i++ % src.length].cloneNode(true)); }
if (SCALE !== 1) {
  const all = [...document.body.querySelectorAll('*')];
  const sizes = all.map(e => parseFloat(getComputedStyle(e).fontSize));
  all.forEach((e, i) => { const fixed = e.closest('[data-text-scale=fixed]'); e.style.fontSize = (sizes[i] * (fixed ? Math.min(SCALE, 1.3) : SCALE)) + 'px'; });
}
const vw = document.documentElement.clientWidth, vh = window.innerHeight;
const parse = s => { const m = s.match(/[\d.]+/g); if (!m) return null; const [r, g, b, a] = m.map(Number); return [r, g, b, a === undefined ? 1 : a]; };
const lin = v => { v /= 255; return v <= 0.04045 ? v / 12.92 : ((v + 0.055) / 1.055) ** 2.4; };
const lum = c => 0.2126 * lin(c[0]) + 0.7152 * lin(c[1]) + 0.0722 * lin(c[2]);
const over = (top, under) => { const a = top[3]; return [0, 1, 2].map(i => top[i] * a + under[i] * (1 - a)).concat(1); };
function bgOf(el) {
  const layers = [];
  for (let e = el; e; e = e.parentElement) { const c = parse(getComputedStyle(e).backgroundColor); if (c && c[3] > 0) { layers.push(c); if (c[3] >= 1) break; } }
  let col = parse(getComputedStyle(document.body).backgroundColor);
  for (let i = layers.length - 1; i >= 0; i--) col = over(layers[i], col);
  return col;
}
const ratio = (a, b) => { const x = lum(a), y = lum(b); return (Math.max(x, y) + 0.05) / (Math.min(x, y) + 0.05); };
const name = e => (e.tagName.toLowerCase() + (e.className && typeof e.className === 'string' ? '.' + e.className.split(' ')[0] : '') + ' "' + (e.textContent || e.getAttribute('aria-label') || '').trim().slice(0, 24) + '"');
const fixedScroller = e => { for (let p = e; p; p = p.parentElement) { const s = getComputedStyle(p); if (s.overflowX === 'auto' || s.overflowX === 'scroll') return true; } return false; };
const out = {overflow: [], contrast: [], covered: 0, small: [], overlaps: [], page_scrolls_sideways: document.documentElement.scrollWidth > vw};
// overflow
for (const e of document.body.querySelectorAll('*')) {
  const r = e.getBoundingClientRect(); if (!r.width) continue;
  if (r.right > vw + 0.5 && !fixedScroller(e.parentElement)) out.overflow.push(name(e) + ' right=' + Math.round(r.right));
}
// contrast
for (const e of document.body.querySelectorAll('*')) {
  const own = [...e.childNodes].some(n => n.nodeType === 3 && n.textContent.trim());
  if (!own) continue;
  const r = e.getBoundingClientRect(); if (!r.width || r.bottom < 0 || r.top > vh || r.right < 0 || r.left > vw) continue;
  const cx = Math.min(Math.max(r.left + Math.min(r.width, 20) / 2, 0), vw - 1), cy = Math.min(Math.max(r.top + r.height / 2, 0), vh - 1);
  const hit = document.elementFromPoint(cx, cy);
  if (hit && !(hit === e || e.contains(hit) || hit.contains(e))) { out.covered++; continue; }
  const fg = parse(getComputedStyle(e).color), bg = bgOf(e), c = ratio(over(fg, bg), bg);
  const need = e.closest('[aria-hidden=true]') ? 3 : 7;
  if (c < need - 0.005) out.contrast.push(name(e) + ' ' + c.toFixed(2) + ':1');
}
// squeezed: a box narrower than its longest word, so the word is broken or cut
out.squeezed = [];
const probe = document.createElement('span'); probe.style.cssText = 'position:absolute;visibility:hidden;white-space:nowrap'; document.body.appendChild(probe);
for (const e of document.body.querySelectorAll('*')) {
  const text = [...e.childNodes].filter(n => n.nodeType === 3).map(n => n.textContent).join(' ').trim();
  if (!text || e === probe) continue;
  const r = e.getBoundingClientRect(); if (!r.width) continue;
  const s = getComputedStyle(e); probe.style.font = s.font; probe.style.letterSpacing = s.letterSpacing;
  const longest = text.split(/\s+/).sort((a, b) => b.length - a.length)[0]; probe.textContent = longest;
  const room = e.clientWidth - parseFloat(s.paddingLeft) - parseFloat(s.paddingRight);
  if (e.clientWidth && probe.getBoundingClientRect().width > room + 1) out.squeezed.push(name(e) + ' needs ' + Math.round(probe.getBoundingClientRect().width) + ' has ' + Math.round(room));
}
probe.remove();
// targets
const targets = [...document.querySelectorAll('button, [role=slider], a[href]')].filter(t => { const r = t.getBoundingClientRect(); return r.width && r.bottom > 0 && r.top < vh; });
const box = t => { const r = t.getBoundingClientRect(); const b = getComputedStyle(t, '::before');
  if (b.content !== 'none' && b.position === 'absolute') { const top = parseFloat(b.top) || 0, bottom = parseFloat(b.bottom) || 0;
    return {l: r.left, r: r.right, t: r.top + Math.min(top, 0), b: r.bottom - Math.min(bottom, 0)}; }
  return {l: r.left, r: r.right, t: r.top, b: r.bottom}; };
// A target scrolled out of its list (behind the bar, past a sheet's edge) is clipped to what shows.
const clip = (t, b) => { for (let p = t.parentElement; p && p !== document.body; p = p.parentElement) {
  const s = getComputedStyle(p); if (s.overflowY === 'visible' && s.overflowX === 'visible') continue;
  const r = p.getBoundingClientRect(); b = {l: Math.max(b.l, r.left), r: Math.min(b.r, r.right), t: Math.max(b.t, r.top), b: Math.min(b.b, r.bottom)}; }
  return b; };
const shownPart = targets.map(t => { const r = t.getBoundingClientRect(), b = {l: r.left, r: r.right, t: r.top, b: r.bottom}; return {full: b, vis: clip(t, b)}; });
const keep = shownPart.map(x => x.vis.r - x.vis.l > 1 && x.vis.b - x.vis.t > 1 && (x.vis.b - x.vis.t) >= (x.full.b - x.full.t) - 0.5);
targets.splice(0, targets.length, ...targets.filter((_, i) => keep[i]));
// A target under an overlay (a sheet, the toast, a heads-up) cannot be tapped; it is listed, not paired.
const onTop = t => { const r = t.getBoundingClientRect(); const h = document.elementFromPoint(r.left + r.width / 2, r.top + r.height / 2); return h && (h === t || t.contains(h)); };
out.covered_targets = targets.filter(t => !onTop(t) && t.closest('main')).map(name);
targets.splice(0, targets.length, ...targets.filter(onTop));
const boxes = targets.map(box);
boxes.forEach((b, i) => { if (b.r - b.l < 47.5 || b.b - b.t < 47.5) out.small.push(name(targets[i]) + ' ' + Math.round(b.r - b.l) + 'x' + Math.round(b.b - b.t)); });
for (let i = 0; i < boxes.length; i++) for (let j = i + 1; j < boxes.length; j++) {
  const a = boxes[i], b = boxes[j]; if (targets[i].contains(targets[j]) || targets[j].contains(targets[i])) continue;
  const w = Math.min(a.r, b.r) - Math.max(a.l, b.l), h = Math.min(a.b, b.b) - Math.max(a.t, b.t);
  if (w > 0.5 && h > 0.5) out.overlaps.push(name(targets[i]) + ' / ' + name(targets[j]) + ' ' + Math.round(w) + 'x' + Math.round(h));
}
// fold
const covers = [...document.querySelectorAll('nav, .toast, .sheet, .scrim, .notif')].map(e => [e, e.getBoundingClientRect()]).filter(x => x[1].height);
const rows = [...document.querySelectorAll('main li.row, main .fold')];
const free = r => !covers.some(([e, c]) => r.bottom > c.top + 0.5 && r.top < c.bottom - 0.5 && !e.contains(document.querySelector('main')));
const inview = rows.filter(r => { const b = r.getBoundingClientRect(); return b.top >= 0 && b.bottom <= vh && free(b); });
out.rows_in_view = inview.length;
const last = rows.find(r => { const b = r.getBoundingClientRect(); return b.top < vh && !inview.includes(r) && b.bottom > 0 && b.top >= (inview.length ? inview[inview.length - 1].getBoundingClientRect().bottom - 1 : 0); });
if (last) { const b = last.getBoundingClientRect(); const by = covers.filter(([e, c]) => b.bottom > c.top && b.top < c.bottom).map(([e]) => e.tagName.toLowerCase() + '.' + (e.className || '')); out.next_row_cut_by = by.join(',') || 'screen edge'; }
return JSON.stringify(out);
})()"""


def main():
    results = {}
    for page in PAGES:
        for mode in ("light", "dark"):
            f = str(HERE / f"{page}-m3-{mode}.html")
            for w, h in SIZES:
                for scale in (1, 2):
                    key = f"{page} {mode} {w} {scale * 100}%"
                    results[key] = json.loads(hb.evaluate(f, JS.replace("__SCALE__", str(scale)), w, h))
    hb.close_all()
    (HERE / "measure-batch.json").write_text(json.dumps(results, indent=1, ensure_ascii=False), encoding="utf-8", newline="\n")
    bad = {k: {x: v[x] for x in ("overflow", "squeezed", "contrast", "small", "overlaps", "page_scrolls_sideways") if v[x]} for k, v in results.items()}
    bad = {k: v for k, v in bad.items() if v}
    print(json.dumps(bad, indent=1, ensure_ascii=False))
    print(len(results), "measured,", len(bad), "with a finding")


if __name__ == "__main__":
    main()
