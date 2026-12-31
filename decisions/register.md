# Decision register

The contests are taken in dependency order. There is one row per contest.

| # | Contest | Status | Pick | Cases | ADR |
|---|---|---|---|---|---|
| 01 | Sync identity and conflict | decided | hybrid+ | 10 | [01-sync.md](01-sync.md) |
| 02 | Task: Entry kind or own table | decided | shared (Item / TrackerReading) | 9 | [02-task.md](02-task.md) |
| 03 | Reminder location | decided | item-kind; timeline toggle (off); snooze syncs | 11 | [03-reminder.md](03-reminder.md) |
| 04 | Recurrence encoding | decided | rrule+ext; missed: ALARM rings via setAlarmClock, NOTIFICATION fires once late | 11 | [04-recurrence.md](04-recurrence.md) |
| 05 | Check-in | decided | own-axis (mood separate); no numbers on screen | 7 | [05-checkin.md](05-checkin.md) |
| 06 | Habit | decided | item+tracker; the verb is "Log" | 8 | [06-habit.md](06-habit.md) |
| 07 | Timed interval (map: duplicated; verification: contested) | decided | activity-item; several timers at once; a span counts for its start day | 9 | [07-timelog.md](07-timelog.md) |
| 08 | Tagging (map: duplicated; verification: contested) | decided | one-vocab; the word is "Label" | 10 | [08-tagging.md](08-tagging.md) |
| 09 | Settings store (map: duplicated; verification: contested) | decided | scoped-live (owner, against the recommendation) | 9 | [09-settings.md](09-settings.md) |
| 10 | Full-text search (map: duplicated; verification: contested) | decided | chronicle-all (one FTS4 index, unicode61, triggers) | 7 | [10-search.md](10-search.md) |
| 11 | Occurrence edits (sole-owner probe) | decided | edit-log+move; a clash on one occurrence asks; ADR 02 and 04 amended | 10 | [11-occurrence-edits.md](11-occurrence-edits.md) |
| 12 | Page merge granularity (sole-owner probe) | decided | per-row+revive; same-paragraph clash: later wins, with a notice | 8 | [12-page-merge.md](12-page-merge.md) |
| 13 | Sync folder layout (SPEC §10.9) | decided | device-log+copies: per-device 16 KiB log segments, snapshot every 64, conflict copies merged | 4 | [13-folder.md](13-folder.md) |
| 14 | The sole-owner modules (R195) | decided | formulas and rollups, checklists and saved charts, regulation, rows as tasks, images; each moves across, with the changes the file lists | - | [14-sole-owner-modules.md](14-sole-owner-modules.md) |
| 15 | Screens, navigation and wording (SPEC §10.1) | T0 answered; navigation decided (R191); the Hub's groups and icons (R209) and the palette, type, shapes and density (R192) decided 2026-12-26 (decision 20) | tiers T0-T6; one register per screen cluster; System/Light/Dark + OLED; settings in two sections | 1 | [15-screens.md](15-screens.md) |
| 16 | Databases in pages (SPEC §3.12) | decided: O6 | front O1 < O2 inline < O3 linked views < O5 hybrid query < O6 views over items; O4 query-only dominated; control fails as required | 17 | [16-databases.md](16-databases.md) |
| 17 | Screens T1: shared parts | approved in full (2026-10-10) | header and bar A′; item rows D; capture sheet v4; Hub sheet A0; one When sentence; labels as dots; toasts with Undo, held confirms; one-sentence empty states | - | [17-screens-t1.md](17-screens-t1.md) |
| 18 | Screens T2: items, calendar and alarms | approved in full (2026-10-13) | the alarm full screen, slide to dismiss; an item's page (in place; since 2026-12-26 a bottom sheet, R261, decision 20); Reminders by day; Calendar's week, month, 3 days and day | - | [18-screens-t2.md](18-screens-t2.md) |
| 19 | Screens T3: daily basics, measuring, looking back | T3a approved; T3b approved in part; T3c (Review) being scored | Habits as if-then cues with routines; trackers and activities as one Measuring list; the Paced timer sheet | - | [19-screens-t3.md](19-screens-t3.md) |
| 20 | The look: palette, type, spacing, icons, and how an item opens | approved (2026-12-25 and 2026-12-26) | the October greys; Standard and Compact spacing and three typefaces, per device; one new icon set; six Hub cards by purpose; an item opens as a bottom sheet | - | [20-look.md](20-look.md) |
| 21 | The owner's answers to 42 rule questions | answered (2026-12-26) | each question with its answer and the rules it changed; 37 as recommended, 5 not | - | [21-rule-answers.md](21-rule-answers.md) |

Standing owner answers (2026-09-30):
- Fresh start.
- Folder sync with no server.
- Constraint 0.14 (no streaks or missed-day counts) applies to Habits only.

Standing owner answers (2026-10-01):
- Platforms: Android and Windows, as Tendril ships now from shared code.
- Every sole-owner module moves across; no single-app feature is dropped, except what the spec names since: streaks in Habits (R81), Archive (R29) and Tendril's Claude text verbs (R202).
