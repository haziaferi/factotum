# 20. The look: palette, type, spacing, icons, and how an item opens

Status: **approved (owner, 2026-12-25 and 2026-12-26).** Rules: R188, R191, R192, R209, R261.

The October screens (T0 to T3) return as the look of the app, in place of M1's Material look. They go in the shared `:ui` module, on the phone. The Windows app does not copy the phone's layout.

- The options, drawn side by side on October's own screens: `docs/screens/look/look-options.html`.
- The picks together, with switches for the icons, the spacing, the typeface and the card's edge: `docs/screens/look/look-choice.html`. It was drawn before the last answers: its bar shows an open book for Pages and a dial for Check-in, where the picks are the sheet and the lotus (both drawn lower on the page). What it calls still open, and its advice of sliders for Settings, are answered in the table below.
- The icons drawn for Pages: `docs/screens/look/pages-icon.html`.

The pages name their typefaces and carry none of the files: one that is not installed on the computer shows in the browser's own.

## The owner's picks

| Part | Pick | Also offered |
|---|---|---|
| Palette | the October greys, with one place in the code to add a palette later; as drawn but for the quieter text, darker in light and lighter in dark so that it reaches 7:1 | two groups of module colours for Calendar, Routines and Check-in (one with a pink); the wallpaper's colours (M1) |
| Opening an item | a bottom sheet, for tasks, events, reminders and habits, on every screen | in place (T2's pick of 2026-10-12); a full page |
| A field with more to set | the same sheet, with a back arrow | a second sheet over the first |
| Spacing | Standard, the default: rows of 52 dp, 12 between cards. Compact: 48 and 4 | as drawn (48 and 8); roomy (56 and 14) |
| Typeface | the phone's own, the default; Atkinson Hyperlegible; Space Grotesk, for titles only | Space Grotesk for every word |
| Icons | one new set for the whole app, filled where its screen is open | Android's own; Factotum's own; the two mixed |
| Check-in | a lotus | a dial |
| Settings | a gear | sliders |
| Pages | a sheet of paper, as a placeholder | an open book; then the four drawn in `pages-icon.html`: a page made of blocks, pages inside pages, building blocks, and text with a card and a table |
| Corners | as drawn: cards 14 dp | small; large; one sharp corner |
| A card's edge in light | a thin one | none; a darker page |
| Typeface, spacing, and the Hub's Pinned and recent | each device its own | the same on every device |
| The Hub's cards | six: What's next, Daily basics, Measuring, Looking back, Noticing myself, Writing and knowing | seven, with Planning the week, which has no screen yet; T1.4's five by module |

The owner's reasons, in their words:
- on the sheet: "to avoid misclicks due to all controls blending with the following tasks";
- on the gear: "The Settings' icon is very far away and distinguished from the Hub's, keep the gear for general settings.";
- on Pages: "Let's keep pages a sheet as a placeholder for now".

## The measures

Taken on the drawings, not on a phone.

**Where a tap lands.** Each tap is aimed at a control's middle and spread as a thumb's is; the share that lands on another control.

| Aimed at | Lands on | In place | In the sheet |
|---|---|---|---|
| the tick | Delete | 9.3% | 0% |
| the tick | another task | 5.3% | 0% |
| Notes | another task | 5.9% | 0% |
| Notes | Delete | 0% | 1.0% |

**Rows.** The share of taps aimed at a row that land on the row beside it, and the rows in view on a 360 × 804 dp phone.

| Row | Lands beside | In view |
|---|---|---|
| 48 dp (Compact) | 20.7% | 11 |
| 52 dp (Standard) | 17.1% | 10 |
| 56 dp | 14.1% | 9 |

**Typefaces.** Width against the phone's own, and the two letters each tells apart worst (0 is the same shape).

| Typeface | Wider by | Worst pair |
|---|---|---|
| the phone's own | 0% | I and l, 0.137 |
| Atkinson Hyperlegible | 6% | rn and m, 0.359 |
| Space Grotesk | 19% | I and l, 0.045 |

**Cards.** A card stands 2.4 dE from the page in light and 4.9 in dark, so light has a hairline edge.

**Icons.** The gear and the Hub's hexagon are 89% alike by shape. The owner kept the gear: the two are never side by side.

## The builder's, to be confirmed by the owner

- Delete is last in the sheet, under a line.
- The title is typed where it stands, at the top of the sheet.
- While a sheet is open, the toast stands above it, so it covers no field.
- At the system's largest text sizes, rows wrap.

Already the owner's: at those sizes the bar's labels and the header's title stop growing at 1.3 times (2026-11-30 for M1, and 2026-12-25 with the findings to carry back).

## What it changes in earlier decisions

- **Decision 18**, an item's page and the Reminders list: a tap opens a sheet, where T2 grew the row in place.
- **Decision 17**, T1.4: the Hub's five cards by module become six by purpose.
- **Decision 15**, Q on palette and type: answered here.
- **`docs/m1-phone-app.md`**: its eleven findings to carry back are applied to the October screens as they are built (owner, 2026-12-25).
