# Proposals borrowed from other apps (2026-12-05)

Ideas from ten well-known apps and seven open-source repositories the owner named, written as proposed rules for `Factotum SPEC.md`. Each agreed proposal is now a rule in the spec, named in the table below. Screens go through R187.

Sources read on 2026-12-05: the README (or store description) of each repository named, and the well-known apps' published behaviour as the builder knows it, not checked against their current versions. An independent review, given only this file and the spec, checked every proposal against the spec, the owner's rulings in `decisions/` and `docs/m1-phone-app.md`, and the other proposals; its findings are folded in below.

## Where each stands

| # | Proposal | From | Status |
|---|---|---|---|
| P1 | A routine runner | Routinery, visual-routines | **R232**, v1; a run follows the person (owner, 2026-12-05) |
| P2 | A habit strength score | Loop, Payanam | **dropped** (owner, 2026-12-05) |
| P3 | "Later" on an upcoming notice | Due | **R225's Later row**, v1, by the reminder's snooze length (R226) |
| P4 | The check-in grid | How We Feel | already Equipoise's grid (R06, ADR 05); the filter offer is **R230**, v1 |
| P5 | Patterns | Daylio, Perfice | **R237**, after v1 |
| P6 | A goal over several sources | Perfice | **R238**, after v1 |
| P7 | Saving data as CSV | Perfice | **R236**, v1 |
| P8 | Quick add that shows what it understood | Todoist | **already ruled** (T1.3 v4) |
| P9 | Breaking a task into steps with an LLM | Goblin Tools | **not in v1** (owner, 2026-12-05) |
| P10 | How full a day is | Sunsama, Structured | **R229**, v1: the weighted count (owner, 2026-12-05) |
| P11 | Canvas saved as JSON Canvas | Obsidian | **R239**, after v1 |
| P12 | Backlinks | Obsidian | **R234**, v1 |
| P13 | The journal day's record | Logseq, jtxBoard | **R233**, v1 |
| P14 | A weekly walk-through | Mindwtr | **R228**, v1, sought |
| P15 | Today filtered by label | Mindwtr | **already ruled** (T1.7; M1 Today) |
| P16 | Inbox, Waiting for, Someday | Mindwtr | **R227**, v1 |
| P17 | Ordering by urgency and importance | do-the-thing | **R231**, v1, within each zone |
| P18 | A morning plan and an evening wrap-up | do-the-thing | **already ruled** (decision 15): Edit home, off by default |
| P19 | Calendar files (.ics) | jtxBoard | **R240**, after v1 |
| P20 | A Board of every task | jtxBoard | **dropped**: R157's Board needs a Select, which items lack |
| P21 | Saying when automatic backups stop | Payanam | **R235**, v1 |
| P22 | Audio in pages, PDF of a page | OpenJot | **R241**, after v1 |
| P23 | The licence if distributed | owner | **agreed** (owner, 2026-12-05); R09 changed |

## Order of dependency, and the v1 cut

The owner said yes to all on 2026-12-05, "in order of dependency, some can be left out of v1". The builder's order and cut, for the owner to confirm:

1. **R226** a reminder's snooze length, then **R225**'s Later, which snoozes by it.
2. **R227** Someday and Waiting for, then **R228** the walk-through, whose steps list them, and **R229**, which leaves held tasks out.
3. **R229** how full a day is, then **R230**, which offers the Low filter on the same allowance, and **R231**, the order within Today's zones.
4. **R232** the routine runner, on R221's routines, R223's filter and R220's pictures, all built.
5. **R233** the journal record and **R234** backlinks, on built pages.
6. **R235** the backup warning and **R236** CSV, on built backups and trackers.
7. After v1: **R237** patterns (weeks of data first), **R238** goals over several sources (a change to Chronicle's goals), **R239** JSON Canvas, **R240** .ics, **R241** recordings (a new permission, and R168's blobs widen).

The rules' sub-choices left open in P3 to P22 were taken by the builder, each named in its rule's Evidence: the allowance's energy thirds (R229), the walk-through's steps (R228), 14 days and a shuffle test (R237), and regulation logs out of patterns (R237).

## The proposals as first written

Kept as written before the owner's rulings, for the record. Their "Owner decides" lines are answered above, and where a proposal differs from its rule (P1's run kept on the device, P3's 10 minutes, P16's status value, P17's order by time, P21's single notice, P12's sources), the rule in `Factotum SPEC.md` holds.

### P1 · A routine runner (Routinery, visual-routines)

**Proposed rule:** A routine (R221) can be run: the runner shows its live steps in their order, one at a time, with the step's picture (R220) and notes, and offers Done, Skip, Back and Pause, where Done Logs the step's habit (R83, R88) and Skip skips its occurrence (R71). A step with a length (`duration_min`, R85) starts a timer on its habit (R98), which the runner ends when the step is done or skipped, since a Log ends no timer (R105), and says when the length is up without moving on by itself. A paused run is kept as a DEVICE_STATE key (R118, R120) and resumes after a restart, and a run left open past its personal day (R94) ends without writing anything more.

**Conflicts:** none. Showing R220's picture in the runner adds a third place to its notification and ringing screen.

**Owner decides:** whether a run follows the person to another device (synced) or stays on the device.

### P3 · "Later" on an upcoming notice (Due) — agreed

**Proposed rule:** An upcoming notice (R225) also carries "Later", which snoozes the firing it announces (R57) by 10 minutes, as the alarm's heads-up does (R60); it never moves the occurrence, as a snooze never does.

**Fixed after review:** first written as a move of the occurrence by "the reminder's snooze length (R71)". R57 rules that a snooze never changes the item's schedule, R71's edits exist only for repeating items, and no reminder field holds a snooze length (R53), though T2 set one "in the reminder": that gap stands on its own, below.

**Owner decides:** 10 minutes, as the heads-up, or the T2 per-reminder length once R53 gains it.

### P4 · The check-in grid (How We Feel)

**Already there:** Equipoise's circumplex grid moves across as it is (R06, R10), on an even grid so no cell sits on 0.5 (ADR 05), writing R129's `energy` and `pleasantness`.

**Proposed addition:** after a two-axis check-in whose energy is in the grid's lowest row, the app offers once to set the energy filter (R223) to Low for the day; it never sets it unasked.

**Owner decides:** whether the offer is wanted.

### P5 · Patterns (Daylio, Perfice)

**Proposed rule:** Patterns are worked out on demand and never stored, as R139's index is, between the check-in's axes and a tracker's readings or an activity's time on the same personal days, said in words ("on days with more than 30 minutes walking, energy was higher") only with at least 14 such days and a difference beyond what shuffling the days gives in 95 of 100 draws. They show in Review (T3c.1), never on the check-in screen (R130), and read no check-in notes.

**Fixed after review:** labels left out, since a label "adds up to nothing else" (R117); habits' Logs left out, since "on days without the habit" is the missed-day signal P2 was dropped for.

**Owner decides:** the minimum days and the test; whether masking and sensory logs (R137, R138) take part.

### P6 · A goal over several sources (Perfice)

**Proposed rule:** A goal can name several trackers or activities, met when all are, or any, as the goal says, over its window, with its sources as rows as a chart's are (R186); a source deleted leaves the goal on the rest, and the last one deleted deletes the goal as R84 and R104 do now.

**Conflicts:** Chronicle's goals move "as they are" (R06, R79), so this is a ruled change to them; R83's DAY goal stays one per tracker.

**Owner decides:** wanted or not, and whether v1.

### P7 · Saving data as CSV (Perfice) — agreed

**Proposed rule:** A tracker's readings or an activity's spans can be saved as a CSV file to a place the person chooses, unencrypted, after the app says that anyone who can open the file can read it. Check-ins are not offered, since R218 encrypts backups to keep them private.

**Fixed after review:** not called an "export", which the Glossary keeps for an encrypted manual backup; check-ins taken out.

### P10 · How full a day is (Sunsama, Structured) — tested

Two measures were on the table:
- **By count** (Equipoise's capacity design, ADR 02, not built): 1, 3 or 5 tasks from today's check-in, at most one on a lower-than-usual day.
- **By minutes**: each item's length (its usual length, R107, which needs 3 timed spans, or `duration_min`), against the time left in the day.

Real days, and which measure judges them right:

| Day | By count | By minutes |
|---|---|---|
| 1. Twelve 5-minute errands (post a letter, reply to the plumber) on an ordinary day | wrong: full at the 4th of 12, though they take an hour | right, if the lengths are known |
| 2. One 4-hour report and two small tasks, 3 free hours | wrong: 3 tasks, "fits" | right |
| 3. A low check-in, 6 free hours, four 30-minute tasks | right: one task, which is the design's point | wrong: "fits" |
| 4. Tasks never timed, the usual case (R107 needs 3 timed spans) | works | blind: unknown lengths count as nothing, so it says "fits" |
| 5. A 2-hour appointment and 3 tasks | wrong: events are not counted (ADR 02's case `equipoise-capacity-ignores-events`) | right, if events take time out of the day |
| 6. No check-in today | no N to use (the design is silent) | works |
| 7. Twelve short daily habits and 3 tasks | counts tasks only: fine | adds the habits' `duration_min`, which may say "full" on an ordinary day |

**Result:** neither holds alone. Count protects a low day (3), which is what Factotum is for, and works without timings (4); minutes catches size (1, 2) and appointments (5) only where lengths are known, which for most tasks they are not.

**Recommended:** count, weighted where size is known: a task counts 1, or 2 when its known length is over an hour and 3 over three hours; an event counts by its length the same way; an ordinary day without a check-in uses 3; habits are left out. This keeps day 3 and 4 right, fixes days 2 and 5, and leaves day 1 wrong only until the errands have been timed. It says "full", never blocks, and stays on Today's own zones (decision 15).

**Also found:** decision 15 already rules the morning plan as an opt-in Edit home element, off by default, so no separate planning moment is proposed; the capacity-scaled day itself is still marked pending in `docs/screens/purpose-map.md`, and Equipoise's spec rules out a timeline planner (ADR 02).

**Owner decides:** count, minutes, or the weighted count; whether the capacity-scaled day is in v1 at all.

### P11 · Canvas saved as JSON Canvas (Obsidian)

**Proposed rule:** A canvas (R172) can be saved as a `.canvas` file in the open JSON Canvas format: text cards, page cards as file links, frames as groups, lines as edges, with position, width and colour; heights are measured from the text. Mind-map parents, folds, layouts and stacking, which the format lacks, are left out, and the app says so.

**Owner decides:** wanted or not.

### P12 · Backlinks (Obsidian)

**Proposed rule:** A page lists every page linked to it by R178's links, which are undirected, and every page whose blocks refer to it (the references R182 already copies with a template).

**Owner decides:** wanted or not (a screen tier).

### P13 · The journal day's record (Logseq)

**Proposed rule:** A journal day (R177) shows, folded at its foot, what was done, skipped and Logged that personal day, read from the completion log and the Logs, never written into the page.

**Dropped after review:** an item–page link, which would be a second way to tie items to pages beside labels (R110, R158) and a second link kind beside R178.

**Already noted:** the owner listed a day's list as "a collapsed line at the foot of Journal (tbd)" (T3); this is that line.

### P14 · A weekly walk-through (Mindwtr) — agreed: sought

**Proposed rule:** A weekly walk-through, reached from Review, steps through items without a date, items still open from earlier days, and next week's planner (R90), each step skippable; it arrives on a set day only if the person switches that on.

**Fixed after review:** not "the weekly review", which the owner defined as Review's one screen of graphs (T3c.1); no "labelled waiting" step (R111). Tendril's Review triage queue (kept by R01) is the nearest source behaviour, so this may be that queue on a weekly turn.

**Owner decides:** the steps.

### P16 · Inbox, Waiting for, Someday (Mindwtr)

**Found in review:** an item carries at most one label (R111), so none of these can be a label without taking the item's only one.

**Proposed rule, if wanted:** the Inbox is a view of items captured without a date or a label. Someday and Waiting for each need a mark of their own (a value in the item's status group), since neither a date nor the one label can hold them.

**Owner decides:** wanted or not.

### P17 · Ordering by urgency and importance (do-the-thing)

**Found in review:** Today shows tasks past their date in their own zone, "still open from earlier days, folded and neutral" (decision 15), so a past task rising in the day's order clashes with it.

**Proposed rule, if wanted:** within each of Today's zones, tasks with an `importance` (R48) come first, highest first, then by time.

**Owner decides:** wanted or not.

### P19 · Calendar files (.ics) (jtxBoard)

**Proposed rule:** RRULE and RULE_SET items (R62) can be saved as an `.ics` file, with their single-occurrence edits as exceptions; items with DAY, WEEK or FROM edits (R72), random kinds, PLANNED or ROLLING are left out, and the app says which.

**Fixed after review:** dates "over the next 90 days" for the other kinds are undefined for ROLLING (they wait on Logs) and false for PLANNED "n a day" (fake times); R65's DTSTART differs from RFC 5545 and is written as its first real occurrence.

**Owner decides:** wanted or not.

### P21 · Saying when automatic backups stop (Payanam)

**Found in review:** R118 and R218 already keep a wrong passphrase out, and the app never makes one itself.

**Proposed rule:** When automatic backups stop because this device's passphrase reads as no secret, the app says so at the next start, until the passphrase is entered again.

### P22 · Audio in pages, a PDF of a page (OpenJot)

**Proposed rule:** A block can hold a recording, stored, travelling and collected as pictures are (R168 to R171), carried by a backup (R217). A page can be saved as a PDF.

**Found in review:** R168 names blobs `.jpg` or `.png` and R169's insert is picture-only, so both widen; recording needs the microphone permission, a new one beside R208's, where R220 took photos through the camera app to avoid one.

**Owner decides:** wanted or not, and whether v1.

## The licence

### P23 · If Factotum is ever distributed — agreed

**Change to R09:** "Factotum is for personal use and not distributed; if it ever is, it is licensed GPL-3.0, once this rule's signing and R207's permission are settled again." Its debug-key signing (R09) and `USE_EXACT_ALARM` (R207) rely on not being distributed, and decision 15 accepted that anyone could sign an update only for that reason.

**Borrowing code (owner, 2026-12-05):** where copying would limit Factotum, it is rebuilt. Otherwise:
- MIT (Perfice) and Apache-2.0 (OpenJot) code may be adapted, keeping its notice.
- GPL-3.0 code (visual-routines, jtxBoard, do-the-thing, Loop) may be adapted, keeping its notice.
- AGPL-3.0 code (Mindwtr, Payanam) is rebuilt: combined, that part keeps the AGPL's terms.

R17 covers only llama.cpp, so adapted code widens R17 and the About screen's notices. R16's review passes apply to it as to any import.

## A gap found on the way

T2 set the Snooze length "in the reminder" (`decisions/18-screens-t2.md`), but R53 lists no snooze-length field, and the heads-up uses 10 minutes (R60). R226 now holds it, per reminder.
