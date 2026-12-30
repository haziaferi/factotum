# M1: a usable phone app first

Decided by the owner on 2026-11-30. Factotum's data layer was built and tested, but neither app had a usable screen. M1 ships a phone app the owner uses every day. Details such as the final look (R192), the Hub (R209) and Review are refined afterwards, in the order real use shows they matter.

The rules in `Factotum SPEC.md` stay authoritative. This file records M1's scope and order; each decision below goes into the spec when it is built, by the steps here.

**Changing a rule.** These are the steps of the project-spec-writer skill, which is outside this repository, as is its checker `speccheck.py`.
1. Rewrite the rule's own fields so that they state the new truth. The rule keeps its number, its prefix follows its kind, and the old wording goes to git. An old option that should not come back goes in **Not**, with its reason.
2. Set **Since** to the date, who decided (owner or builder) and what changed.
3. Add one line of at most 200 characters at the bottom of `Factotum SPEC-history.md`: date · rule · event · detail · who.
4. Correct every place that relied on the old text: other rules, the code and tests that cite it as `SPEC:Rnn`, and these documents, which cite it as Rnn.
5. Run `speccheck.py "Factotum SPEC.md" --write-index`, which rebuilds the rule index and the acceptance list, then checks the file. Run it with `--base HEAD` before the commit: it asks about any change to an owner's rule, and blocks a change to a rule the code cites when no file citing it changed.

A rule whose id starts with O-, or whose Since names the owner, is changed only with the owner's yes.

**The October screens return as the look of the app (owner, 2026-12-25).** They are the screens designed from 2026-10-05 on (T0 to T3: `decisions/15` to `19`, `docs/screens/t0` to `t3`, `tools/screens/`, the prototypes). They replace the Material 3 redraws here, which were M1's provisional look (owner, 2026-11-30), and they keep the neutral greys they are drawn in (decision 15, 2026-10-07). Screens go in the shared `:ui` module (R11). Only the phone gets them, and the Windows app will not copy the phone's layout.

At commit 3f9f1ce none of this is built: `:ui` does not exist, and the phone shows the Material look in `:android`. Each layout approved below holds until its October screen replaces it.

The October files are kept as they are: never deleted, overwritten or regenerated over by M1 work, and M1's screens live apart in `docs/screens/m1/`. An M1 finding that also holds for an October screen (the Water row's repeated time, a task's dot mark, colour-only selection) is listed below to carry back, never applied to them silently.

## Owner's answers (2026-11-30)

| Question | Answer |
|---|---|
| Jobs in M1 | Today and ticking (habits, tasks, the item editor); quick capture; reminders (alarms and notifications); sync and backup folders |
| Look | Material 3 with dynamic colour (the wallpaper's), with the colour relations tightened: text always at least 7:1 against its background. Replaced as the look by the October screens (owner, 2026-12-25) |
| Layouts | Where the T1 to T3 picks (`decisions/17-screens-t1.md`, `18-screens-t2.md`, `19-screens-t3.md`) decide a layout, they are reviewed and adjusted with the owner before approval, then built |
| Device | OnePlus 9 Pro |

## Two tracks, in parallel

They touch different files, so they run side by side.

### A. Android plumbing (no layout decisions)

1. Compose and Material 3 in `:android`; one Activity; an empty scaffold for the bar of R191.
2. The data layer on Android: the framework SQLite driver, the composition root (`com.hazia.factotum.data.Factotum`), the device id and DEVICE_STATE (R204), the SECRET store on the Android Keystore (R118), pictures in `pictures/` (R212).
3. The sync folder and the backup folder chosen with the system folder picker (R45, R215); the sync pass at start and on return to the app, with `backupIfDue` in it (R216).
4. Alarms and notifications: exact alarms, channels, the permissions of R207 and R208, rescheduling after a reboot and an update; the force-stop sentinel of R206.
5. The theme: a Material 3 scheme from the wallpaper (Android 12 and later) or from a fixed seed (Android 11, the minimum), adjusted so every text pair reaches 7:1. A test checks every text-on-background pair of the scheme for several seeds.
5b. A picture on a reminded item (R220, owner 2026-12-02): one picture on the item, Keep or Until done, shown in its reminders' notifications and on the ringing screen; taken with the camera or picked. The data, the notification and the ringing screen are built; the item page (T2, track B) places taking, picking, the setting and removing, through `rememberPictureSources` and `AndroidDataLayer.setItemPicture`.

6. The habit data the Habits screen needs (owed since 2026-10-13): an if shared by habits with a routine's optional name, a habit's energy level with the energy filter setting, and several "at" times per habit. Spec rules first, then data with full rigour.

### B. Layout review (the owner's decisions)

For each M1 screen, the T1 to T3 pick is redrawn in Material 3 at 7:1, checked at realistic counts (40 items, 20 goals) and against the last row above the fold, and put to the owner with any adjustment it needs:

| M1 screen | Picks to start from |
|---|---|
| Header and bar | T1.1 |
| Item rows | T1.2, with T3's counted-habit row |
| Capture sheet and shorthands | T1.3 v4, the shorthand rules |
| When sentence (date, time, repeat) | T1.5 and T1.6 merged |
| Labels | T1.7 |
| An item's page, the Reminders list, the alarm ringing | T2 |
| The alarm while the phone is in use, and the upcoming notification | T2's "upcoming"; the in-use form is new (owner, 2026-11-30: Snooze and Open) |
| Habits as Daily basics, the New habit sheet | T3a.1c, T3a.2 |
| Today, with its goals row and timer strip | the T0 answers in the spec, T3b.4g, T3b.5b |
| The Hub sheet, with M1's screens only | T1.4 A0 |
| Toasts, dialogs, empty states and Trash (Restore, Delete forever, Empty Trash) | T1.8, T1.9 |
| Settings: sync folder, backup folder, passphrase; Settings › Labels and a label's page | none yet for the folders; T1.7 D for labels |
| A label's colour picker, guided so colours stay apart for colour-blind vision | T1.7 (the owner's "advanced colour picker", T0's series contest) |

**The tabs M1 does not build (owner, 2026-11-30).** The bar keeps its five tabs. The Hub works: its sheet holds the capture line and M1's own screens (Reminders and Habits; Settings is behind ⚙ only since 2026-12-03). Calendar, Pages and Check-in show T1.9's empty state, one sentence: "Coming in a later version." Not chosen: hiding them, which would change the bar's shape later; or all four empty, which would leave Reminders and Habits with no way in.

**The alarm while the phone is in use (owner, 2026-11-30).** Android shows a full-screen alarm only when the phone is locked or its screen is off. While the phone is in use, or when the full-screen permission is denied (R208), the alarm is a heads-up notification with two actions: "Snooze 10 min" (the reminder's own length) and "Open", which shows the full ringing screen and its slide to dismiss. There is no one-tap dismiss in any form. Not chosen: a Dismiss button in the notification, where a mis-tap can dismiss an alarm.

Then the screens are built on track A's scaffold, one approved screen at a time.

### Approved layouts

**Header and bar: B, owner 2026-11-30.** Built from T1.1 A′ and R191, in Material 3:

| Part | Ruling |
|---|---|
| Header | 64 dp; the title on the left; Search, edit and Settings on the right |
| Bar | 80 dp; Today · Calendar · Hub · Pages · Check-in |
| The current tab | the secondary-container pill with a 1.5 dp outline in on-secondary-container (7.2:1), and its label in on-surface at weight 500 |
| Other tabs | the icon and label in on-surface-variant (8.1:1 light, 9.6:1 dark) |
| The Hub | a filled 44 dp circle in primary, with the icon in on-primary. It reads as a button, never as the current tab |
| Primary text in light mode | tone 30 instead of tone 40 (8.9:1 instead of 6.1:1), on every screen |
| Icons | placeholders until R209 |

**Item rows: D in Material 3, owner 2026-11-30.** T1.2 D, with T3's counted-habit row:

| Part | Ruling |
|---|---|
| Row | 56 dp, one line; every target 48 dp |
| Left column | a time, an event's start over its end, or a quiet kind mark, in on-surface-variant (8.1:1) |
| Right edge | the Done circle (its outline 8.1:1), or Log, Open or Add in primary text (tone 30 in light) |
| Events | no Done (decision 02) |
| Done rows | fold into "Done today · n" |
| A counted habit | "Water · 3 glasses today", with its next block's start in the left column only. **[Changed 2026-12-26, owner]** A habit is done or not done; what is counted is a tracker (R82) |

Not chosen: "3 glasses today · next block 14:00" (2026-10-13). The block start was shown twice, once in the left column, and the second line made the row taller than its neighbours. The same wording applies on Habits, by the consistency rule.

**Capture sheet: v4 in Material 3, owner 2026-11-30.** T1.3 v4 and the shorthand rules (`docs/screens/t1/shorthand-cases.jsonl`, 51 cases), as a bottom sheet over the keyboard:

| Part | Ruling |
|---|---|
| Understood words | the primary-container tint with on-primary-container text (13:1 light, 7.2:1 dark), and a 2 dp underline in primary (tone 30 in light) |
| Hint and kind line | 12 sp, on-surface-variant (8.5:1) |
| Add | Enter, which is the keyboard's Done key; the screen reader gets an "Add" action |

Not chosen: the tint alone. It shows at 1.2:1 (light) and 1.8:1 (dark) against the sheet, so understood words were marked by colour alone.

**When sheet: T1.5 + T1.6 in Material 3, owner 2026-11-30.** Mockup `docs/screens/m1/when-m3.html`; behaviour as `docs/screens/t1/when-prototype.html`.

| Part | Ruling |
|---|---|
| Layout | the chooser above; the sentence and the "Next: … · last: …" readout pinned at the sheet's foot, with Undo and Redo under the sentence |
| Sentence | 20 sp; the tappable words in primary text with a 2 dp underline; their hit areas grow with the text and never overlap; it wraps at 200% text |
| Done | a filled primary button, the only filled one; Cancel is a text button |
| Choice chips | drawn 32 dp, hit area 48 dp |
| Time | Android's Material 3 time picker, 24-hour dial (1–12 outer, 13–00 inner) with its keyboard toggle for typed entry. Its inner-ring spacing is measured on the 9 Pro before building on it |

Not chosen: the custom 250 dp dial (2026-10-08). The platform's 24-hour dial has the same two rings at about the same size, so it isn't worth building and keeping a dial of our own. Fixed from the October prototype: text at 4.4 to 4.9:1, sideways scrolling at 200% text, and a Done styled like Cancel.

**Labels: T1.7 in Material 3, owner 2026-11-30.** Mockups `labels-m3-*.html` and `picker-m3-*.html` (generated by `make_labels.py`).

| Part | Ruling |
|---|---|
| On a row | an 8 dp dot in the label's colour under the time or kind mark, every dot on one vertical line, no added row height; an item carries one label (R111), so Today shows no count |
| A task's kind mark | a dash (–), never a dot, since dots are labels |
| Filter bar | chips of named dots under the header; at 200% text it scrolls sideways, the last chip part-cut as the cue |
| # suggestions | chips above the capture line, which stays put |
| Picker | a sheet with every label in a grid, alphabetical, the item's current label filled (primary-container, weight 500), the search-and-create box below |
| Dot colours | the person's, from the guided picker; at least 3:1 against the screen (samples 4.9 to 6.3:1 in light, 8.3 to 10.6:1 in dark) |

**Second gap check (2026-11-30)**, after labels. Every mockup was measured again at 320 and 412 dp, 100% and 200% text, light and dark. It fixed:
- **Selected chips told apart by hue alone in dark.** On the When sheet, a selected chip and an unselected one differed only in hue. A selected chip now carries a tick and weight 500 as well as the primary-container fill. The same applies to every chip: the When sheet's choosers, the label picker and the filter bar, so a chip reads alike on every screen.
- **The "Repeat every" heading sat almost as close to the content above it as to its own chips.** The gap above is now 32 dp, against 12 dp below.

Rules for the build that no mockup shows:
- **A label's colour in both modes.** A label stores one colour (R109). On screen, its lightness is moved, keeping its hue, until the dot reaches 3:1 against the light and the dark surface. So a colour picked in one mode never disappears in the other.
- **The screen reader.** A row's description includes its label's name ("Dentist, 09:00 to 09:45, label Health"), since the dot itself is hidden from it. A Done circle is read with what it does, its title and its time ("Done, Take vitamins, 08:30"), and whether it is done. Signs such as "▾" and "✓" are not read, and a field that is typed in is read with its name and its text.

Left for the Settings screen (M1 screen 9): Settings › Labels, the list that serves as the colour legend, and a label's own page (T1.7 D).

Not chosen: a dot as a task's kind mark. It sat above the task's own label dot and read as a second label.

**Checked together (2026-11-30).** `docs/screens/m1/today-m3-light.html` and `-dark.html` (generated by `make_today.py`) draw the header and bar, the item rows and the capture sheet on one screen; `when-m3.html` and `when-m3-dark.html` draw the When sheet. All were measured at 320 and 412 dp, at 100% and 200% text, in light and dark, and every text pair reaches 7:1. The gap check fixed:
- the time column, which clipped an event's span at 200% text and now grows with the text;
- the text actions (Log, Open, Add), which now end on the Done circles' right edge;
- the capture sheet, which barely showed against the screen in light (dE 5.5) and now has a 1 dp top edge in outline-variant;
- the Hub's label, which sat 4 dp below the others and now shares their baseline;
- R191 in `Factotum SPEC.md`, which still put the Hub on the always-on tonal circle.

**The bar's labels at large text: capped, owner 2026-11-30.** The labels grow with the system's text size up to 1.3× (15.6 sp) and no further, and the five tabs share the bar's width equally. Drawn at the cap (`today-m3-light-capped.html`), nothing overflows at 320 or 412 dp. On a real phone at 320 dp (the largest display size) "Calendar" and "Check-in" lost their last letter from 1.3× up, so on a bar that narrow all five labels stop at the largest size that shows them whole (builder, 2026-12-29). Not chosen: icons only at large text, which would depend on icons R209 has not settled.

Kept, by B's own ruling: the Hub's circle is larger than the other tabs, and the current tab's label shares on-surface with plain text, since the outlined pill and weight 500 mark it.

Not chosen for the header and bar: A, the Hub's tonal circle always on. It is the same shade as the current-tab pill, so the Hub read as the current tab on every screen, and the pill shows at only 1.1:1 against the bar.

**[Changed 2026-12-26, owner]** An item opens as a bottom sheet, not in place (R261, `decisions/20-look.md`); this stands for M1's Material screens.

**T2: an item's page, the Reminders list and the alarm, in Material 3, owner 2026-11-30.** Mockups `item-page-m3-*.html`, `reminders-m3-*.html` and `alarm-m3-*.html` (generated by `make_t2.py`), measured at 320 and 412 dp, 100% and 200% text, light and dark.

| Part | Ruling |
|---|---|
| An item's page | the row opens in place, its fields under its title (When, Reminder, Label, Notes), every field listed, an unset one reading "Add a reminder" in primary text; autosave with an Undo toast; a tap on the title closes it |
| Field indent | grows with the text up to 72 dp, then stops, so it fits 320 dp at 200% text |
| The Reminders list | soonest first, under Today · Tomorrow · This week · Later, each heading 32 dp below what is above it; a tap opens the row in place, with "Skip for today" under When; "Done today" closes the Today section |
| The alarm | full screen; Snooze a 96 dp tonal button, its length set in the reminder; slide to dismiss with a plain knob, held to at most 45% of the two controls' weight (measured 44% light, 25% dark) |
| Header title | grows with the text up to 1.3× (28.6 sp), the bar labels' rule; at the cap nothing overflows at 320 dp |

Fixed on the way: the dismiss slider outweighed Snooze (53%); "Done today" sat below This week; the field indent pushed the page past 320 dp at 200% text; the day headings sat as close to the rows above as to their own.

**Habits: T3a in Material 3, approved 2026-11-30** (the owner approved it on condition of no contradictions and a fit with real use; both checks are below). Mockups `habits-m3-*.html` and `new-habit-m3-*.html` (generated by `make_habits.py`), measured at 320 and 412 dp, 100% and 200% text, light and dark.

| Part | Ruling |
|---|---|
| The list | time blocks (Morning, Afternoon, Evening); energy chips High · Mid · Low, High on, resetting to High when the personal day starts; habit rows are the approved item rows (time column, Done or Log); a routine shows its name over its if; a lone habit's if is a small line above its title; done habits fold |
| The New habit sheet | one sentence, "If [something] then [the habit], every day, no set time, energy", its blanks typed in place; the available ifs above it as chips, 16 dp apart between rows; the sentence, its "Next: …" readout, Undo and Redo pinned at the foot, as on the When sheet |
| Its button | "Add", filled: it creates a habit, where the When sheet's "Done" changes an item that exists |
| Reordering untimed habits | in Edit, the header's edit glyph (R191, T1.8 N: ✎ holds the screen's own edits), with drag handles; a long press begins a selection (T1.8 I and S) |

Contradiction resolved: T1.8 gives a long press to selection (2026-10-09, replacing T1's action menu of 2026-10-07), while T3a.2 lets untimed habits be dragged to reorder. Both can't own the long press, so reordering happens in Edit, which T1.8 N already gives the screen's own edits, as Settings › Labels does (T1.7 D). Corrected 2026-11-30: this line first named T1's action menu, which T1.8 had replaced.

Real-use gap, closed since (R221 to R224, R251): the screen needed data the data layer did not have, all owed since 2026-10-13 (`decisions/19-screens-t3.md`):
- an if shared by habits, chosen from the list, with a routine's optional name;
- a habit's energy level (High, Mid, Low) and the PERSONAL energy filter setting;
- a habit's several "at" times, each an occurrence on Today.

The manual order of untimed habits (`sort_order`) and the time blocks (ADR 11's `block`) already exist. The missing three become track A's step 6, as spec rules first (they are the owner's rulings, so `speccheck` asks), then data with full rigour.

**Two filters on Habits: E, owner 2026-11-30.** The label filter row (T1.7, "on any screen") sits under the header in the place and form Today has it, and Habits' energy chips sit in a second row under it. Both rows are 44 dp, 4 dp apart, so no hit areas touch. The Reminders list gets the same label row in the same place.

Scored with app-register-layout's route cost and the layout tools (`make_filters.py`, `measure_filters.py`, `filters-{A..E}.html`), at 412 × 915 and 360 × 740, 100% and 200% text:

| | Placement | Habits in view | Label chips seen | Taps energy / label | Label row as on Today |
|---|---|---|---|---|---|
| A | one row, energy, divider, labels | 12 / 9 | 1 of 4 | 1 / 1 after a swipe | no |
| B | energy row, label row | 12 / 9 | 4 of 4 | 1 / 1 | no, 44 dp lower |
| C | energy plus a "Labels" chip | 12 / 9 | none | 1 / 2 | no row |
| D | label row, energy as a menu chip | 12 / 9 | 2 of 4 | 2 / 1 | no, chips 250 dp right |
| **E** | **label row, then energy row** | **12 / 9** | **4 of 4** | **1 / 1** | **yes** |

The second row costs 44 dp, which loses no habits at these sizes. A and D hid chips at 320 dp with no sign there were more.

Fixed on the way: a long row title ("Lay out tomorrow's clothes") pushed the page past 320 dp at 200% text; row titles now wrap on every screen.

**Today: decision 15's zones in Material 3, capture at the top, owner 2026-11-30.** Mockups `today-top-*.html` (generated by `make_today_m1.py`), measured at 412 × 915 and 360 × 740, 100% and 200% text, light and dark.

| Part | Ruling |
|---|---|
| Order, top to bottom | the label filter row; the capture line ("Add anything…", ⋯ beside it); "Still open from earlier · n", folded and neutral; the Agenda; Routines due |
| Done rows | each zone ends with its own "Done today · n" (decision 15) |
| Capture | tapping the line opens the approved capture sheet over the keyboard; a long press on the Hub opens it too (R191) |
| Left out in M1 | running timers, check-in beside the ledger, the journal beside pinned pages, and the goals row (T3b.5b): their modules come later, and each takes its October place when it arrives |

Kept at the top by the owner's choice, against the measures: the line sits at 4.0 bits from the resting thumb (over 3.5 for an action this frequent), and shows one row fewer on a 360 × 740 phone (5 of 7 against 6). Not chosen: docked above the bar (`today-bottom-*.html`), which moved decision 15's zone 1 to the bottom. The earlier `today-m3-*.html`, with the line docked, is superseded for Today's order but still draws the approved header, bar, rows and capture sheet.

**Settings, Settings › Labels and a label's page, approved 2026-11-30** (on the owner's condition of no contradictions and a fit with real use; the check is below). Mockups `settings-m3-*.html`, `labels-list-m3-*.html` and `label-page-m3-*.html` (generated by `make_settings.py`), measured at 320 and 412 dp, 100% and 200% text, light and dark.

| Part | Ruling |
|---|---|
| Reached | the header's ⚙, one tap from Today (R191) |
| First | the other screens behind ⚙: Labels, Trash, About, opened more often than any setting |
| On every device (R189) | Day starts at (`day_start`, R94) |
| On this device (R189) | Theme (R188); New reminders (`default_alert_mode`; **[Changed 2026-12-26]** `default_alert_kind`, R120); Sync folder; Backup folder; Backup passphrase; Back up now; Restore from a backup, last |
| Order | a setting before what depends on it (folder, then passphrase, then a backup); the restore last, as it changes the data |
| Folders | shown by name ("Phone › Sync › Factotum"), as Android's folder picker gives them, never a raw path |
| Settings › Labels | T1.7 D's legend: dot, name, what carries it and how many; reordering behind ✎ |
| A label's page | name, colour, what carries it; Delete, to Trash with Undo (T1.8's vocabulary) |

The check against the spec and real use:
- **Only M1's settings show.** R189's acceptance asks for every PERSONAL and DEVICE_PREF setting. The others (app lock, Mixed mode, the burnout threshold and the rest) belong to features M1 doesn't build, and appear when those are built; a setting for a missing feature would do nothing. R189's sections are kept as ruled.
- **Nothing set yet (a new phone).** A folder or passphrase not set reads "Not set" and opens its picker. "Back up now" stays enabled and says what is missing ("Choose a backup folder first"), never a greyed-out row. A restore tries this device's passphrase and asks only if it doesn't open the file (R218).
- **Theme.** R188's OLED option draws on black; the 7:1 test (track A step 5) also covers that surface.
- **A label's colour.** A new label takes Tendril's colour for its name, so M1 works without a picker (**[Changed 2026-12-26, owner]** the first of the eight colours that no label wears, R109), but changing a colour needs one: the guided picker is added to M1's screens.
- **The header across screens.** On the Labels screen, ✎ first sat in a different place from Today's. Following R191, every screen's header keeps ⌕ ✎ ⚙ in the same three places, and on Settings and the screens behind it ⚙ marks where you are. Measured across Today, Habits, Settings and Labels, no pinned control moves.

**The remaining screens, one batch: approved 2026-12-03** (owner, every question answered as recommended). Mockups in `docs/screens/m1/` (generated by `make_rest.py`; index and questions in `batch-2026-12-03.html`). `measure_batch.py` measured 112 layouts: 14 pages at 320 and 412 dp, 100% and 200% text, light and dark, with 40 rows. None overflows, squeezes a word, puts text under 7:1 or a target under 48 dp, or overlaps two targets.

| Part | Ruling |
|---|---|
| The Hub sheet | the capture line, then the purpose map's groups: What's next › Reminders, Daily basics › Habits. Settings stays behind ⚙ only (T1.4 A0, R191) |
| The Undo toast | anchored above the bar, 7 s, merged ("2 done · Undo all"), swiped away (T1.8); while it shows, the list gets 64 dp at its foot, so the row under it can be scrolled clear |
| Banners | under the header, saying what is wrong, with Fix (T1.9): "Sync folder unreachable."; R207 and R208's permission turned off: "Notifications are off." |
| A sync clash | a card on Today under the capture line, folded to one row ("Call the bank · Changed on two devices · Answer"); it opens in place into the two versions stacked, "This phone" and "The other device", with "Keep this phone's", "Keep the other's" and "Keep both" (R24). Folded, Today keeps 9 of its 10 rows in view at 412 dp and 5 of 6 at 320 dp; open, it would keep 5 and 0 |
| Empty Today | "Nothing here.", centred under the capture line. With everything done, each zone keeps its heading and its own "Done today · n" (decision 15) |
| The label row | hidden until the first label exists, on Today, Habits and Reminders alike |
| Filtered to nothing | centred, naming the filter ("Nothing labelled Health today."), no button: the chip clears it (T1.9) |
| A tab M1 does not build | "Coming in a later version.", centred |
| First run | no tour in M1: it opens on an empty Today. T1.9's tour returns with the October screens |
| Trash | grouped by kind, each row saying when it was deleted. "Hold to empty Trash" sits at the top right of the list, under the header, since R191's ⌕ ✎ ⚙ hold the header's corner. A line says how to select |
| Trash, selecting | "✕ n selected" with Restore and Delete forever (held) in the header (T1.8); where they don't fit on one line (320 dp), the actions drop to a second line of the header, words kept |
| The alarm, phone in use | a heads-up notification with "Snooze 10 min" and "Open" (owner, 2026-11-30) |
| The upcoming notification | for alarms only, an hour before, quiet (in the shade, never popping up); a repeating alarm's carries "Skip for today", a one-off's "Open". Built since as R225, which turns the notice on by default for an alarm only and lets any reminder have one |
| A label's colour picker | eight swatches, stored as Navy #212F82, Orange #FFA659, Sky #90C9D3, Brown #54301F, Lilac #B180FC, Grey #717171, Sage #8FA782 and Rust #A14206. Each is drawn by R109's rule (lightness moved, hue kept, to 3:1), and any two stay at least ΔE 12.1 apart in both modes, for normal vision and the three colour-blind types (`colour_cvd.py`). The sample dots on the approved mockups are redrawn from them when the label screens are built |
| Custom colour | allowed; a line under it names any label it is close to (ΔE under 10 in any of the four visions), for example "Close to Home for red-green colour blindness". Never blocked |

Notifications are drawn by Android in the system's colours, so their contrast is not Factotum's to set; their words and actions are.

Fixed on the way: the Hub put Reminders under Daily basics; empty Today had no capture line; the toast and the heads-up were drawn over the Today replaced on 2026-11-30; "1 selected" was squeezed to 21 of the 87 dp it needs at 320 dp; the checkbox's tick overflowed at 200% text; "Lavender" was cut at 200% text (now "Lilac"); the draft's swatches merged for colour-blind eyes (Teal and Grey at ΔE 2.0, Red and Orange at 2.7); the clash card named a device the data layer cannot name.

Not chosen: Settings in the Hub as well; Empty Trash in the header or behind ✎; glyph-only selection actions; six swatches; blocking or leaving out Custom colour; one fold for the whole day; a "+ Label" chip on an empty row; the clash card always open; the upcoming notification for every reminder, or none; a tour of M1's screens.

### To carry back to the October screens

Findings from M1 that also hold for the October designs. They are not applied to them, which stay as they are. Those screens return (owner, 2026-12-25), and the owner's answer to every finding is yes: each is applied as the October screen it names is built (owner, 2026-12-25). The Hub's groups are R209's six cards.

| Finding | October screen | M1 ruling |
|---|---|---|
| The Water row shows its next block's start twice | T1.2 D, amended 2026-10-13 (`tools/screens/tier_t1.py`, `frames_all.py`) | "Water · 3 glasses today", the time in the left column only. **[Changed 2026-12-26, owner]** No habit is counted any more (R82), so this row becomes a tracker's, T3b |
| A task's kind mark is a dot, like a label dot | T1.2 D with T1.7's dots | a dash (–) |
| A selected chip differs from an unselected one by colour alone | T1.5 + T1.6 choosers, T1.7 picker and filter bar | a tick and weight 500 as well. **[Changed 2026-12-30, owner]** No tick in a chip that holds words, or where it would push aside what stands there: a chosen one is dark with light letters. Weight 500 stays |
| Grey text at 4.4 to 4.9:1 | the When prototype (`docs/screens/t1/when-prototype.html`) | 7:1 for all text |
| The page scrolls sideways at 200% text | the When prototype | the sentence wraps |
| A label stores one colour, which may fail in the other mode | T1.7 | lightness moved per mode to 3:1, hue kept |
| The bar's labels and the header title overflow at 200% text | T1.1 A′ | capped at 1.3× |
| The guided picker's colours merge for colour-blind eyes | T1.7's picker | eight colours searched to ΔE 12.1 or more in every vision (`colour_cvd.py`) |
| Empty Trash "fixed top right" collides with ⌕ ✎ ⚙ there | T1.8 T | at the top right of the list, under the header |
| The selection header's actions don't fit at 320 dp | T1.8 N | they drop to a second line, words kept |
| The Hub's groups | T1.4 A0 (module cards) | the purpose map's groups (`docs/screens/purpose-map.md`) |

## Process for M1

- Full rigour, a spec rule plus tests with planted faults (`tools/mutants.py`), for whatever can lose or corrupt data: sync, merging, purging, backup and restore. Screens and minor behaviour get plain tests.
- The owner's questions are batched, once per screen or per milestone. A provisional answer meanwhile is marked as such.
- The remaining track B layouts go to the owner as one batch, not one review per screen (owner, 2026-12-03, to speed up M1): every screen not yet approved is drawn, measured and checked as the approved ones were, and its open questions are listed together, each with a recommended answer, in `docs/screens/m1/batch-2026-12-03.html`.
- One session builds each track. Changes land by PR against `main` (`CLAUDE.md`).

## Built, and still to build (2026-12-25)

Read against the code at commit 3f9f1ce. Track A is built, and so are the screens above, except the approved or owed parts below. Until each is built, the app does what the last column says.

| Part | Where it is ruled | What the app does |
|---|---|---|
| An item's picture: taking, picking, Keep or Until done, removing | R220 | the data, the notification and the ringing screen are built; the page has no field |
| A habit's own page, and reordering untimed habits in Edit | Habits, R251 | a habit can be made and Logged; once its Undo toast is gone it can't be changed or deleted |
| The label filter row | Today, Habits, Reminders | on none of the three |
| ⋯ beside the capture line | Today | not drawn |
| # suggestions above the capture line | Labels | none; a # is read from the words typed |
| A long press that begins a selection | Habits (T1.8) | in the Trash only |
| The banner for a folder that can't be reached | the batch of 2026-12-03 | said in Settings only |
| The banner for notifications turned off, with Fix | the batch of 2026-12-03, R207, R208 | a plain line under the header, with no Fix |
| Settings: Day starts at, Theme, New reminders | R188, R189 | not shown; the defaults hold |
| Settings: the approved layout for the folders and the passphrase | Settings | they work, in a placeholder layout |
| An upcoming notice's choices, and the question about merging | R225, R250 | the defaults hold: on for an alarm, off for a notification |
| Done for a standalone reminder | R257 | none |
| Search, and ✎ outside Labels and Trash | R191 | the glyphs do nothing |
| A change sent soon after it is made | R36, R38 | a pass runs when the app is opened or returned to, after a folder is chosen or a backup restored, and on "Sync now" |

Four parts, as built, match no approved drawing (R187). The reminder sheet (R250) and About (R255) have no mockup; the sheet's layout and words are the builder's, kept for M1 (R250). The folder settings and the alarm notices under the header are placeholders: their approved layouts, ruled above, are not built.

For the "Done today" of "Still open from earlier" (R248), when it is built: the stamp of a task's status group holds the day it was ticked, but only until an importance or a rank set later moves that stamp (read in the code, 2026-12-25).

## Done

M1 is done when the owner has used the app on the 9 Pro for a day: items appear on Today, ticking works, an alarm rings on time, and a change made on the phone reaches the PC through the sync folder.

### The builder's check before the day (2026-12-13)

Run over USB on the 9 Pro (Android 14) and the 6T (Android 11), with `main` at step 5's merge. Each phone's data was copied off first (`build/phone-backup-2026-12-13*`, both empty).

| Criterion | Result |
|---|---|
| Items appear on Today | Captured on both phones; on Today under Agenda at once |
| Ticking works | On the 9 Pro: the row moved to "Done today · 1", with Undo |
| An alarm rings on time | On the 6T, locked: set for 03:10, the ringing screen up at 03:10:00.5 over the lock screen; slide to dismiss closed it and its notification |
| A change reaches the PC | The 9 Pro's sync pass wrote its log to a new folder of its own; that folder, copied to the PC, gave the Windows pass "1 row changed", the ticked item DONE in the PC's database |

Found and fixed: on the 9 Pro an ALARM fired on time and showed nothing, since notifications had never been allowed and the app asked for them only after the next sync pass, not when the first reminder was set (R208). The 9 Pro now shows Android's ask; it was left for the owner to answer.

Left for the owner's day:
- Allow notifications on the 9 Pro when asked ("Don't allow" silences every alarm, and Android does not ask again).
- Choose the sync folder: the builder's check used `Documents/FactotumDayCheck`, a folder no other device sees. A folder Syncthing shares with the PC carries changes for real. Done the same day: the 9 Pro syncs into Syncthing's "Factotum-test" share, and the Windows pass on the PC's end of it read the 9 Pro's log: "3 rows changed". The pass (R205) takes the folder's real path in two layers of quotes, as in `.\gradlew :windows:run "--args='D:\Sync\Factotum folder'"`: the double ones for PowerShell, the single ones for Gradle, which splits `--args` at spaces.
- Delete the "Day check" items (two on the 9 Pro, one on the 6T), or keep them as the day's first rows. The app had no Delete for a task, an event or a reminder until R256 added one to the item's page.

Checked on the phones after the day, and moved here from the spec's Evidence (2026-12-26):
- **The sync folder (R45), 2026-12-01, the 9 Pro:** a folder made and chosen in the system's picker was kept across a force-stop and a restart. A PC device's log put into it was imported (1 row changed), and the PC read the phone's log back. The phone wrote its log a second time by the swap: two whole lines, and no `.old-`, `.tmp-` or `name (1)` file left. With the folder deleted, the next pass said it could not be reached, made nothing and went on.
- **Alarms (R60), 2026-12-14:** one rang on time on the 9 Pro, and a snoozed one on the 6T.
- **Upcoming notices (R225), 2026-12-14, both phones:** the quiet channel, "Open", "Skip for today" and "Later"; the notice went away when its alarm rang, and none came for a firing set inside its lead. The 9 Pro's OxygenOS held each notice back 1 to 3 minutes, before notices were set in steps; the 6T posted one on time in deep Doze.
- **How often an idle phone lets the app's alarms through (R225), 2026-12-14:** a quota from Android 12 on, read as 72 an hour on the 9 Pro; before Android 12, alarms 12 minutes apart, seen on the 6T in deep Doze.
- **Restore (R219), 2026-12-15, the 9 Pro, with the debug build of `fa5b5c7` and throwaway passphrases:**
  - With no backup folder the row says "Choose a backup folder first"; with one, the system's picker opens in it. The device's own export restores asking nothing, and the sync pass after it runs.
  - A backup sealed by a second device with another passphrase asks for one: a wrong one keeps the prompt open with "That passphrase doesn't open this backup.", the right one restores, and Cancel closes the prompt.
  - A file that is no backup is said to be none, and a 3 GB one is refused; nothing is restored and the app goes on. The same backup picked in Download is refused, naming the backup folder, and backing out of the picker changes nothing.
  - The prompt and the result stay through a rotation, and a backup picked after a rotation with the picker open restores. Leaving Settings drops the result.

Not covered by the check, so the day is its test: an alarm after hours with the phone idle (Doze, and OnePlus's own background limits; the locked alarm above was set four minutes ahead), and the PC's changes reaching the phone through Syncthing.
