# Purpose map

Factotum's screens by purpose (owner, 2026-10-13): what each screen does, where it comes from (or that it is new), its tier and status, and what it overlaps with. It replaces grouping by source app, and it is what the Hub's groups are drawn from once it is settled. Rendered to purpose-map.md by tools/screens/purpose_map.py, which also checks that every screen in the navigation scoring (nav_score2.SCREENS) and every Hub entry (tier_t1.FEATURES) has a place here. A draft: it is refined as the tiers go.

Generated from `purpose-map.json` by `tools/screens/purpose_map.py`; edit the JSON, not this page.

## Purposes

| | Purpose | Its job | Screens |
|---|---|---|---|
| P1 | **Catch and find** | get something in, or get to anything, from anywhere | 5 |
| P2 | **What's next** | see and act on what is due: commitments, deadlines, reminders | 8 |
| P3 | **Daily basics** | the basic things that get a day done (make the bed, brush teeth, shower), as if-then cues, with no judgment; a clear reference on a low day | 3 |
| P4 | **Measuring** | record an amount (water, exercise, studying, knitting, time) and, if wanted, aim at one | 6 |
| P5 | **Looking back** | see how things went over time; a weekly review (owner, 2026-10-05) | 5 |
| P6 | **Noticing myself** | notice how I am, and what helps; event-driven (owner, 2026-10-05) | 6 |
| P7 | **Planning the week** | lay out the week: blocks, planned habits, outside calendars | 3 |
| P8 | **Writing and knowing** | write, keep and find what I know: pages, journal, databases, canvas, lists | 9 |
| P9 | **Looking after the app** | make the app work: settings, sync, trash, backup, lock, labels | 9 |

## P1 Catch and find

_get something in, or get to anything, from anywhere_

| Screen | Comes from | New in Factotum | Tier | Status | Overlaps |
|---|---|---|---|---|---|
| Capture line (one line, parsed chips) | Tendril QuickAddField (tokens); Chronicle QuickAdd card; Mnemo quick-add widget | the chips, corrected by a tap, and one line for every module | T1.3 | approved |  |
| Search and the quick switcher | Tendril (Ctrl+K) |  | T6 | pending |  |
| Hub sheet | **none** | Factotum's own navigation (decision 15); its groups follow this map (R209) | T1.4 | approved (its groups: R209's six cards) |  |
| Home-screen widgets (Android) | Chronicle; Mnemo; Equipoise (one-tap energy) |  | none yet | pending (owner: they move across) |  |
| Windows global quick-add | Tendril QuickAddWindow |  | none yet | pending (owner: it moves across) |  |

## P2 What's next

_see and act on what is due: commitments, deadlines, reminders_

| Screen | Comes from | New in Factotum | Tier | Status | Overlaps |
|---|---|---|---|---|---|
| Today | Tendril (calendar and tasks for today); Mnemo Home |  | T1 | approved; to revisit: trackers appear on Today, and the habits' energy filter (owner, 2026-10-13) | Reminders list, Calendar: Week (planner) · Month · 3 days, Capacity-scaled day (a shorter list on a low day) |
| Calendar: Week (planner) · Month · 3 days | Tendril Calendar | Week as a paper-planner grid of day cells | T2 | approved | Habit planner (confirm the week into time blocks) |
| Day screen (opened from a day) | Tendril day view |  | T2 | approved |  |
| An item's page (a bottom sheet, R261) | Tendril item editor; Mnemo Edit |  | T2 | approved |  |
| This occurrence only (move, skip, edit one) | Tendril (ADR 11) |  | none yet | pending |  |
| Reminders list | Mnemo Home; Chronicle Remind |  | T2 | approved | Today |
| The alarm ringing, and Skip from upcoming | Chronicle AlarmActivity; Mnemo |  | T2 | approved |  |
| Missed alarm and 'alarms were stopped' notices | Mnemo; Chronicle |  | none yet | pending (they arrive) |  |

## P3 Daily basics

_the basic things that get a day done (make the bed, brush teeth, shower), as if-then cues, with no judgment; a clear reference on a low day_

| Screen | Comes from | New in Factotum | Tier | Status | Overlaps |
|---|---|---|---|---|---|
| Habits: today's basics as if-then cues (yes/no only) | Tendril habits (the data: blocks, Log, rolling, pause); Equipoise (the no-shame rules G05/G06, the low-capacity path) | the owner's definition (2026-10-13): basic daily yes/no actions, a written cue per habit ordered by its block, an energy level (low/mid/high) with a filter on Habits and Today that resets each day, no history in the list | T3a | approved (T3a.1c, 2026-10-13): routines named; the New habit sheet T3a.2 | Routines (a named if-then holding ordered habits; routine checklists merged in), Capacity-scaled day (a shorter list on a low day) |
| Routines (a named if-then holding ordered habits; routine checklists merged in) | Chronicle checklists | the routine as a parent if-then with ordered steps and a 'what to expect' header (owner, 2026-10-13) | T3a | merged into routines; approved with the Habits list (2026-10-13) | Habits: today's basics as if-then cues (yes/no only) |
| Capacity-scaled day (a shorter list on a low day) | Equipoise G04 |  | T3a or T4 | pending; whether it moves across is to check in the SPEC | Today, Habits: today's basics as if-then cues (yes/no only) |

## P4 Measuring

_record an amount (water, exercise, studying, knitting, time) and, if wanted, aim at one_

| Screen | Comes from | New in Factotum | Tier | Status | Overlaps |
|---|---|---|---|---|---|
| Measuring (trackers and activities as one list; running strip, Recent, labels) _(Trackers and Activities and timers, one screen since T3b.1d (merged in the map 2026-10-16))_ | Chronicle Track; Chronicle activities and sessions; Tendril time logs |  | T3b | Measuring list approved with trackers (T3b.1d); the Paced timer sheet approved (T3b.4e, 2026-10-15): the When sentence and dial, breaks as 'N evenly', - / + beside every box, the chip remembers the whole run; while running it lives on the activity's page with a Today strip (pause, stop by holding, Undo), work resumes after a rest (T3b.4g, 2026-10-16); several running timers each have their card, a forgotten timer (past 3x its usual length) is asked about on Today when the app next opens, a session is edited from Edit beside Undo right after its stop (T3b.3, 2026-10-16); a goal's progress reads plain on its Measuring row under the name, before 'last' ('20 of 30 min/day'), set on the item's page, no Goals screen (T3b.5, 2026-10-16); on Today one collapsed Goals row at the bottom: pinned goals, then All (day, week, month), each row startable or loggable (T3b.5b, 2026-10-16); the goal line is a setting - '8k steps today' (default), '8k of 10k steps today', '8k steps today · 80%' - shown by default, hideable per item or for all (T3b.5c, 2026-10-16) | Goals, inside their tracker or activity |
| Log sheet (a number, a rating, yes or no, a choice) | Chronicle; Loop's picker (reference) |  | T3b | pending |  |
| A timer past its limit (keep, end at a time, end at the limit) | Factotum §3.7 (owner, 2026-10-02) | the question itself | T3b | pending (it arrives) |  |
| Editing a session | Chronicle |  | T3b | pending |  |
| Goals, inside their tracker or activity | Chronicle goals |  | T3b | pending | Measuring (trackers and activities as one list; running strip, Recent, labels) |
| A tracker's or activity's page (running view, sessions, goals, statistics and charts) _(A tracker's detail and charts (P5) is this page (merged 2026-10-16))_ | Chronicle Data; Chronicle activity detail |  | T3c | the running view approved (T3b.4g); goals on it (T3b.5, reopened); its statistics pending | Saved charts, Time totals |

## P5 Looking back

_see how things went over time; a weekly review (owner, 2026-10-05)_

| Screen | Comes from | New in Factotum | Tier | Status | Overlaps |
|---|---|---|---|---|---|
| Review (one screen: overlapping graphs over Today · Week · Month · 6 M · Year; replaces This week, Saved charts, Time totals and Review's day) | Tendril Review; Chronicle Charts; Tendril time logs |  | T3c | defined (T3c.1, owner 2026-10-18); long spans picked (T3c.2: the mean of logged days, a session over midnight on its start day); overlap and items next | Saved charts, Time totals, Stability trend (in words), Ledger and sensory history |
| Saved charts | Chronicle Charts |  | T3c | merged into Review (this_week), T3c.1 (owner, 2026-10-18) | A tracker's or activity's page (running view, sessions, goals, statistics and charts), Time totals |
| Time totals | Tendril time logs; Chronicle |  | T3c | merged into Review (this_week), T3c.1 (owner, 2026-10-18) | Saved charts |
| Stability trend (in words) | Equipoise |  | T3c or T4 | pending | Review (one screen: overlapping graphs over Today · Week · Month · 6 M · Year; replaces This week, Saved charts, Time totals and Review's day) |
| Ledger and sensory history | Equipoise |  | T3c or T4 | pending | Review (one screen: overlapping graphs over Today · Week · Month · 6 M · Year; replaces This week, Saved charts, Time totals and Review's day) |

## P6 Noticing myself

_notice how I am, and what helps; event-driven (owner, 2026-10-05)_

| Screen | Comes from | New in Factotum | Tier | Status | Overlaps |
|---|---|---|---|---|---|
| Check-in | Equipoise (the grid); Tendril check-ins |  | T4 | pending |  |
| Regulate sheet, and the outcome at the next open | Equipoise |  | T4 | pending (it arrives from the check-in) |  |
| Ledger (three masking scales, once a day) | Equipoise |  | T4 | pending | Journal (one page a day) |
| Sensory log | Equipoise |  | T4 | pending | Journal (one page a day) |
| Burnout notice (a triggered state) | Equipoise |  | T4 | pending (it arrives) |  |
| Onboarding question (what helps when low) | Equipoise |  | T6 | pending (once) |  |

## P7 Planning the week

_lay out the week: blocks, planned habits, outside calendars_

| Screen | Comes from | New in Factotum | Tier | Status | Overlaps |
|---|---|---|---|---|---|
| Habit planner (confirm the week into time blocks) | Tendril PlanView |  | none yet | dropped for habits (owner, 2026-10-13); its structure kept for a possible other use | Calendar: Week (planner) · Month · 3 days |
| Time blocks (setup) | Tendril |  | T6 | pending |  |
| Outside calendars (links, on this device) | Tendril |  | T6 | pending |  |

## P8 Writing and knowing

_write, keep and find what I know: pages, journal, databases, canvas, lists_

| Screen | Comes from | New in Factotum | Tier | Status | Overlaps |
|---|---|---|---|---|---|
| Journal (one page a day) | Tendril Journal |  | T5 | pending | Ledger (three masking scales, once a day), Sensory log |
| Page tree | Tendril Pages |  | T5 | pending |  |
| A page (blocks, images, labels) | Tendril Pages |  | T5 | pending |  |
| Databases in pages (table, board, timeline views) | **none** | decision 16 (O6): inline databases with views, to improve on Notion; the source apps had plain pages only | T5 | pending |  |
| Canvas and mind map | Tendril Canvas |  | T5 | pending |  |
| Templates | Tendril |  | T5 | pending |  |
| Road Map (links between pages) | Tendril Road Map |  | T5 | pending |  |
| Page History (revisions, what a sync replaced) | Factotum §3.12 | the sync-replaced notice and its History | T5 | pending |  |
| One-off lists (packing, shopping) | Chronicle checklists |  | T5 | pending (owner: they stay lists; where they live is open) |  |

## P9 Looking after the app

_make the app work: settings, sync, trash, backup, lock, labels_

| Screen | Comes from | New in Factotum | Tier | Status | Overlaps |
|---|---|---|---|---|---|
| Settings ('On every device', 'On this device') | all four apps | the two sections (decision 15) | T6 | pending |  |
| Sync folder and its status | **none** | ADR 13's folder layout | T6 | pending |  |
| The sync clash question | **none** | ADR 01/11 | T1 (dialog) | approved as a dialog form |  |
| Trash (Delete, Restore, Delete forever for every kind) | **none** | one vocabulary for every kind (2026-10-09) | T6 | pending |  |
| Backup | Factotum §3.9 |  | T6 | pending |  |
| App lock | Chronicle (PIN) |  | T6 | pending |  |
| Labels (one vocabulary, any element) | Tendril areas; Chronicle categories | merged into one global vocabulary (2026-10-10) | T1.7 (chips), T6 (manager) | chips approved; manager pending |  |
| About (llama.cpp's MIT notice) | all four apps |  | T6 | pending |  |
| On-device language model | Equipoise (llama.cpp, no screen there) | no app gave it a screen; where it sits is open | none yet | pending (owner: it moves across) |  |

## Screens with no parent app

- **Hub sheet** (P1): Factotum's own navigation (decision 15); its groups follow this map (R209)
- **Databases in pages (table, board, timeline views)** (P8): decision 16 (O6): inline databases with views, to improve on Notion; the source apps had plain pages only
- **Sync folder and its status** (P9): ADR 13's folder layout
- **The sync clash question** (P9): ADR 01/11
- **Trash (Delete, Restore, Delete forever for every kind)** (P9): one vocabulary for every kind (2026-10-09)

## Screens whose purposes overlap

| | Strength | Screens | Why |
|---|---|---|---|
| O3 | strong | Review (one screen: overlapping graphs over Today · Week · Month · 6 M · Year; replaces This week, Saved charts, Time totals and Review's day), Saved charts, A tracker's or activity's page (running view, sessions, goals, statistics and charts), Time totals, Stability trend (in words), Ledger and sensory history | see how things went over time; time totals is a chart of activities, tracker detail a chart of one tracker |
| O4 | medium | Calendar: Week (planner) · Month · 3 days, Habit planner (confirm the week into time blocks), Time blocks (setup) | lay out the week; two things are now called a planner |
| O5 | medium | Check-in, Ledger (three masking scales, once a day), Sensory log, Journal (one page a day) | note how I am; the journal is free writing, the rest structured and quick |

### Wrapped

Resolved overlaps, kept to re-consult if something relevant arises.

| | Screens | Why | Wrapped |
|---|---|---|---|
| O1 | Habits: today's basics as if-then cues (yes/no only), Routines (a named if-then holding ordered habits; routine checklists merged in), Capacity-scaled day (a shorter list on a low day) | the basic things to get through today, with no judgment: a routine checklist is the owner's definition of habits; Equipoise's no-shame rules are the rules set for Habits | 2026-10-13: routines of habits replace routine checklists |
| O2 | Measuring (trackers and activities as one list; running strip, Recent, labels), Goals, inside their tracker or activity | record an amount and aim at one: a timer is a way to enter a time amount; a goal always belongs to one tracker or one activity | 2026-10-14 (T3b.1d): trackers and activities are one Measuring screen; goals' place reopened in the T3b.5 workshop and followed in the what-where table |
| O6 | Today, Reminders list, Calendar: Week (planner) · Month · 3 days | what is next; Reminders keeps managing repeating reminders as its own job | settled: Reminders keeps managing repeating reminders as its own job |

## What, and where (owner, 2026-10-16)

Each thing a person reads or does has one home; Today may show any of it (a master board of what is relevant, owner 2026-10-16), and that is not counted as redundancy; any other place is a repeat, listed until it is scored.

| What | Home | On Today (not counted) | Repeats | Elsewhere | Scored |
|---|---|---|---|---|---|
| Start or log an item (▶, + usual, chips) | Measuring | the Goals row's rows (T3b.5b) | the item's page (approved (T3b.4g)) | capture line (T1.3); widgets (pending) | **to score** |
| A running timer (pause, stop) | the item's page | the running strip (T3b.4g) | Measuring (Measuring's running strip (T3b.1d)) | Android's notification | **to score** |
| Today's amount, and when last | Measuring | — | the item's page (approved); Journal (one page a day) (the day's list under a collapsed line (tbd, T3c.1)) | — | **to score** |
| Goal progress | **undecided (T3b.5 workshop)** | the Goals row (T3b.5b) | Measuring (the row's goal line (T3b.5c)); the item's page (the page (T3b.5)); Review (Review's graphs (stage 3)) | — | **to score** |
| Setting a goal | the item's page | — | — | — | T3b.5 (reopened) |
| Sessions and their edits | the item's page | Edit beside Undo after a stop (T3b.3) | Journal (one page a day) (the day's list under a collapsed line (tbd, T3c.1)) | — | **to score** |
| Totals and charts over time | Review | — | the item's page (its graph and statistics, one item (T3b.7f)) | — | T3c.1 (Review defined), T3c.2 (long spans) |
| Shortcut lists of items | **undecided** | pinned goals (T3b.5b) | Measuring (Recent (T3b.1d)); Hub (Pinned and recent (T1.4)) | one pin for all (owner, 2026-10-16) | **to score** |

_11 repeats outside Today, in 7 things; 2 things with no home decided._

## The owner's answers

- 2026-10-13: re-cut T3 and T4 by purpose (T3a Daily basics, T3b Measuring, T3c Looking back); it is refined as we go.
- 2026-10-13: Checklists split: routine checklists join Daily basics, one-off lists stay lists.
- 2026-10-13: the purpose map, once settled, decides how the Hub's elements are grouped.
- 2026-10-13: habits are yes/no only; trackers appear on Today; the if-then cue is the block (order) and a written cue (wording); a habit has an energy level, and Habits and Today get a filter for what can be handled now, reset each day.
- 2026-10-13: the habit Planner is dropped; its empty structure may be repurposed later for something other than habits. Habits repeat daily or on chosen weekdays; a habit's reminder is off by default, at its block's start or a set time.
- 2026-10-13: a habit is added as an open if-then sentence; a routine (named by the user) carries the if and the time and holds ordered habits; routine checklists merge into routines; the energy filter hides steps above the level; the routine header's preview is scored.
- 2026-10-16: "all these screens are redundant if all added singularly": overlaps are scored, with redundancy an axis; shortcuts on Today are not redundancy (Today is a master board); resolved overlaps are marked wrapped; the map gains a what-where table and merges duplicate entries (Trackers + Activities; a tracker's detail into its page).

_54 screens; 5 with no parent app; 10 approved._
