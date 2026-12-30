# Factotum spec

Scope: the merged data model, sync and behaviour rules of Factotum, the one app that replaces Tendril, Chronicle, Mnemo and Equipoise. Screens are settled with the owner (R187). Section 17 holds what they share, and what a screen does with its data is in that data's section: capture is R247, Today R248 and R260, an item's page R249, R250, R256, R258 and R259, the Reminders list R257, Habits R251, the label screens R252 and R254, the Trash R253.

History: `Factotum SPEC-history.md`, one line per change. It is never a source of current rules.

Kinds: O owner rule · D decided · I inherited · A assumed · Q open.

Standing answers: R05, R06, R07, R08, R09, R20, R81, R198 and R199 hold the owner's standing answers, and every other rule is filtered through them.

Evidence lives in `decisions/`: one ADR per decision, with the verified `file:line` facts, the scored options, the behaviour cases and the harness that measured them (`decisions/register.md` is the index). A rule states its decision once and cites its ADR; it never restates the evidence. Its Evidence is one or two lines: who decided, where it is in the code and which test shows it (owner, 2026-12-26); a longer one is shortened when its rule next changes.

## Rule index

| ID | Name | Section |
|---|---|---|
| D-R01 | Source behaviour survives | 1. Purpose and jobs |
| D-R02 | One home per concept | 1. Purpose and jobs |
| D-R03 | Source defects fixed | 1. Purpose and jobs |
| D-R04 | Jobs and how often | 1. Purpose and jobs |
| D-R05 | Platforms | 2. Scope, platform and build |
| D-R06 | Every sole-owner module moves across | 2. Scope, platform and build |
| D-R07 | Visible choices are the owner's | 2. Scope, platform and build |
| D-R08 | App id and packages | 2. Scope, platform and build |
| O-R09 | Personal use, one signing key | 2. Scope, platform and build |
| I-R10 | Source apps | 2. Scope, platform and build |
| D-R11 | Modules split by layer | 2. Scope, platform and build |
| D-R12 | One write path | 2. Scope, platform and build |
| D-R13 | Corruption guard | 2. Scope, platform and build |
| D-R14 | Committed schema files | 2. Scope, platform and build |
| D-R15 | Upgrades drop the app's triggers first | 2. Scope, platform and build |
| D-R16 | Imports are hybrid and reviewed | 2. Scope, platform and build |
| D-R17 | Licensing | 2. Scope, platform and build |
| D-R204 | Where each device keeps its files | 2. Scope, platform and build |
| D-R205 | The Windows app before the screens | 2. Scope, platform and build |
| D-R212 | Where Android keeps pictures | 2. Scope, platform and build |
| D-R214 | Android's own backup is off | 2. Scope, platform and build |
| D-R18 | Synced tables | 3. Data model |
| D-R19 | Local stores, never synced | 3. Data model |
| D-R20 | Folder sync for one person | 4. Sync |
| D-R21 | Identity and stamps | 4. Sync |
| D-R22 | Group values | 4. Sync |
| D-R23 | When a person is asked | 4. Sync |
| D-R24 | Answers settle the clash everywhere | 4. Sync |
| D-R260 | A clash on Today | 4. Sync |
| D-R25 | The clock never goes back | 4. Sync |
| D-R26 | Old versions do not move the base | 4. Sync |
| O-R27 | A permanent purge registry | 4. Sync |
| D-R28 | A purge undone by a later edit | 4. Sync |
| D-R29 | One deletion vocabulary | 4. Sync |
| D-R30 | What Delete and Restore take | 4. Sync |
| D-R31 | Delete forever | 4. Sync |
| D-R253 | The Trash | 4. Sync |
| D-R32 | The device id | 4. Sync |
| D-R33 | The composition root | 4. Sync |
| D-R34 | Recovery re-reads its own files | 4. Sync |
| D-R35 | Device logs in the folder | 4. Sync |
| D-R36 | Folder requirements | 4. Sync |
| D-R37 | Conflict copies | 4. Sync |
| D-R38 | A local outbox decides what to export | 4. Sync |
| D-R39 | Imports in chunks | 4. Sync |
| D-R40 | Read positions | 4. Sync |
| D-R41 | Lines this version cannot read | 4. Sync |
| D-R42 | A row whose parent has not arrived waits | 4. Sync |
| D-R43 | A deleted row takes its merge state | 4. Sync |
| D-R44 | Tables reach the importer through RowTable | 4. Sync |
| D-R45 | Folder implementations | 4. Sync |
| D-R46 | One item table | 5. Items |
| D-R47 | Names in code | 5. Items |
| D-R48 | Item field groups | 5. Items |
| D-R49 | Kind rules are triggers | 5. Items |
| D-R50 | The completion log | 5. Items |
| D-R51 | Subtasks go with their parent | 5. Items |
| O-R263 | A bundle of tasks | 5. Items |
| D-R52 | The capacity query | 5. Items |
| O-R227 | Someday and Waiting for | 5. Items |
| O-R228 | The weekly walk-through | 5. Items |
| O-R229 | How full a day is | 5. Items |
| O-R231 | Importance within Today's zones | 5. Items |
| D-R247 | The capture line | 5. Items |
| D-R248 | Today in M1 | 5. Items |
| D-R53 | Reminders on any item | 6. Reminders |
| D-R54 | Reminder field groups | 6. Reminders |
| D-R55 | Standalone reminders on the day view | 6. Reminders |
| D-R56 | Fire time | 6. Reminders |
| D-R57 | Snooze syncs | 6. Reminders |
| D-R58 | A reminder needs a start date | 6. Reminders |
| D-R59 | A standalone reminder's last reminder | 6. Reminders |
| D-R60 | Alarms and missed occurrences | 6. Reminders |
| D-R262 | How long an alarm sounds | 6. Reminders |
| D-R61 | A force-stopped app says so | 6. Reminders |
| D-R206 | How a force-stop is told | 6. Reminders |
| D-R207 | The exact-alarm permission | 6. Reminders |
| D-R208 | Notification and full-screen permissions | 6. Reminders |
| D-R220 | A picture on a reminded item | 6. Reminders |
| O-R225 | The upcoming notification | 6. Reminders |
| O-R226 | A reminder's snooze length | 6. Reminders |
| D-R250 | The Reminder field | 6. Reminders |
| D-R256 | Delete on an item's page | 6. Reminders |
| D-R257 | The Reminders list | 6. Reminders |
| D-R258 | An item's title and label on its page | 6. Reminders |
| D-R259 | An item's notes | 6. Reminders |
| D-R62 | Recurrence kinds | 7. Recurrence |
| D-R63 | Random forms | 7. Recurrence |
| D-R64 | Seeded random draws | 7. Recurrence |
| D-R65 | DTSTART and set times | 7. Recurrence |
| D-R66 | Times are floating | 7. Recurrence |
| D-R67 | The expander | 7. Recurrence |
| D-R68 | Cron is input only | 7. Recurrence |
| D-R69 | One recurrence engine | 7. Recurrence |
| D-R70 | Reminders on a repeating item | 7. Recurrence |
| O-R240 | Calendar files | 7. Recurrence |
| D-R264 | Outside calendars | 7. Recurrence |
| D-R249 | The When sentence | 7. Recurrence |
| D-R71 | The occurrence-edit log | 8. Occurrence edits |
| D-R72 | What each scope reaches | 8. Occurrence edits |
| D-R73 | A clash on one occurrence asks | 8. Occurrence edits |
| D-R74 | Answers are edits | 8. Occurrence edits |
| D-R75 | Series edits | 8. Occurrence edits |
| D-R76 | Habit fields in an edit | 8. Occurrence edits |
| D-R77 | Edits reach reminders | 8. Occurrence edits |
| D-R78 | Every edit is kept | 8. Occurrence edits |
| D-R79 | Trackers move across as they are | 9. Habits and trackers |
| D-R203 | A choice tracker's choices | 9. Habits and trackers |
| D-R80 | A habit is an item over a tracker | 9. Habits and trackers |
| D-R81 | No streaks in Habits | 9. Habits and trackers |
| D-R82 | Presence | 9. Habits and trackers |
| D-R83 | Habit types and Logs | 9. Habits and trackers |
| D-R84 | Deleting a tracker | 9. Habits and trackers |
| D-R85 | Habit columns | 9. Habits and trackers |
| D-R86 | Pause | 9. Habits and trackers |
| D-R87 | Rolling habits | 9. Habits and trackers |
| D-R88 | Logged occurrences are quiet | 9. Habits and trackers |
| D-R89 | Time blocks | 9. Habits and trackers |
| D-R90 | The week planner | 9. Habits and trackers |
| D-R91 | A confirmed week | 9. Habits and trackers |
| D-R92 | PLANNED habits | 9. Habits and trackers |
| D-R93 | Placing an occurrence | 9. Habits and trackers |
| D-R94 | Timed and whole-day occurrences | 9. Habits and trackers |
| D-R95 | An occurrence's block and order | 9. Habits and trackers |
| D-R96 | Reminders on an "n a day" habit | 9. Habits and trackers |
| O-R221 | A habit's if, and routines | 9. Habits and trackers |
| O-R222 | A habit's energy | 9. Habits and trackers |
| O-R223 | The energy filter | 9. Habits and trackers |
| O-R224 | A habit's several "at" times | 9. Habits and trackers |
| O-R232 | The routine runner | 9. Habits and trackers |
| O-R242 | A routine asks before it would lose a step | 9. Habits and trackers |
| D-R251 | The Habits screen and the New habit sheet | 9. Habits and trackers |
| O-R243 | Routines never share time | 9. Habits and trackers |
| O-R244 | A step's timing | 9. Habits and trackers |
| D-R245 | A routine's reminder | 9. Habits and trackers |
| D-R246 | Steps outside their routine | 9. Habits and trackers |
| D-R97 | Activities | 10. Time |
| D-R98 | One span table, several timers | 10. Time |
| D-R99 | Span field groups | 10. Time |
| D-R100 | A span's end is checked where it is written | 10. Time |
| D-R101 | Day totals | 10. Time |
| D-R102 | Time is an activity's: spans and amounts | 10. Time |
| D-R103 | Goals on tracked time | 10. Time |
| D-R104 | Deleting an activity | 10. Time |
| D-R105 | What ends a running timer | 10. Time |
| D-R106 | A timer past its limit asks | 10. Time |
| D-R107 | An item's usual length | 10. Time |
| D-R108 | The limit before 3 spans | 10. Time |
| D-R109 | One label vocabulary | 11. Labels |
| D-R110 | Labels are global | 11. Labels |
| D-R111 | How many labels each element carries | 11. Labels |
| D-R112 | Label names are unique | 11. Labels |
| D-R113 | Same-name labels merge | 11. Labels |
| D-R114 | Label field groups | 11. Labels |
| D-R115 | No foreign key on a label | 11. Labels |
| D-R116 | A label in the Trash | 11. Labels |
| D-R117 | What a label counts | 11. Labels |
| D-R252 | The guided label colours | 11. Labels |
| D-R254 | Settings › Labels and a label's page | 11. Labels |
| D-R118 | Settings by scope | 12. Settings |
| D-R119 | A typed registry | 12. Settings |
| D-R120 | Setting keys | 12. Settings |
| D-R121 | Where each scope lives | 12. Settings |
| D-R122 | Repositories read settings on every call | 12. Settings |
| D-R123 | The settings part of a backup | 12. Settings |
| D-R124 | One search index | 13. Search |
| D-R125 | What search indexes | 13. Search |
| D-R126 | Kept current by triggers | 13. Search |
| D-R127 | What a search shows | 13. Search |
| D-R128 | Queries | 13. Search |
| D-R129 | One check-in table, mood on its own axis | 14. Check-in and regulation |
| D-R130 | No numbers on the check-in screen | 14. Check-in and regulation |
| D-R131 | A check-in about a past day | 14. Check-in and regulation |
| D-R132 | Check-in field groups | 14. Check-in and regulation |
| D-R133 | Check-in scales | 14. Check-in and regulation |
| D-R134 | Check-in engines | 14. Check-in and regulation |
| D-R135 | The direction engine | 14. Check-in and regulation |
| D-R136 | Outcome at the next open | 14. Check-in and regulation |
| D-R137 | The masking ledger | 14. Check-in and regulation |
| D-R138 | Sensory logs | 14. Check-in and regulation |
| D-R139 | The burnout index | 14. Check-in and regulation |
| O-R230 | An offer after a low check-in | 14. Check-in and regulation |
| O-R237 | Patterns | 14. Check-in and regulation |
| D-R140 | Page parts are rows | 15. Pages |
| D-R141 | Page and block field groups | 15. Pages |
| D-R142 | Block order | 15. Pages |
| O-R143 | Later text wins, earlier is kept | 15. Pages |
| D-R144 | The replaced-by-a-sync notice | 15. Pages |
| O-R145 | Revive | 15. Pages |
| D-R146 | The app's own writes are marked | 15. Pages |
| D-R147 | Trash, restore and delete forever for pages | 15. Pages |
| D-R148 | What a merge can leave | 15. Pages |
| D-R149 | Page History | 15. Pages |
| D-R150 | Database tables | 15. Pages |
| D-R151 | Cell values and type changes | 15. Pages |
| D-R152 | A cell is kept when replaced | 15. Pages |
| D-R153 | A property in the Trash | 15. Pages |
| D-R154 | Select options | 15. Pages |
| D-R155 | Renames take the later name | 15. Pages |
| D-R156 | A database's rows | 15. Pages |
| D-R157 | Views | 15. Pages |
| D-R158 | Databases in pages | 15. Pages |
| D-R159 | Formulas and rollups | 15. Pages |
| D-R160 | A formula is checked when written | 15. Pages |
| D-R161 | Where formulas differ from Tendril | 15. Pages |
| D-R162 | Database rows as tasks | 15. Pages |
| D-R163 | A row task's life is its page's | 15. Pages |
| D-R164 | Row-task clashes | 15. Pages |
| D-R165 | Bound columns read the task | 15. Pages |
| D-R166 | Repeating rows and intervals | 15. Pages |
| D-R167 | Rows changed | 15. Pages |
| D-R168 | Pictures in pages | 15. Pages |
| D-R169 | Inserting a picture | 15. Pages |
| D-R170 | Pictures through the folder | 15. Pages |
| D-R171 | Collecting pictures | 15. Pages |
| D-R172 | Canvas tables | 15. Pages |
| D-R173 | Moving cards | 15. Pages |
| D-R174 | Deleting a card | 15. Pages |
| D-R175 | Page cards | 15. Pages |
| D-R176 | Canvas History | 15. Pages |
| D-R177 | The journal | 15. Pages |
| D-R178 | Road Map links | 15. Pages |
| D-R179 | Database relations | 15. Pages |
| D-R180 | Blocked-by | 15. Pages |
| D-R181 | Templates | 15. Pages |
| D-R182 | Copying a template | 15. Pages |
| O-R233 | The journal day's record | 15. Pages |
| O-R234 | Backlinks | 15. Pages |
| O-R239 | A canvas saved as JSON Canvas | 15. Pages |
| O-R241 | Recordings in pages, and a page as a PDF | 15. Pages |
| D-R183 | Checklists | 16. Checklists and charts |
| D-R184 | Deleting a checklist | 16. Checklists and charts |
| D-R185 | Checklist order and text | 16. Checklists and charts |
| D-R186 | Saved charts | 16. Checklists and charts |
| O-R236 | Saving readings and spans as CSV | 16. Checklists and charts |
| O-R238 | A goal over several sources | 16. Checklists and charts |
| D-R187 | Screens are settled tier by tier | 17. Screens |
| D-R188 | Dark mode | 17. Screens |
| D-R189 | Settings in two sections | 17. Screens |
| D-R190 | Fixed words | 17. Screens |
| D-R191 | Navigation | 17. Screens |
| D-R209 | The Hub's groups, its switch and the icons | 17. Screens |
| D-R255 | M1's Hub sheet and the screens behind the Settings glyph | 17. Screens |
| D-R192 | Palette, type, shapes and density | 17. Screens |
| D-R261 | An item opens as a sheet | 17. Screens |
| D-R193 | Build order | 18. Phasing and validation |
| D-R194 | Schema slices | 18. Phasing and validation |
| D-R195 | Sole-owner module order | 18. Phasing and validation |
| D-R196 | Triggers on the Android driver | 18. Phasing and validation |
| A-R197 | The search index on the phones | 18. Phasing and validation |
| D-R213 | The app's own backup | 19. Backup |
| D-R215 | The backup folder | 19. Backup |
| D-R216 | When a backup is made, and how many are kept | 19. Backup |
| D-R217 | What a backup carries | 19. Backup |
| D-R218 | Encrypting a backup | 19. Backup |
| D-R219 | Restoring a backup | 19. Backup |
| O-R235 | When automatic backups stop | 19. Backup |
| D-R198 | Importing data from the source apps | Out of scope |
| D-R199 | A sync server, accounts or cloud storage | Out of scope |
| D-R200 | Source mechanisms not carried over | Out of scope |
| D-R201 | Waking a powered-off phone | Out of scope |
| D-R202 | Tendril's Claude text verbs | Out of scope |

## Glossary

| Term | Meaning |
|---|---|
| Source app | One of the four apps Factotum replaces: Tendril, Chronicle, Mnemo, Equipoise (R10) |
| Owner app | A source app that owns a concept being merged, in an ADR's behaviour cases |
| Sole-owner module | A module only one source app has, moved across whole (R06) |
| Item | A row of the `item` table: a task, event, reminder, habit or activity (R46) |
| Kind | An item's `kind`: TASK, EVENT, REMINDER, HABIT or ACTIVITY |
| Occurrence | One date-time of a repeating item, from its rule and its edits |
| Stamp | The `(hlc, device)` pair that orders writes to one field group |
| HLC | Hybrid logical clock: wall time that never goes backwards on one device (R25) |
| ULID | An id that begins with its creation time; the primary key of a synced row, unless R18 gives it another id |
| Field group | Columns of a row written and merged together, under one stamp |
| Base stamp | The stamp of the other side's version a device last merged, per group |
| Peer | Another device of the same person, syncing through the same folder |
| Purge | Deleting a row for good; recorded in the purge registry (R27) |
| Trash | Where Delete puts an element until Restore or Delete forever (R29) |
| Revive | Bringing back a trashed page or part because a later edit touches it (R145) |
| Automatic write | A write the app makes itself, marked with `~` after its stamp's device where revive or a restore must tell it from a person's (R146) |
| Keep-loser group | A field group whose replaced version is kept in History, with a notice (R143) |
| Notice | The synced "replaced by a sync" notice, `page_notice` (R144) |
| Personal day | The day a moment belongs to under the person's day boundary (R120) |
| Tracker | A measured quantity, Chronicle's model (R79) |
| Reading | One value logged on a tracker, `TrackerReading` |
| Log | A reading made by marking a habit; the word on screen (R190) |
| Hub | The bar's centre destination: a sheet of every module's screens on cards (R191) |
| Item's page | What a tap on an item's row opens: a bottom sheet with its fields (R261) |
| Activity | An item of kind ACTIVITY that holds tracked time (R97) |
| Span | One timed interval on a task, habit or activity, a `time_span` row |
| Amount | Untimed time added to an activity on a picked day (R102) |
| Counted span | One of an item's last 10 spans by start that has ended, is not deleted and lasts at least a minute (R107) |
| Usual length | The median length of an item's counted spans, once it has 3 (R107) |
| Time block | A part of the day a habit can sit in, a `habit_block` row (R89) |
| Block | A part of a page: a paragraph, heading, image and so on, a `block` row |
| Doorway label | The label whose pages a database counts as rows (R156) |
| Check-in | A mood and energy record, a `check_in` row (R129) |
| Slice | One step of the data-layer build, named after the ADR it builds (R194) |
| Backup | A file the app writes to the backup folder by itself, once a day when something changed (R216, R217) |
| Manual export | A backup the person asks for from Settings, which the app never deletes (R216) |
| Backup restore | Bringing a backup's or manual export's rows into a device by merging them (R219), which R206 calls an import of one; not the Trash's Restore (R29) |
| Device log | A device's own segments and snapshots under `devices/<device-id>/` (R35) |
| Composition root | `com.hazia.factotum.data.Factotum`, which wires every repository and sync (R33) |
| M1 | The first usable phone app (owner, 2026-11-30, `docs/m1-phone-app.md`); its Material 3 look is provisional, until the October screens (T0 to T3) take its place (owner, 2026-12-25) |
| Tier (T0 to T6) | A group of screens settled together (`decisions/15-screens.md`): T0 the frame; T1 shared parts; T2 items, calendar and alarms; T3 habits, trackers, time, goals, charts and checklists; T4 check-in and regulation; T5 pages, databases, canvas, journal and templates; T6 search, settings, sync, lock, backup, onboarding and about |

## 1. Purpose and jobs

One app that does what Tendril, Chronicle, Mnemo and Equipoise do, over one data model and one sync folder, so the same idea is never stored twice. It is for one person, on their own phone and computer (R09).

### D-R01 · Source behaviour survives

**Rule:** Every owner app's verified behaviour survives in Factotum, unless a decision records its loss and the owner accepted it.

**Evidence:** Each ADR in `decisions/` lists its owners' behaviour cases and any accepted loss (ADR 05 and ADR 09 were picked against the recommendation, and record what was lost).

**Acceptance:** Every case R194 asks for passes as a test against the real implementation.

**Since:** 2026-12-26 · owner · Acceptance points at the cases R194 asks for, agreed

### D-R02 · One home per concept

**Rule:** Each concept has one home: one item table, one recurrence encoding, one label vocabulary, one search index and one sync model.

**Evidence:** R46, R62, R109, R124, R21.

**Acceptance:** The data model (R18) holds one table family per concept, and no second table stores items, rules, labels, search text or sync state.

**Since:** 2026-10-01 · unrecorded · migrated

### D-R03 · Source defects fixed

**Rule:** A defect found in a source app while the decisions were settled is fixed in Factotum, not carried over.

**Evidence:** Each ADR's fixes list in `decisions/`; their behaviour cases encode the fixed behaviour.

**Acceptance:** The ADR cases that encode a fix pass as tests (R194).

**Since:** 2026-10-01 · unrecorded · migrated

### D-R04 · Jobs and how often

**Rule:** Factotum serves the jobs below, as often and on the devices each row says. A job that arrives is pushed to the person (a notification, an alarm, a prompt at the next open), so navigation never carries it; a job that is sought is reached through navigation.

**Values:**

| Job | Covers | How often | Arrives or sought | Device |
|---|---|---|---|---|
| Catch something quickly | quick add from one line, one-tap readings, home-screen widgets | open; a tap or less away | sought, from anywhere | both; widgets phone only |
| See what's next | Today, the calendar's day, week and month | daily; weekly to plan | sought | both; week and month lean to desktop |
| Answer a prompt | alarms, reminders, missed alarms, sync clashes, notices, outcomes, the long-timer ask, burnout notice, app lock | per firing or rare; app lock every open | arrives | both |
| Do it and log it | habits, ticking tasks and occurrences, timers, readings, checklists | daily; several times a day for tasks and for habits with several times (R224) | sought, or from the reminder | habits, readings, checklists phone |
| Check in with myself | check-in, regulation, ledger, sensory log | when something is noticed; the ledger once a day | sought; regulation arrives from the check-in | phone |
| Plan ahead | the item editor, one-occurrence edits, time blocks, outside calendars (R264) | per item | sought | both; outside calendars phone only |
| Write and think | journal, pages, canvas | daily, on both devices | sought | both; long writing and canvas lean to desktop |
| Organise and look things up | search, page tree, databases, templates, Road Map, labels | search several times a day | sought | both; tree, databases and Road Map lean to desktop |
| Look back over time | tracker detail, charts, goals, time totals, the stability trend, page History | a weekly review; can sit deeper than the daily jobs | sought | both |
| Look after the app | settings, sync folder, Trash, backup, onboarding, About | rare; onboarding once | sought; onboarding arrives | both |

**Evidence:** `docs/screens/t0/jobs.md` (owner's answers 2026-10-05, decision 15): pages, databases and canvas are daily on both devices; looking back is a weekly review; a check-in happens when something is noticed, not on Equipoise's several-a-day model.

**Acceptance:** The navigation scoring (`tools/screens/nav_score2.py`, decision 15) weighs each screen by the cadences of this table, and no screen puts a weekly job above a daily one.

**Since:** 2026-12-26 · owner · the habit planner and "n a day" habits are out of the table, as dropped on 2026-10-13; Acceptance names the scoring script, agreed

## 2. Scope, platform and build

### D-R05 · Platforms

**Rule:** Factotum runs on Android and Windows, as Tendril ships.

**Evidence:** Tendril is the only source app on both platforms; the other three are Android-only. Android 11 is the minimum (`minSdk` 30): `tools/apicheck.py`, run in CI after the Android build, fails on a platform call Android 11 lacks, which lint misses in the code shared with the desktop.

**Acceptance:** `./gradlew --offline :android:assembleDebug :windows:assemble` passes from the repository root.

**Since:** 2026-12-26 · owner · Acceptance names the build command CI runs; before, one that builds nothing, agreed

### D-R06 · Every sole-owner module moves across

**Rule:** Every sole-owner module moves across, and no single-app feature is dropped unless the owner dropped it and a rule says so, such as Tendril's opt-in Claude text verbs (R202), habit planner (R92), rolling habits (R87) and streaks (R81), habits that are counted or rated (R82), archiving (R29), and Mnemo's looks for a reminder (R53). Each moves as it is, with only R21's identity and sync columns added, unless one of its rules says otherwise. Android widgets, the on-device LLM, a Windows global quick-add and natural-language input where appropriate move across too.

**Values:**

| Module | Owner app | Tables | Rules |
|---|---|---|---|
| Pages and canvas | Tendril | the page tables of R18 | R140 to R182 |
| Trackers and goals | Chronicle | `tracker`, `tracker_choice`, `tracker_reading`, `goal`, `saved_chart`, `chart_source`, `checklist`, `checklist_item` | R79, R183, R186 |
| Regulation | Equipoise | `sensory_log`, `masking_entry`, `regulation_event`, `pending_outcome` | R135 to R139 |
| Time blocks, calendar links | Tendril | `habit_block`, `calendar_link` (device-local) | R89, R264 |

**Evidence:** Owner, 2026-10-05 (`decisions/15-screens.md`: the features in the third sentence) and 2026-12-26 (answers 7 and 37); the modules in `docs/sole-owner-probe-2026-10-01.md` and `decisions/14-sole-owner-modules.md`. The capture line reads shorthands on the phone (R247). Not built: widgets, the LLM, the Windows quick-add and outside calendars (R264).

**Acceptance:** Each module in the table has its rules built and their tests passing; the features in the third sentence each have a screen or entry point once their tier is settled.

**Since:** 2026-12-26 · owner · answer 7 and 37 of `decisions/21-rule-answers.md`

### D-R07 · Visible choices are the owner's

**Rule:** Every visible choice is the owner's. Layout, navigation, palette and names that outlive a build are settled with the owner before they are built (R187). Small wording and placement may be built first as a provisional answer: marked as provisional in the code, marked as to be confirmed by the owner in its rule, and put to the owner with the next batch of questions.

**Evidence:** Standing practice since 2026-09-30; on 2026-10-05 the owner corrected an app id the skeleton had set without asking (R08).

**Acceptance:** none: a working practice; each screen's approval is recorded in `decisions/` or `docs/m1-phone-app.md` before it is built, and each provisional answer in its rule.

**Since:** 2026-12-26 · owner · answer 39 of `decisions/21-rule-answers.md`, wording the builder's

### D-R08 · App id and packages

**Rule:** The app id and every package are `com.hazia.factotum`. Builds install with no `.debug` suffix.

**Evidence:** `applicationId` in `android/build.gradle.kts` and the no-suffix note in its `buildTypes`; the Room schema folder moved unchanged with the rename (f901399).

**Acceptance:** `applicationId` is `com.hazia.factotum` with no suffix, and every Kotlin package starts with `com.hazia.factotum`.

**Not:** `com.factotum`: the skeleton set it without asking, against R07.

**Since:** 2026-12-26 · owner · Evidence names the build file's blocks; before, line numbers that had moved, agreed

### O-R09 · Personal use, one signing key

**Rule:** Factotum is for personal use and not distributed; if it ever is, it is licensed GPL-3.0, once this rule's signing and R207's permission are settled again. Every Android build is signed with Tendril's shared debug key (`keystores/my-shared-debug.keystore`, SHA-256 `20:FB:3E:76…`), committed on purpose. While it is not distributed, no store, release-signing or distribution concerns apply.

**Why:** The key can never change without an uninstall, which loses the app's data.

**Evidence:** `signingConfigs` and `buildTypes` in `android/build.gradle.kts` sign every build with that keystore, the one `.gitignore` keeps. Owner, 2026-10-05 (`decisions/15-screens.md`, Identity: this key, and two others also called shared) and 2026-12-05 (GPL-3.0, and which code may be borrowed: `docs/proposals-2026-12-05-borrowed.md`, P23).

**Acceptance:** The installed APK's signing certificate has SHA-256 starting `20:FB:3E:76`, and every build type uses `signingConfigs.debug`.

**Since:** 2026-12-26 · owner · Evidence names the build file's blocks; before, lines that left the release signing out, agreed

### I-R10 · Source apps

**Rule:** The four source apps live beside this repository, in the folder that holds it, on the platforms and with the concepts each row gives.

**Values:**

| App | Path | Platform | Brings |
|---|---|---|---|
| Tendril | `Tendril/` (`shared/`, `Tendril android/`, `Tendril windows/`) | Android and Windows, Kotlin Multiplatform | calendar items, habits, reminders, check-ins, time logs, labels, pages and canvas |
| Chronicle | `chronicle-native-pending/chronicle-native/` | Android | trackers, goals, charts, activities and sessions, categories, checklists, reminders with alarms |
| Mnemo | `mnemo_pass4/mnemo/` (not git) | Android | reminders: cron and stochastic schedules, nag, modes and skins |
| Equipoise | `Personal assistant project/` | Android | check-in circumplex, regulation, burnout index, on-device LLM, capacity-ranked tasks |

**Since:** 2026-12-26 · builder · where the folders are; the rest 2026-10-01 · unrecorded · migrated

### D-R11 · Modules split by layer

**Rule:** The code is Kotlin Multiplatform, split by layer into the modules below, each depending only on the modules its row names. What a screen needs from its platform (permissions, the folder and picture pickers, the wallpaper's colours, the activity) stays in the app shells and is passed in.

**Why:** The owner asked which option scored best for the app's size and data and picked from the front (R11 is option C).

**Values:**

| Module | Holds | Depends on |
|---|---|---|
| `:core` | pure common Kotlin with no Room: ULID, HLC, the field-group merge, the recurrence expander and seeded draw, occurrence edits, presence, the page-part merge | nothing |
| `:data` | the one Room database with every entity and DAO, the triggers, the corruption guard, the repositories and the sync importer | `:core` |
| `:llm` | llama.cpp with the build switches of R17 | nothing |
| `:ui` | the screens, in Compose Multiplatform for Android and the desktop; only the phone uses them at first, and Windows gets a layout of its own (owner, 2026-12-25) | `:data`, `:core` |
| `:android`, `:windows` | the app shells | all of the above |

**Evidence:** `settings.gradle.kts` includes `:core`, `:data`, `:android` and `:windows`. Not built: `:ui`, and `:llm`, which is made when Equipoise's LLM code lands.

**Acceptance:** `:core` has no Room dependency, `:data` depends only on `:core`, and `./gradlew --offline :android:assembleDebug :windows:assemble` passes.

**Not:** A, one `shared` module as Tendril has: on the front with C, but every engine edit recompiles everything and reruns Room's code generation. B, split by feature: dominated by C, since the hub tables (sync stamps, search triggers, labels, habit to tracker) would cross module lines. D, Android first: fails R05.

**Since:** 2026-12-26 · owner · `:ui` is Compose Multiplatform, the phone first; what a screen needs of its platform is passed in; Acceptance names CI's command, agreed

### D-R12 · One write path

**Rule:** Every local write goes through one repository layer in `:data`, as one transaction through the same staged merge as an import, which stamps the groups it changes and saves the clock with them; answers to a pending question go the same way. DAOs are `internal`, so only `:data` writes rows. The sync importer is the only code that writes remote rows, applying R21's merge per field group and R140's per-row rule for page parts.

**Evidence:** `LocalWrites.kt` (every repository writes through it); `ItemRepository.kt`. The search index stays correct even on a path that bypasses the layer, through its triggers (R126).

**Acceptance:** Every DAO in `:data` is `internal`, and the two-device tests through the composition root (R33) pass.

**Since:** 2026-10-02 · builder · migrated

### D-R13 · Corruption guard

**Rule:** Both database drivers carry a guard that keeps a corrupt database file instead of deleting it, recovering only from `SQLITE_CORRUPT` and `SQLITE_NOTADB`. A locked or full database is rethrown and its file left in place; the guard moves the `-journal`, `-wal` and `-shm` files with the database it sets aside. The phone says which of the two happened, as below.

**Why:** Room's corruption handler deletes the database file before any recovery code runs. Without a word, either case shows as an app with nothing in it, and after a recovery the data comes back only once the sync folder is chosen again (R34).

**Values:**

| Case | What the phone says | Until |
|---|---|---|
| a corrupt database set aside | that it started again empty and kept the damaged file, and that choosing the sync folder or restoring a backup brings the data back | the person closes it, across restarts |
| a database that did not open | that its screens are empty, nothing was deleted, and the phone may need free space | it opens; it is tried again each time the app comes to the front |

**Evidence:** All three syncing source apps guard against it: Tendril with `shared/src/androidMain/.../KeepFileOnCorruptionDriver.kt` (the starting point, already KMP), Chronicle and Mnemo each with a `DatabaseRecovery.kt`. The guard is wired into Room's open path (slice 01). The two messages are `Notice.STARTED_AGAIN` and `Notice.NOT_OPENED`, read by `FactotumApplication`; their words are provisional (R07).

**Acceptance:** `KeepFileOnCorruptionDriverTest` and `BundledDriverCorruptionTest` cover the two drivers, with a control showing that the stock Android driver deletes a corrupt file; `DatabaseRecoveryTest` checks the order of build, probe and set-aside. `FactotumApplicationTest.aDamagedDatabaseStartedAgainIsSaidUntilClosed_SPEC_R13` and `aDatabaseThatDoesNotOpenIsSaidAndTriedAgain_SPEC_R13` read the two messages.

**Since:** 2026-12-26 · builder · the phone says when a database was started again or did not open

### D-R14 · Committed schema files

**Rule:** A committed Room schema file never changes: `tools/schema_check.py` fails when one differs from HEAD, from the commit where the branch left `main`, or from the commit since then that added it. A new version's file is not a change, nor is one moved with its bytes and its version unchanged. CI runs the check after the desktop tests' build, where a schema file the build made that is not committed fails too.

**Why:** A KSP build run before `SCHEMA_VERSION` was raised rewrote the committed schema file, so the next AutoMigration skipped columns; an upgrade test built from that same file cannot catch it.

**Acceptance:** `tools/schema_check.py` passes, and `tools/schema_check_test.py`, which CI runs before it, finds in a small repository a file rewritten uncommitted, one of `main`'s rewritten and committed, and a new version's rewritten or taken away after the commit that added it.

**Since:** 2026-12-26 · builder · a version new on the branch is compared with the commit that added it

### D-R15 · Upgrades drop the app's triggers first

**Rule:** Before Room upgrades an older database file, the app drops its own triggers, which it makes again on every open.

**Why:** A Room upgrade that rebuilds a table dies when SQLite checks every trigger at the rename: the span rule, which names `item`, stopped the upgrade that added the label columns.

**Acceptance:** A test upgrades a version 9 file holding the triggers and its child rows (`OldSchema.kt`).

**Since:** 2026-10-02 · builder · migrated

### D-R16 · Imports are hybrid and reviewed

**Rule:** Self-contained units of the source apps are ported, then cleaned; code bound to the old schemas is rewritten against this spec, reading the source only for behaviour. Every import passes, in order, `code-verification-core`, `/code-review`, `/simplify` and a sweep that removes AI slop before it is committed.

**Values:**

| Ported as units | From |
|---|---|
| `KeepFileOnCorruptionDriver` | Tendril |
| `HabitPresence` | Chronicle |
| the seeded draw | the spike's Java (R64) |
| the RRULE expander | Tendril's `RecurrenceSpec` (R67) |

**Evidence:** AI slop here means comments that restate the code, dead branches, speculative generality and invented APIs.

**Acceptance:** none: a working practice, checked in review rather than in code.

**Since:** 2026-10-01 · owner · migrated

### D-R17 · Licensing

**Rule:** The four source apps are the owner's own. Of Equipoise's vendored `third_party/llama.cpp`, only the MIT-licensed `llama` and `ggml` are built, with `common` and `tools` off, on Android and on Windows. Factotum shows llama.cpp's MIT notice in the app.

**Evidence:** Spike 6 (`docs/spikes-2026-10-01.md`): the vendored extras aren't linked. The phone's About (R255) shows the app's version and no licence notice yet. Not checked: no `:llm` build exists yet.

**Acceptance:** The `:llm` build links only `llama` and `ggml` on both platforms, and the About screen shows llama.cpp's MIT notice.

**Since:** 2026-12-15 · builder · Evidence brought up to date by the builder 2026-12-15; the Rule unchanged since 2026-10-01 (migrated)

### D-R204 · Where each device keeps its files

**Rule:** Each device keeps its database, its device-id file and its pictures outside the sync folder, in the places below. On Windows all three sit in `%LOCALAPPDATA%\Factotum`.

**Values:**

| File | Windows | Android |
|---|---|---|
| database | `%LOCALAPPDATA%\Factotum\factotum.db` | `factotum.db` in the app's database folder |
| device id | `%LOCALAPPDATA%\Factotum\device-id` | `device-id` in the app's files |
| pictures | `%LOCALAPPDATA%\Factotum\pictures\` | `pictures/` in the app's files (R212) |
| the lock a running sync pass holds (R205) | `%LOCALAPPDATA%\Factotum\sync-pass.lock` | none |

**Evidence:** `DeviceFiles.inFolder` (`SyncPass.kt`) and `windows/src/main/kotlin/com/hazia/factotum/windows/Main.kt`; `openFactotumDatabase(context)` uses `getDatabasePath`; the Android backup rules name `device-id` in the `file` domain (R32). Owner's answer 2026-11-26. The Android data layer is built (2026-11-30): `androidDeviceFiles` (`data/src/androidMain/kotlin/com/hazia/factotum/data/AndroidDataLayer.kt`) gives the three places in the Android column, and `AndroidDataLayer.open` reads or makes the device id there at each start. `AndroidDataLayerTest` (Robolectric) kills mutants `the device id kept in the cache`, `pictures kept in the cache`, `a new device id at every start` and `a renewed id not written`, and `aWriteAfterANewIdIsStampedWithTheNewIdAfterTheLastWrite` kills `a new id keeps the old one's data layer` (`tools/mutants.py`, slice `android`); one data layer is current at a time, under a lock, so one clock stamps every write (R25). Not checked: on a phone.

**Acceptance:** `DEVICE_ID_FILE` is `device-id`, and `AndroidBackupRulesTest` finds that name excluded from every Android backup; the Windows app gives `DeviceFiles.inFolder` the folder `%LOCALAPPDATA%\Factotum`; `AndroidDataLayerTest.theDatabaseTheDeviceIdAndThePicturesSitWhereR204AndR212PlaceThem` and `theDeviceIdIsMadeAtTheFirstStartAndKeptAtEveryLaterOne` pass.

**Not:** `~\.factotum`, a dot-folder in the home folder as Tendril's Windows app used: the owner chose `%LOCALAPPDATA%`, where Windows keeps app data that stays on one machine.

**Since:** 2026-11-30 · owner · agreed rewording

### D-R205 · The Windows app before the screens

**Rule:** Until the Windows app has screens of its own, it runs one sync pass and exits. A pass opens the database, imports from the sync folder, takes a new device id if one is owed (R37), exports, and closes. The sync folder is the app's one argument, saved as this device's `sync_folder` for later passes; a folder that does not exist is refused, never made.

**Values:**

| Case | What the pass does | What it prints |
|---|---|---|
| no folder given or saved | opens or recovers the database, makes the device id, and exits | "No sync folder yet: give one as the argument." |
| a folder given | saves it as a whole path with no `..` (a relative one taken from where the app started), then syncs with it | "Synced with <folder>: <n> rows changed.", or "1 row changed." for one |
| a folder given with a trailing `"` (cmd's `"D:\Sync\"` arrives as `D:\Sync"`, and through `factotum.bat` as `D:\Sync" `) | drops the trailing spaces and the quote, which no Windows name ends in | the sync line |
| no folder given, one saved | syncs with the saved one | the same |
| the folder does not exist | refuses, saves and makes nothing, and exits with 1 | "No sync folder at <folder>." |
| more than one argument | exits with 2 | "Usage: factotum [sync folder]" |
| `LOCALAPPDATA` not set | exits with 1 | "LOCALAPPDATA is not set." |
| another pass is running (one started by hand during a scheduled one) | refuses, touches nothing, and exits with 1 | "Another sync pass is running." |
| another program holds the lock file open (a virus scanner, a backup) | refuses, touches nothing, and exits with 1 | "Another program holds <lock file> open." |
| a new id owed at start or after the import | before the import, writes a new id and builds the data layer again, so the import reads the old id's files as a peer's; after it, the same; then exports a snapshot under the new id | " This device took a new id." after the sync line |
| the database was recovered, losing `sync_folder` | its first pass given the folder again reads the device's own files too (R34) | the sync line |
| a secret to be saved | refused: the Windows shell's store holds none until the first feature that needs a secret there brings the DPAPI store | none |

**Evidence:** `syncPass` (`data/src/jvmCommon/kotlin/com/hazia/factotum/data/SyncPass.kt`) and `windows/src/main/kotlin/com/hazia/factotum/windows/Main.kt`; it runs with `gradlew :windows:run --args="<sync folder>"`. Owner's answers 2026-11-26. `aSecondPassWhileOneRunsIsRefused` holds the lock in the same process; a lock held by another process refused a real pass the same way on Windows, and every row above was run in the installed app, on 2026-11-26.

**Acceptance:** `SyncPassTest` passes: `aPassWithNoFolderOnlyOpensTheDatabaseAndMakesTheDeviceId`, `aFolderGivenOnceIsSavedAndEveryLaterPassSyncsWithIt`, `aRelativeFolderIsSavedAsAWholePath`, `aFolderThatDoesNotExistIsRefusedNeitherMadeNorSaved`, `aSecondPassWhileOneRunsIsRefused`, `aLockFileAnotherProgramHoldsRefusesThePass`, `aClonedIdFoundByTheImportIsRenewedAndEverythingPublishedUnderTheNewOne`, `aDebtLeftByAStoppedPassIsPaidByTheNext`, `aDebtIsPaidBeforeTheImportSoTheClonesWritingArrivesInTheSamePass`, `aRecoveredDatabaseGetsItsRowsBackAtTheFirstPassThatKnowsTheFolder` and `theShellsSecretStoreHoldsNoneAndRefusesToSaveOne`. `MainTest` (`:windows:test`, run in CI) checks every printed line and exit code above.

**Not:** A process that keeps running and syncs: until the Windows app has screens nothing on Windows writes, so it would only import. Ending the pass when the phone's screens or `:ui` (R11) are built: Windows still has none of its own then, and would stop syncing.

**Since:** 2026-12-25 · builder · the pass lasts until the Windows app's own screens, not the phone's, to be confirmed by the owner; before, 2026-11-26 · owner · agreed rewording

### D-R212 · Where Android keeps pictures

**Rule:** The Android app keeps its pictures in `pictures/` in the app's files, the place R204 leaves to the Android data layer.

**Why:** The same folder name as on Windows. Android's own backup is off (R214), so the place decides nothing about a backup; the app's own backup carries pictures (R217).

**Evidence:** Owner, 2026-11-28. `SyncPass.kt:20` names the Windows folder `pictures`. Built 2026-11-30: `AndroidDataLayer` gives its `DirectoryBlobStore` `androidDeviceFiles(context).pictures`, `pictures` in `Context.filesDir`; `AndroidDataLayerTest.theDatabaseTheDeviceIdAndThePicturesSitWhereR204AndR212PlaceThem` kills mutant `pictures kept in the cache` (slice `android`). Not checked: on a phone.

**Acceptance:** The Android data layer gives its `BlobStore` the folder `pictures` in `Context.filesDir`.

**Since:** 2026-11-30 · owner · agreed rewording

### D-R214 · Android's own backup is off

**Rule:** The Android app takes no part in Android's own backup. The manifest sets `allowBackup="false"`, and `backup_rules.xml` (Android 11) and both sections of `data_extraction_rules.xml` (cloud backup and device transfer, Android 12 on) exclude every domain and include nothing. The app's backup is its own (R213).

**Why:** The app's own backup is what a restore is based on (R213). Android's would carry the whole database to another phone under a new device id, DEVICE_STATE and each device's own tables with it, and its cloud copy stops for everything once the app's data passes 25 MB. `allowBackup="false"` alone stops the cloud backup, but some devices still run a device transfer on Android 12 and later, so the rule files exclude everything as well.

**Evidence:** Owner, 2026-11-28: "exclude Android backup for good". Android 12's behaviour changes (`developer.android.com/about/versions/12/behavior-changes-12`, "Backup and restore", read 2026-11-28): for an app targeting Android 12 or later, `allowBackup="false"` stops cloud backup but, on some devices, not a device transfer. The Auto Backup guide (`developer.android.com/identity/data/autobackup`, read 2026-11-28): a mode with no rules is fully on, an exclude takes precedence over an include, a rule on a directory covers everything beneath it, and cloud backup is limited to 25 MB per app. `gradle/libs.versions.toml:3` and `:4` set `minSdk` 30 and `targetSdk` 36, so Android 11 reads `backup_rules.xml` and Android 12 on reads `data_extraction_rules.xml`. `AndroidBackupRulesTest` passed on 2026-11-28. R206's value still names the device id; with the backup off, that guards only a database copied whole some other way. Not checked: on a device, that a cloud backup or a device transfer takes nothing; that `path="."` excludes a whole domain, which the guide shows only on includes.

**Acceptance:** `AndroidBackupRulesTest` finds `allowBackup="false"` in the manifest, and in each of the three rule sets every domain excluded, no include, and the device-id file named (R32).

**Not:**
- Clearing DEVICE_STATE and the owed outcome on a phone restored from Android's backup, ruled 2026-11-27 and retired 2026-11-28: with the backup off, no database arrives that way.
- `allowBackup="false"` alone: some devices still transfer the app's data on Android 12 and later.

**Since:** 2026-11-28 · owner · agreed rewording

## 3. Data model

### D-R18 · Synced tables

**Rule:** The synced tables are those of the first table, each in the area whose rules own it. Each carries a stamp per field group, and `deleted_at` in the group that decides whether the row exists; the eight of the second table hold no `deleted_at`. A row's id is a ULID, or, where two devices may make the same row apart, one that says what the row stands for (`setting:<key>`, `pv:<page>:<property>`, `block-morning`), so they make one row.

**Values:**

| Area | Tables | Rules |
|---|---|---|
| Items | `item` (TASK, EVENT, REMINDER, HABIT, ACTIVITY), `completion`, `reminder`, `occurrence_edit`, `time_span`, `time_amount` | R46, R53, R71, R98, R102 |
| Trackers | `tracker`, `tracker_choice`, `tracker_reading`, `goal`, `saved_chart`, `chart_source` | R79, R186, R203 |
| Check-in and regulation | `check_in`, `sensory_log`, `masking_entry`, `regulation_event` | R129, R135 |
| Pages | `page`, `block`, `page_database`, `property`, `property_option`, `property_value`, `value_pick`, `page_view`, `page_canvas`, `canvas_node`, `canvas_edge`, `page_relation`, `relation_link` | R140, R150, R172, R178, R179 |
| Labels | `label`, `page_label` | R109 |
| Page notices | `page_notice` | R144 |
| Other | `checklist`, `checklist_item`, `habit_block`, `habit_if`, `routine_step`, `setting` (PERSONAL keys only), `purge_registry` | R183, R89, R221, R121, R27 |

| Table with no `deleted_at` | What says its row is gone | Rules |
|---|---|---|
| `setting` | a null value, which is the default | R121 |
| `property_value` | a null value, which is an empty cell | R151 |
| `routine_step` | `member` at 0: the habit has left the routine | R221 |
| `page_notice` | `dismissed_at` | R144 |
| `page_database`, `page_canvas` | the deletion of their page | R150, R172 |
| `habit_if` | nothing: it is kept until it is deleted forever, with its last habit or by the person once it is empty | R221 |
| `purge_registry` | nothing: an entry never goes | R27 |

**Evidence:** `FolderSyncTest.everySyncedTableIsQueuedForExportAndRoundTrips` kills mutant `a synced table with no export trigger` (`tools/mutants.py`, slice `gapA`), 2026-11-21. The test makes its `tracker_choice` row with `TrackerRepository.addChoice` (R203), and its `time_amount` row with `TimeRepository.addAmount` (R102, Schema 28). Checked against Schema 36 on 2026-12-25: of the synced tables, these eight alone have no `deleted_at`. The composed ids are made by `settingId`, `stepId`, `maskingId`, `shellId`, `canvasShellId`, `valueId`, `pickId`, `pageLabelId`, `noticeId`, `relationId`, `linkId`, `journalDayId`, `rowTaskId` and `chartSourceId`; the seeded time blocks (`block-morning` and four more) and the Journal's own page (`journal:root`) have fixed ids, a purge's entry has the id of the row it purged, and "Keep both" on an occurrence makes `both-<edit>` (R74).

**Acceptance:** `FactotumDatabase.kt:235` checks at open that every synced table has its `RowTable`, and `FolderSyncTest.everySyncedTableIsQueuedForExportAndRoundTrips` makes a row in every synced table, finds each table in the outbox, and reads the same rows on a peer after sync. Two devices that make one row apart hold one: a setting in `SettingsCasesTest.aPersonalSettingChangedOnTwoDevicesKeepsTheLaterAndTheDefaultClearsIt`, the time blocks in `PlannerCasesTest.twoDevicesSeedTheSameBlocksAndAnEditOnOneReachesTheOther`, and a journal day in `JournalLinksTemplatesTest.twoDevicesOpeningOneDayMakeOneDayUnderOneJournal`.

**Since:** 2026-12-26 · owner · answer 22 of `decisions/21-rule-answers.md`, wording the builder's

### D-R19 · Local stores, never synced

**Rule:** The stores below stay on their device and are never exported to the folder.

**Values:**

| Store | Holds | Rules |
|---|---|---|
| `page_revision`, `sync_lost` | a page's History and the versions a merge replaced | R149, R143 |
| `calendar_link`, not built | the outside calendars this device shows | R264 |
| `pending_outcome` | the regulation outcome this device still owes | R136 |
| `search_fts`, `search_key` | the search index | R124 |
| `sync_waiting` | imported lines whose parent has not arrived | R42 |
| `clock` | the HLC's high-water mark | R25 |
| `sync_id_owed`, `sync_base`, `sync_ask`, `sync_read`, `sync_written`, `sync_outbox`, `sync_tables` | the sync's own bookkeeping: a new id owed, merge bases, open questions, what was read, written and is queued | R23, R37, R38 |
| `blob_seen` | since when this device has found a picture that nothing names, which the 30 days count from | R171 |
| Android's `alarms` preferences | up to when the firings were read, and what is set with the system | R56, R60 |
| Android's `before_unlock` preferences, in device-protected storage | what ringing needs before the phone's first unlock: the coming alarms' times and names, how long one sounds, which firings rang, the snoozes still to be written and the alarms nobody has answered | R60, R262 |
| Android's `notices` preferences | whether the message about a database started again is still to be closed | R13 |
| `device_setting` | DEVICE_PREF and DEVICE_STATE keys | R121 |
| the secret store | SECRET keys, in the Keystore or DPAPI | R121 |
| the device id file | this device's identity | R32 |

**Evidence:** `calendar_link` has no table and no entity (Schema 36, read 2026-12-25). The triggers are `SchemaTriggers`', on the synced tables and `purge_registry` alone.

**Acceptance:** No export trigger names a store in this table: `FolderSyncTest.everySyncedTableIsQueuedForExportAndRoundTrips` finds the synced tables in the outbox and no other (R18), and `SettingsCasesTest.aDevicePreferenceNeverReachesTheFolder` finds no DEVICE_PREF value in the folder.

**Since:** 2026-12-26 · builder · `calendar_link` is R264's; Android's `before_unlock` and `notices` preferences, to be confirmed by the owner

## 4. Sync

### D-R20 · Folder sync for one person

**Rule:** One person syncs several devices through one folder they choose, with no server. Factotum is not compatible with the source apps' sync files.

**Acceptance:** `FolderSyncTest` syncs two devices through a shared folder and nothing else.

**Since:** 2026-09-30 · owner · migrated

### D-R21 · Identity and stamps

**Rule:** Every synced row has a primary key, a ULID unless R18 gives it another id, and one `(hlc, deviceId)` stamp per field group; the whole row is one group unless its rule names more. `deleted_at` sits in the group that decides whether the row exists. A `Row` names its table, and ids stay unique across tables.

**Why:** The three syncing source apps disagree on identity, deletion and conflict: Tendril's purge registry never expires, Chronicle garbage-collects tombstones after 90 days, and Mnemo raises a conflict on any `updatedAt` difference.

**Evidence:** ADR 01 (`decisions/01-sync.md`), hybrid+; `tools/sync_sim.py` is the reference model. The merge engine is in `:core` (`com.hazia.factotum.core.sync`) behind a `SyncStore` interface; `tools/mutants.py 01` shows each rule is needed.

**Acceptance:** The 10 cases of `decisions/cases/01-sync.jsonl` pass as tests on both targets (`SyncCasesTest`): 8 hold, two of them cases that call for a question, and 2 ask a person where the case calls for none, as hybrid+ scored (R23).

**Since:** 2026-12-26 · owner · Acceptance says which of the ten sync cases ask, as the tests do (R23), agreed

### D-R22 · Group values

**Rule:** A group value is a String, Long, Boolean, finite Double or null. Clashes compare values with `==`.

**Why:** 5 and 5L would otherwise differ; NaN never equals itself, and JSON cannot carry it.

**Evidence:** Decoding goes through `Group` (`Row.kt:17`); `RecordCodecTest.aLineCarryingANaNOrAnInfiniteDoubleIsRefused` kills mutant `a group takes an infinite Double` (`tools/mutants.py`, slice `gapA`), 2026-11-21.

**Acceptance:** `RecordCodecTest.aLineThatIsNotARecordIsRefused` refuses a value of another type, `ClockAndIdTest.aGroupRefusesADoubleThatNeverEqualsItself` a NaN, and `RecordCodecTest.aLineCarryingANaNOrAnInfiniteDoubleIsRefused` a line carrying NaN or an infinite Double.

**Since:** 2026-11-21 · builder · migrated

### D-R23 · When a person is asked

**Rule:** A person is asked (keep mine, take theirs, keep both) only when an item's schedule group changed on both sides since its base stamp, to different values, or an occurrence clashes (R73). Everything else merges silently.

**Evidence:** ADR 01; ADR 02 assigns the schedule group (R48). A device's own earlier change, passed back by another before that one had the later, is no change on the other side (`Merger`, found and corrected 2026-12-30).

**Acceptance:** Four of the ten cases of `decisions/cases/01-sync.jsonl` ask (`chronicle-tie-converges`, `shared-converges`, `mnemo-same-time-shown`, `mnemo-delete-vs-edit-shown`), and the other six merge without a question (`SyncCasesTest`); `FolderSyncTest.aDevicesOwnChangePassedBackAsksNothing_SPEC_R23` changes or deletes an item twice on one device.

**Since:** 2026-12-30 · owner · Evidence and Acceptance brought up to date by the builder; the Rule unchanged since 2026-12-26: a question needs different values, agreed

### D-R24 · Answers settle the clash everywhere

**Rule:** An answered group carries `settles`, the other side's stamp the answer saw, and it syncs, so the other device that was asked takes the answer instead of asking again. Each answer does what its row says. Two devices that answer differently are asked again, as both sides changed the schedule since their base.

**Values:**

| Answer | Effect |
|---|---|
| Keep mine | re-stamps the local group; its base becomes the stamp it settled, so a later edit on the other side is asked again |
| Take theirs | adopts their group, stamp and all when theirs is the newer; an older one is re-stamped as keep mine is, settling the local version, so a device that already took that newer one takes the answer too |
| Keep both | keeps mine, and makes their version a new row with a new ULID and copies of the item's reminders, unless it has no date |

**Evidence:** Each asking group carries one more synced `(hlc, device)` pair. Known limits: "Keep both" tapped on both devices before they sync makes two copies and asks again; with three devices, a change the third passed on before the other side had seen it can be replaced with no question (found 2026-12-29, not fixed). On a repeating item the copy of "Keep both" does not carry what was ticked or skipped, so an occurrence both versions have at the same time is open again on it.

**Acceptance:** `ResolutionTest` checks each answer, `ResolutionTest.takingTheOlderVersionWinsOnAThirdDeviceToo` an older version taken reaching a third device, `FolderSyncTest.anAnswerSettlesTheQuestionOnBothDevices` an answer settling the question on both devices, and `FolderSyncTest.keepingBothTimesOfATaskKeepsBothRinging_SPEC_R24` a reminder at both times kept.

**Since:** 2026-12-30 · builder · Evidence names a known limit of "Keep both" on a repeating item

### D-R260 · A clash on Today

**Rule:** Each question waiting for a person (R23, R73) shows on Today as a card under the capture line, folded to one row, and opens in place into the two versions in words, "This phone" and "The other device", with R24's answers as "Keep this phone's", "Keep the other's" and "Keep both". Each version of an occurrence reads as its answer would leave it. An answer counts only for the two versions the card showed: when either has changed since, nothing is written and the card shows the versions that replaced them.

**Why:** Until it is answered each device goes on with its own version, and nothing else on the phone says so.

**Values:**

| Choice | Value |
|---|---|
| the card, folded and open | T1.8 D and B8 (`clash-folded-m3-*.html`, `clash-m3-*.html`) |
| a clash on one occurrence | its day and time before "Changed on two devices" |
| a device that changed an occurrence more than once | one version, its latest edit with all it set |
| an occurrence three devices changed | one card at a time, on the device's own version first; the answer settles the two versions shown, and the third is asked about next |
| which version of an occurrence is "This phone" | the one made on it; on a device that made neither, the later, which it shows meanwhile |
| a version that deleted the item | "Moved to the Trash", with no "Keep both" |
| a version that skipped the occurrence | "Skipped", with no "Keep both" (R73) |
| a version that skipped the occurrence, where the other moved it, retimed it or gave it another length (R73) | "Skipped", with no "Keep both"; keeping the other brings the occurrence back where that version has it |
| two versions the When sentence reads alike | the start, deadline, pause or length that differs is added, then the years, then what a rule of its own holds |
| a question no answer would change anything for | not shown: an item both sides deleted, an occurrence both sides skipped or the series no longer has. Nor is a clash on an occurrence of an item in this device's Trash, until the item is restored |
| Undo after an answer | none |

**Evidence:** Owner, 2026-12-03 (`docs/m1-phone-app.md`, "A sync clash") and 2026-12-26 (answer 13). In code: `ClashRepository`, `OccurrenceRepository.version`, `EditWords.kt`, `ClashCard`; mutants of slice `r260`. That a skip offers no "Keep both" is the builder's, to be confirmed by the owner. No screen moves one occurrence, so on a phone only whole items ask. Tried on a OnePlus 9 Pro (Android 14) on 2026-12-29 against a second device played by a PC: each answer, in light, and in dark at 130% and 200% text. Beyond the Values: a start, a year or a rule of its own that differs is said also when the sentences differ elsewhere, unless the sentence shows the year already (R249), and an item set by hand to the other's version is not shown. Known limits, until a screen makes such edits: two patterns changed from a day on whose sentences are alike, and two planned habits that differ only in their time blocks, read alike; a rolling habit's occurrence is still asked about once a later Log has moved the series on.

**Acceptance:** `ClashesTest` reads each device's own version first, gives each answer on two devices and finds both agreed and no question left, changes nothing for an answer to a version that has been replaced or a question settled, words a deletion and a skip and offers no "Keep both" with either, asks nothing when both sides deleted the item or skipped the occurrence, or when it was set by hand to the other's version, reads a skip against a move as "Skipped" with no "Keep both" and gives either answer on both devices, holds back a clash on an occurrence while its item is in the Trash and asks once it is restored, names the occurrence of a clash on one (R73) and the first day of a pattern's, asks once about a side that moved it twice, asks about a third device's version after the first two, reads the later first on a device that made neither, tells apart versions the sentence reads alike, and lets no difference in the sentences hide another; over 24 weeks of random edits on two and three devices, each card's words are what its answer leaves. `ClashCardTest` opens and folds the card under the capture line with each version under its own name, sends each answer for the versions shown, offers "Keep both" only where it can be answered, and keeps the card open on the new versions when an answer did not hold.

**Not:** The other device's name: the data layer holds none.

**Since:** 2026-12-30 · owner · Evidence and Acceptance brought up to date by the builder; the Values unchanged since 2026-12-26: a clash on an item in this device's Trash waits until it is restored; both sides skipped asks nothing, one side alone asks (R73), agreed

### D-R25 · The clock never goes back

**Rule:** The clock resumes from its stored high-water mark (table `clock`), so a wall clock set backwards cannot reissue an older stamp. Each write saves the clock in the same transaction. The phone's data layer, which holds the clock between passes, is the one the last pass built; a pass an error stopped, or a sync folder chosen since, leaves none, and the next call builds one from the stored mark.

**Acceptance:** `ClockAndIdTest` sets the wall clock back and gets a newer stamp. `AndroidDataLayerTest.aChangeAfterAPassThatStoppedIsStampedAfterWhatItMerged_SPEC_R25` stops a pass after its import and stamps the next change after the peer's (mutant `a stopped pass keeps the old clock`, slice `fe_store`).

**Since:** 2026-12-26 · builder · which data layer, and so which clock, stays after a pass that ends and one an error stops

### D-R26 · Old versions do not move the base

**Rule:** A version no newer than the base is ignored, and a pending question is not replaced by an older replay of the other side's version.

**Why:** A device log replays old versions. Merging one moved the base up to this device's own newer stamp, so the other side's next change looked uncontested and replaced this device's change without asking.

**Acceptance:** `ResolutionTest.aReplayedOldVersionIsNotAskedAbout`, `aPendingQuestionIsNotReplacedByAnOlderReplay` and `anImportThatBringsNothingNewDoesNotHideALaterClash` replay in memory; `FolderSyncTest.anOldVersionReadAgainFromTheFolderMovesNoBaseAndNoQuestion` replays an older version of the other side through the folder: the base and the pending question stay as they were, and the other side's next change is still asked.

**Since:** 2026-12-26 · builder · Why and Acceptance name what the tests do; the Rule unchanged

### O-R27 · A permanent purge registry

**Rule:** A purge is recorded in one `purge_registry` table that never expires, one entry per row holding its latest purge: a purge held already, or an earlier one, changes nothing, and a later one raises the entry, so an edit made between two purges never brings the row back, whichever order they arrive in. An import re-checks only the registry entries it added or raised, and the registry is looked up by id (`SyncStore.purge(id)`), never loaded whole by an import; only a snapshot and a backup (R217) read all of it.

**Why:** A device away longer than any expiry would bring a purged row back, as Chronicle's 90-day collection does. The registry never shrinks, so it is read by id. Only a newer edit supersedes a purge (ADR 01), so the latest purge is the one that holds: kept at the earliest, a device catching up on a delete forever, an edit that brought the row back elsewhere, and a second delete forever made after that edit was seen, would bring the row back and export it to every device.

**Evidence:** ADR 01; owner, 2026-12-02 (the latest purge is the one kept). `Merger.import` skips a purge held at the same or a later stamp, `StagedStore` loads only the entries an import names, and `FolderSync.apply` keeps the later of two in one read. `tools/mutants.py`, slice `gapA`.

**Acceptance:** The purge case of `decisions/cases/01-sync.jsonl` passes (`SyncCasesTest.tendrilPurgeHolds`), `FolderSyncTest.anImportTouchingOnePurgedIdReadsOneRegistryRow` reads one registry row for an import touching one of 30 purged ids, `FolderSyncTest.aPurgeAlreadyHeldOrAnEarlierOneChangesNothingAndALaterOneRaisesIt` imports a purge already held and an earlier one with nothing changed, and a later one that raises the entry, `FolderSyncTest.aRowDeletedForeverAgainAfterAnEditBroughtItBackStaysGoneEverywhere` deletes a row forever on one device, edits it on a second that had not seen that, deletes it forever again on a third that saw both, and finds it gone on all four devices once a fourth hears from the third and only later from the first two (an end-to-end check, which R28's re-read also holds), and `FolderSyncTest.twoDeletesForeverInOneFileKeepTheLater` reads both purges and the edit between them from one file with the row staying gone.

**Since:** 2026-12-26 · owner · a backup reads the whole purge registry too; Evidence names the function, agreed

### D-R28 · A purge undone by a later edit

**Rule:** An import that takes back a purge reads every folder file again from its start, this device's own included: the rows it still holds merge without change, and the rows under the purged one come back; a backup restore that takes one back (R219) owes the next import the same read. The read owed is kept in the device's database, written with the merge that took the purge back, and given up only once the read is done, so a data layer built anew, or an app killed before or during the read, still does it. While that read is owed, no export replaces this device's log segments with a snapshot (R35).

**Why:** ADR 01 lets a row edited after its purge come back, but the device that purged it also lost, through foreign-key cascades, the rows under it (a page's blocks, a database's schema and cells, a canvas's cards, a task's completions); the peer that edited keeps them and never sends them again, since they did not change. When the read owed is lost, the next import reads the peers' files again but not this device's own, so the rows under the revived one stay missing here whenever its own files are the folder's only copy of them: a peer took the page before they were written, or the revival came from a backup of a device that no longer syncs. This device never sends them again, since it does not hold them, and its next snapshot (R35) replaces the log segments that held them, so a device that reads the folder later never gets them. A peer that already holds them keeps them. No purge comes back: the read only brings back rows the merge takes.

**Evidence:** Found by the slice 12c review. `PageCasesTest.aPurgeUndoneByALaterEditBringsBackWhatThePurgeTookOnThisDevice` kills mutant `an undone purge reads nothing again` (slice `12c`). Review finding S1, confirmed 2026-12-07: the read again ran once, so when it took back a purge of its own (a sub-page's, once a later file brought its page back), the lines it had read under that one while the purge still stood were dropped, and none waited. Since 2026-12-07 `FolderSync.import` reads again until a read takes back no purge the reads before it had not; it counts ids, since a device's own purge line, read again, takes its purge back on every read. `PageCasesTest.aPurgeTakenBackOnlyByTheReadAgainBringsBackTheRowsReadBeforeIt_SPEC_R28` (one line per segment, so a block and its page's revival never share a merge) failed before and kills mutant `the read again runs once` (slice `r28`). An earlier try with every line in one segment passed before the fix: a peer re-exports what it imports, so the reviving file also held the block, and both were applied in one merge. A line waiting for its parent is retried after the files, and until 2026-12-08 a purge that retry took back read nothing again (the restore already counted it). Since then the import retries the waiting lines once the files take back nothing new, and reads again if the retry takes one back. `PageCasesTest.aPurgeTakenBackByALineThatWaitedForItsParentBringsBackTheRowsUnderIt_SPEC_R28` failed before and kills mutant `a purge the waiting lines take back reads nothing again` (slice `r28`). Found building R219's phone restore, 2026-12-14: the read owed was kept in memory only (`FolderSync.readOwn`) beside read positions cleared in the database, so the phone's pass after a restore, which builds the data layer anew, and an app killed after a restore or during the read again, read the peers' files again but not its own. Since 2026-12-14 the merge that takes a purge back deletes, in its own transaction, the record of the tables the last read knew (`sync_tables`, R41), and an import with no such record reads every file, its own too, as a first import does (R34), and writes the record again only at the end of a read that took back no purge the reads before it had not; a read that took back a new one leaves the record for the read it owes. `PageCasesTest.aPurgeTakenBackOnlyByTheReadAgainBringsBackTheRowsReadBeforeIt_SPEC_R28` kills mutant `a read that took back a new purge marks its tables known` (slice `r28`). `BackupTest.aRestoreTakingBackAPurgeIsFollowedByAReadOfOwnFilesInADataLayerBuiltAnew_SPEC_R28`, `BackupTest.aReadAgainOwedByARestoreOutlivesAKillDuringIt_SPEC_R28` and `PageCasesTest.aReadAgainCutShortByAKillIsDoneAtTheNextStart_SPEC_R28` failed before and kill mutant `a purge taken back reads only peers' files again` (slice `r28`); the two with a kill also kill `the first import is marked before it reads`. `AndroidDataLayerTest.aPassAfterARestoreTakingBackAPurgeReadsThePhonesOwnFilesAgain_SPEC_R28` and `aRestoreTakingBackAPurgeKilledBeforeItsPassReadsOwnFilesAgainAtTheNextStart_SPEC_R28` kill `a restore's read again lost with the phone's layer` (slice `r219`). Not checked: a kill inside the merge's transaction, which no test stops; SQLite then commits the merge and the deleted record together or neither. That no snapshot is written while the read is owed holds by order alone: both production passes (`devicePass`, and the Windows `syncPass`, R205) import before they export, and `FolderSync.export` does not look at the record. `exportAfterQuiet` (R38) has no production caller; whatever first calls it must import first, or have the export leave its segments in place while `sync_tables` holds no record, with a test that restores over a purge and lets the delayed export come due before the import.

**Acceptance:** After a purge is undone by a peer's later edit, both devices hold the same rows under the revived one (`PageCasesTest.aPurgeUndoneByALaterEditBringsBackWhatThePurgeTookOnThisDevice`). The device's own files are still read again by a data layer built anew after the restore that took the purge back (`BackupTest.aRestoreTakingBackAPurgeIsFollowedByAReadOfOwnFilesInADataLayerBuiltAnew_SPEC_R28`), after a kill before the read (`AndroidDataLayerTest.aRestoreTakingBackAPurgeKilledBeforeItsPassReadsOwnFilesAgainAtTheNextStart_SPEC_R28`) and after one during it (`BackupTest.aReadAgainOwedByARestoreOutlivesAKillDuringIt_SPEC_R28`, `PageCasesTest.aReadAgainCutShortByAKillIsDoneAtTheNextStart_SPEC_R28`).

**Since:** 2026-12-25 · builder · the Rule in three sentences, its meaning unchanged; its last sentence is the owner's of 2026-12-15, word for word

### D-R29 · One deletion vocabulary

**Rule:** Every kind that can be deleted has the same verbs: Delete moves it to the Trash, Restore brings it back, Delete forever purges it from the Trash only, and Empty Trash purges what the Trash showed when it was held (R253). The Trash keeps everything until Delete forever. An empty if never goes there: the person deletes it forever at once, after a question, as it holds only its words, name and window (R221).

**Values:**

| Kinds | Rules |
|---|---|
| tasks, events, standalone reminders, habits, trackers, activities | R51, R59, R84, R104 |
| checklists | R183 |
| pages, databases and their rows | R147, R156 |
| a database's properties, options and views | R153, R154, R157 |
| canvas cards and frames | R174 |
| labels | R116 |
| charts | R186 |

**Evidence:** `docs/screens/t1/actions-inventory.md` draft 4 (owner, 2026-10-09).

**Acceptance:** `VocabularyTest` walks every kind through Delete, its Trash, Restore, Delete again and Delete forever; a kind missing one does not compile or fails.

**Not:** Archive: dropped, since the Trash keeps everything until Delete forever.

**Since:** 2026-12-26 · owner · answer 22 of `decisions/21-rule-answers.md`, wording the builder's

### D-R30 · What Delete and Restore take

**Rule:** Delete sets `deleted_at` in the existence group, and what the deletion takes with it shares its one stamp, or takes an automatic one (R146) where the values say so. Restore is an edit with a new stamp: it brings back what that one deletion took, and nothing deleted by hand before. A part waits for its whole: a subtask for its parent, a habit for its tracker, except that restoring the habit from the Trash restores the tracker first (R253).

**Values:**

| Deleted | Takes with it |
|---|---|
| a task | every subtask under it (R51) |
| a standalone reminder | nothing more: its reminders stop firing until it is back; deleting the last of them deletes it too, in the same stamp (R59) |
| a tracker | its habits and goals |
| an activity | its spans and goals |
| a canvas card | its lines, the frames that follow it and their lines; its children are lifted to its parent, and moved back (R174) |
| a relation column | its pair |
| a checklist | its live items, each in an automatic stamp just above the item's own last one, not the list's: a restore of the list brings back every item but those deleted by hand |
| a page or a database | its sub-pages at every level; the task of any of these pages that is a database row, in an automatic stamp just above the deletion's (R163) |
| the task of a database row | its row, and what a page takes; the task itself goes in the automatic stamp (R163) |
| a label | nothing; it comes off the items, trackers and checklists that carried it, or a label merged into it, in an automatic stamp just above the deletion's (R116) |

**Evidence:** Each kind's `delete` and `restore` in :data; a task's subtasks are read from `TaskTree`, at every level (R51).

**Acceptance:** `VocabularyTest.everyDeletableKindGoesToTheTrashComesBackAndIsDeletedForever` takes each kind to the Trash, back, and out for good. What the deletion took comes back, and what was deleted by hand before does not, in `ItemCasesTest.aRestoredTaskBringsBackTheSubtasksItsDeletionTookAndNotOneDeletedBefore`, `FolderSyncTest.aSecondLevelMadeApartGoesWithTheTopTask_SPEC_R51` (at every level), `HabitCasesTest.aRestoredTrackerBringsBackTheHabitsAndGoalsItsDeletionTook`, `PageCasesTest.trashTakesSubPagesAndRestoreBringsBackOnlyThoseTrashedTogether` and `ChecklistChartTest.anItemDeletedByHandComesBackFromTheTrashAndAListsRestoreTakesBackOnlyWhatItsDeletionTook`. What it took comes back in `ReminderCasesTest.aRestoredStandaloneReminderFiresAgainWithTheReminderItsDeletionTook`, `TimeCasesTest.chronicleActivityDelete_anActivityGoesToTheTrashWithItsTimeAndIsDeletedForeverOnlyFromThere`, `CanvasCasesTest.aRestoredCardBringsBackItsLinesAndChildrenAndOneDeletedForeverIsGone`, `JournalLinksTemplatesTest.aRelationNeverChangesTypeAndGoesWithItsPair`, `DatabaseCasesTest.trashingADatabaseTakesItsRowsAndDeletingItForeverTakesEverything`, `RowTasksTest.deletingTheTaskTrashesTheRowAndTheRowCarriesItsTask` and `LabelCasesTest.aRestoredLabelIsBackOnWhatItsDeletionTookItOffAndOneDeletedForeverReadsAsNone`.

**Since:** 2026-12-26 · builder · a task takes every subtask under it and brings each back (R51), to be confirmed by the owner

### D-R31 · Delete forever

**Rule:** Delete forever is the purge of R27, and it travels; what hangs off a row by a foreign key goes with it. Delete forever refuses a live row, for every kind of R29's table. A purge from a peer is the import's own and applies to a row live here too.

**Acceptance:** `VocabularyTest` checks that Delete forever of a live row of each kind is refused.

**Since:** 2026-12-26 · owner · answer 22 of `decisions/21-rule-answers.md`, wording the builder's

### D-R253 · The Trash

**Rule:** The Trash lists every deleted element that stands on its own, by kind and the latest deleted first (`TrashRepository`); a deleted part (a subtask deleted with its parent, a database's property, a canvas card) stays in its whole's own trash, and a subtask deleted by hand is a row of its own. Empty Trash deletes forever the rows the Trash showed when it was held, each by the deletion it showed, never a deletion that came in after (one read by a sync, or a row restored and deleted again), and passes over a row that went already with its tracker or its parent page. Restoring a habit whose tracker is in the Trash restores the tracker first (R30), and a label whose name a live label has taken stays in the Trash, saying so (R116).

**Why:** M1 step 5: the Trash of T1.8. Empty Trash purges what the Trash showed (R29), so listing every kind keeps it from leaving one behind unseen; taking only what was shown keeps a sync from slipping a deletion in between the look and the hold. In M1 a habit's tracker is made with it and never shown on its own, so a habit waiting for a tracker the person cannot see would never come back.

**Values:**

| Choice | Value | Provisional |
|---|---|---|
| the groups | Items, Habits, Labels; then Trackers, Activities, Checklists, Pages, Charts | the last five: yes |
| a row | its name, or with none a journal day's date ("2026-10-05") and "Untitled" for anything else, then "Deleted today", "Deleted yesterday", "Deleted 28 Nov", by the day it went here; the year when not this one | "Untitled", the year: yes |
| Empty Trash | "Hold to empty Trash", top right of the list, held for 1 s | the time: yes |
| selecting | press and hold a row, or the edit glyph; a header of the close glyph and "1 selected", Restore, and Delete forever held; under 360 dp the two on a second line | the width: yes |
| the line | "Kept until you empty it. Restore or delete forever from a selection: press and hold a row, or" the edit glyph | no |
| a label kept back, an empty Trash | "Errands kept in the Trash: another label has its name now", "Nothing in the Trash." | yes |

**Evidence:** T1.8 and M1's Trash (`docs/m1-phone-app.md`, `docs/screens/m1/trash-m3-light-412.png`, `trash-select-m3-light-412.png`). Built 2026-12-13: `TrashRepository`, `TrashScreen`, `HoldButton`. Not checked: a phone; a Trash of thousands of rows; restoring a subtask whose parent is in the Trash, which R30 refuses and which stops a selection's restore at that row (no screen makes a subtask yet).

**Acceptance:** `TrashTest` lists every kind by group and the latest first, a journal day with no name by its date, a task, a page and a chart with none as "Untitled" (`whatHasNoNameIsListedAsUntitled_SPEC_R253`), empties only what was shown and by the deletion shown, a lone habit too, passes over a habit gone with its tracker, restores a habit's tracker with it, and keeps a label whose name was taken. `TrashScreenTest` says the day each row went, groups the rows, empties on a hold but not a tap and only what was shown, selects on a long press, restores the selection, names a label kept back, deletes forever on a hold, and drops the actions to a second line at 320 dp.

**Since:** 2026-12-26 · builder · an unnamed journal day listed by its date, whatever else has no name as "Untitled"; the rest 2026-12-15 · builder · to be confirmed by the owner

### D-R32 · The device id

**Rule:** The device id lives in its own file, written atomically, and is not a setting. An unreadable file is set aside and a new id made. The file is excluded from Android Auto Backup and device transfer, so two devices never share an identity.

**Evidence:** ADR 09; ADR 13 requirement 5 (`decisions/verify/13-folder/workload.md`). The manifest names `res/xml/backup_rules.xml` (Android 11) and `res/xml/data_extraction_rules.xml` (Android 12 on), which exclude `device-id` in the `file` domain (R204), 2026-11-26. Not checked: a backup restored to a second phone.

**Acceptance:** `SyncStorageTest.anUnreadableDeviceIdIsSetAsideAndReplaced` sets an unreadable id file aside and makes a new id; `AndroidBackupRulesTest` finds the file excluded from Auto Backup, cloud backup and device transfer.

**Since:** 2026-11-26 · builder · migrated

### D-R33 · The composition root

**Rule:** `com.hazia.factotum.data.Factotum` builds every repository over one database and sync over one folder, and runs the after-import rules in the order below. It publishes pictures before an export and fetches them after an import (R170), and has rows' tasks follow a local write that can change which pages are rows (R167).

**Values:**

| Order | After-import rule |
|---|---|
| 1 | labels merge (R113) |
| 2 | a tracker's choices come back or merge into the first (R203) |
| 3 | finished timers end (R105) |
| 4 | row-task clashes settle (R164) |
| 5 | pages keep their replaced text and revive (R143, R145) |
| 6 | options and cards settle (R154, R174) |
| 7 | rows' tasks follow (R163) |
| 8 | standalone reminders settle (R59) |

**Acceptance:** Every two-device test runs through `Factotum` (`World.Device` delegates to it).

**Since:** 2026-12-26 · builder · rows' tasks follow a local write without a call; the rest 2026-12-15 · builder · to be confirmed by the owner

### D-R34 · Recovery re-reads its own files

**Rule:** A database made anew after a corrupt one was set aside reads this device's own folder files on its first import, so its data and settings come back with no peer. Its DEVICE settings go back to their defaults.

**Evidence:** ADR 09; `DatabaseRecoveryTest` checks the recovery order. `FolderSync` reads this device's own files while the database holds no known-tables row, and writes that row only once the import's read is done, so the first import is the first one that finishes, in whichever run; a database file lost by hand comes back the same way (2026-11-26). A line from its own files no newer than the version the device holds is skipped (`Merger.import`, `own`): no peer has seen it, so taking it as agreed would hide a later clash, and taking an older one as a peer's would ask about the device's own two edits (ADR 01), as for a device that wrote before its first import; `ResolutionTest.aDevicesOwnChangeReadBackDoesNotHideALaterClash` and `aDevicesTwoOwnChangesReadBackAskNothing` kill `a device's own change read back moves its base`, the second also `a device's own older change read back is asked about`, and `FolderSyncTest.anAnswerSettlesTheQuestionOnBothDevices` kills `own files are read as a peer's` (slice `r205`). `SettingsCasesTest.aRecoveredDeviceGetsItsRowsBackFromItsOwnFilesAndItsDeviceSettingsStartAtTheirDefaults` and `SyncPassTest.aRecoveredDatabaseGetsItsRowsBackAtTheFirstPassThatKnowsTheFolder` kill mutant `a recovery reads only peers` (slice `gapA`); `SyncPassTest.aFirstImportStoppedPartWayReadsItsOwnFilesAgain` kills `the first import is marked before it reads` (slice `r205`).

**Acceptance:** `SettingsCasesTest.aDeviceWhoseDatabaseWasRecoveredGetsItsSettingsBackFromItsOwnFiles` recovers a device alone and finds its PERSONAL settings again, and `aRecoveredDeviceGetsItsRowsBackFromItsOwnFilesAndItsDeviceSettingsStartAtTheirDefaults` finds its rows again and its DEVICE settings at their defaults. `SyncPassTest.aRecoveredDatabaseGetsItsRowsBackAtTheFirstPassThatKnowsTheFolder` finds them at a later run, and `aFirstImportStoppedPartWayReadsItsOwnFilesAgain` after a first import stopped part way. `ResolutionTest.aDevicesOwnChangeReadBackDoesNotHideALaterClash` still asks about a peer's later change after the device reads its own back, and `aDevicesTwoOwnChangesReadBackAskNothing` asks nothing about the device's own two edits.

**Not:** A recovery flag held in memory for the run that recovered: on Windows that run knows no sync folder, since `sync_folder` was in the corrupt database, so the flag ended with it and the device's own files were never read.

**Since:** 2026-11-26 · builder · migrated

### D-R35 · Device logs in the folder

**Rule:** Each device writes only under `devices/<device-id>/`, so ordinary use makes no conflict copies. An export appends the versions written since the last export, including versions imported from peers, to log segments, and every few segments the device writes a snapshot and deletes its older segments, with the values below. Every folder write replaces the whole file atomically (R36).

**Why:** With ADR 01's merge every layout that delivers every version is lossless, so the layouts differ in cost and risk. At one year of data, rewriting each device's whole state costs hundreds of MB of writes a day (Chronicle's snapshot 900 MB/day, Tendril's per-area files 411 MB/day); shared files produce conflict copies and lose a wiped device's losing edit; one file per row passes Android's 10,000-file slowdown within a year.

**Values:**

| Parameter | Value |
|---|---|
| segment | `log-<seq>.jsonl`, up to 16 KiB, or one longer record alone |
| snapshot | `snapshot-<seq>.jsonl`, one record per line, every 64 segments |
| export delay | 30 s after the last local write |
| a first export | starts at number 0, so two devices under one id clash on their first file (R37) |
| a folder emptied by hand | the next export goes on past the highest number this id wrote (`sync_written`), so a name a peer read part way is not written again (R40); with the database lost too it starts at 0, and R40's check reads such a file from its start |

**Evidence:** ADR 13 (`decisions/13-folder.md`), measured with `tools/folder_sim.py`. `FolderSync` in `com.hazia.factotum.data.sync`; `tools/mutants.py`, slices `13` and `folderreset`. Not built: the export 30 s after a change; each app exports in its sync pass (R45, R205).

**Acceptance:** The 4 cases of `decisions/cases/13-folder.jsonl` pass through the real importer and exporter under a Syncthing double (`FolderSyncTest`), and so do `aFolderEmptiedByHandGoesOnPastTheNamesItWrote` and `aFolderEmptiedInPartDoesNotLowerTheNamesItGoesOnFrom`.

**Not:** `snapshot.json`, ADR 13's name: the sequence number in the name tells a reader a snapshot is new without opening it.

**Since:** 2026-12-26 · owner · a record longer than 16 KiB is a segment of its own; before, not said, agreed

### D-R36 · Folder requirements

**Rule:** Whatever is synced, the folder meets the five requirements below.

**Values:**

| Requirement | Detail | Rules |
|---|---|---|
| Firing a reminder writes nothing that syncs | fire bookkeeping is device state; occurrences come from the rule | R56 |
| Exports are debounced | the database may be written on every keystroke | R35 |
| Every folder write is an atomic replace | temp file, then rename; where Android's SAF cannot, the reader tolerates a torn file | R40 |
| Synced files are compact JSON | never pretty-printed | R35 |
| The device-id file is excluded from Android Auto Backup and device transfer | two devices never share an identity | R32 |

**Evidence:** `decisions/verify/13-folder/workload.md`. `firings()` only reads; `FolderSyncTest.aReminderFiringLeavesTheOutboxEmpty` kills mutant `a firing writes its reminder` (`tools/mutants.py`, slice `gapA`), 2026-11-21. The Android backup rules exclude the device-id file (R32, 2026-11-26). Not checked: `exportAfterQuiet` has no production caller (R38).

**Acceptance:** `ExportTimingTest.aBurstOfWritesExportsOnceThirtySecondsAfterTheLast` (debounce), `DirectorySyncFolderTest.aReplaceLandsWholeAndLeavesNoTemporaryFile` (atomic replace), `RecordCodecTest.aRecordIsOneCompactLine` (compact JSON) and `FolderSyncTest.aReminderFiringLeavesTheOutboxEmpty` (a firing writes nothing) pass. In each shell, every export after a local write starts through `exportAfterQuiet` (R38); the only other production calls to the export close a sync pass: the phone's (R45) and Windows' (R205). The Android manifest's `dataExtractionRules` and `fullBackupContent` both exclude the device-id file (R32).

**Since:** 2026-12-15 · owner · agreed rewording, 2026-11-26; the Acceptance brought up to date 2026-12-15

### D-R37 · Conflict copies

**Rule:** Readers merge, then delete, any `.sync-conflict-` copy. A copy in a device's own folder also makes it re-read its own files, because the side that won the clash is not its own writing, and leaves it owing a new id, held in its database from before the copy is deleted until the device runs under another id. The shell then writes a new id and builds the data layer again over the same database and folder, and the first export under the new id is a snapshot of everything the device holds.

**Why:** A conflict copy in a device's own folder means a cloned device id, and only a new id for one of the two devices ends the clashes. The debt is held, not only reported, so stopping between the clash and the new id cannot lose it once the copy is gone. The snapshot is needed because what the device wrote under its old id is in no file a peer reads: the clone's writing won the clash, and the copy is deleted.

**Values:**

| Step | Where |
|---|---|
| The debt, one local row of the device id given up | `sync_id_owed` (`IdOwedEntity`, Schema 26) |
| Held before any copy in its own folder is deleted | `FolderSync.kt:132` |
| Asked by the shell at start and after each import | `Factotum.newIdOwed` (`FolderSync.kt:106`): owed only while the row names this device's id |
| A new id, moved over the old file in one step | `renewDeviceId` (`DeviceId.kt:47`) |
| The first export under another id: a snapshot of everything, then the debt cleared | `FolderSync.kt:331`, `publishAllUnderNewId` |

**Evidence:** The data layer is built as in Values (2026-11-25). The Windows sync pass asks `newIdOwed` at start and after its import and, while owed, renews and builds again (`SyncPassTest`, R205, 2026-11-26). The phone's pass renews its id the same way, at start and after the import (`devicePass`, R45).

**Acceptance:** `FolderSyncTest.aClonedDeviceIdsClashIsMergedAndTheCopyRemoved` merges and deletes a conflict copy. `FolderSyncTest.aClonedIdIsOwedANewOneUntilTheDeviceRunsUnderAnother`: after one in its own folder the device owes a new id across imports; built again under a new id it owes none, its folder starts with a snapshot, and the clone and a third device hold every row with no further clash. `FolderSyncTest.aClonedIdIsOwedBeforeItsConflictCopyIsDeleted`: an import stopped at the copy's delete leaves the debt held. `SyncStorageTest.anOwedIdOutlivesAReopen` and `SyncStorageTest.aRenewedDeviceIdReplacesTheOldOneForGood` cover the debt and the id file. Each shell asks `newIdOwed` at start and after each import and, while owed, renews and builds again.

**Not:** Factotum swapping its own id, clock and sync in place: every repository's writer would need a replaceable clock. Only reporting the clash: a stop before the new id would forget it until the next clash.

**Since:** 2026-12-15 · owner · Evidence brought up to date by the builder 2026-12-15; the Rule unchanged since 2026-11-26 (agreed rewording)

### D-R38 · A local outbox decides what to export

**Rule:** Every local write, and every import that changes a row, queues the row in a local outbox. Triggers on every synced table and on the purge registry queue it, so no write path can forget the outbox. The export starts from the queue through `exportAfterQuiet`.

**Evidence:** Not built: starting the export from the queue; each app exports in its sync pass (R45, R205). It needs the app's process wiring, which must not let an export write a snapshot while a read again is owed (R28).

**Acceptance:** A write through any repository, and an import that changes a row, each leave the row queued for export.

**Not:** A stamp cursor: a version imported from a peer can carry an older stamp than anything this device has exported.

**Since:** 2026-12-26 · builder · Evidence: the export from the queue is not built; the Rule unchanged since 2026-10-02

### D-R39 · Imports in chunks

**Rule:** An import commits in chunks of at most 2,000 lines, each one transaction holding the merge, the read position it reached and the clock. What a chunk can touch is loaded first, merged in memory by the synchronous merge in `:core`, and written back.

**Why:** A peer's 16 MB snapshot then never holds the write lock for long, only one chunk's records and rows are in memory at a time, and a crash only means the rest is read again.

**Evidence:** The file itself is held whole: `FolderSync.readFiles` reads it into one byte array, and `completeLines` makes a string of every line before the first chunk is merged (read 2026-12-25). Not checked: how much memory a 16 MB snapshot takes on a phone.

**Acceptance:** `FolderSyncTest.aBigFileIsMergedInChunksEachWithItsReadPosition` stops the import of a file of 2,500 lines after its first 2,000, finds the read position there, and resumes to the end.

**Since:** 2026-12-25 · builder · the Why claims memory only for a chunk's records and rows, as the file is read whole

### D-R40 · Read positions

**Rule:** Read positions are per file, in bytes, and local to the device. A peer file is read only once it has grown, a last line with no newline is left for a later read, and a file that shrank (a torn SAF write), or no longer starts with the bytes read (written again under its name, as by a device whose folder was emptied by hand), is read again from the start.

**Evidence:** `FolderSync.readFiles` reads a shorter file from its start; `FolderSyncTest.aFileThatShrankIsReadAgainFromTheStart` kills mutant `a shrunk file read from the old position` (`tools/mutants.py`, slice `gapA`), 2026-11-21. Since Schema 33 a position also holds `read_hash`, a 64-bit FNV-1a hash of the bytes before it (`headHash`), and a file whose first bytes no longer hash to it is read from its start: `aFileRewrittenUnderANameReadPartWayIsReadFromItsStart` kills `a file rewritten under its name is read on from the old position` and `a read position holds the hash of the wrong bytes` (slice `folderreset`). Not covered: a file rewritten to exactly the size read is not opened until it grows, as any unchanged file is not; a device on this version never writes one (R35).

**Acceptance:** `FolderSyncTest.aPeerFileIsReadOnlyWhenItHasGrown`, `aLineStillBeingWrittenWaitsForItsNewline`, `aFileThatShrankIsReadAgainFromTheStart` and `aFileRewrittenUnderANameReadPartWayIsReadFromItsStart` pass.

**Since:** 2026-11-24 · owner · agreed rewording

### D-R41 · Lines this version cannot read

**Rule:** A line this version cannot read, or a row that does not fit its table (missing groups, wrong value types), is skipped. When the set of synced tables or the schema version changes in an upgrade, the read positions are dropped and every peer file is read once more, so a group an older version read past in a table it had is applied too. A line the database refuses is applied again one line at a time; one refused with its parents present is dropped and counted as skipped, never kept waiting.

**Why:** Peers' snapshots and segments hold their whole state, so a record for a table this version lacked is applied after the upgrade, and nothing skipped is lost.

**Evidence:** A field added to a group an older version has is dropped there on the way, and the group sent on under the same stamp. The same stamp is the same write, so `Merger` fills in what is empty here from the line that still has it, but for the app's own stamps, which two devices can each write.

**Acceptance:** `FolderSyncTest` skips an unreadable line, applies it after the table set changes, applies a group an older version dropped after the schema changes (`aGroupAnOlderVersionReadPastIsAppliedAfterTheUpgrade`, mutant `a new schema reads no file again`), fills in the fields one dropped from a Log and a completion (`fieldsAnOlderVersionDroppedAreBackAfterTheUpgrade_SPEC_R41`), and drops a line that breaks its table's rules.

**Since:** 2026-12-30 · owner · Evidence and Acceptance brought up to date by the builder; the Rule unchanged since 2026-12-02

### D-R42 · A row whose parent has not arrived waits

**Rule:** Each table names the parents a row needs (`RowTable.parents`); before a chunk is applied, a line whose parent is neither here nor in the chunk is kept once in `sync_waiting`. After every import the waiting lines whose parents have arrived are applied, a line whose parent was purged is dropped, and one refused because its parent is itself still waiting goes on waiting. Foreign keys are deferred, and a snapshot lists parents first.

**Why:** Sync gives no order between files, so a subtask or a completion can arrive before its parent; a purge of the parent already meant the cascade.

**Acceptance:** `FolderSyncTest.aSubtaskThatArrivesBeforeItsParentWaitsForIt` and `aCompletionThatArrivesBeforeItsItemWaitsAndIsDroppedOnceTheItemIsPurged`: a line waits, applies once its parent arrives, and is dropped once the parent is purged. `aReminderWaitsWhileItsHabitWaitsForTheTracker` and `aChainOfPagesWhoseTopHasNotArrivedWaitsWhole` keep a line whose parent waits too, and `aRefusedLineCostsNoPageListedBeforeItsParent` drops only the line its table refuses (`tools/mutants.py`, slice `fe_store`).

**Since:** 2026-12-26 · builder · a line whose parent is itself waiting is kept, not dropped

### D-R43 · A deleted row takes its merge state

**Rule:** A trigger clears a deleted row's local merge state (its base and pending questions), whether the merge removed it or a foreign key's cascade did.

**Acceptance:** Purging a row with a pending question leaves no base or question behind.

**Since:** 2026-10-02 · builder · migrated

### D-R44 · Tables reach the importer through RowTable

**Rule:** Each synced table reaches the importer through one `RowTable`. A snapshot is written while paging `RowTable.all()`, without holding every row at once.

**Evidence:** Not checked: paging `RowTable.all()` is not built.

**Acceptance:** Every synced table of R18 has its `RowTable`, and a snapshot of a large table is written with bounded memory.

**Since:** 2026-10-01 · builder · migrated

### D-R45 · Folder implementations

**Rule:** The folder is `DirectorySyncFolder` on Windows and in app storage, and `SafSyncFolder` on Android's shared storage, over a tree the system folder picker granted, whose read and write grant the app keeps across restarts. SAF cannot rename onto a name in use, so every file is written whole under a temporary name first; a file that exists is then set aside under an old name, the new one renamed into place and the old one deleted, and a swap a stop left part way is settled as the values say, so no reader meets a file cut short. The Android app syncs at each start and each return to the foreground, and only once a folder is chosen.

**Values:**

| Who meets a swap left part way | What it does |
|---|---|
| the device the directory belongs to, when it next reads it, or an Android device that next writes that file | finishes or undoes it |
| another Android device | changes nothing, and takes the file set aside for the missing one |
| a Windows device | leaves the set-aside copy as it is, and finds no file of that name: a log's lines are read once the phone's next pass has finished the swap, and a picture it holds is written again |
| an Android device's pass, in the pictures' directory, which every device writes | deletes a copy set aside whose file is in its place, and leaves one whose file is missing |

**Evidence:** Built 2026-11-30: `SafSyncFolder` (`data/src/commonMain/kotlin/com/hazia/factotum/data/sync/SafSyncFolder.kt`) over `Documents`, which `ContractDocuments` gives through `DocumentsContract` with the write mode `wt`; `AndroidDataLayer.syncPass` runs `devicePass` from `FactotumApplication` each time the app comes to the foreground, the first start included (`ProcessLifecycleOwner`; in a process an alarm started before the phone's first unlock, R60, the app's own count of its screens, as that library counts only from the unlock on). Android's external storage provider renames onto a name in use by taking a new one, `name (1)`; `SafSyncFolderTest` runs over `SafDocuments`, a model of that whose renamed documents take new ids, as path-named ones do, and whose writes can be stopped part way; `aReplaceStoppedAtAnyPointLeavesTheOldFileOrTheNewOneWhole` stops a replace at each of its changes and kills mutants `an existing file written in place` and `a swap stopped part way is not healed`; `anotherDevicesHalfDoneSwapIsReadWithoutTouchingItsFolder` and `aDeletedFileIsNotReadAgainFromItsOldCopy` kill `a reader heals another device's swap` and `a delete leaves the old copy`, and `ImagesTest.aPassClearsTheCopySetAsideForAPictureInItsPlace_SPEC_R45` kills `an old copy left beside its picture` and `a swap another device has not finished cleared` (slice `fe_store`), and the others kill `an existing file renamed over`, `the old copy deleted by its id before the rename` and `a temporary file left behind is doubled`; `DevicePassTest.aTaskWrittenOnOnePhoneReachesAnotherThroughTheFolder` kills `the phone's pass never exports`, and `anUnreachableSyncFolderIsReportedAndTheBackupStillRuns` kills `an unreachable sync folder stops the pass` (`tools/mutants.py`, slice `r45`). The pass takes a new id as R37 rules, at start and after the import (`aClonedIdFoundByTheImportIsRenewedAndEverythingPublishedUnderTheNewOne` kills `a clone the import finds keeps its id`); the backup folder is chosen with the same picker (R215) and saved through `AndroidDataLayer.chooseBackupFolder`, which is `Backups.chooseFolder`. On the OnePlus 9 Pro (Android 14), 2026-12-01: a folder made and chosen in the system folder picker was kept across a force-stop and a restart; a PC device's log pushed into it was imported (1 row changed), and the phone wrote its own log through SAF, then, after the swap replaced the write in place (2026-12-01), swapped it for one with a second row through the real provider's renames: two whole lines, and no `.old-`, `.tmp-` or `name (1)` file left; the PC read the phone's log back; the folder deleted, the next pass said it could not be reached, made nothing and went on. A task captured and ticked on the 9 Pro reached the PC's database through its log on 2026-12-13 (`docs/m1-phone-app.md`, the builder's check). Not checked: a grant revoked in Settings.

**Acceptance:** `DirectorySyncFolderTest`, `SafSyncFolderTest`, `DevicePassTest`, `ImagesTest.aPassClearsTheCopySetAsideForAPictureInItsPlace_SPEC_R45`, `SyncPassTest.aLogAPhoneHasSetAsideIsReadOnceItsSwapIsFinished_SPEC_R45` and `FactotumApplicationTest.startedBeforeTheFirstUnlockEachReturnToTheAppStillSyncs_SPEC_R45` pass; on the phone, a folder chosen with the system folder picker carries a change to the PC at the next pass.

**Not:**
- Writing a file that exists in place: a write stopped part way leaves it cut short, the next export builds on what is left, the lines cut off reach no peer until a snapshot, and a peer that had read past the cut resumes mid-line (review, 2026-12-01).
- Deleting the old file before renaming the new one in: a stop between the two would leave neither under its name. The swap sets the old one aside first, so whichever is whole can be put back. Between its first two renames the file is missing for a moment, which Syncthing may carry to peers as a deletion followed by the file again.
- Finishing a swap found in another device's directory: Syncthing would carry the reader's renames and deletes back to the device still writing there.

**Since:** 2026-12-26 · builder · a return to an app started before the phone's first unlock syncs too; what each device does with a swap left part way

## 5. Items

### D-R46 · One item table

**Rule:** Tasks, events, standalone reminders, habits and activities are rows of one `item` table, told apart by `kind`: TASK, EVENT, REMINDER (R53), HABIT (R80) and ACTIVITY (R97). Rules keep each kind's columns on that kind.

**Evidence:** ADR 02 (`decisions/02-task.md`); `com.hazia.factotum.data.item`.

**Acceptance:** The 9 cases of `decisions/cases/02-task.jsonl` pass as tests against the real database: eight in `ItemCasesTest`, and `tendril-reminder-fk` in `ReminderCasesTest`.

**Since:** 2026-10-02 · owner · migrated

### D-R47 · Names in code

**Rule:** The code calls a row of `item` an `Item`, and Chronicle's logged value a `TrackerReading`; neither is called an Entry.

**Evidence:** ADR 02. Chronicle's `EntryEntity` became `tracker_reading`.

**Acceptance:** No class, table or column in `core/` or `data/` that stands for a row of `item` or a tracker reading has Entry in its name; `MaskingEntry`, `HabitEntry` and `OutlineEntry` name other things.

**Since:** 2026-12-26 · owner · only an item or a tracker reading may not be called an Entry; before, nothing might, agreed

### D-R48 · Item field groups

**Rule:** An item's columns merge in the eight groups below, and only the schedule group asks a person on a clash (R23). Every other group merges silently, the later write standing.

**Values:**

| Group | Columns | On a clash | Rules |
|---|---|---|---|
| schedule | dates, times, `due_date`, `deleted_at`, recurrence, `pause_from`, `pause_until`, `duration_min` | asks | R62, R85 |
| status | `status`, `importance`, `capacity_rank` | merges silently | R52 |
| details | `kind`, `title`, `parent_id`, `tracker_id`, `block_id`, `icon`, `color`, `sort_order` | merges silently | R85, R97 |
| labelled | `label_id` | merges silently | R111 |
| picture | `picture`, `picture_width`, `picture_height`, `picture_keep`, `picture_day` | merges silently | R220 |
| if | `if_id`, read only from a peer older than Schema 32 | merges silently | R221 |
| energy | `energy` | merges silently | R222 |
| notes | `notes` | merges silently | R259 |

**Evidence:** ADR 02 names schedule and status; the details group was the builder's, confirmed by the owner on 2026-11-24. Columns checked against `ItemEntity.toRow` in `ItemTables.kt` on 2026-12-15. `FolderSyncTest.theDetailsAndStatusGroupsChangedOnTwoDevicesMergeWithNoQuestion` kills mutant `details and status ask` (`tools/mutants.py`, slice `gapA`), 2026-11-21.

**Acceptance:** `FolderSyncTest.anAnswerSettlesTheQuestionOnBothDevices` asks for a schedule clash, and `theDetailsAndStatusGroupsChangedOnTwoDevicesMergeWithNoQuestion` merges the details, status and notes groups changed on two devices with no question, the later write standing.

**Not:** Keeping a replaced item title in History with a notice, as a page title is kept (R143): the owner chose the silent merge on 2026-11-24. Asking a person on a title clash: a question for a rare, small clash.

**Since:** 2026-12-20 · builder · the notes group added (R259); before, 2026-12-15 · builder · brought into line with the code and the later rules, to be confirmed by the owner; before, 2026-11-24 · owner · agreed rewording

### D-R49 · Kind rules are triggers

**Rule:** The rules that keep each kind's columns on its kind are BEFORE INSERT and BEFORE UPDATE triggers (`SchemaTriggers`) that refuse a row breaking them; a missing value breaks a rule, as the rules sit in `COALESCE`, so a task with no status is refused. They are dropped and made again on every open, so an upgrade never keeps an old body.

**Why:** Room cannot declare a CHECK constraint.

**Acceptance:** `ItemCasesTest.sharedEventHasNoTaskState_theDatabaseRefusesIt` and `theKindRulesHoldAfterAReopen` (updates), `PlannerCasesTest.plannedAndBlockRulesHold` (inserts), `HabitCasesTest.aTaskWithoutAStatusIsRefused`, `ReminderCasesTest.aStandaloneReminderNeedsATime` and `TimeCasesTest.activitiesKeepTheirOrderAndTheirColumnsStayTheirs` pass.

**Since:** 2026-10-02 · builder · migrated

### D-R50 · The completion log

**Rule:** Resolving an occurrence writes a `completion` row, DONE or SKIPPED, naming the occurrence by its date-time (the series' own, or an added one's), so two occurrences on one day are resolved apart. Two devices resolving one occurrence leave two rows, and reads take the later stamp per occurrence. When the time of a series with no more than one occurrence a day changes, what was done, skipped, moved or changed on a day stays so: a completion, a habit's Log (R88) or an edit of one occurrence (R71) whose date-time the changed series lacks is read as naming the series' occurrence of the same personal day (R94), unless it names an added one.

**Values:**

| After a change of time | What holds |
|---|---|
| once a day at 08:00, done today, then set to 20:00 | today stays done and does not ring at 20:00; tomorrow rings at 20:00 |
| several times a day, before the change or after it | only the times that stay the same keep what was done, skipped or moved |
| to be done again on the day of the change | the person puts today back by hand first |

**Evidence:** Owner, 2026-12-26 (answer 8); going by the personal day and not the date is the builder's, to be confirmed by the owner. `ItemRepository.outcomes` takes the later stamp; Today and the reminders ask only whether an occurrence is resolved (`TodayRepository`, `ReminderRepository`). `Series` in `Series.kt` is the one place that matches a completion, a Log or an edit to an occurrence. From Schema 37 each says, beside its date-time, the personal day it was the series' only occurrence of, or that it was one of several (`occurrence_day`, and `day` in an edit's `changes`); a completion or an edit that does not say, from an older version, is read as the only one of its day.

**Acceptance:** `FolderSyncTest.oneOccurrenceResolvedOnTwoDevicesReadsOneResultTheLater` resolves one occurrence on two devices, keeps two log rows and reads one result, the later. `TodayTest` ticks a daily task at 08:00, sets it to 20:00, finds it done today and puts it back, and does the same for one skipped and one moved; with two times a day it keeps only the time that stayed, and leaves that one open when the one done is taken away. `ReminderCasesTest` finds no firing before 20:00 the next day, and none that night for one done at 08:00 and set to 01:00 with the day starting at 04:00; `HabitCasesTest` finds the same after a Log.

**Not:** A unique key per occurrence: the second device's row would fail to import.

**Since:** 2026-12-26 · owner · answer 8 of `decisions/21-rule-answers.md`, wording the builder's

### D-R51 · Subtasks go with their parent

**Rule:** In v1 a subtask has no subtasks of its own: the app refuses to make or move one there. Deleting a task deletes every subtask under it, in the same stamp (R30). Deleting it forever removes every subtask under it through the foreign key, with their completions and its own.

**Values:**

| Made on two devices apart | What happens |
|---|---|
| a task put under another that the other device puts under a third | both moves stand: the lowest shows directly under the top one, and Delete takes it too |
| two tasks each put under the other | both show on their own, as two pages do (R148) |
| a task put under one that the other device ticks Done | it stays open and shows on its own until that one is open again |
| a task put under one that the other device deletes | it reads as deleted with it (R127), its reminders quiet, and is back when that one is restored |

**Evidence:** Owner, 2026-12-26 (answer 12: "One level only for v1"); the values are the builder's, to be confirmed by the owner. `TaskTree` reads the tasks' links as the values say, for Today, Search, the firings, Delete and Restore; `ItemRepository.create` and `setParent` refuse a second level; the parent key in `ItemDao.kt` takes every level on Delete forever, once a task that shows on its own has been taken out, from under a database row's task too. Known limit: a task put under one that the other device deletes forever before the two sync goes with it where it was moved, and stays, on its own, on the other device. To be settled before a screen can move a task (R263).

**Acceptance:** `ItemCasesTest.tendrilSubtaskCascade_aDeletedParentTakesItsSubtasks`, `ItemCasesTest.aRestoredTaskBringsBackTheSubtasksItsDeletionTookAndNotOneDeletedBefore` and `ItemCasesTest.tendrilSubtaskCascade_aPurgedParentTakesItsSubtasksAndCompletions` delete, restore and purge a parent with subtasks. `ItemCasesTest` also refuses a subtask under a subtask and a task with subtasks under another, and `FolderSyncTest` deletes a second level that two devices made apart, shows on their own two tasks put under each other and one put under a task ticked Done apart, finds the two with Search, and finds no firing for a task put under one deleted apart until that one is restored. `RowTasksTest.aRowDeletedForGoodLeavesATaskThatStandsOnItsOwn_SPEC_R51` deletes a row forever.

**Since:** 2026-12-30 · owner · Evidence and Acceptance brought up to date by the builder; the Rule unchanged since 2026-12-26

### O-R263 · A bundle of tasks

**Rule:** The person can gather several tasks into a bundle: a new task they name, under which the ones they picked become subtasks (R51), in the order they were listed. The bundle stands on Today in their place and counts as one task (R229), and each task in it keeps its reminders, label, length and notes. Undo, or taking a task out, lets it stand on its own again, on the day it had.

**Why:** Several small errands are often done in one outing: "Shopping trip" gathers "grocery shopping", "look for new jeans" and "buy the same shoes as last year", because the person will probably do them all together (owner, 2026-12-26).

**Values:**

| Case | What happens |
|---|---|
| what can go in | open one-off tasks with no subtasks of their own; the screen says which of those picked cannot, and why |
| what cannot | an event, a habit, a standalone reminder, a repeating task, a task that has subtasks (R51), or the task of a database row, which lives and goes with its row (R163) |
| the bundle's day | the day of the screen it is made on; from a list of several days, the earliest day among the tasks, or none when none of them has one |
| the bundle's label | the one they all carry, else none |
| the bundle ticked Done | its open subtasks are marked done with it, in one write, and Undo brings back exactly those |
| its last open subtask ticked | the bundle stays open until it is ticked |
| the last task taken out | the bundle stays, a task like any other |
| a task moved into two bundles on two devices apart | the later move stands |
| the bundle put on Someday (R227) | its tasks are not shown and their reminders are quiet with it |
| a one-off task given subtasks in another way | the same as a bundle: only its subtasks make it one |

**Evidence:** Owner, 2026-12-26 (the note on answer 19). The values are the builder's, to be confirmed by the owner. Built: `ItemRepository.bundle`, `bundleRefusals`, `setParent` and `undoMoves`, and how many of the bundle's tasks are done, which `TodayRepository` gives with its row. Not built: that count drawn on the row, the selection on Today that offers a bundle, its count (R229) and Someday (R227). Known limit: a task's parent and its title are one group (R48), so a later rename on a device that had not seen the bundle takes the task out of it.

**Acceptance:** `BundleTest` gathers three tasks under a new one, finds one row on Today and a count of 1 (R229), keeps a gathered task's reminder firing, refuses a repeating task and one with subtasks, takes everything back with Undo, takes one task out onto its own day, and marks the open ones done with the bundle and back.

**Not:** Counting short tasks together by their length: the person, not the length, says which errands are one (owner, 2026-12-26).

**Since:** 2026-12-30 · owner · Evidence brought up to date by the builder; the Rule unchanged since 2026-12-26

### D-R52 · The capacity query

**Rule:** Equipoise's capacity query gives the pending top-level tasks whose start date is one date, by `capacity_rank`, through the index `item_kind_date`, and never scans the `item` table. It reads the start date alone, so it finds a repeating task on its first date only, and a task timed before the personal day starts (R94) on its calendar date.

**Evidence:** Checked from the query plan (2026-10-01). Only `ItemCasesTest` calls `ItemRepository.capacity` and `setCapacityRank` (read 2026-12-25); Today reads its tasks with `TodayRepository.today` (R248), and R229 sizes a day without this query.

**Acceptance:** `ItemCasesTest.equipoiseCapacityQuery_oneSlotGetsTheRankOneTask` reads a day's tasks by rank, and `ItemCasesTest.equipoiseCapacityIgnoresEvents_theQueryNeverScansTheTable` finds `item_kind_date` and no table scan in the query plan.

**Not:** Removing the query with `capacity_rank` because nothing calls it: two of ADR 02's cases, which R46 keeps passing, are its.

**Since:** 2026-12-25 · builder · which tasks the query finds and leaves out, and that no screen calls it

### O-R227 · Someday and Waiting for

**Rule:** Only a task can be put on hold, as Someday or Waiting for, in a group of its own, `hold`, which merges silently; the task keeps its dates, label and reminders, shows as the values below say, and comes back as it was when the hold is cleared. The Inbox is a view, not a mark: the live, open, top-level tasks with no day, no label and no hold, one with a deadline until its day comes, when Today shows it (R248). Once a screen shows the Inbox, a captured task line with no day, time, repeat or label is saved with no date and goes there; any other line keeps the day R247 gives it.

**Why:** An item carries one label (R111), so neither can be a label without taking it, and a date cannot say "not now". With a group of its own, a hold set apart from a Done keeps both, and a line without it still reads (R41).

**Values:**

| Hold | On Today and the calendar | Its reminders | Listed in |
|---|---|---|---|
| none | as its dates say | as set | its dates' places |
| WAITING | as its dates say (R248: on its day, on its deadline, and after them in "Still open from earlier"), marked waiting; undated, not shown | as set: a date on a waited-for task is when to chase it | Waiting for |
| SOMEDAY | not shown | quiet; the app says so when the hold is set | Someday |

**Evidence:** Owner, 2026-12-05 (`docs/proposals-2026-12-05-borrowed.md`, P16) and 2026-12-26 (answer 11). That a task with only a deadline waits in the Inbox until that day is the builder's, to be confirmed by the owner: it would be in no list till then. Not built: the Inbox, and a captured line going there; the group `hold` (column `hold`) in R48; a SOMEDAY task's reminders kept quiet in R56; R248 leaving SOMEDAY out and marking WAITING; R257 leaving SOMEDAY out. Known limit: a device on a version from before it reads past the group (R41), so it shows a Someday task and rings its reminders until it is upgraded.

**Acceptance:** `TaskHoldTest` puts a dated task with a reminder on Someday and finds it off Today with its reminder quiet, then back with both when the hold is cleared; shows a Waiting for task on its date and, once missed, in the earlier days' zone marked waiting; lists the Inbox as the open top-level tasks with no day, label or hold, one with a deadline until its day; sends a captured line with no day, time, repeat or label there, and one with a label to today; refuses a hold on an event or a habit; keeps a Done on one device and a hold set apart on another; and carries a hold to a peer, kept through a line written without it.

**Not:** Labels for them (R111). Values of `status` beside DONE and SKIPPED: resolving a held task would clear its hold, and undoing that would not bring it back. The hold in the status group (review, 2026-12-05): a hold set apart from a Done would undo the Done.

**Since:** 2026-12-26 · owner · answer 11 of `decisions/21-rule-answers.md`, wording the builder's

### O-R228 · The weekly walk-through

**Rule:** The weekly walk-through, opened from Review, steps through the Inbox; what Today still has open from earlier days (R248), without what is on hold; Waiting for; Someday (R227); and next week, as the Calendar's Week shows it, where a tap on a day opens it, in that order, each step skippable and each item handled in place: dated, labelled, held, done or deleted. It writes nothing of its own beyond those edits, and one left part-way starts again at the first step. It is offered on a weekday only when the person sets one, in the PERSONAL setting `walkthrough_day`, none by default.

**Why:** The owner wants it sought, not pushed (2026-12-05); a weekly prompt only when chosen.

**Evidence:** Mindwtr's weekly review (P16, P14); Tendril's Review triage queue (R01) is the nearest source behaviour. Owner, 2026-12-05 (sought unless switched on) and 2026-12-26 (answer 15). Not built: R120 gains `walkthrough_day` (PERSONAL, none) when it is; its screen is a tier's (R187), and its last step waits for the Calendar.

**Acceptance:** `WalkthroughTest` lists each step's items in order from a fixture, a missed Waiting for task in Waiting for only, empties a step once its items are handled, writes nothing when a step is skipped, and offers the walk-through on the set weekday only.

**Not:** A weekly prompt by default (owner, 2026-12-05). The name "weekly review", which is Review's screen of graphs (T3c.1).

**Since:** 2026-12-26 · owner · answer 15 of `decisions/21-rule-answers.md`, wording the builder's

### O-R229 · How full a day is

**Rule:** Today says how full the personal day is by a weighted count against an allowance from the latest check-in that counts for that day and has an energy (R131; values below): a top-level task in the day's Agenda (R248), open or resolved, counts 1 (its subtasks nothing, so a bundle is one, R263), or 2 when its known length is over an hour and 3 over three hours, and a timed event counts by its length the same way. A known length is the length the person gave the task (`duration_min`, which a task can hold as a habit does, R85), else its usual length (R107); a whole-day event, a habit, a task on hold (R227) and a task still open from earlier days count nothing. Today says "full" when the count passes the allowance, so at the fourth task of an ordinary day, and never blocks, hides or moves anything.

**Why:** Tested on seven real days (P10): a plain count protects a low day and works without timings, the usual case, and weighing what has a known length catches a four-hour report and a two-hour appointment.

**Values:**

| The day's latest check-in that has an energy (R129) | Allowance |
|---|---|
| energy below 1/3, or a low moment (R134) | 1 |
| energy from 1/3 to below 2/3 | 3 |
| energy of 2/3 or more | 5 |
| none such | 3 |

| A day of P10 | Count | Allowance | Today says |
|---|---|---|---|
| 1. twelve 5-minute errands, an ordinary day | 12 | 3 | full |
| the same twelve in one bundle (R263) | 1 | 3 | not full |
| 2. a 4-hour report whose length is known and two small tasks | 3 + 1 + 1 = 5 | 3 | full |
| 3. a low check-in and four 30-minute tasks | 4 | 1 | full |
| 4. three tasks never timed, an ordinary day | 3 | 3 | not full |
| 5. a 2-hour appointment and three tasks | 2 + 3 = 5 | 3 | full |
| 6. no check-in, two tasks | 2 | 3 | not full |
| 7. twelve short habits and three tasks | 3 | 3 | not full |

**Evidence:** Owner, 2026-12-05 (the weighted count, on the seven days of `docs/proposals-2026-12-05-borrowed.md`, P10) and 2026-12-26 (answers 16 to 19). The thirds are the builder's: Tendril's five taps read 1, 1, 3, 5, 5 and Equipoise's three values 1, 3, 5 (R133). Built: a length on a task (`ItemRepository.setLength`). Not built: the count, the allowance and `DayLoadTest`.

**Acceptance:** `DayLoadTest` counts P10's days as the rule's table of them says, reads the allowance from the day's latest check-in by each row above and a low moment as 1, keeps the morning's allowance after a later check-in with no energy, ignores a later check-in about yesterday, takes `duration_min` before the usual length, and counts nothing for a subtask, a whole-day event, a habit, a held task or one from earlier days.

**Not:** Minutes alone: blind to untimed tasks and to a low day (P10). A count alone: a four-hour report reads as one task. Counting short tasks for less: each one still has to be started, so twelve errands fill the day unless the person bundles them (R263). "Full" at the allowance itself: three of three is a day that fits (owner, 2026-12-26). Blocking an add on a full day.

**Since:** 2026-12-26 · owner · answer 16, 17, 18 and 19 of `decisions/21-rule-answers.md`, wording the builder's

### O-R231 · Importance within Today's zones

**Rule:** "Still open from earlier days" comes in order of day, then time, then `importance` (R48), unless the person picks another order of the three, which stays picked when the app is closed and opened again. In the Agenda, timed rows come first, in order of time, so it stays a timeline; the untimed ones follow in order of `importance` (R48), higher first, then in the order they were made. A task never moves between zones for its importance, and the earlier days stay folded and neutral (decision 15).

**Why:** An important task should not sink below small ones, and a task past its date must not rise into the day, which decision 15 keeps apart.

**Values:**

| By | First |
|---|---|
| day | the earlier personal day (R94) |
| time | a task with a time before one without, then the earlier time, counted from the start of the personal day (R94) |
| importance | the higher |
| nothing left to tell two apart | the one made first |

| Case | Where |
|---|---|
| the order picked | the setting `earlier_order` (R120), one of the six orders of the three; the six are `EarlierOrder` |
| an event still running from an earlier day, in the Agenda | above the day's own timed rows, the earlier day first |

**Evidence:** do-the-thing's urgency and importance (P17); the review of 2026-12-05 found the clash with decision 15's zone; owner, 2026-12-05: yes; owner, 2026-12-25: the order of the earlier days, and that the person can change it. Built 2026-12-11 with Today (`TodayRepository.zone`, R248), the order of the earlier days 2026-12-26 (`EarlierOrder`, `Settings.EARLIER_ORDER`). Not built: a control on a screen that picks the order, and one that sets an importance.

**Acceptance:** `EarlierOrderTest` compares by each of the six orders' factors in turn, by day, time and importance unless told otherwise, and a time from the start of the day. `TodayOrderTest` orders the earlier days by the default and by an order picked, which a database opened again still has; orders the Agenda's untimed tasks by importance; keeps a 09:00 task above an important 17:00 one, an event running since the evening before above both and a 01:00 task of a day that starts at 04:00 below them; and leaves an important task from an earlier day in its own zone. `SettingsCasesTest` syncs the order picked to a second device.

**Not:** A score of urgency and importance that lifts past tasks into the day: it undoes decision 15's neutral zone.

**Since:** 2026-12-25 · owner · the order of earlier days in the owner's words, wording the builder's

### D-R247 · The capture line

**Rule:** A captured line is read by decision 17's shorthand rules and for the words below, each piece read highlighted and taken out of the title, and "Keep as text" puts any one piece back. In M1 a line makes a task, or an event with `ev`, on the day it names, else the personal day it is typed (R94), and at the time it names, else for the whole day. A line naming a kind M1 does not build, or with no title left, makes nothing.

**Why:** Capture should file a line where it was typed: a task with no day would go to the Inbox, a view M1 does not show (R227). "sat" and "sun" are English words, so only their full names count, as decision 17's safety rule keeps words people write as text.

**Values:**

| Read | As | Example |
|---|---|---|
| a kind: the line's whole first token, then a space and more text | `td` task, `ev` event; the others make nothing in M1 | "ev dentist" |
| a field marker: at a token's start, its value parsing | as below; `!`, `~`, `@`, `^` and `*every` stay in the title in M1 | "buy milk #home" |
| today, tomorrow (the first day word) | that day | "call mum tomorrow" |
| monday to sunday in full; mon, tue, wed, thu, fri | the nearest such day, today included | "call mum fri" |
| 21:00, 9am, 9:30pm (the first time word) | that time | "meds 21:00" |
| a bare hour, 7 to 23, right after the day word, with nothing but markers after it | that hour | "dentist tomorrow 9"; "buy tomorrow 8 eggs" keeps its 8 |
| a time before the day starts, with no day word or one for the day itself | the end of the personal day (R94), on the next date | "meds 01:00", typed at 22:00 with the day starting at 04:00 |
| a time before the day starts, after any other day word | that time on the date named | "taxi tomorrow 1am" |
| `#name`: a letter, then letters of any alphabet, digits, `_` and `-` | the live label of that name (R112), any case and however its accents are typed; made with R109's colour when none has it | "buy milk #home", "paper #università" |
| `*daily`, `*weekly`, `*monthly`, `*yearly` | repeats from its day, stored as the When sheet stores the same words (R249), so a day after the 28th falls on the last day of a shorter month | "water plants *weekly" |
| `*weekdays` | repeats Monday to Friday, from the first of them on or after its day; at a time before the day starts on a line for today, the end of each of those days, so the dates Tuesday to Saturday | "gym *weekdays 7am" |

**Evidence:** Decision 17 (`decisions/17-screens-t1.md`: T1.3 v4 and the shorthand rules, owner 2026-10-07; the reference matcher `tools/screens/shorthand_rules.py`); owner, 2026-12-26 (answer 10: the bare hour). `readShorthand`, `readCapture`, `Capture.schedule`, `TodayRepository.capture`. The builder's, to be confirmed by the owner: the other day and time words, which markers M1 reads, markers after a bare hour, and a time before the day starts. Not read in M1: `!`, `~`, `@`, `^` and `*every`, which stay in the title. Not checked: a phone.

**Acceptance:** `ShorthandCasesTest` passes the 51 cases of `docs/screens/t1/shorthand-cases.jsonl`, decision 17's 48 and three names with accents; `CaptureTest` reads the day, time, label and repeat words, a bare hour in "dentist tomorrow 9 #health" and none in "dentist tomorrow 3", "buy tomorrow 3 loaves" or "buy tomorrow 8 eggs", leaves kept pieces in the title, files a time before the day starts, starts `*weekdays` on a weekday, gives one at 01:00 the nights of Monday to Friday, and repeats from the 29th to the 31st through the shorter months; `TodayTest` makes a task on today from a plain line and at 01:00 for tonight, an event from `ev` on its day and time, a label once by name whichever way its accent is typed, a weekly repeat, nothing from `j`, and "meds 01:00" typed at 22:00 on the next date when the day starts at 04:00.

**Not:** Matching a kind or a date by part of a word (Vikunja read a date out of "Renovation").

**Since:** 2026-12-26 · owner · answer 10 of `decisions/21-rule-answers.md`, wording the builder's

### D-R248 · Today in M1

**Rule:** Today shows decision 15's zones under the capture line, as the values say, each ending in its own "Done today · n" that rows done or resolved as skipped fold into; an occurrence taken away with "Skip for today" leaves Today (R257). Ticking Done on a task or a standalone reminder marks a one-off done, or records a completion for its occurrence (R50), and an event has no Done (decision 02). Undo, or tapping a done row's Done, puts it back: a one-off to pending, an occurrence by deleting every live completion of it, so the deletion syncs.

**Why:** The approved Today (owner, 2026-11-30) is decision 15's zones. A completion can be written on two devices, so putting an occurrence back must take both, or the other device's would keep it done.

**Values:**

| Zone | Holds |
|---|---|
| Still open from earlier · n, folded and neutral | the one-off standalone reminders whose personal day (R94) is before today, until marked Done or deleted (whatever R55 says), and the open one-off top-level tasks whose personal day (R94), or due date when they have no start, is before today |
| Agenda | the day's top-level tasks and events, the open one-off top-level tasks due on the day, marked due and left out of the zone above, every day an event spans, and each repeating one's occurrence on the day; standalone reminders only with `show_reminders_on_day` (R55) |
| Routines | the day's open habits as Habits lists them, flat, under the energy filter (R251) |

| Case | What happens |
|---|---|
| a task planned for one day and due on another | in the Agenda on both; on its due day it shows no time, as the time is the planned day's (the builder's) |
| a task planned for the day it is due | one row, marked due |
| a repeating event | each occurrence lasts its own `duration_min`, else the series', else as long as the series' first, from its start to `end_date` and `end_time` (the builder's, to be confirmed by the owner) |
| an event over several days | on each of them; a timed one on a day only when it ends after that day's start (R94) |
| a second tap on Done before the row has moved | writes nothing |
| the day ends while Today is open | Today is read again at the next day's start |

**Evidence:** Decision 15 (`decisions/15-screens.md`, owner 2026-10-06) and M1's Today (`docs/m1-phone-app.md`, owner 2026-11-30). Built 2026-12-11: `TodayRepository.today`, `tick` and `untick`, in R231's order; a tick was seen on a phone on 2026-12-13. Built 2026-12-26 in `TodayRepository`: a task on its due day and in the earlier zone by it, a standalone reminder in the earlier zone until its Done, and the earlier zone's own done rows. Not built: a screen that marks a row due and draws the earlier zone's done rows.

**Acceptance:** `TodayTest` keeps a task from yesterday in the earlier zone until ticked; folds a ticked task into "Done today" and puts it back; resolves only today's occurrence of a daily task; deletes every completion of an occurrence and none of another's; shows a three-day event on its middle day, with no Done, and a weekly one's occurrence on each day it spans, one an edit made longer than its series too, a timed one ending at midnight on its own day alone; places a 01:00 task, and an event ending at 02:00, by the day start; writes nothing for a second tap on Done before the row has moved; shows a standalone reminder of the day only with the setting, and one of an earlier day in the earlier zone until it is Done; shows a task on the day it is due, marked due; and leaves subtasks and deleted items out. `HabitsScreenTest.todaysRoutinesZoneListsTheDaysOpenHabitsFlatAndLogsThem` passes.

**Since:** 2026-12-26 · owner · answer 6 and 9 of `decisions/21-rule-answers.md`, wording the builder's

## 6. Reminders

### D-R53 · Reminders on any item

**Rule:** Reminder rows hang off any item, and a standalone reminder is an item of kind REMINDER. A reminder row carries `alert_kind` (NOTIFICATION or ALARM), nag count and duration, sound and vibration. `mode` (EASE, SCHEDULE or ALERT), `skin` and `exact`, taken over from Mnemo, are stored and synced and change nothing: a reminder has no look of its own, its colour is its label's, as for every item, and it fires at its time (R56).

**Evidence:** ADR 03 (`decisions/03-reminder.md`); `com.hazia.factotum.data.reminder`. Not built: nag, sound and vibration: nothing sets or reads them yet, and the phone reads `alert_kind` only.

**Acceptance:** The 11 cases of `decisions/cases/03-reminder.jsonl` pass: ten in `ReminderCasesTest`, and `chronicle-standalone-repeats` in `RecurringItemTest`, where `shared-one-recurrence-home` is also checked across every synced table.

**Not:** Choosing a look for each reminder, as in Mnemo: six colour schemes to fit into screens in greys, where a label's colour already marks an item (owner, 2026-12-26).

**Since:** 2026-12-26 · owner · answer 7 of `decisions/21-rule-answers.md`, wording the builder's

### D-R54 · Reminder field groups

**Rule:** A reminder row has four groups, none of which asks a person: `alert` (the offset, anchor, alert settings and `deleted_at`), `status` (only the snooze, `snoozed_until` and `snoozed_from`), `snooze` (only its length, `snooze_min`, R226) and `upcoming` (its upcoming notice and the firing "Skip this alarm" silenced, R225). A reminder from before `snooze` or `upcoming` does not have that group until it is first set. A standalone reminder's time is its item's schedule, which does ask; each of its reminders' offsets is in `alert`, as on any item (R250).

**Acceptance:** `FolderSyncTest.aSnoozeOnOneDeviceAndAnAlertChangeOnAnotherBothStayWithoutAQuestion`, `FolderSyncTest.aSnoozeLengthReachesThePeer_SPEC_R226` and `ReminderCasesTest.theUpcomingGroupReachesThePeerAndALineWithoutItKeepsIt_SPEC_R225` pass.

**Since:** 2026-12-13 · builder · the `upcoming` group added (R225)

### D-R55 · Standalone reminders on the day view

**Rule:** Standalone reminders show on the day view only while the DEVICE_PREF setting `show_reminders_on_day` is on, and it is off by default; one still open from an earlier day shows on Today either way (R248). The day query takes the setting from its caller, with no default of its own.

**Evidence:** ADR 03; ADR 09 (owner answer 2026-10-02: DEVICE_PREF).

**Acceptance:** `ReminderCasesTest` reads the day with the setting off and on.

**Since:** 2026-12-26 · owner · answer 6 of `decisions/21-rule-answers.md`, wording the builder's

### D-R56 · Fire time

**Rule:** A reminder fires on its item's start date, at the start time (else the reminder's anchor, else 09:00), moved by its offset in wall-clock minutes. A reminder is quiet once its item is done, skipped or deleted. Computing firings writes nothing; which firings have rung is device state, kept by the shells.

**Values:**

| Case | Fires at |
|---|---|
| five minutes before 14:00 | 13:55 on any day, whatever the time zone does |
| ten minutes before, on an item whose time was taken off | 08:50 that day, as 09:00 stands in for the time |
| a time in the hour the spring change skips | later by the hour skipped (R64, R66): five minutes before 03:00 fires at 02:55, which no clock shows that day, so it rings at 03:55, after the start it announces |
| a repeating item | R70 |
| an "n a day" habit | R96 |
| an edited occurrence | R77 |

| A reminder that has rung and still shows | At the next refresh (R60) |
|---|---|
| its item is done, skipped or deleted, or the reminder removed | it goes |
| its occurrence is done, skipped or Logged, here or on another device | it goes |
| it was snoozed on another device (R57), or moved to a time still to come | it goes, and rings again then |
| a repeating item's occurrence moved, or its series given another time, one already gone too | it goes, and the next firing of the item as changed rings at its time |
| a one-off moved to a time already gone | it stays, as nothing would ring for it again |
| this database holds neither the reminder nor a purge of its item or of its row's page, as after a damaged one was set aside (R13) | it stays until it is answered, also when its item went for good with its parent or its tracker |

**Evidence:** The record of rung firings is built on Android: up to when they were read, in the `alarms` preferences (`Alarms`, R60), and which rang since the day before, in `before_unlock` (`BeforeUnlock`, R60). 09:00 is `WHOLE_DAY_ANCHOR` in `ReminderRepository` (2026-12-26). Not built: the Windows shell's record.

**Acceptance:** `ReminderCasesTest.tendrilFollowsItem_aReminderMovesWithItsTask` and `tendrilAnchorDateOnly_theDayBeforeAtNine` compute fire times from the start and from the anchor; `tendrilQuietWhenDone_aDoneTasksReminderNoLongerFires`, `aSkippedTasksReminderNoLongerFires_SPEC_R56`, `mnemoStandaloneDone_theRowStaysAndStopsFiring` and `tendrilCascade_aDeletedTaskSilencesItsReminderAndAPurgedOneRemovesIt` find no firing for an item done, skipped or deleted; `anOffsetIsWallClockMinutesOnTheDaysTheClocksChange_SPEC_R56` keeps 13:55 on both days the clocks change and reads the skipped 02:55 as 03:55; `FolderSyncTest.aReminderFiringLeavesTheOutboxEmpty` finds the firing at 13:55 and no synced row written. `ReminderCasesTest` takes the time off an item with a reminder 10 minutes before, and it fires at 08:50. `ReminderCasesTest.aRungOneOffIsAnsweredOnceItsItemIsDoneSkippedOrDeleted_SPEC_R56` and `aRungOccurrenceIsAnsweredByItsOwnResolutionOnly_SPEC_R56` tell a rung firing that is answered from one that is not, `anUnknownReminderIsNotAnsweredAndAPurgedOneIs_SPEC_R56` one never held from one purged with its item or its row's page, `AlarmsTest.aReminderShowingGoesOnceItsOccurrenceIsDone_SPEC_R56` and `anAlarmSnoozedOnAnotherDeviceGoesHereAndRingsAgain_SPEC_R57` take its notification down, and `anAlarmOfAReminderThisDatabaseNeverHeldRingsOn_SPEC_R56` leaves it up; `AlarmsTest.aFiringInTheHourAClockSkipsRingsOnceAfterIt_SPEC_R56` rings one in the hour a change of the clocks skips, once.

**Since:** 2026-12-26 · owner · answer 5 of `decisions/21-rule-answers.md`, wording the builder's

### D-R57 · Snooze syncs

**Rule:** A snooze is stored as `snoozed_until` in the reminder's status group, and it syncs. It holds for the firing it snoozed and never overwrites the next occurrence or changes the item's schedule; once the item is rescheduled or the reminder retimed, the reminder fires at its new time.

**Evidence:** ADR 03; Mnemo's reminders behave the same when a reschedule replaces the next fire. A snoozed firing names the firing it snoozed (`Firing.of`, 2026-12-01), so snoozing it again holds: named by its snooze time, which is no firing of the reminder, the second snooze was read as stale and the alarm skipped to the next day (review, 2026-12-01). `ReminderCasesTest.aSnoozedFiringSnoozedAgainMovesAgain` kills mutant `a snoozed firing stands for itself` (`tools/mutants.py`, slice `r57`); the Android alarm snoozes by `Ring.of`.

**Acceptance:** `ReminderCasesTest` snoozes on one device, reads the snooze on the other, then reschedules and gets the new time; `aSnoozedFiringSnoozedAgainMovesAgain` snoozes a snoozed firing again and gets the later time.

**Since:** 2026-12-01 · owner · migrated

### D-R58 · A reminder needs a start date

**Rule:** The repository refuses a reminder on an item with no start date, taking the start date away from an item with live reminders, and adding a reminder to a deleted item. A synced reminder whose item lost its date on another device is kept, and does not fire.

**Acceptance:** `ReminderCasesTest` is refused in each of the three cases and keeps the synced reminder silent.

**Not:** A trigger: it would drop a synced reminder whose item lost its date on another device.

**Since:** 2026-10-02 · owner · migrated

### D-R59 · A standalone reminder's last reminder

**Rule:** Deleting a standalone reminder's last reminder deletes its item, which would otherwise sit unseen, never firing; an import that leaves a live one with no live reminder, as when two devices each removed one of its last two, brings back the one removed last, the same on every device. "Keep both" on a clash over a standalone reminder copies its reminders onto the new item, so both times fire.

**Acceptance:** `ReminderCasesTest` deletes the last reminder; `FolderSyncTest.keepingBothTimesOfAStandaloneReminderKeepsBothFiring` keeps both on a clash; `FolderSyncTest.aStandaloneRemindersLastTwoRemovedOnTwoDevicesLeaveTheOneRemovedLast_SPEC_R59` removes one of the last two on each of two devices and both keep the same one.

**Since:** 2026-12-26 · owner · Acceptance names the test that keeps both on a clash, agreed

### D-R60 · Alarms and missed occurrences

**Rule:** On the phone an alarm rings at its time with the app closed too, and after a restart before the first unlock as well, with its name. A missed one rings up to 6 hours late; later than that it is only listed. The values say what each kind of alert does on each platform.

**Values:**

| Platform | ALARM | NOTIFICATION | A missed one |
|---|---|---|---|
| Android | held by the OS through `setAlarmClock`; rings even while the app is dead, for as long as R262 says; set again at boot, which clears every alarm, and before the phone's first unlock too, with its name | fires at its time | an ALARM up to 6 hours late rings, and an older one is listed, as the next table says; a NOTIFICATION fires once, late, at boot or the next start, then continues |
| Windows | the app lives in the tray; a toast keeps ringing, as its nag settings say, until dismissed or for as long as R262 says | not ruled on | an ALARM missed while the app was not running is shown once at the next start, since nothing holds an alarm then |

| On Android | What happens |
|---|---|
| an ALARM due after a restart, before the first unlock | it rings over the lock screen with its name, without its picture (R220); a snooze or a dismissal there holds at once, and a snooze syncs after the unlock (the builder's) |
| a NOTIFICATION due before the first unlock | it comes at the unlock (the builder's) |
| one ALARM missed several times | its latest missed firing counts: a daily pill missed for four days rings once, if its last time was at most 6 hours ago |
| ALARMs missed by more than 6 hours | none rings; one quiet notification lists each with when it was due: "Missed: bins, Tue 19:00; call, Wed 09:00" |
| an ALARM while the phone is in use | a heads-up with "Snooze n min", the reminder's length (R226), and "Open", and no Dismiss; a slide dismisses the ringing screen (owner, 2026-11-30) |
| a refresh | sets each reminder's next firing and catches up what was missed since the last one: at each start, after a write, a sync pass or a firing, and after a restart, an update or a change of the time or zone; a device's first refresh rings nothing late |
| a phone that holds exact alarms back | from Android 12 on a NOTIFICATION's alarm is set in steps, so it comes at most about 90 seconds late; a firing already rung late does not sound again when its own alarm arrives |

**Evidence:** ADR 04 (`decisions/04-recurrence.md`); owner, 2026-10-04 (Windows), 2026-11-30 and 2026-12-26. Built on Android: `Alarms`, `AlarmPlan`, `Steps`, `Notifier`, `RescheduleReceiver` and `RingingActivity`, with `AlarmsTest`; ringing before the first unlock, the 6 hours and the list on 2026-12-26. `BeforeUnlock` keeps the coming ALARMs' times and names, a week of them and each reminder's next, in device-protected storage, written at each refresh: they can be read without the unlock code, and are in no backup (R214). "Later" on a notice (R225) snoozes a firing yet to come, and an earlier one missed meanwhile still counts. Not built: the Windows app's alarms. Not checked on a phone: a NOTIFICATION's steps, ringing before the first unlock.

**Acceptance:** On each platform an alarm set before the app is closed rings (Android) or is shown at the next start (Windows), and a missed NOTIFICATION fires once. On Android an alarm set before a reboot rings after it, before the phone is unlocked too, and says its name; one missed 5 hours ago rings, and one missed 7 hours ago does not ring and is listed in the quiet notification with when it was due; a daily one missed for four days, the last time 5 hours ago, rings once (`AlarmsTest`). `ReminderCasesTest.ofTheFiringsMissedEachRemindersLatestCounts_SPEC_R60` finds the latest missed firing beside a snooze of one that came and of one to come.

**Not:** Showing only the time before the first unlock: the name is what says why it rings, and the owner accepts that, after a restart, the names of the coming alarms can be read on the phone before it is unlocked. Ringing every missed alarm however late: several at once, for things long past.

**Since:** 2026-12-30 · owner · Evidence and Acceptance brought up to date by the builder; the Rule unchanged since 2026-12-26

### D-R262 · How long an alarm sounds

**Rule:** An alarm that nobody answers sounds for as long as the PERSONAL setting `alarm_length` says: 5, 10, 15 or 30 minutes, 1 hour, or until it is answered, which is the default. When that time is over its sound and vibration stop, its item stays open, and a silent notification stays that names it and says when it rang.

**Values:**

| Case | What happens |
|---|---|
| the setting changed while an alarm sounds | that alarm keeps the length it started with |
| an alarm stopped by its length | it counts as rung: it is not missed (R60), and does not ring again |
| Snooze from the notification that stays | the alarm rings again after its snooze length (R226), for the whole length once more |
| a second alarm due while the first sounds | each has its own length, counted from its own start |
| the same alarm on two devices | each sounds for itself: answering one leaves the other sounding |

**Evidence:** Owner, 2026-12-26 (answer 3). The steps between 5 minutes and "until answered", and the values, are the builder's, to be confirmed by the owner. Built on Android 2026-12-26: `Sounding`, whose alarm ends the sound though the app is dead, and which brings an alarm nobody answered back after a restart or an update for what is left of its time, or, with no length set, up to 6 hours after it was due. Not built: the setting's row in Settings. Not checked: a phone.

**Acceptance:** `AlarmsTest` keeps an alarm sounding with the setting as it comes, stops one after 5 minutes with the setting at 5, leaves its item open and one silent notification naming it, does not ring it again at the next refresh, and rings it again after a snooze.

**Not:** One fixed length for everyone, 10 minutes or none: how long is the person's to set (owner, 2026-12-26).

**Since:** 2026-12-26 · owner · answer 3 of `decisions/21-rule-answers.md`, the values the builder's

### D-R61 · A force-stopped app says so

**Rule:** On the next start after a force-stop, the app detects that the OS cancelled its alarms and says so.

**Why:** A force-stopped app loses its alarms until it is next opened; this is a platform limit, not a defect.

**Evidence:** Spike 5 (`docs/spikes-2026-10-01.md`). Device half, on the API 32 emulator, 2026-11-26 (`ForceStopOnDeviceTest`, run by `tools/device/run.sh`; Settings' button pressed by hand):
- Force-stopped while running, by Settings' "Force stop" or `am force-stop`: the alarm is removed. The next start reads an exit record: reason `REASON_USER_REQUESTED`, description "stop <package> due to from pid <n>".
- Force-stopped while not running, by either: the alarm is removed, and no exit record is written, since no process ended. The next start reads nothing.
- No force-stop (the control, a test run's own end): the alarm is kept. The exit record has the same reason, described "… due to finished inst".

- On API 32 the alarm's PendingIntent mostly stays after a force-stop, but was gone in 3 of 18 reads over five runs (2026-11-27), so asking for it (`FLAG_NO_CREATE`) cannot tell that the alarm is gone. On API 36 it is gone after either force-stop and kept on a plain end, as Android 15 documents.
- The reason code cannot tell a force-stop either; only the description can, and that text is undocumented. On API 36 every description starts "[FORCE STOP]", a plain end's included.
- So on API 32 a force-stop of an app that is not running leaves no trace in the exit history; R206 holds how R61 is met.

The notice and the alarms set again are built, and the notice was seen on two phones (R206). Not checked: the alarms set again, on a phone; `ApplicationStartInfo.wasForceStopped()` (Android 15), whose history held no entry for a test run's start on API 36; other ends of a process (a swipe from Recents, a low-memory kill).

**Acceptance:** On a device, force-stopping the app and opening it again shows the notice, and the alarms are set again.

**Since:** 2026-12-15 · owner · Evidence brought up to date by the builder 2026-12-15; the Rule unchanged since 2026-11-27 (migrated)

### D-R206 · How a force-stop is told

**Rule:** The Android app keeps a sentinel: a periodic daily job, persisted across a reboot, under an id no other job of the app uses, that does nothing. At each start, when a DEVICE_STATE value (R118) names this device's id (R32) as the one that set the sentinel and the job is not pending, the app shows R61's notice; every start sets the sentinel, that value and every alarm. The manifest declares the job's service and `RECEIVE_BOOT_COMPLETED`, which a persisted job needs.

**Why:** Android cancels the job on a force-stop, whether the app was running or not, and keeps it on a plain end, an update and a reboot, so it tells R61's case on every version tested, at one idle job a day. The value names the device so that a database reaching another device whole, where no job is pending, is not read as a force-stop. Android's own backup no longer carries one (R214), and the app's own carries no DEVICE_STATE under R217, so this guards only a database copied by hand. The cost: after an unreadable id file (R32), the first start reads the value as another device's and tells nothing. "Clear data" cancels the job and clears the value, so it reads as a first start. A reboot clears the alarms but not the job; the alarms come back at boot (R60).

**Evidence:** `ForceStopTraceOnDeviceTest`, run by `tools/device/run.sh` on the API 32 emulator (five runs; the job periodic and persisted from the third, the update case in the fifth) and the API 36 emulator (two runs; the update case in the second), 2026-11-27. Every run that held a case gave the same:
- A plain end (the control): the sentinel job pending, the alarm clock (`setAlarmClock`) set.
- Force-stopped while not running: the job gone, the alarm clock gone.
- Force-stopped while running: the job gone, the alarm clock gone.
- The same APK installed over it: the job pending, the alarm clock set.
- A reboot: the job pending, the alarm clock gone, as every alarm is.

The job's state is asserted from 2026-11-27's last API 32 run on; the API 36 runs reported the same values. Built 2026-12-01: `SentinelJob` (job id 206) and `Readiness.forceStopped` (`android/src/main/kotlin/com/hazia/factotum/alarm/Readiness.kt`), read and set at each start of the process, with the value `force_stop_sentinel` (R120); the app says R61's notice inside the app. `AlarmsTest.theSentinelTellsAForceStopAndNothingElse` checks a first start, a plain start, a force-stop and another device's value on Robolectric. On two phones, 2026-12-13 (OnePlus 9 Pro on Android 14, OnePlus 6T on Android 11): a force-stop of an idle app, then the same APK installed over it, showed the notice at the next open. Not checked: an update over a plainly ended app on a phone; API 33 and 35; a job that has run once stays pending (a periodic job should); "Clear data"; whether revoking `SCHEDULE_EXACT_ALARM` on Android 12 (R207) cancels the job too; other ends of a process (a swipe from Recents, a low-memory kill).

**Acceptance:** `ForceStopTraceOnDeviceTest`, run by `tools/device/run.sh`, finds the job gone after a force-stop of a running and of an idle app, and pending after a plain end, an update and a reboot. On a device, the app shows R61's notice after either force-stop, and not after a reboot, an update, a first start, "Clear data" or an import of a previous automatic backup or manual export of the app's settings and contents, from the device's memory files.

**Not:**
- The exit history: it misses a force-stop of an idle app, and reads undocumented text that Android 16 changed.
- `ApplicationStartInfo.wasForceStopped()`: Android 15 and later only, and not seen in a test run.
- The alarm's PendingIntent: it outlives a force-stop on API 32 in most runs, not all.
- A heartbeat alarm that writes when it fires: it tells only after a day, at a wake-up a day.

**Since:** 2026-12-15 · owner · Evidence brought up to date by the builder 2026-12-15; the Rule unchanged since 2026-12-13 (Evidence from two phones added by the builder 2026-12-13; the Rule unchanged since 2026-12-01 (agreed rewording))

### D-R207 · The exact-alarm permission

**Rule:** The Android app's manifest declares `USE_EXACT_ALARM`, which Android 13 and later grant at install and the user cannot revoke, and `SCHEDULE_EXACT_ALARM` for Android 12, where it is granted by default; Android 11 needs neither. At each start the app asks `canScheduleExactAlarms()`; when the answer is no, its alarms are set inexact, to ring late rather than never, and once a reminder is set it says so; it sets them again on `ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED`.

**Why:** R60's alarms use `setAlarmClock`, which fails without an exact-alarm permission. `USE_EXACT_ALARM` cannot be taken away, and Play's limit on it does not bind an app that is never distributed (R09).

**Evidence:** Android's alarm guide (`developer.android.com/develop/background-work/services/alarms/schedule`) and its Android 13 and 14 pages, read 2026-11-26; on the API 32 and 36 emulators a fresh install set an alarm clock without asking (`ForceStopTraceOnDeviceTest`, 2026-11-27). Built 2026-12-01: the manifest, `Readiness`, `RescheduleReceiver`; `AlarmsTest.withoutTheExactAlarmPermissionAlarmsAreStillSetAndTheAppSaysSo`. Not checked: a phone; API 31.

**Acceptance:** On Android 13 or later, a fresh install sets an alarm through `setAlarmClock` without asking for anything. On Android 12 with a reminder set and exact alarms turned off in Settings, the next start says so, and turning them on again sets the alarms again.

**Not:**
- `SCHEDULE_EXACT_ALARM` alone: Android 14 denies it by default on fresh installs, and revoking it stops the app and cancels its exact alarms, as a force-stop does (R61).
- Inexact alarms in place of the permission: they need none, but break R60's "rings at its time".

**Since:** 2026-12-26 · owner · the app speaks of the exact-alarm permission only once a reminder is set; before, not said, agreed

### D-R208 · Notification and full-screen permissions

**Rule:** The Android app's manifest declares `POST_NOTIFICATIONS` and `USE_FULL_SCREEN_INTENT`. On Android 13 and later it asks for notifications the first time it has something to notify, not at first open: when a reminder is set on this device, or at the first open after a sync brings one (R20) or a job R04 pushes as a notification arrives. At each start it asks `areNotificationsEnabled()`, and on Android 14 and later `canUseFullScreenIntent()`; when either is off, or the phone's alarm volume is at 0, and a reminder is set, it says so inside the app, as R207 does for exact alarms.

**Why:** Without notifications, R60's NOTIFICATION reminders stay silent and an ALARM has nothing to show; without the full-screen intent, an alarm shows only as a heads-up notification, not over the lock screen. An ALARM's sound follows the phone's alarm volume, so at 0 it only vibrates.

**Evidence:** Android's notification-permission page and its Android 14 behaviour changes (`developer.android.com`, read 2026-11-26). Built 2026-12-01: `AskForNotificationsWhenNeeded`, `Readiness.missing`, `FactotumApplication.readNotices`; `AlarmsTest.withNoReminderNothingIsSaidAboutPermissions`. On a OnePlus 9 Pro (Android 14, installed outside Play) the full-screen permission was granted at install (2026-12-13). On a OnePlus 6T (Android 11), 2026-12-29, an alarm rang without a sound, as the phone's alarm volume was at 0, and nothing said so; `AlarmsTest.anAlarmVolumeOfZeroIsSaid_SPEC_R208` checks that it is said now (slice `fe_alarms`). A volume changed while the app stays open is read at the next return, write or sync pass. Not tested: when the app asks. Not checked: the ask right after the first reminder is set, and the volume's warning, on a phone.

**Acceptance:** On Android 13 or later, a fresh install asks for notifications when its first reminder is set, and not before; a fresh install that syncs a folder already holding reminders asks at the first open after the import. With a reminder set and notifications, or on Android 14 full-screen alarms, turned off in Settings, the next start says which is off. With the phone's alarm volume at 0 and a reminder set, the next start says that an alarm makes no sound.

**Not:** Asking at first open: it asks before the person knows why.

**Since:** 2026-12-29 · owner · the app also says when the phone's alarm volume is at 0; agreed rewording

### D-R220 · A picture on a reminded item

**Rule:** An item can carry one picture, stored as a page's is (R168, R169) in a group of its own (`picture`: its name and size, `picture_keep`, and `picture_day`), which every reminder of the item shows in its notification and on the ringing screen while its setting below allows; a picture set on two devices at once keeps the later, as any group that does not ask (R23). It travels while an item not deleted forever names it, published while the item is not in the Trash (R170) and collected as R171 rules, and a backup carries it (R217).

**Why:** One picture serves every reminder of the item: the sink before each reminder to wash the dishes, the bill a week and a day before it is due. A snapshot is true until the job is done, a reference (the right pills, the plant, a face) every time.

**Values:**

| Setting | Its reminders show the picture |
|---|---|
| Until done (the default) | until an occurrence falling on `picture_day` or later (where it was moved to, if moved, R71), both days read by `day_start` (R94) and `picture_day` the day the group was last written, is resolved in the completion log (done or skipped) after that write; undoing it brings the picture back, and writing the group again starts it over |
| Keep | at every firing |
| either, on a one-off item | at every firing: it is never in the completion log, and its reminders are quiet once it is done (R56) |
| either, on a habit | at every firing: a habit is done by a Log (R83, R88), not in the completion log |
| either, on an alarm that rings before the phone's first unlock after a restart (R60) | not shown: the phone cannot read the picture yet (the builder's) |

**Evidence:** Owner, 2026-12-02: one picture on the item, with Keep or Until done, for v1, after weighing a picture per reminder. Nothing is cleared when an occurrence is done: Until done is read from the completion log against the picture group's stamp, so a done undone, or a picture set on another device as one is done, settles alike everywhere. Built 2026-12-02 (Schema 30): `ItemPictureRepository` in `com.hazia.factotum.data.image`; the group exists once a picture was first set, so a line from before it is read as no picture; `BlobSync.exchange` and `Backups` name item pictures. On Android, `ReminderPictures` decodes the picture to at most 1024 px for the notification (`Notifier`, a big picture on either kind) and to the screen for `RingingActivity`; a firing waits at most 2 s for the data layer, then rings without it, and missed firings rung late wait 2 s in all; the ringing screen, already up, waits as long as a sync pass holds the data layer. `rememberPictureSources` takes a photo with the camera app (through a FileProvider into the cache, so no camera permission) or picks one, for the item page to place. Mutants of slice `r220` (`tools/mutants.py`) are killed: `Until done hidden by an older occurrence`, `Until done hidden by a done before it`, `Keep hidden once done`, `the picture's day by the calendar`, `an item in the Trash takes a picture`, `an item's picture never published`, `a trashed item's picture published`, `a trashed item's picture dropped here`, `a backup leaves item pictures out`, `a picture that is no name read`, `a notification without its picture`, `an alarm waits long for its picture`, `a notification's picture at full size`, `an occurrence's day by the calendar`, `a new schema reads no file again` (R41), `the ringing screen gives up on its picture`. After an independent review (2026-12-02), fixed: an occurrence's day read by the calendar while the picture's was read by the day start; a device that read a picture line before Schema 30 never read it again (R41); the ringing screen giving up after 2 s; late firings' pictures read with no time limit; a photo left from a stopped camera, or none written, handed on. A completion names its occurrence where the series put it, so one named on an earlier day is read where it was moved to, among the occurrences from the picture's day to a week after today (`aDoneOccurrenceMovedFromAnEarlierDayCountsWhereItWasMovedTo_SPEC_R220` kills mutant `a moved occurrence read where the series put it`); one moved further ahead and done that early is read where the series put it. `AlarmReceiver.handle` posts a firing whose data layer never opens or fails (`aFiringIsPostedWhenTheDataLayerNeverOpensOrFails_SPEC_R220` kills mutant `a firing waits for the data layer before posting`). Known limit: the earlier of two pictures set at once is not offered back, as a page's is (R168), since an item has no notices. Not checked: on a device; the item page that places taking and picking, which is track B's (T2).

**Acceptance:** `ItemPictureTest` shows a picture at each firing with Keep, hides it with Until done once an occurrence of its day or later (both by the day start) is resolved after it, brings it back when that is undone, keeps it through a resolution before it or an older occurrence resolved after it, keeps the later of two set at once, keeps it through an older peer's line without it, carries it to a peer, and collects the folder copy 30 days after it is replaced or its item is trashed; `BackupTest.anItemsPictureIsCarriedByABackupAndComesBack` restores it; `ReminderPicturesTest` shows it in both kinds of notification and on the ringing screen. On a phone, a reminder with a picture shows it in its notification and, as an alarm, on the ringing screen.

**Since:** 2026-12-26 · builder · a row for an alarm before the first unlock, to be confirmed by the owner; the rest 2026-12-02 · owner · agreed rewording

### O-R225 · The upcoming notification

**Rule:** A reminder with its upcoming notice on gets, a lead time before each of its firings (R56), an Android notification naming the item and the firing's time, as loud as the reminder says, taken away when that firing rings or its occurrence is done, skipped, Logged (R88) or deleted. Each reminder holds its choice in a group of its own (`upcoming`, which merges silently): on or off (on for an ALARM and off for a NOTIFICATION when made), its lead and loudness (from the PERSONAL settings `upcoming_lead` and `upcoming_loudness` when made, R120), and whether its notices merge with those of the item's other reminders, which the app asks when a second reminder with its notice on is added to an item. A lone or merged notice carries "Skip for today" on a repeating item, or, when the occurrence is on another day, "Skip Tue 15 Dec" with that day in its text too, skipping the occurrence (R71) and so every reminder of it on every device, and "Open" on a one-off; a notice kept apart carries "Skip this alarm", which silences only its own firing on every device and leaves the occurrence due.

**Why:** The owner (T2, 2026-10; batch B9, 2026-12-03): a notice ahead of an alarm lets a person skip it before it rings, without a Skip on the ringing screen, which a half-asleep tap could hit. The lead, the loudness and which reminders get one are the person's, per reminder, since a medicine alarm and a bin-day alarm need different warnings (owner, 2026-12-05).

**Values:**

| Case | What happens |
|---|---|
| a new ALARM / NOTIFICATION reminder | its notice on / off, either changeable on the reminder |
| the lead | 5 minutes to 24 hours; `upcoming_lead` is 60 minutes by default |
| QUIET loudness (the default) | in the shade only: no sound, vibration or heads-up |
| SOUND loudness | in the shade, with the reminder's sound and vibration, no heads-up |
| POP_UP loudness | a heads-up with the reminder's sound and vibration |
| an occurrence on another day than the notice's, by the personal day (R94) | the text reads "19:00, for Tue 15 Dec"; on a repeating item a lone or merged notice has the button "Skip Tue 15 Dec", while a one-off keeps "Open" and a notice kept apart "Skip this alarm" |
| a second reminder with its notice on added to an item | the app asks "Merge their upcoming notices?"; the answer is written to each of the item's reminders with the notice on, and can be changed on any of them later |
| merged reminders on one occurrence | one notice, posted the earliest one's lead before its firing and naming each time, taken away when the first of them rings |
| reminders kept apart, a day before and at the time | a notice for each; "Skip this alarm" on the first leaves the second, and its notice, as they are |
| "Later" on any notice | the notice goes, and only the next firing it names is snoozed from its own time by its reminder's snooze length (R226), as a snooze does (R57); a merged notice's later firings, such as the alarm at the time after one a day before, keep their times, and the occurrence never moves |
| a habit with several times (R224), skipped from the 08:00 notice | only the 08:00 occurrence is skipped; the 20:00 one gets its own notice, as a Log naming one leaves the others (R88) |
| a firing set or synced less than its lead before it, or its moment missed while the phone was off or the app force-stopped | no notice; the firing still rings (R60) |
| the occurrence skipped, done or Logged elsewhere, or the item rescheduled | the notice goes at this device's next refresh (R60), and one for the new time comes at its own moment |
| a skip or a silenced firing undone | the firing rings as set; its notice is not posted again |
| a reminder from before the group | its notice on for an ALARM and off for a NOTIFICATION, 60 minutes, QUIET, kept apart |
| Windows | none yet: R60 has not ruled its notifications |

**Evidence:** Owner, `decisions/18-screens-t2.md`, `docs/m1-phone-app.md` ("The upcoming notification"), 2026-12-05 and 2026-12-26. Built on Android 2026-12-13: `Notices`, `Notifier`, `Alarms.act`; the words not given here are the builder's (R07). Another day named, and merged notices read from the firings of the week ahead, 2026-12-26. Not built: a reminder's own sound and vibration (R53), as a notice has its channel's; the choices and the merge question in the reminder sheet (R250). Not tested: a Log on a real peer. Not checked on a phone: merged notices, "Skip this alarm", the steps (R60) on a OnePlus 9 Pro.

**Acceptance:** On Robolectric, `AlarmsTest` posts a QUIET notice an hour before a repeating alarm made with the defaults, with "Skip for today", whose skip writes an occurrence skip so the alarm does not ring; names Tuesday in the text and the button of a Monday notice about Tuesday's bins; posts a one-off's with "Open"; posts none for a NOTIFICATION reminder until its notice is turned on, then one at its own lead and loudness; posts one merged notice for two merged alarms, and two for alarms kept apart, where "Skip this alarm" silences one and the other rings; posts none for a firing set inside its lead or missed across a reboot; posts a notice set a day ahead at most 90 seconds after its moment, and never before it, on a phone that holds each alarm back by three quarters of the time it was set ahead; and takes a notice away when its firing rings and when its occurrence is Logged on a peer; "Later" takes the notice away and the alarm rings at its time plus the reminder's snooze length, its occurrence unmoved, while a merged alarm at the time the next day keeps its time. `ReminderCasesTest` asks about merging when a second reminder with its notice on is added, and carries the `upcoming` group to a peer, kept through a line written without it. On a phone, each loudness shows as its row says.

**Not:** Alarms only, or a notice for every reminder with no way to turn it off (owner, 2026-12-05). One lead and loudness for every reminder, or per device (owner, 2026-12-05). Skip on the ringing screen (T2). Skipping the whole day from a notice: an item with several times keeps its later ones, as a Log does (R88). Posting a notice late: it would promise a lead that is no longer there, and the firing still rings (R60).

**Since:** 2026-12-26 · owner · answer 4 of `decisions/21-rule-answers.md`, wording the builder's

### O-R226 · A reminder's snooze length

**Rule:** A reminder row holds its snooze length, `snooze_min`, in a group of its own (`snooze`) that merges silently, so a line without it still reads (R41): 1 to 120 minutes, taken when made from the PERSONAL setting `snooze_length`, 10 minutes by default. Snooze on the ringing screen and on an alarm's heads-up (R60), and Later on an upcoming notice (R225), snooze by it, as R57 rules. A reminder from before the column reads 10 minutes.

**Why:** The owner set the snooze length in the reminder (T2): a pill wants 5 minutes, the bins 30.

**Evidence:** Owner, `decisions/18-screens-t2.md` ("One Snooze, whose length is set in the reminder") and 2026-12-05. Built 2026-12-12 and 2026-12-13: `ReminderRepository.setSnooze`, the `snooze` group (R54), "Snooze n min" in `Notifier` and `RingingActivity`, Later in `Alarms.act`.

**Acceptance:** `ReminderCasesTest` makes a reminder with the setting's length, changes it on the reminder, and reads a line written without it as 10 minutes; `FolderSyncTest.aSnoozeLengthReachesThePeer_SPEC_R226` carries it to a peer; on Robolectric, `AlarmsTest` snoozes a heads-up by the reminder's length.

**Not:** One length for every reminder: T2 set it per reminder.

**Since:** 2026-12-26 · owner · Acceptance: snoozing by the length is `AlarmsTest`'s; before, two tests were named for it, agreed

### D-R250 · The Reminder field

**Rule:** An item's page lists its live reminders and offers "Add a reminder", each opening, inside the item's own sheet (R261), a page that sets when it fires, Notification or Alarm and its snooze length (R226); an add, an edit or a removal is one write offered back with Undo, and Done on what the page opened with writes nothing. An item with no date is given one in the When sheet first, since a reminder on it could never fire (R58), and the reminder's page then opens. A standalone reminder's reminders are as any item's, but the page never removes its last one, Undo included, since its item would go with it (R59).

**Why:** M1 step 3: the item page's Reminder field (T2: "Add a reminder"). A standalone reminder can need two alerts, such as bins put out the evening before and checked in the morning (owner, 2026-12-12: any number, all equal); a removal or an Undo that took its last reminder would delete the item unasked.

**Values:**

| Choice | Offered | Provisional |
|---|---|---|
| when | at the time; 5, 10, 15, 30 min, 1 h, 2 h, 1, 2 or 7 days before; Custom: a number of minutes, hours or days before; an offset set elsewhere stays listed | no: owner, 2026-12-12 |
| Custom's most | 999 minutes, 999 hours, 365 days | yes |
| a new reminder | 10 min before a timed item; at the time, 09:00, on a whole-day item; the kind `default_alert_kind` gives (R120), Notification as it comes; the setting's snooze length | no: owner, 2026-12-12 |
| snooze | 5, 10, 15, 30 min; Custom: 1 to 120 min (R226); a length set elsewhere stays listed | no: owner, 2026-12-12 |
| the sheet's layout and words | "When", "How", "Snooze", "At", "Custom…", "Remove", "Reminder added", "Reminder removed" | yes: kept for M1 (owner, 2026-12-12) |
| a whole-day item's reminder | also takes a time of day | yes |
| a whole-day reminder set without a time | shown at 09:00, the time it counts from | no: R56 counts it from 09:00 |
| Undo | removes an added reminder, puts an edited one's earlier values back, brings a removed one back | no |

**Evidence:** T2 (`decisions/18-screens-t2.md`) shows only "Add a reminder"; the owner's answers of 2026-12-12 (PR #40) and 2026-12-26; the rest is the builder's (R07). Built 2026-12-12: `ReminderSheet`, and `update`, `restore` and `delete` in `ReminderRepository`. 09:00 for a whole-day reminder set without a time, and a new one's kind from `default_alert_kind`, 2026-12-26. Not checked: a phone. Not built: the page inside the item's sheet; M1 opens a sheet of its own.

**Acceptance:** `ReminderEditorTest` adds a reminder with the setting's snooze length and removes it with Undo; saves an edit in one change and puts it back with Undo; writes nothing on Done with no change, nor on a whole-day reminder set without a time; brings a removed reminder back with Undo; adds, retimes and removes a standalone reminder's reminders but offers no Remove on its last; gives an item with no date its date, then opens its reminder; takes a custom time and snooze as typed. `ReminderCasesTest.aReminderIsSavedInOneChangeAndARemovedOneComesBack` and `ReminderCasesTest.aPageNeverRemovesAStandaloneRemindersLastReminder_SPEC_R250` pass.

**Since:** 2026-12-30 · owner · a reminder opens inside the item's sheet, as picked for every field with more to set on 2026-12-26 (R261); before, 2026-12-26 · owner · answer 5 of `decisions/21-rule-answers.md`, wording the builder's

### D-R256 · Delete on an item's page

**Rule:** An item's page ends with Delete, which moves the item to the Trash (R253) in one write, closes the page and offers Undo, which brings it back with its subtasks and, for a standalone reminder, its reminders; a Delete whose write failed offers no Undo. A repeating item goes with its whole series, and its button says so. A deleted item's reminders do not fire.

**Why:** M1 step 6: the owner's day check found no way to delete a task, an event or a reminder (owner, 2026-12-13: "add Delete"). Only habits and labels could be deleted. The data layer's delete and restore already existed (`ItemRepository.delete`, `restore`); the page lacked the button.

**Values:**

| Choice | Value | Provisional |
|---|---|---|
| where | the last row of the page, under Notes and a line (R261) | yes |
| the words | "Delete"; a repeating item's "Delete every repeat"; the toast "Moved to the Trash", with Undo for 7 s | yes |
| a repeating item | the whole series; on its page only today's occurrence can be skipped, with "Skip for today" (R257) | yes |
| a confirmation | none: Undo and the Trash take it back | yes |

**Evidence:** The 9 Pro and the 6T on 2026-12-13: the "Day check" items could not be deleted. Built 2026-12-13: `ItemPage`'s Delete, `AndroidDataLayer.deleteItem`, `restoreItem`. Not checked: a phone.

**Acceptance:** `ItemPageTest` deletes once and closes the page, brings the item back on Undo, offers no Undo after a failed write, and words a repeating item's Delete for every repeat. `ItemCasesTest` brings a restored task's subtasks back with it; `ReminderCasesTest` silences a deleted task's reminder and fires a restored standalone reminder again.

**Not:** Deleting one occurrence of a repeating item: today's is taken away with "Skip for today" on its page (R257), and the page has no way to take away another day's; an upcoming notice skips the occurrence it names (R225).

**Since:** 2026-12-26 · builder · Delete stands under a line in the sheet, to be confirmed by the owner; before, 2026-12-15 · builder · asked for by the owner 2026-12-13, to be confirmed by the owner

### D-R257 · The Reminders list

**Rule:** The Reminders list opens from the Hub's Reminders card, over the bar (R255), and shows each live item with a live reminder once, as the values say, under the heading of the day it falls on, soonest firing first; reading it writes nothing (R36). A tap on a row opens its page (R261), as on Today (R249, R250). On Today and in the list alike, the page of a repeating item's occurrence open on the day offers "Skip for today", which skips that occurrence (R71).

**Why:** The owner's M1 day check, 2026-12-13: an item dated for another day showed nowhere, since Agenda is a section of Today and Calendar comes later, and the Hub's Reminders card did nothing. T2 approved the list on 2026-11-30.

**Values:**

| Choice | Value | Provisional |
|---|---|---|
| the occurrence a row shows | the one its soonest firing stands for (R56), counted from the start of the personal day (R94), that moment included; a snooze stands for the firing it snoozed (R57) | yes |
| an occurrence done or skipped | gives way to the item's next one | yes |
| the rows done today | fold into "Done today · n", which closes the Today section | no: T2, owner 2026-11-30 |
| the headings | Today · Tomorrow · This week · Later, each 32 dp below what is above it | no: T2, owner 2026-11-30 |
| This week | the days after tomorrow up to Sunday, the week starting on Monday | yes |
| a row's day | under This week the weekday ("Thu") over its time, under Later the date ("15 Dec"); every row's left column as wide as the widest day, so the titles line up | This week: no (T2's mockup); Later and the width: yes |
| "Skip for today" | under When, on a repeating item's occurrence open on the day, on Today's page and the list's alike; not on one still open from an earlier day | yes: T2's mockup shows it on a one-off, whose only occurrence a skip would end, and only in the list |
| the toast after a skip | "Skipped for today", with Undo, which takes the skip away | yes |
| Done | the Done circle on a task's and a standalone reminder's row, as on Today (R248) | no: the owner has one marked Done (2026-12-26) |
| an item with several reminders | one row, at its soonest firing | yes |
| an item of an earlier day with a reminder still to come, such as a snoozed one | under Today | yes |
| the label filter row | not built, as on Today | yes |
| a one-off whose reminders all fired before the day's start | listed first under its own day until done, if that day is today or later; an overdue task or standalone reminder is left to Today's "Still open from earlier" (R248), and an event past its first day to Agenda | yes |

**Evidence:** T2 (`docs/m1-phone-app.md`, "The Reminders list"); the owner's day check of 2026-12-13. Built 2026-12-13: `RemindersScreen`, `TodayRepository.reminders`, `AndroidDataLayer.skipToday`. Built 2026-12-26: Done on a standalone reminder, and an overdue one on Today (R248), though no screen makes one yet. Not built: a page that opens as a sheet (R261). Not checked: a phone.

**Acceptance:** `RemindersListTest` lists items by their soonest firing from the day's start, one row each, with an earlier firing today still listed, one at the very start too; moves a ticked or skipped occurrence to Done today or to the next one; keys a moved occurrence by where it was, so ticking it from the list takes it away; lists a snoozed reminder's item at the occurrence it snoozed; keeps a pending one-off whose reminders all fired before the day, first, until it is done, but not an overdue task or standalone reminder; and leaves out a deleted reminder, a deleted item and a task done with no reminder. `RemindersScreenTest` heads the rows Today, Tomorrow, This week and Later with their days; folds Done today under Today; opens a row's page; offers "Skip for today" only on a repeating row under Today, skips that occurrence and takes the skip away with Undo; brings a reminder removed from a row's page back with Undo and never removes a standalone reminder's last. `ItemPageTest` offers "Skip for today" on Today's page of a repeating item's open occurrence, not on a one-off, a done occurrence or one from an earlier day, and takes the skip away with Undo. `ScreensTest` opens the list from the Hub's card.

**Since:** 2026-12-26 · owner · answer 6 of `decisions/21-rule-answers.md`; before, 2026-12-26, a row opens as a sheet

### D-R258 · An item's title and label on its page

**Rule:** An item's page changes its title, typed in place, and its label, chosen in the picker; each is saved as the values say and offered back with Undo, and a write that failed offers none. The picker shows every live label (R110), the item's own marked, and makes a label of a name none has (R112). The label picked takes the place of the one the item carried (R111).

**Why:** A line captured with a slip in it, or without its label, could only be deleted and captured again.

**Values:**

| Choice | Value | Provisional |
|---|---|---|
| when the title is saved | on the keyboard's Done, on opening another field, and on leaving the page or the app | yes |
| a blank title | the old one is put back | yes |
| when the label is saved | at once, when one is picked, taken off or made; the picker closes | yes |
| the picker | a grid by name, the current label filled with a tick and weight 500, over the box "Search or create a label", which filters it | no: T1.7, owner 2026-11-30 |
| where the title is typed | in the sheet's own title, beside Done (R261) | yes |
| a title that arrives from elsewhere while one is typed | the typed one stays and is saved over it; Undo puts the other back | yes |
| a line break pasted into the title or the box | becomes a space | yes |
| taking a label off | a tap on the item's own label in the picker | yes |
| making a label | a chip, "Create “Errands”", after the labels found; the keyboard's Done makes it only when no label's name holds what was typed | yes |
| Undo after a label was made | the item gets its old label back; the new label stays | yes |
| the toast | "Saved", with Undo for 7 s, as after When (R249) | yes |

**Evidence:** T2's item page and T1.7's picker (`docs/m1-phone-app.md`), `docs/screens/m1/item-page-m3-*.html`, `picker-m3-*.html`. Built 2026-12-19: `TitleField`, `LabelPicker`, `PageSheets.title` and `onLabel`, `AndroidDataLayer.renameItem`, `labelItem` and `labelNamed`. Not checked: a phone.

**Acceptance:** `ItemFieldsTest` saves a title once on the keyboard's Done and puts the old one back on Undo, saves one typed and left by opening When, a reminder or the label picker, by closing the page or by leaving the screen or the app, keeps the one being typed when another arrives, makes a pasted line break a space, keeps the field's line clear of the text at the largest text size, does the same from the Reminders list (R257), writes nothing for a blank one, and offers no Undo after a failed write, which leaving tries again; marks the item's label in the picker, replaces it with Undo, takes it off with a tap, filters by the box, makes a label only of a name none has, and leaves the item's own when one could not be made. `AndroidDataLayerTest.anItemsTitleAndLabelAreChangedFromItsPage_SPEC_R258` trims a title, refuses a blank one and one for an item in the Trash, finds a label by its name in any case, and replaces and takes off an item's label as Today shows it.

**Since:** 2026-12-26 · builder · the title is typed where it stands in the sheet, to be confirmed by the owner; before, 2026-12-25 · builder · T2's title and label fields of 2026-12-19

### D-R259 · An item's notes

**Rule:** An item of any kind can hold notes, plain text of any number of lines, in `notes`, a group of its own that merges silently (R48), and Search finds them (R125). They are trimmed, a blank text leaves none, and an item in the Trash takes none. An item's page shows them last of its fields and changes them in place, saved as the values say and offered back with Undo.

**Why:** A task often needs a detail or two that is not its title: who to ask for, what to bring.

**Values:**

| Choice | Value | Provisional |
|---|---|---|
| an item with none | "Add a note", in the quieter grey of a row not set (R192); M1 draws it in primary | no: T2, `item-page-m3-*.html` |
| when they are saved | on going to another field, on Delete and "Skip for today", which wait for them, and on leaving the page or the app | yes |
| the keyboard open | the screen ends above it, so the field can be scrolled into sight | yes |
| two notes typed apart on two devices | the later stands and the other is lost, as for a title (R48) | yes |
| the keyboard's Enter | starts a new line, so there is no Done | yes |
| long notes | shown whole, the page growing with them | yes |
| notes that arrive from elsewhere while some are typed | the typed ones stay and are saved over them, as a title's are (R258) | yes |

**Evidence:** T2's item page (`docs/m1-phone-app.md`). Built 2026-12-20 (Schema 36): the item's `notes` group, `ItemRepository.setNotes`, `AndroidDataLayer.setNotes`, `NotesField` and `PageSheets.notes`; mutants of slice `r259`. Not checked: a phone. Not built: the notes in the routine runner (R232).

**Acceptance:** `ItemNotesTest` trims notes and takes them away with a blank text, keeps them through the Trash and refuses them for an item in it, merges notes changed on one device with a title changed on another, lets the later of two notes stand with no question, keeps them through a line from a version before notes, copies them with "Keep both", and opens a database from before them (Schema 35) with its items. `ItemFieldsTest` saves notes typed by leaving the page and by going to the title or the label, offers Undo after notes written and after notes cleared, keeps what was typed and offers no Undo after a failed write, saves notes typed before Delete and before "Skip for today" does its work, lets notes put back during a write stand, reads only spaces as none, ends the screen above the keyboard, and saves notes from the Reminders list too (R257). `AndroidDataLayerTest.anItemsNotesAreChangedFromItsPage_SPEC_R259` writes, reads and clears them through the phone's layer.

**Not:** Formatting, links and pictures: a page has them (R168).

**Since:** 2026-12-30 · builder · "Add a note" in R192's quieter grey, where it was in primary, to be confirmed by the owner; before, 2026-12-26 · owner · answer 28 of `decisions/21-rule-answers.md`

## 7. Recurrence

### D-R62 · Recurrence kinds

**Rule:** An item's recurrence is stored on `item`, in its schedule group, as one of the kinds below. A clashing rule change asks a person (R23), and triggers tie each kind to its columns and require a start date.

**Values:**

| `recurrence_kind` | Meaning | Rules |
|---|---|---|
| RRULE | an RFC 5545 rule, read strictly | R67 |
| RULE_SET | several rules as one, such as several set times a day | R65 |
| RANDOM_DAYS | random days, drawn per R64 | R63 |
| RANDOM_WINDOW | a random time in a window | R63 |
| RANDOM_TIMES | several drawn times a day | R63 |
| RANDOM_GAPS | random gaps between occurrences | R63 |
| PLANNED | a habit laid out by the planner | R92 |
| ROLLING | due a period after the last Log | R87 |

**Evidence:** ADR 04 (`decisions/04-recurrence.md`), rrule+ext; `com.hazia.factotum.core.recurrence`.

**Acceptance:** The 11 cases of `decisions/cases/04-recurrence.jsonl` pass (`RecurrenceCasesTest`): the 9 fixed rules match, occurrence by occurrence, the truth `tools/recurrence_sim.py` computes from the owner apps' rules (written as a fixture by `tools/recurrence_fixtures.py`), Mnemo's three through the cron converter.

**Since:** 2026-10-08 · owner · migrated

### D-R63 · Random forms

**Rule:** The When sheet's random forms are kinds of their own, with the columns below, and each takes an end, `rec_until` (inclusive) or `rec_count`. "For n days" is an until: the last moment of the n-th day. The plain forms RANDOM_WINDOW and RANDOM_DAYS keep their draws.

**Why:** A version that cannot read a new form leaves the row waiting, instead of reading it as an old kind and dropping what it does not know.

**Values:**

| Kind | Draws |
|---|---|
| RANDOM_TIMES | `window_count` times a day, one in each equal part of the window, which may run past midnight |
| RANDOM_GAPS | gaps counted in `rand_unit`, minutes to months, with an optional window for the time; minutes and hours need one |

**Evidence:** Decision 17 (owner, 2026-10-08); schema 23.

**Acceptance:** `RandomKindsTest` and `WhenKindsTest` pass.

**Since:** 2026-10-08 · owner · migrated

### D-R64 · Seeded random draws

**Rule:** A random draw is seeded with FNV-1a 64 of `itemId|date|draw`, as the values say, and drawn with SplitMix64, cut at the spike's bound, so every device computes the same time and nothing drawn is stored. A drawn time in a DST gap moves forward by the gap.

**Values:**

| What is drawn | `date` | `draw` |
|---|---|---|
| the gap in days, weeks or months to the next occurrence | the day of the occurrence before the gap; with a window, the day that window opens | `RANDOM_DAYS` |
| the time, in a window, of an occurrence of such a repeat | the day that window opens | `RANDOM_GAP_TIME` |
| the i-th gap in minutes or hours, from 0 | the window's day | `RANDOM_GAPS#i` |
| one random time in a window | the window's day | `RANDOM_WINDOW` |
| the j-th of several random times, from 0 | the window's day | `RANDOM_WINDOW#j` |

**Evidence:** Spike 4 (`docs/spikes-2026-10-01.md`): the draws are identical across 18 Kotlin versions and 4 time zones, and both generators pass a uniformity test; Chronicle's seed made two items draw in lockstep 1000/1000 times, the item-keyed seed does not. `SeededDraw.kt`.

**Acceptance:** `RecurrenceCasesTest` compares the draws with the spike's own SplitMix64 in Python and in its Java, and checks the random kinds' properties.

**Since:** 2026-12-26 · owner · a table says what each random draw is seeded with; before, "kind", which the code does not use, agreed

### D-R65 · DTSTART and set times

**Rule:** DTSTART is the start as it was chosen, and it is an occurrence only when it matches the rule: the first occurrence is the first one the rule allows from it on. Several set times a day are a RULE_SET, one rule per time, or one RRULE with several BYHOUR when their minutes are the same. Month ends anchor to the original date.

**Why:** Unlike RFC 5545, a DTSTART that does not match is no occurrence: a converted cron rule starts at midnight, which must not ring.

**Evidence:** Spike 2 (`docs/spikes-2026-10-01.md`): all 8 RRULE-form rules match, with set times as a RULE_SET. It moved DTSTART to the rule's first match, to bring the old apps' data over; none is brought over (R198), so no code moves a start (`RRule.occurrences`).

**Acceptance:** `RecurrenceCasesTest.theNineFixedRulesGiveTheOwnerAppsOccurrences` and `aStartTheRuleDoesNotMatchIsNotAnOccurrence` cover an unaligned start, a cron rule from midnight and a month end, and `CronTest.severalLinesAreOneRuleTheirUnion` a rule set.

**Since:** 2026-12-26 · owner · DTSTART is the start as chosen, an occurrence only when it matches; before, moved to the first match, agreed

### D-R66 · Times are floating

**Rule:** Every time in Factotum is a floating local date-time, and an `UNTIL` with a `Z` is read as local like every other time. Turning a time into an instant, with the DST-gap rule of R64, belongs to the shells' alarm code.

**Evidence:** `RRule.kt:57` takes the optional `Z`.

**Acceptance:** `RecurrenceCasesTest.anUntilEndingInZIsReadAsLocal_SPEC_R66` reads an `UNTIL` ending in `Z` as the same local time without it, and expands it to that day.

**Since:** 2026-11-21 · builder · migrated

### D-R67 · The expander

**Rule:** The expander is Tendril's `RecurrenceSpec`, ported and extended to local date-times, `MINUTELY`, `HOURLY`, `BYHOUR`, `BYMINUTE`, `BYSETPOS` and `UNTIL` to the second. It is strict: a rule with a part it lacks, or one that would mislead, is refused, never half-read. A minutely or hourly rule skips the days its limits exclude, so a rare one costs no more than a frequent one.

**Values:**

| Refused | Why |
|---|---|
| a part the expander lacks | half-reading it would make wrong occurrences |
| YEARLY day selection without `BYMONTH` | not implemented |
| `BYMONTHDAY` under WEEKLY | it would mislead |
| a day no listed month has | it would mislead |
| an INTERVAL over 10,000 | it is a typo, and its dates would overflow |
| COUNT together with UNTIL | RFC 5545 forbids the two in one rule |
| a numbered weekday (`2TU`) under anything but MONTHLY, or YEARLY with `BYMONTH`; beside `BYMONTHDAY`; or past the fifth | the expander counts weekdays within a month alone |
| a part written twice, malformed or empty, a rule with no `FREQ`, and one with no text | it has no one meaning |

**Evidence:** Porting found a bug in the original: a YEARLY period began at the start's month, so a `BYMONTH` earlier in the year was missed in the last year of a window.

**Acceptance:** `RecurrenceCasesTest.aRuleWithAPartTheExpanderLacksIsRefusedNotGuessed` and `aRuleThatCouldNeverOccurOrOverflowsIsRefused` refuse a rule of each row, but for a numbered weekday past the fifth, which no test covers; `RecurrenceCasesTest.theNineFixedRulesGiveTheOwnerAppsOccurrences` passes the fixed rules, and `RecurrenceCasesTest.aRareMinutelyRuleSkipsTheDaysItExcludes` a rare one.

**Since:** 2026-12-25 · builder · the table lists every rule the parser refuses, and Acceptance names its tests

### D-R68 · Cron is input only

**Rule:** Raw cron is accepted as input, converted to a rule, and never stored. Beyond Mnemo's five numeric fields it takes names (`MON`, `JAN`), `L` (the last day; `FRIL`, the last Friday), `#` (`TUE#2`, the second Tuesday) and several lines as one rule, their union. `W`, `?`, seconds and years are refused.

**Evidence:** Decision 17 (owner, 2026-10-08). Not built: no screen takes a cron line, and only tests call `Cron.toRecurrence`; decision 17 shows the line read-only in the When sheet and leaves typing one to the capture line.

**Acceptance:** `CronTest` passes.

**Since:** 2026-12-26 · owner · Evidence: no screen takes a cron line yet, agreed

### D-R69 · One recurrence engine

**Rule:** Recurrence expansion is one engine for every item kind, and it reads `occurrence_edit` (R71).

**Acceptance:** Tasks, events, reminders and habits all expand through `com.hazia.factotum.core.recurrence`, with no second expander in `core/` or `data/`.

**Since:** 2026-10-01 · unrecorded · migrated

### D-R70 · Reminders on a repeating item

**Rule:** A reminder on a repeating item fires at its next occurrence after a given moment that the completion log has not resolved; the search starts at the beginning of the day before that moment, earlier by a positive offset. A whole-day item's reminder fires at the reminder's anchor, else at 09:00 (R56), unless its rule sets times (`BYHOUR`, a random window, cron). A rule this version cannot read, from a newer peer, silences only its own item's reminders.

**Why:** A whole-day occurrence sits at midnight and fires hours later; a search starting at the given moment missed the rest of a day for a reminder set before its anchor (fixed 2026-10-02).

**Acceptance:** `RecurringItemTest` passes, including a whole-day item reminded before its anchor after a firing has passed.

**Since:** 2026-12-26 · owner · answer 5 of `decisions/21-rule-answers.md`, wording the builder's

### O-R240 · Calendar files

**Rule:** A one-off item with a start date, or a repeating one of kind RRULE or RULE_SET (R62), can be saved as an `.ics` file, written as the values say. Items with no start date or with DAY, WEEK or FROM edits (R72), random kinds, PLANNED and ROLLING are left out, and the app says which. It is saved only after R236's warning that the file is not encrypted, and comes after v1.

**Why:** A file another calendar reads; the other kinds have no true RFC 5545 form.

**Values:**

| What | In the file |
|---|---|
| a whole-day item | dates and no times |
| a repeating item's start | its first real occurrence, since R65's DTSTART differs from RFC 5545's |
| its moved, cancelled and added occurrences (R71) | exceptions |
| a RULE_SET | one event per rule, each with its own exceptions, since RFC 5545 advises against several RRULEs in one |

**Evidence:** jtxBoard's iCalendar (P19); the review of 2026-12-05 found ROLLING's and PLANNED's dates undefined or fake; owner, 2026-12-05: yes, some after v1; which ones is the builder's cut, confirmed by the owner 2026-12-05. Not built.

**Acceptance:** `IcsTest` writes an RRULE item whose start the rule does not match, and a RULE_SET of two set times, each with a moved and a cancelled occurrence, and a one-off with a time and one for the whole day, reads them back with an RFC 5545 parser to the same occurrences over two years, and leaves out and names an item with a FROM edit and a ROLLING habit.

**Since:** 2026-12-26 · owner · answer 36 of `decisions/21-rule-answers.md`, wording the builder's

### D-R264 · Outside calendars

**Rule:** On the phone, Calendar can show the outside calendars the person picks, read from Android's own calendar store, and an event in one that the phone may write to can be changed and deleted in Factotum, which writes that change to the store and nowhere else. An outside event never becomes an item: it is not in the folder, not in a backup, and not counted in how full a day is (R229).

**Values:**

| Case | What happens |
|---|---|
| which calendars | picked one by one on each device, none at first; the picks are `calendar_link`, which stays on the device (R19) |
| the permission | reading is asked for when the first calendar is picked, writing at the first change; while one is refused or taken back, nothing is shown, or nothing is written, and Calendar says so |
| an event made in Factotum | is Factotum's own (R46); none is added to an outside calendar |
| a calendar the phone may only read | shown, and its events offer no change |
| a change | only the fields the person changed are written, after the event is read again; one that changed meanwhile is shown as the calendar holds it, and nothing is written |
| Undo | writes back the fields as they were, or puts a deleted event back |
| a repeating event | "Only this one" or "Every one" is asked before anything is written |
| an event with guests | the app says that the guests may be told, before it writes |
| Windows | shows none: it has no such store, and Factotum signs in to no account (R199) |

**Evidence:** Owner, 2026-12-26 (answer 37), against the recommendation to only show them. The builder's, to be confirmed by the owner: that the phone alone shows them, that an event can be deleted too, that an outside event never becomes an item and does not count in how full a day is, and the values. Not built: tier T6 (`docs/screens/purpose-map.md`, Outside calendars).

**Acceptance:** `OutsideCalendarsTest` on Robolectric shows events of a picked calendar only, writes one changed field and leaves the others, writes nothing to an event that changed meanwhile or to a calendar that is read-only, puts a change and a deleted event back with Undo, shows nothing without the permission to read and writes nothing without the one to write, changes one occurrence without the series, and finds no line in the folder and no item after all of it.

**Not:** Only showing them (owner, 2026-12-26). Copying outside events in as items: each would be there twice, and a change on one side would not reach the other.

**Since:** 2026-12-26 · owner · answer 37 of `decisions/21-rule-answers.md`, the values the builder's

### D-R249 · The When sentence

**Rule:** The When sheet reads an item's start, end and recurrence as one sentence of decision 17's grammar, and writes the sentence back as the stored forms below, so a sentence read back stands for the days and times it was written for, though not always in the same words (the values say when). A date more than a year before or after the day it is read shows its year ("until 30 Jun 2028"), but never the date a yearly repeat falls on. A schedule the grammar cannot say, such as a planner habit, a cron rule set or a rule with a part the sentence has no word for, reads as "Repeats by its own rule" and changes only when a new sentence is chosen, and an option no stored form can hold is not offered, as decision 17 hides impossible options.

**Why:** One sentence for dates, times and repeats (decision 17, owner 2026-10-08); a sentence that read back differently from what was chosen would lose the person's schedule unasked.

**Values:**

| The sentence | Stored as (R62) |
|---|---|
| Once on [date] at [time] · from [a] to [b] · all day | the start date and time, no recurrence; from–to sets `end_time`, on the next day when [b] is before [a]; a [b] equal to [a] becomes an hour later |
| Every [n] days · weeks on [days] · months on day [d], the last day or the [nth] [weekday] · years on [date], at [time] | one RRULE with INTERVAL, and BYDAY for a week's days, BYMONTHDAY for a month's day (-1 for the last) or an ordinal BYDAY for its [nth] [weekday]; the start's own weekday, its own day of the month up to the 28th and a year's date are left to the start, and so is the time |
| day 29 to 31 of a month, 29 February | BYMONTHDAY 28 to the day with BYSETPOS -1, and BYMONTH 2 for 29 February: the last day in shorter months, 28 February in other years |
| … at [t1] and [t2] | RULE_SET, one rule per time with BYHOUR and BYMINUTE (R65) |
| … from [a] to [b], days or longer | the item's span: each occurrence lasts as the first (R248) |
| Every [n] minutes · hours between [a] and [b], or all day, on [days] | daily rules, one per minute past the hour, giving [a], [a]+[n], … up to [b]: one RRULE when a single rule says it, else a RULE_SET, whose rules name all seven days when each holds one hour, which tells them from set times; read back, [b] is the last time given |
| … on [days], [b] being before [a] | the times past midnight in rules of their own, on the day after each of [days] |
| … giving one time alone, [n] being longer than the window | the same rule, which reads back as every day, or every week on [days], at that time |
| … at [k] random times between [a] and [b] | RANDOM_WINDOW, or RANDOM_TIMES for [k] over 1, an end or a window past midnight (R63); [k] is at most the minutes in the window |
| Every [a]–[b] [units] at random, at [time] or between [a] and [b] | RANDOM_DAYS, or RANDOM_GAPS for a unit other than days, a window or an end (R63) |
| Every [n] days · weeks · months after it's done | ROLLING (R87) |
| …, starting [date] | the start date, once moved from Once's date |
| forever · until [date] · [n] times in all · for [n] days | no end · an until at the end of that date, or in a window past midnight at [b] on the day after, so the last night is whole · a count · R63's until, which reads back as "until [date]" |

| Not offered (stored forms cannot hold it) | Provisional |
|---|---|
| after it's done by minutes, hours or years, with an end, at several times, between two times or at random times | yes |
| a random time on an interval over 1, or by months or years | yes |
| random gaps of years, or with several times or all day | yes |
| [n] times in all with several times a day, or by minutes or hours, where a RULE_SET counts each rule apart | yes |
| several times on Once | yes |
| for [n] days on anything but minutes or hours, where until [date] says it | yes |
| from–to, or days, as the item's own end on anything but an event (only an event has `end_date` and `end_time`) | no: the item rules |
| after it's done: only a habit can hold it, and no screen offers a habit one (R87) | no: the item rules and R87 |
| all day, a random time, or a window with no first time, on a standalone reminder (it always has a time) | no: the item rules |

**Evidence:** Decision 17 (`decisions/17-screens-t1.md`, owner 2026-10-08; the behaviour reference `docs/screens/t1/when-prototype.html`); M1's When sheet (`docs/m1-phone-app.md`, owner 2026-11-30); the year, owner 2026-12-26. The stored forms, the options not offered, "Repeats by its own rule", and the line under the sentence ("each day's last at 17:00" while [n] does not reach [b], "once a day" while the window gives one time) are the builder's, to be confirmed. `When.kt`, `WhenStore.kt`, `WhenWords.kt`. A window past midnight stored before 2026-12-26, on named days or with an until, rang at other times than its sentence said, so it reads as "Repeats by its own rule"; one whose rules held one hour each reads as set times every day. Not checked: a phone.

**Acceptance:** `WhenTest` writes each row's sentence, reads it back to the same sentence and words (but for "for [n] days", which it only stores as R63's until), expands day 31, 29 February, minutes in a window, a night on named days, the last night before an until and two times a day to the occurrences they say, reads out the next and the last of them, that last night included, reads a window its step does not fill back to its last time and one with one time as that time a day, keeps random times within their window's minutes, reads the approved mockups' sentences ("Once on Tue 1 Dec at 10:30", "Every 2 weeks on Mon, Thu at 09:00, until 30 Jun"), reads a planner habit and a cron rule set as "Repeats by its own rule", offers none of the options not offered, and shows the year of a date a year and a day away but not of one a year away; `WhenWriteTest` writes a sentence to a task in one change that keeps its due date, and an event's overnight span with its end on the next day; `ItemPageTest` writes nothing on Done when the sheet opened on a rule the sentence cannot say and nothing was chosen.

**Not:** Storing the sentence's words; the stored forms are the only truth, and the sentence is read from them each time.

**Since:** 2026-12-26 · owner · answer 14 of `decisions/21-rule-answers.md`, wording the builder's

## 8. Occurrence edits

### D-R71 · The occurrence-edit log

**Rule:** Every repeating item has one insert-once `occurrence_edit` log, with the scopes OCCURRENCE, DAY, WEEK, FROM and EXTRA. An edit's `changes` holds only the fields it sets, and edits apply in stamp order, field by field. A move is one OCCURRENCE edit with `moved_to`.

**Evidence:** ADR 11 (`decisions/11-occurrence-edits.md`); the engine in `com.hazia.factotum.core.recurrence` (`OccurrenceEdits.kt`), the log in `com.hazia.factotum.data.item`.

**Acceptance:** Nine of the 10 cases of `decisions/cases/11-occurrence-edits.jsonl` pass on the engine (`OccurrenceEditsTest`, with `tools/occurrence_sim.py`'s fixture), and the tenth, `shared-one-mechanism`, in `OccurrenceEditSyncTest`, which also runs the concurrent moves, the concurrent field edits and the clash across two syncing devices.

**Not:** Tendril's Entry exception columns and `HabitScheduleEdit`: replaced by this log.

**Since:** 2026-12-26 · owner · Acceptance says which test holds which of the ten cases, agreed

### D-R72 · What each scope reaches

**Rule:** An OCCURRENCE edit names the series' own date-time, and follows its day when the series' time changes (R50), and a skip takes the added occurrences at that date-time too; DAY, WEEK and FROM reach occurrences where they are at that point, moved and added ones too. A new pattern is a FROM edit with `week_days` or a rule, which takes the place of the item's own from the edit's date, as the values say; each day follows the latest-created pattern dated on or before it. An added occurrence is keyed by its edit, so it never replaces the series' occurrence at the same time.

**Values:**

| A FROM edit with | Repeats the item from its date |
|---|---|
| `week_days` | every week on those days, with no end; the interval, the until and the count of the rule before it do not carry over |
| a rule | as that rule says, counting its interval and its count from that date |

| Case | What happens |
|---|---|
| an added occurrence at the series' own time | both show, and one Done, Skip or Undo is for the two together: the completion log names an occurrence by its date-time (R50) |
| an added occurrence where the series had put one that was moved since | the two stand apart but share that name, so one Done, Skip or Undo is for both |

**Evidence:** Tendril's split series and its "weekly" move behave the same. `patternsOf` in `OccurrenceEdits.kt` (read 2026-12-25). No screen makes a FROM edit or adds an occurrence, but "Keep both" of a clash can (R74). A WEEK edit with `week_days` is no pattern: it confirms one week (R91). An OCCURRENCE edit is put on its day's occurrence by `Series.follow` before any edit applies, and before clashes are looked for.

**Acceptance:** `OccurrenceEditsTest` applies each scope over moved and added occurrences, as `tools/occurrence_sim.py` does: `fromNowOnReachesOccurrencesWhereTheyAreNow`, `aNewWeeklyPatternFromADate`, `aNewRuleFromADateRepeatsDifferentlyFromThen`, `aLaterCreatedRuleWithAnEarlierDateEndsTheEarlierCreatedOne`, `anAddedOccurrenceAtASeriesTimeKeepsBoth` and `aConfirmedWeekReplacesTheSeriesDaysAndKeepsWhatWasMovedOrAddedThere`. With the series' time changed from 08:00 to 20:00, a skipped, a moved and a renamed day stay so, and with two times a day only the edits at a time that stayed do. Its `aSkipTakesTheAddedOccurrencesAtItsDateTime_SPEC_R72` skips the added ones, which the simulator leaves. `OccurrenceEditSyncTest.eachOccurrenceKeptByKeepBothCanBeSkipped_SPEC_R72` and `anAddedOccurrenceAtTheSeriesTimeIsSkippedWithIt_SPEC_R72` skip one on two devices and undo it. `HabitsScreenTest.twoOccurrencesAtOneTimeAreTwoRowsOnTodayAndInHabits_SPEC_R72` draws the two. Not tested: `week_days` over a rule with an until or a count.

**Since:** 2026-12-26 · owner · answer 8 of `decisions/21-rule-answers.md`, wording the builder's

### D-R73 · A clash on one occurrence asks

**Rule:** Two live OCCURRENCE or FROM edits on one place, from two devices, neither having seen the other, that set a same schedule field to different values, or of which one skips an occurrence the other moves, retimes or gives another length, make a question, until an edit that has seen both settles it. The clash is computed from the ids of the edits on the same place each author had seen, live or undone, never stored.

**Evidence:** ADR 11 (owner, 2026-10-01: a same-occurrence clash asks, like ADR 01); a skip against a move, owner 2026-12-26. `clashes` in `OccurrenceEdits.kt`. Until a skip against a move is answered the later of the two applies.

**Acceptance:** `OccurrenceEditSyncTest` makes the clash on two devices and a third that saw only one, and asks exactly once; it asks the same way when one device skips an occurrence the other moves, and keeping the move undoes the skip on both.

**Not:** A base stamp, as ADR 11 said: one stamp cannot tell that a third device never saw an edit.

**Since:** 2026-12-26 · owner · answer 13 of `decisions/21-rule-answers.md`, wording the builder's

### D-R74 · Answers are edits

**Rule:** An answer is a new edit that has seen both versions, and only those. Keeping one leaves the occurrence where that version had it: the answer sets the version's schedule fields again, and sets back the day, time, length and skip only the other set, while the other's title still merges. Keeping both (one occurrence only, which neither version skipped) also adds an occurrence where the earlier version had put it, with its title, length and time block, under an id made from that version's latest edit, so two devices keeping both make one; the two are one write.

**Why:** The card shows two versions (R260), and the one chosen must be the one kept.

**Evidence:** `OccurrenceRepository.version` and `answer`. Setting back a skip is an edit with `skip` false, which a version before Schema 37 reads as no skip of its own, so there the occurrence stays skipped until it is updated. Two devices answering differently make two corrections that clash in turn. A trigger refuses any change to an edit but the one undo.

**Acceptance:** `OccurrenceEditSyncTest` answers each way, keeps an edit without the other's day or time, keeps the earlier of two pattern changes, answers differently on two devices, and is refused an update. `ClashesTest` keeps an edit without the other's time on a whole-day item and without the other's length on a habit, and keeps both versions' lengths, and on both the title the earlier one set.

**Not:**
- Setting back what only the other set on a pattern changed from a day on (FROM): its time, length or rule still merges into the one kept, and the card says so (R260). No screen makes such an edit yet.
- Taking a length away from an item with none of its own: an edit cannot say "no length", so one only the other set stays, and the card says so. No screen sets an occurrence's length yet.

**Since:** 2026-12-30 · owner · Acceptance brought up to date by the builder; the Rule since 2026-12-26: answer 13 of `decisions/21-rule-answers.md`, wording the builder's

### D-R75 · Series edits

**Rule:** Renaming a series renames its moved occurrences. Tasks and events gain "this week" and "from now on" edits.

**Evidence:** ADR 11. Not built: no screen offers "this week" or "from now on".

**Acceptance:** `OccurrenceEditsTest` renames a series with a moved occurrence, and `OccurrenceEditSyncTest.thisWeekAndFromNowOnWorkOnTasksToo` retimes one week of a repeating task and renames it from a later week on.

**Since:** 2026-12-26 · owner · "this week" and "from now on" are for events too, and no screen offers them yet, agreed

### D-R76 · Habit fields in an edit

**Rule:** An edit's `block` field is read and merges silently (R95). The habit fields `sort_order`, `rule_patch` and `pause` stay in `changes` as raw JSON, as written, so nothing a newer peer wrote is lost on a round trip.

**Why:** Factotum edits a rule with a FROM edit and pauses on the item.

**Acceptance:** `OccurrenceEditSyncTest.habitFieldsThisVersionDoesNotApplyReachAPeerAndComeBackAsWritten_SPEC_R76` sends an edit with `sort_order`, `rule_patch` and `pause` to a second device, which undoes the edit and sends it back, and the three are as they were written.

**Since:** 2026-12-26 · builder · Acceptance names its test, which goes through the folder; the Rule unchanged since 2026-10-02 (migrated)

### D-R77 · Edits reach reminders

**Rule:** Reminders fire on the edited occurrences: a skipped one is quiet, a moved or retimed one fires at its new time, and an added occurrence on a whole-day item fires at the anchor unless it was given a time.

**Acceptance:** `OccurrenceEditSyncTest.aSkippedOccurrenceDoesNotFireAndAMovedOneFiresAtItsNewTime`, `anAddedOccurrenceOnAWholeDayItemFiresAtTheAnchor`, `aRetimedOccurrenceFiresAtItsNewTimeWithoutBeingMoved` and `anAddedOccurrenceGivenATimeOnAWholeDayItemFiresAtThatTime` pass.

**Since:** 2026-11-21 · builder · migrated

### D-R78 · Every edit is kept

**Rule:** Every occurrence edit is kept, however old, so past days keep showing what happened. A policy for the log's growth waits for a measurement that it has grown too large.

**Acceptance:** none: nothing deletes an edit, and a test of a growth policy waits for that measurement.

**Since:** 2026-10-04 · owner · migrated

## 9. Habits and trackers

### D-R79 · Trackers move across as they are

**Rule:** Chronicle's trackers move across as they are, in `tracker`, `tracker_choice`, `tracker_reading` and `goal`, one field group per row, as Chronicle stamps whole rows, except a tracker's label, a group of its own. Their domain rules are triggers, listed below. A reading's time is a floating local date-time (R66), and a tracker's category is a label (R111).

**Values:**

| Domain rule | Kept by |
|---|---|
| one value per reading | trigger |
| a rating from 1 to 5 | trigger |
| a unit only on a number tracker | trigger |
| a CHOICE tracker has no default | trigger |

**Evidence:** `TrackerType` in `TrackerRepository.kt` (NUMBER, BOOLEAN, RATING, CHOICE); `com.hazia.factotum.data.tracker`; the triggers are in `SchemaTriggers.kt`. The units are Chronicle's without HOURS (`TRACKER_UNITS`, R102).

**Acceptance:** `HabitCasesTest.trackerAndReadingRulesHold` refuses a row breaking each rule: a reading with two values or none, a rating of 0 or 6 on a reading or a default, a unit on a yes/no or rating tracker, and a default of any kind on a CHOICE tracker. `LabelCasesTest.aLabelDeletedOnOneDeviceDoesNotReviveATrackerDeletedOnAnother` deletes the label a tracker carries on one device and the tracker on another: the tracker stays deleted, with no label.

**Since:** 2026-12-25 · builder · the tracker's label as a group of its own stated

### D-R203 · A choice tracker's choices

**Rule:** A CHOICE tracker's choices are added, renamed, recoloured, moved, deleted to the Trash, restored and deleted forever as a database's Select options are (R154), each name taken once per tracker, ignoring case; unlike a deleted option, which reads as none, a deleted choice still reads on the Logs that picked it. A Log picks a live choice of its own tracker and keeps the id it picked, read through merges. After every import, a choice in the Trash comes back when a device that had not seen its delete Logged it, or a choice merged into it, after the delete, and live choices a sync left with one name merge into the lowest id, the one made first.

**Why:** A CHOICE tracker had no way to get its choices, and one person's choices are a list they reorder and prune like any Select.

**Values:**

| Case | What happens |
|---|---|
| a name a live choice of the tracker has, ignoring case | refused on add, rename and restore |
| a choice on a trashed tracker or one that is not CHOICE | refused |
| a move | writes the moved choice only, between its neighbours' places; all are renumbered only when no place is left between two |
| a deleted choice | leaves the list, and a device that has seen the delete refuses a new Log of it; the Logs that picked it still read it |
| a Log of a trashed choice, or of a choice merged into it, by hand, on a device that had not seen the delete, stamped after it | the choice comes back, stamped automatically from its delete |
| two live choices of one tracker and one name after a sync | the one with the higher id goes, `merged_into` the first, stamped automatically; its Logs read as the first |
| a merged choice | not in the Trash, so neither restored nor deleted forever; a new Log naming it picks the choice it went into |
| a choice deleted forever | the purge travels; its Logs, and those of choices merged into it, read as its id, which names no choice from then on |

**Evidence:** `TrackerRepository.kt` (`addChoice` to `settleChoices`), run after each import by `Factotum.kt`; `merged_into` added in Schema 27. A choice is one field group (R79), so a rename and a move of one choice on two devices keep the later of the two. Owner's answers 2026-11-25: the Select options' set of writes, and duplicates merge into the first.

**Acceptance:** `TrackerChoicesTest` adds, renames, recolours and moves choices and refuses a taken name, a blank one and a choice on a NUMBER tracker, and on a trashed tracker until its restore; refuses a Log of a deleted choice or another tracker's; restores and deletes forever from the Trash, with Logs keeping the id; merges two choices of one name made on two devices into the first on both, refuses to restore or delete forever the merged one, and Logs it as the first, which still names those Logs once deleted forever; brings back a choice Logged after its delete, directly or through a choice merged into it, but not one Logged before it or Logged and undone; keeps a rename made elsewhere when a move lands; and renumbers when a move falls between two tied places.

**Not:** Merging duplicates by rewriting the Logs' `choice_id`: every device would write the Logs again, and a Log keeps the id it picked. Keeping both duplicates: the owner chose the merge (2026-11-25). Reading a deleted choice as none on its Logs, as a deleted option reads (R154): a Log records what was picked then, and without its choice it would hold no value.

**Since:** 2026-11-25 · owner · agreed rewording

### D-R80 · A habit is an item over a tracker

**Rule:** A habit is an item of kind HABIT with a required `tracker_id`, and Logging it is a reading on that tracker. A habit and its tracker are made in one write, or the habit uses an existing tracker and shares its Logs, which belong to the tracker. Deleting a habit leaves the tracker and its Logs.

**Evidence:** ADR 06 (`decisions/06-habit.md`); owner's answers 2026-10-02; `HabitRepository` in `com.hazia.factotum.data.item`.

**Acceptance:** The 8 cases of `decisions/cases/06-habit.jsonl` pass (`HabitCasesTest`), with the owner's answers and as later rules changed them: `tendril-counting-and-undo` on a number tracker alone (R82), and `tendril-planner-fields` with a length allowed on a task (R85).

**Since:** 2026-12-26 · owner · answer 16 and 20 of `decisions/21-rule-answers.md`, wording the builder's

### D-R81 · No streaks in Habits

**Rule:** Inside Habits, nothing stores or shows a streak, a chain or a missed-day count. Nothing outside Habits inherits the rule.

**Evidence:** `decisions/06-habit.md` records it as the owner's rule of 2026-09-30, citing the source constraint `0.14`. `HabitPresence.kt:51` keeps no count of misses.

**Acceptance:** No table or column stores a streak or missed-day count, and presence (R82) returns none.

**Not:** Tendril's stored streak columns and its `show_habit_streaks` setting: not carried over.

**Since:** 2026-09-30 · owner · migrated

### D-R82 · Presence

**Rule:** A habit is yes/no only: each of its occurrences is Logged or it is not. Anything counted or rated is a tracker of its own, never a habit, and the trackers the person wants in sight stand on Today as rows. A habit's presence is derived as in `HabitPresence`: the days this month, the last date, and the usual time, withheld below 3; it counts a "yes", and a "no" counts for nothing.

**Evidence:** ADR 06; owner's answer 2026-10-02; owner, 2026-10-13 (`decisions/19-screens-t3.md`, T3a, answer 1: habits are yes/no only) and 2026-12-26; `HabitPresence`, from Chronicle. A number or rating habit an older version made is still read, any Log of a day marking that day's occurrences done, and none of its Logs is deleted (`HabitCasesTest.aHabitMadeOnANumberOrARatingBeforeIsDoneOnceItHasALogThatDay_SPEC_R82`). Not built: trackers on Today.

**Acceptance:** `HabitPresenceTest` counts a habit's "yes" Logs and none of its "no" ones, for the days this month, the last date and the usual time; `HabitCasesTest` refuses a habit on any tracker but a yes/no one (R83).

**Since:** 2026-12-26 · owner · answer 20 of `decisions/21-rule-answers.md`, wording the builder's

### D-R83 · Habit types and Logs

**Rule:** A habit is a yes/no habit (R82): the app makes one only on a live yes/no tracker, its own or one it shares, and a Log must be of its tracker's kind. A habit's Log with no value is a "yes". A number tracker's daily amount is Chronicle's recurring, automatic DAY goal, one per tracker; of two made on devices apart, the one edited last counts, as it does for a chart's line.

**Evidence:** Owner, 2026-10-13 and 2026-12-26 (R82); `HabitRepository.create` and `log`; `TrackerRepository.addDailyGoal` and `progress`. A number habit an older version made still Logs its tracker's own amount per Log.

**Acceptance:** `HabitCasesTest` Logs a yes/no habit without a value and refuses a habit on a number and a rating tracker, and `aYesNoHabitLoggedWithAnExplicitValueKeepsIt` keeps an explicit no and an explicit yes; `aHabitTakesOnlyALiveTrackerItCanLog_SPEC_R83` refuses a choice tracker, a deleted one and one that does not exist; `ofTwoDailyGoalsMadeApartTheLastEditedCountsOnBothDevices_SPEC_R83` reads one goal on both devices.

**Since:** 2026-12-26 · owner · answer 20 of `decisions/21-rule-answers.md`, wording the builder's

### D-R84 · Deleting a tracker

**Rule:** Deleting a tracker deletes its habits and goals; a purge takes its goals too, which name it without a foreign key. A habit another device made on it meanwhile reads as deleted. Undo on a tracker takes back the day's reading made last; a habit's is R251's.

**Evidence:** Owner's answer 2026-10-02 (a habit whose tracker is deleted goes with it).

**Acceptance:** `HabitCasesTest` and `VocabularyTest` delete, restore and purge a tracker with habits and goals. `HabitCasesTest.undoTakesTheLogMadeLastNotTheLatestTime` takes back a tracker's reading made last.

**Since:** 2026-12-26 · builder · Undo on a number habit is gone with number habits (R82); before, it took the day's last Log

### D-R85 · Habit columns

**Rule:** A habit's own columns sit in the item groups below.

**Values:**

| Column | Group |
|---|---|
| `tracker_id`, `block_id` | details (a block merges silently) |
| `pause_from`, `pause_until` | schedule |
| `duration_min`, on a task too (R229) | schedule |
| `roll_every`, `roll_unit` | schedule |
| `plan_n`, `plan_per`, `plan_days`, `plan_blocks` | schedule (R92) |
| `if_id`, read only from a peer older than Schema 32 | if (R221) |
| `energy` | energy (R222) |

**Evidence:** Spike 2: the planner needs `block_id` (the habit's default time block) and `duration_min`. `RecurrenceColumns` is embedded in `ItemEntity`. A task's length is taken from Schema 37 on (`SchemaTriggers.kt`, `ItemRepository.setLength`).

**Acceptance:** `HabitCasesTest.habitColumnsChangedOnTwoDevicesAskOnlyForTheSchedule` changes a details column on two devices with no question, then a schedule column on two devices with one. A task takes a length and refuses a pause and a block.

**Since:** 2026-12-26 · owner · answer 16 of `decisions/21-rule-answers.md`

### D-R86 · Pause

**Rule:** A habit is paused from `pause_from` to `pause_until`, both days included; no `pause_until` means until resumed, as in Tendril. Pause is kept per habit, and goes by the personal day.

**Evidence:** Found in slice 06b: habits sharing a tracker shared one pause, as their state was keyed by tracker.

**Acceptance:** `PlannerCasesTest.twoHabitsOnOneTrackerPauseOnTheirOwn` passes, and a habit paused until a day is quiet on that day and due the day after.

**Since:** 2026-12-26 · owner · both days of a pause are included; before, not said, agreed

### D-R87 · Rolling habits

**Rule:** No screen offers a rolling habit: a habit repeats every day or on chosen weekdays (owner, 2026-10-13; R224), though the data layer keeps the kind ROLLING ("due again N days after the last Log", Tendril's default). A rolling habit falls due a period after the day of its last Log that counts as presence, or at its start before any, and stays due every day until a Log. A month is a calendar month.

**Evidence:** Owner's answer 2026-10-02.

**Acceptance:** `HabitCasesTest` rolls a habit by days, and `HabitPresenceTest.aRollingMonthIsACalendarMonth` by a month.

**Not:** Tendril's 30-day month.

**Since:** 2026-12-26 · owner · no screen offers a rolling habit (owner, 2026-10-13); Acceptance names the month's test, agreed

### D-R88 · Logged occurrences are quiet

**Rule:** A Log naming an occurrence silences that one, and when the time of a habit with one occurrence a day changes, a Log naming the old time silences the occurrence of the same date, as R50 says of a completion. A Log naming none silences the first other occurrence of its personal day, so one dose of three leaves two. Logs go by the personal day.

**Evidence:** Owner, 2026-12-26 (answer 8 of `decisions/21-rule-answers.md`); that it holds for a habit's Log too is the builder's reading. A Log from Schema 37 on says whose occurrence it names (`habit_id`), as habits can share a tracker (R83); an older one names its time alone.

**Acceptance:** `HabitCasesTest.aLogNamingNoOccurrenceQuietsOnlyOneOfTheDays` Logs one dose of three, the other two still fire that day, and the next day's first fires as usual. A pill Logged at 08:00 and then set to 09:00 stays quiet that day.

**Since:** 2026-12-26 · owner · answer 8 of `decisions/21-rule-answers.md`, wording the builder's

### D-R89 · Time blocks

**Rule:** Time blocks are Tendril's rows in `habit_block`, one group each, with a block's weekday times in its own text (`SAT,SUN@480-630`). The five defaults are written when a database is made or upgraded to blocks, under fixed ids and one fixed stamp, so two devices hold the same five and any real edit is newer. A habit names its block without a foreign key, so a deleted block leaves its habits at any time of day.

**Evidence:** `com.hazia.factotum.core.plan`, ported from Tendril's `CalendarSchedule.kt`; the 7 to 8 `AutoMigrationSpec` seeds the defaults.

**Acceptance:** `PlannerCasesTest` makes a database on two devices and finds the same five blocks.

**Since:** 2026-10-02 · builder · migrated

### D-R90 · The week planner

**Rule:** Each habit's occurrences come from the expander with the occurrence edits applied, less its paused days and the occurrences a routine's window holds (R221); the planner only places them and suggests. The load a suggestion balances is what is left, so a routine's minutes are not counted in it, and each day follows the rule in force on it, the item's own or one a FROM edit set.

**Evidence:** Tendril's planner tests that still apply pass (`PlannerTest`). `HabitRepository.planWeek` leaves out what a routine holds. Not checked: a suggestion for a day a routine fills.

**Acceptance:** `PlannerTest` and `PlannerCasesTest` pass. `HabitIfTest.aHabitIsAStepOfSeveralRoutinesEachHoldingItsOwnOccurrences` finds no occurrence a routine holds in the week's plan, and the dose no routine holds in it.

**Not:** Tendril's planner counted the week before its edits.

**Since:** 2026-12-25 · builder · the occurrences a routine holds named as left out

### D-R91 · A confirmed week

**Rule:** A confirmed week is laid out before the other edits, so every DAY, WEEK and FROM edit reaches its days whenever it was written, and a moved or added entry in that week stays. Confirmed days count only from the habit's start and on its own days. The days suggested leave out paused and skipped ones.

**Acceptance:** `PlannerCasesTest.aConfirmedWeekTakesTheSkipMadeBeforeItAndTheTimeSetAfter_SPEC_R91` skips a Wednesday, confirms Monday, Wednesday and Saturday, then moves Monday to 07:00: the week has Monday at 07:00 and Saturday. `PlannerTest.editsMadeBeforeAWeekIsConfirmedReachItsDays` does the same with a FROM edit's block.

**Not:** Clearing whatever was in the week on confirmation (slice 11's rule).

**Since:** 2026-12-26 · builder · Acceptance names its tests; the Rule unchanged since 2026-10-02 (migrated)

### D-R92 · PLANNED habits

**Rule:** No screen makes a PLANNED habit: the habit planner is dropped, and this kind and its reminders (R96) are kept unused for a possible other use (owner, 2026-10-13). PLANNED is `plan_n`, `plan_per` (DAY or WEEK), `plan_days` and `plan_blocks`, on a HABIT only. Its occurrences are placed as the values say.

**Values:**

| Kind | Where its occurrences go |
|---|---|
| "n a day" | they have no set time: the i-th of a day is at i seconds past midnight, an ordinal no real time uses, and it sits in the block it names or is spread evenly over the blocks in their order |
| "n a week" | nowhere until a WEEK edit confirms the week's days; until then the planner suggests them as Tendril does (evenly spaced, rotated to keep the busiest day lightest, then the load even), each habit on the load the earlier ones left |

**Evidence:** Spike 2: PLANNED round-trips to Tendril's plans on 500/500 random weeks.

**Acceptance:** `PlannerTest` and `PlannerCasesTest` pass.

**Since:** 2026-12-26 · owner · no screen makes a PLANNED habit (owner, 2026-10-13); before, it read as if one did, agreed

### D-R93 · Placing an occurrence

**Rule:** An occurrence goes in the first block that applies, in the order below. Each pair of blocks that overlap on a day is reported. With every block deleted, "n a day" occurrences are at any time, and still exist to be Logged.

**Values:**

| Order | Block |
|---|---|
| 1 | a set time: the block holding it (start in, end out), else outside every block, kept and shown |
| 2 | the block an edit gave the occurrence, or none |
| 3 | its slot's block |
| 4 | the habit's block |

**Acceptance:** `PlannerCasesTest` (a set time in a block, an edit's block, a slot's block) and `PlannerTest` (a set time outside every block, the habit's block, `overlappingBlocksAreReportedOncePerOverlappingPair`) pass.

**Not:** Tendril placed no "n a day" occurrence once every block was deleted.

**Since:** 2026-12-26 · builder · every overlapping pair is reported, not only neighbours

### D-R94 · Timed and whole-day occurrences

**Rule:** The personal day of a whole-day occurrence is its own date; only a timed one moves to the day before when the day starts after midnight. An occurrence is timed when the item has a set time, its day's rule sets a time, or an edit gave it one, and this one rule serves the planner, the lists of a day, a routine's run (R223), pause, Logs and reminders, and by the item's set time alone the day a rolling habit falls due on (R87). Times within a personal day are in order from its start, so 01:00 comes after 23:00 when the day starts at 04:00.

**Acceptance:** `PlannerCasesTest.aWholeDayOccurrenceIsPausedOnItsOwnDateWhenTheDayStartsLater` and `aTimedOccurrenceBeforeTheDayStartBelongsToTheDayBefore` (a pause and its reminder read an occurrence before the day start as the day before's), `PlannerTest.aTimeBeforeTheDayStartIsPlacedLastOnTheDayBefore_SPEC_R94` (the week ends at 04:00 on Monday), `HabitsDayTest.habitsAfterMidnightAreTheEndOfTheirPersonalDay_SPEC_R94` (the list, two routines and a Log), `HabitPresenceTest.aRollingHabitBeforeTheDayStartIsDueThePersonalDaysAfterItsLastLog_SPEC_R94` (an edit's time too, which leaves it on the date it was due) and `HabitsDayTest.aHabitAfterMidnightDueAfterItsLastLogCountsPersonalDays_SPEC_R94` (its list, its reminder and its routine's run), `HabitCasesTest.aDaysProgressAndUndoReachItsHoursPastMidnight_SPEC_R94`, and `TodayTest` and `TodayOrderTest` (Today's rows) pass.

**Since:** 2026-12-26 · builder · the planner, Habits, routines and a rolling habit's next day follow it, and the order within a day

### D-R95 · An occurrence's block and order

**Rule:** An occurrence's block is ADR 11's `block` field, read and merged silently. An occurrence keeps its habit's manual order: `sort_order` on the item, then the item.

**Evidence:** `block` is outside an edit's schedule fields (`OccurrenceEdits.kt:34`).

**Acceptance:** `OccurrenceEditSyncTest.anOccurrencesBlockMovedOnTwoDevicesMergesWithoutAQuestion` moves an occurrence's block on one device while the other retimes it, and moves another's block on both, with no question and one result on both devices; `PlannerTest.habitsInABlockFollowTheirManualOrderThenTheirId` passes.

**Since:** 2026-11-21 · builder · migrated

### D-R96 · Reminders on an "n a day" habit

**Rule:** A reminder on an "n a day" habit fires once per unlogged occurrence, at the start of its block that day (weekday times included), moved by the reminder's offset. An occurrence with no block left fires at the reminder's anchor. The next firing is the earliest due, not the next occurrence's, as blocks need not follow the occurrences' order.

**Evidence:** Owner's answer 2026-10-02. Tendril gave such habits no reminder at all.

**Acceptance:** `PlannerCasesTest` fires each occurrence at its block's start and an unblocked one at the anchor.

**Since:** 2026-10-02 · owner · migrated

### O-R221 · A habit's if, and routines

**Rule:** A habit's if is a row of the synced `habit_if` table, one group holding a connective (IF, AFTER, BEFORE, WHEN or DURING), a premise in the person's words and an optional name; a habit is its step through a row of the synced `routine_step` table, one per if and habit, whose membership, order and timing (R244) are groups of their own that merge silently, without foreign keys, as a habit names its block (R89). Two habits share an if only when one takes it from the ifs offered, and an if with two or more live steps, or with days and a window (`window`, a group of its own; all day with no times, R243), is a routine: its name shows above its if, its steps keep their own order, a habit can be a step of several routines, and each occurrence belongs to the routine whose window holds it (a timed window before an all-day one, then the earlier), one no window holds standing alone. A step keeps its own days and times however it joins, changes, leaves, comes back from the Trash or is copied with its routine, and nothing copies them; an if with no step left stays among the ifs offered, folded under "Empty · n", until a habit joins it or the person deletes it; one whose only steps are in the Trash is not offered, and is kept, until the last of them is deleted forever, which deletes the if and its step rows forever too.

**Why:** The owner's model (2026-10-13): the if is the one entity, a routine is an if with two or more habits, and a routine carries the if and the time. The time is a block with a length (owner, 2026-12-06): Morning from 07:30 to 08:30 holds meds at 08:00, so steps keep their own times and every schedule stays on its item, read by the one recurrence engine (R69) for reminders, Today, pause and Logs. Routines are separate, any number with any names, and eye drops at 08:00 and 21:00 are one habit in Morning and Evening, not two (owner, 2026-12-06). The window is the routine's own and need not match a time block (R89).

**Values:**

| Case | What happens |
|---|---|
| a new habit with words of its own | a new if, made in the habit's write, with its window when one is given (R243) |
| a habit taking an offered if | a step row, placed after the last step; its days and times stay its own |
| an if's connective, premise or name changed | changed for every step |
| a routine's days or window set, moved or cleared | the if's window group alone; each step keeps its clock times (owner, 2026-12-06) |
| a step's days or times changed, on the Habits screen or as an item's repeat or set time | that step's alone, in every routine it is a step of |
| a pill at 08:00 and 20:00, a step of Morning (07:30 to 08:30, every day) | the 08:00 dose runs in Morning; the 20:00 dose stands alone (owner, 2026-12-06) |
| eye drops at 08:00 and 21:00, a step of Morning and of Evening (20:30 to 21:30) | one habit: Morning holds the 08:00 drops, Evening the 21:00 ones (owner, 2026-12-06) |
| an untimed step of two routines on one day | the earlier routine holds it; a timed window before an all-day one |
| a window past midnight, Friday 22:00 to 01:00 | Saturday 00:30 falls in Friday's run (R232) |
| a routine with no window | every step falls in it, at its own times |
| a routine duplicated (owner, 2026-12-06) | a copy with its words, name, steps, order and timing, at a window of its own (R243) |
| an occurrence a routine's window holds | left out of the planner (R89): the routine is its block |
| a step restored from the Trash, alone or with its tracker | its own days and times, in the window or beside it |
| the last habit that is an if's step deleted forever, alone or with its tracker | the if and its step rows deleted forever in the same write, their purges travelling (R27) |
| a habit leaving a routine | its step row left, its other routines kept; it keeps its days and times and can join again |
| the last habit taken out of an if | the if keeps its words, name and window, moves under "Empty · n" at the end of the list, and a habit can join it as before, unless that would bring its window into another routine's time (R243) |
| an empty if deleted by the person | asked once, then the if and its step rows deleted forever in one write, their purges travelling (R27) |
| an empty if deleted here while a habit joined it on a device apart | the habit stands alone, with its own days and times |
| one device moves a step while another takes it out | both stand: membership and order are groups of their own |
| two devices change a routine's window while apart | the later window stands; the steps are not touched |
| a step naming an if or a habit this device lacks | read as no step until both arrive |
| a database from before shared steps (Schema 31) | each habit's if becomes its step row, in its order, under the stamp its if was set with; every device makes the same rows |
| a habit's if set or cleared by a device still on a version before 32 | read as its step joining that routine and leaving any other, under the if's stamp; a step written later stands |

**Evidence:** Owner, 2026-10-13 (`decisions/19-screens-t3.md`), 2026-12-03, 2026-12-06 and 2026-12-26; the fold "Empty · n" and its question are the builder's. `HabitIf.kt`, `RoutineStep.kt`, `RoutineWindow.kt` and `HabitRepository` (Schema 32); `HabitIfTest`. An empty if ends the list `HabitRepository.ifs` gives (`HabitIf.isEmpty`), and `deleteIf` deletes it, refusing one a habit on this device is a step of, in the Trash included; a step row whose habit went forever with its tracker keeps no if (`HabitIfTest.anIfWhoseHabitWentWithItsTrackerOnADeviceApartIsEmpty_SPEC_R221`). Not built, on the phone: the fold "Empty · n" and its question, and changing, duplicating or leaving a routine.

**Acceptance:** `HabitIfTest` takes the last habit out of a routine, finds the routine empty with its name and window, joins a habit to it again, deletes it once empty and finds it gone on a peer, and leaves a habit that joined it on the peer standing alone. `HabitIfTest.anIfIsSharedOnlyWhenTakenFromTheList` makes two ifs from the same words and a routine from one taken from the list, its new step last; `aStepKeepsItsOwnTimesInItsRoutine` gives a routine its window when made and later, keeps each step's own days and times when it joins, changes on the Habits screen or as an item, comes back from the Trash and leaves, and clears a window; `aWindowHoldsTheOccurrencesThatFallInIt` holds a pill's 08:00 dose in Morning and not its 20:00 one, an untimed step, and past midnight the day the window started; `aHabitIsAStepOfSeveralRoutinesEachHoldingItsOwnOccurrences` makes eye drops a step of Morning and Evening, each holding its own dose, keeps both out of the planner, plans the 21:00 dose once Evening is left, and joins it again last; `aRoutineIsDuplicatedAtAnotherWindow` copies a routine's words, steps and timing; `anIfGoesForeverWithTheLastHabitNamingIt` keeps an if while a habit in the Trash is its step, deletes it and every step row forever with the last such habit and with a tracker's, and finds it gone on a peer; `anIfNoLiveHabitNamesIsKeptForAHabitRestored` hides an if whose habit is in the Trash and finds it again on restore; `anIfsWordsAndNameChangeForEveryStep` rewords and names a routine once for its steps; `ifsAndEnergyReachAPeerAndAnOlderLineLeavesThem` carries a routine, its steps and its window to a peer and keeps them through a later line written without ifs; `aHabitIsMidUnlessSetAndOnlyAHabitTakesEnergyOrAnIf` refuses a window with no day, no length, a time that is not one, or a start without an end; `aDatabaseUpgradedFrom31MakesEachHabitsIfItsStep` makes a step row from each habit's if, in its order, under its stamp; `anOlderVersionsIfMovesTheSteps` reads an older device's line joining one habit and clearing another's if as those steps, and keeps a step written after the line.

**Not:** Copying a routine's days and times to every step: a step at 08:00 inside a 07:30 routine would be moved (owner, 2026-12-06; the copy of 2026-12-03 is withdrawn). Moving the steps with a moved window: the owner keeps their clock times (2026-12-06). Copying a habit to put it in a second routine: eye drops in Morning and Evening are one habit, Logged on one tracker (owner, 2026-12-06). An if going with the last habit taken out: its words, name and window would be gone with no way back (owner, 2026-12-26). Matching ifs by their words: ifs are shared only when chosen from the list (owner, 2026-10-13).

**Since:** 2026-12-26 · owner · answer 22 of `decisions/21-rule-answers.md`, wording the builder's; the rest of the Rule unchanged since 2026-12-06

### O-R222 · A habit's energy

**Rule:** A habit has an energy level, LOW, MID or HIGH, in `energy`, a group of its own (`energy`) that merges silently, on a HABIT only. A habit made without one is MID, and a habit from before energy existed reads as MID.

**Why:** The owner (2026-10-13): a habit is made with an energy level, so the energy filter (R223) shows only the habits a person can take on at that moment. MID is the owner's default (2026-12-03).

**Evidence:** Owner, 2026-10-13 and 2026-12-03 (Mid). Built 2026-12-03 (Schema 31): the item's `energy` group, `HabitRepository.create(energy =)`, `setEnergy` and `energyOf`; a trigger refuses an energy on another kind or one not LOW, MID or HIGH, and a line naming another level does not fit the table (R41). Mutants of slice `habits6` are killed: `a habit's default energy High`, `an item's energy never read`, `energy and an if on any kind`.

**Acceptance:** `HabitShapeTest.aHabitsDefaultEnergyIsMid` passes; `HabitIfTest.aHabitIsMidUnlessSetAndOnlyAHabitTakesEnergyOrAnIf` reads a habit made without a level, and one with no energy group, as Mid, and refuses an energy or an if on a task; `ifsAndEnergyReachAPeerAndAnOlderLineLeavesThem` keeps a peer's Low through a later line written without energy.

**Since:** 2026-12-03 · owner · rulings of 2026-10-13 and 2026-12-03, wording the builder's, confirmed by the owner 2026-12-03

### O-R223 · The energy filter

**Rule:** The energy filter is the PERSONAL setting `habit_energy_filter` (R120), filtering habits on Habits and Today and nothing else. It is High when the personal day starts (R94): a level is kept with the personal day it was set on and reads as High on any other day, so no device writes anything when a day starts and every device reads the same. A routine whose steps the filter hides stays, counting the steps it shows of those its run that day holds (R221), or of its live steps when no day is asked for ("2 of 3 steps").

**Why:** The owner (2026-10-13): "Default filter is High (High + Medium + Low). Medium only includes Low. Low is standalone", reset when the day starts, one setting for the person on every device.

**Values:**

| Filter | Shows habits of energy |
|---|---|
| HIGH (the default) | LOW, MID, HIGH |
| MID | LOW, MID |
| LOW | LOW |

**Evidence:** Owner, 2026-10-13 (`decisions/19-screens-t3.md`, T3a.1 approved). Built 2026-12-03: `Settings.HABIT_ENERGY_FILTER` holds an `EnergyFilter`, its level and the personal day, as `MID@2026-12-03`; `EnergyFilter.on` reads High on any other day; `HabitIf.shown` gives a routine's steps under a level, of the day's run (`HabitRepository.ifs(on)`, 2026-12-06) when asked for a day. Mutants of slices `habits6` and `window` are killed: `the filter shows above its level`, `the filter held on every day`, `a day's run holds every step`. The chips are on Habits, and Today's Routines zone follows them (R251).

**Acceptance:** `HabitShapeTest.theEnergyFilterIsCumulativeFromLow`, `theEnergyFilterIsHighOnAnyDayButTheOneItWasSetOn` and `theEnergyFilterReadsBackAndRefusesWhatNoVersionWrote` pass; `HabitIfTest.theEnergyFilterFollowsThePersonAndIsHighTheNextDay` carries Low to a peer for that day only, High the next, and shows a routine's 1, 2 and 3 steps under Low, Mid and High; `aHabitIsAStepOfSeveralRoutinesEachHoldingItsOwnOccurrences` counts the steps of Evening's run that day.

**Not:** Resetting the setting with a write when the day starts: every device would write it, and a device asleep at that hour would show yesterday's level.

**Since:** 2026-12-15 · owner · Evidence brought up to date by the builder 2026-12-15; the Rule unchanged since 2026-12-06 (rulings of 2026-10-13, wording the builder's, confirmed by the owner 2026-12-03; a routine's count by its day's run, the builder's, 2026-12-06)

### O-R224 · A habit's several "at" times

**Rule:** A habit's days are every day or chosen weekdays, and it has no set time, one "at" time, or several. One time is the item's set time; several are a RULE_SET (R65) of one rule per time on the same days, each time an occurrence of its own, Logged on its own (R88). `HabitTimes` reads a habit's days and times from its schedule and writes them back; a rule it cannot read as days and times (a PLANNED or ROLLING habit, a cron rule) reads as none, and is changed only when the person gives the habit days and times.

**Why:** The owner (2026-10-13): a habit with several times is "same habit, shown twice (or more) in screens where time constraints matter", and a habit repeats daily or on chosen weekdays. A RULE_SET is what several set times a day already are (R65), so no new column is needed.

**Evidence:** Owner, 2026-10-13 (`decisions/19-screens-t3.md`). Built 2026-12-03: `HabitTimes` in `com.hazia.factotum.core.habit` writes and reads a habit's days and times, and `HabitRepository.timesOf` reads them; the expander (R67) and the Logs (R88) were not changed. Mutants of slice `habits6` are killed: `two times written as one`, `a daily rule on weekdays read as every day`.

**Acceptance:** `HabitShapeTest.aHabitsDaysAndTimesWriteTheScheduleAndReadBack` and `aRuleThatIsNotDaysAndTimesReadsAsNone` pass; `HabitIfTest.aHabitWithSeveralTimesHasAnOccurrenceAtEachLoggedOnItsOwn` gives a habit at 08:00 and 20:00 two occurrences a day, and a Log naming the first leaves the second.

**Since:** 2026-12-03 · owner · rulings of 2026-10-13, wording the builder's, confirmed by the owner 2026-12-03

### O-R232 · The routine runner

**Rule:** A routine (R221) can be run: the live steps its run that day holds (R221), filed on the personal day its window starts, that the energy filter shows (R223), a step at its time coming up at its time and one in its turn after the step before it (R244), one at a time, with the step's picture (R220) and notes, and Done, which Logs the step's occurrence by name (R88), Skip, which skips that occurrence (R71), Back and Pause; a step whose occurrence is already Logged shows done and is passed over. A step with a length (`duration_min`, R85) starts a timer on its habit (R98), which leaving the step in any way ends in the same write, since a Log ends none (R105), and the runner says when the length is up without moving on. A run is a row of the synced table `routine_run`, `routine_run:<if>:<personal day>`, one run a day, made with one fixed app stamp as a journal day is (R177), its step (named by the step's habit and which of its occurrences it is) and pause one group that merges silently, so a run follows the person to every device; Done Logs the step's occurrence the run holds, and a run reads as ended once a later personal day has started and its window, when it has times, has closed, its step's timer ended when the step's length was up, the time before a pause counted.

**Why:** A routine is done step by step, and on another device it should carry on where it was (owner, 2026-12-05).

**Values:**

| Case | What happens |
|---|---|
| two devices start the same routine at the same time on one day | one run: both write the same row |
| a pill at 08:00 and 20:00, a step of Morning (07:30 to 08:30) | the run Logs the 08:00 dose; the 20:00 dose stands alone (R221) |
| eye drops at 08:00 and 14:00, a step of an all-day routine | two steps of the run, each Logged or skipped on its own |
| leaving a step: Done, Skip, Back, Pause, a later step synced from a peer, or the run read as ended | the step's running timer ends, written by the device that leaves it |
| resumed after a pause, the step having a length | a new span starts on the habit, and the length is up once the time this run spent on the step, before and after the pause, reaches it |
| two devices step it while apart | the later step stands; the Logs of both stand (R88) |
| one step Done on two devices apart | two Logs naming one occurrence, which silence that one only (R88): a later dose of the same habit stays due |
| the filter or the steps' order changed mid-run | the run stays on its step, named by its habit and occurrence |
| a step's habit deleted during the run | the run passes over it |
| the app closed mid-run | the run resumes at its step, its timer still running |

**Evidence:** Owner, 2026-12-05 (`docs/proposals-2026-12-05-borrowed.md`, P1): a run follows the person. The builder's: ending a left timer at the step's length, so a forgotten run never counts hours (R101), and no timer on a step without a length. A run's day and steps are read by `RoutineWindow.runDay` and `HabitRepository.ifs(on)` (`HabitIfTest.aRunPastMidnightHoldsTheNextMorningsStep`). Not built: the runner; with it R18 gains `routine_run` and R44 its `RowTable`.

**Acceptance:** `RoutineRunTest` pauses a 10-minute step at minute 6 and says its length is up 4 minutes after it is resumed; runs a three-step routine with Done, Skip and Back and finds a Log naming its occurrence, an occurrence skip and nothing; starts a step's timer and ends it on each way of leaving the step; passes over a step whose occurrence is Logged and not one with a later dose due; Dones one step on two devices apart and finds the habit's 20:00 dose still due; resumes a run on a peer at its step after the filter changed; makes one row when two devices start it; runs Morning once a day, Logging a pill's 08:00 dose and leaving its 20:00 one; keeps a Friday 22:00 to 01:00 run going at 00:30 on Saturday and reads it as ended after 01:00; and reads yesterday's run as ended, its timer ended at the step's length, the minutes before a pause counted.

**Not:** A run kept on its device (owner, 2026-12-05). Moving on by itself when a length is up.

**Since:** 2026-12-26 · owner · a step is named by its occurrence too, and a run past midnight goes on; no step asks a value, as habits are yes/no, agreed

### O-R242 · A routine asks before it would lose a step

**Rule:** A write that would leave a step with no occurrence inside one of its routines' days and window (R221), where that routine held it before, is made only after the app asks, showing each such step's whole schedule, ends and kinds included, beside its routine's window, and the person says yes; without a yes nothing is written, and a yes holds only for the schedules and windows it was shown. Such a write is a habit joining, a routine made or duplicated with a window, a window moved or shortened, or a step's days or times changed, on the Habits screen or as an item's, asked once for every routine the step is in. A step already outside, one with no rule or a rule whose days cannot be told (an nth weekday, a day of the month, a cron rule), and every step of a routine with no window are never asked about; an untimed, random, rolling or planned step is read by its days and any window or time it has.

**Why:** A step the window misses stays a step but never runs in the routine; moving Morning to 08:15 would quietly drop meds at 08:00 from it.

**Values:**

| Case | What happens |
|---|---|
| a pill at 08:00 and 20:00 joining Morning (07:30 to 08:30) | it joins without a question: the 08:00 dose falls in it |
| a run at 18:00 joining Morning, from the habit or as a new habit | the app asks; on a no, nothing is written, a new habit's tracker included; on a yes it joins at 18:00 |
| an antibiotic at 20:00, daily until 12 October, joining Morning | the question shows its end |
| a yes, then the habit's times changed by a sync before it is written | the app asks again |
| Morning moved to 07:45 to 08:45, meds at 08:00 | no question: meds still falls in it, at 08:00 |
| Morning moved to 08:15 to 09:00, meds at 08:00 | the app asks about meds; an untimed step on Morning's days is not asked about |
| meds moved to 10:00 from 08:30 | the app asks; moved again from 10:00 to 11:00, it does not |
| Morning duplicated at 20:00 to 21:00, meds at 08:00 | the app asks; on a yes the copy has meds, marked outside (R246) |
| a habit planned twice a week on weekends joining a Monday routine | the app asks: no day in common |
| eye drops in Morning and Evening moved to 10:00 | one question naming both routines |

**Evidence:** Owner, 2026-12-05, after a final check found a 20:00 dose lost unasked, and 2026-12-06, when routines became windows (R221) and copying stopped, leaving a step falling outside as the one loss. Built 2026-12-06: `HabitRepository.create`, `join`, `duplicate`, `setWindow` and `setTimes` and `ItemRepository.reschedule` and `setRecurrence` take a `LeaveConsent`, and without one matching throw `StepsWouldLeave` and write nothing; it carries a `Leaving` per step and routine, with the step's `ScheduleShown` (a habit being made under `NEW_HABIT`, a routine being made under `NEW_ROUTINE`) and the window, and `RoutineWindow.missedBy` tells a sure miss, reading random, rolling and planned rules too. Mutants of slice `window` (`tools/mutants.py`) are killed: `a join never asks`, `a yes is not heard`, `a yes to other times is heard`, `a new habit's yes never holds`, `the question leaves out the rule`, `a window change never asks`, `a window change asks about a step it never held`, `a step's new time never asks`, `the When sheet never asks`, `a step already outside is asked about`, `a rule that cannot be told asks`, `a habit with no rule asks`, `a copy never asks`, `a planned habit's days never read`. The New habit sheet asks (R251, `HabitsScreenTest`), but names the routine only: the step's schedule and the routine's window, which this rule wants shown, are not on it yet, and the words are put to the owner (`docs/fresh-eyes-2026-12-15.md`). Not built: the question on the Habits screen, where a routine can't be changed yet.

**Acceptance:** `HabitIfTest.joiningARoutineThatWouldNeverHoldTheHabitAsks` joins a pill at 08:00 and 20:00 and an untimed step to Morning without a question, asks about a run at 18:00, showing its schedule and the window, writes nothing and makes no habit or tracker without a yes, asks again when a yes was to times since changed, and joins on a yes; `theQuestionShowsAnEndingSchedule` shows a daily rule's UNTIL; `aRoutineChangeAsksBeforeAStepItHeldFallsOutside` moves Morning without a question while meds still falls in it, asks before a move that would miss it and writes nothing until a yes, never asks about an untimed step or a window that never held the step, and asks before meds's new time falls outside, from the Habits screen and the item's When sheet, but not when it was already outside; `aWindowHoldsTheOccurrencesThatFallInIt` reads a planned habit's days, a random habit's window and an untimed roll, and never asks about a rule it cannot tell; `aRoutineIsDuplicatedAtAnotherWindow` asks before a copy would miss meds and makes nothing without a yes.

**Not:** Asking before every change to a routine: a question asked every time is answered without reading, and the one change that loses something is a step falling outside.

**Since:** 2026-12-15 · owner · Evidence brought up to date by the builder 2026-12-15; the Rule unchanged since 2026-12-06 (rulings of 2026-12-05 and 2026-12-06, wording the builder's)

### D-R251 · The Habits screen and the New habit sheet

**Rule:** Habits lists the personal day's habits (R94) under the energy filter (R223) by time block, as the values place them, with Done to Log an occurrence (R88) and Logged rows folded into "Done today · n"; Today's Routines zone lists the same open rows, flat. Taking a Log back, by Undo or by a done row's Done, deletes every live Log naming the occurrence, the time it had before its habit's time changed (R88), or the time a moved occurrence was moved to, or when none names it the latest Log naming none of the day it was moved to, so the deletion syncs. The New habit sheet joins an if chosen from "Available ifs" while its words are kept, makes a new if from any other words (R221), and asks first when a routine would miss the new step (R242); it saves one Add at a time, and an Add that did not save leaves it open as written.

**Why:** M1 step 4: T3a's approved Habits screen and New habit sheet (owner, 2026-10-13). A Log can be written on two devices, so taking one back must take both, or the other device's would keep it done.

**Values:**

| Choice | Value | Provisional |
|---|---|---|
| a habit's place | the block its time falls in; a time no block holds, a routine's start included, in time order among the blocks, the day running from its start hour (R94), and under no block's name; a habit with no time at all in the block it names (R89), or under "Any time" when it names none; a lone habit's if above its title | no: T3a.1 |
| the order within a place | by time from the start of the personal day (R94), then the habits without one | yes |
| a habit due after its last Log (R87) | due by its Logs of the days before, so the day's own Log folds it into Done today | yes |
| a routine's place | its name over its if, its open steps under it, in the block its window starts in, under "Any time" when its window has days and no times (the builder's), or with no window where its first step falls; "2 of 3 steps" while the filter hides some, a habit being one step however many of its times the run holds | no: T3a.1c |
| a default block's name | Morning, Midday, Afternoon, Evening, Night | yes |
| the sheet's sentence | "If [something] then [the habit], every day, no set time, energy.", its blanks typed in place, Undo and Redo at its foot | no: T3a.2 |
| the energy filter | hides rows above it, Done today's too; a routine stays while any step shows or one is hidden | yes |
| a new habit's energy | Mid when none is chosen (R222) | no |
| the sheet's words | "Available ifs · n", "Empty · n", "Joins “…” as step n", "A new if, with this one habit", "+ time", "Add anyway", "Habit added", "Add a habit", "No habits yet." | yes |
| reorder in Edit, the label filter row, a habit's page | later in M1 | yes |

**Evidence:** T3a.1 and T3a.2 (`decisions/19-screens-t3.md`), M1's Habits (`docs/m1-phone-app.md`) and the owner, 2026-12-26. `HabitRepository.day` and `unlog`, `HabitsScreen`, `NewHabitSheet`; a routine's question names its first routine. A time no block holds is a `HabitSection` of its own with no block, with a line above it that ends the block before, and "Any time" the one marked `anyTime`; the blocks stand by their hours, not by when they were made, and one the day starts within, as Morning from 06:30 in a day from 07:00, stands first. Not built: the sheet's fold for the empty ifs (R221). Not checked: a phone.

**Acceptance:** `HabitsDayTest` places habits by block, one at 06:00 above Morning, one at 23:45 after Night, and one with no time at any time; a routine's steps under its header in the block its window starts in, and a windowless routine's where its first step falls; folds a Logged occurrence into Done and takes back only its own Log; takes every Log naming an occurrence, and an unnamed Log for the occurrence it counted; takes back a moved occurrence by a Log naming where it was moved to, and by an unnamed Log of that day; hides habits above the filter, the routine saying how many show, a habit taken twice as one step; keeps a habit due after its last Log on the day it is Logged; and lists a habit at 01:00 last on the day before when the day starts at 04:00. `HabitsScreenTest` names the default blocks, draws a line between a block and a habit no block holds after it, shows a routine's name over its if and "2 of 3 steps", Logs and takes back with Undo and from Done today, sets the filter, adds under a new if and joins a chosen one, steps the sentence back and forward, adds after the routine's question on a yes and keeps the sheet on a no, makes one habit from a second tap on Add while the first saves, keeps the sheet when an Add did not save, and lists Today's Routines zone.

**Since:** 2026-12-30 · owner · Evidence and Acceptance brought up to date by the builder; the Rule unchanged since 2026-12-26

### O-R243 · Routines never share time

**Rule:** Two routines a live habit is a step of never share a minute on a day both run: setting a window, making a routine with one or duplicating one at a window that would is refused, naming the routines it would share time with. A routine with days and no times runs all day on them and shares time only with another all-day routine on a shared day, as a Saturday clean beside a Saturday morning routine. Windows that come to share time without a window being set, set on two devices apart or a routine's habit back from the Trash, are both kept, and each routine names the other (`HabitIf.overlaps`) until one is moved.

**Why:** The owner (2026-12-06): routines give the person an idea of what is ahead of them, and if two can run at once a new one starts before the first has ended, so neither tells what to expect. An all-day routine beside timed ones, and keeping windows set apart, are the builder's: a whole-day routine holds what has no time, and a window refused after it synced would be lost.

**Values:**

| Case | What happens |
|---|---|
| Morning 07:30 to 08:30, then a routine at 08:00 to 09:00 | refused, naming Morning; nothing is made |
| Morning 07:30 to 08:30, then one at 08:30 to 09:00 | made: a window ends where the next may start |
| a routine moved into another's time | refused |
| a Saturday all-day routine beside Morning every day | made |
| two all-day routines on Saturday | refused; on Saturday and on Sunday, made |
| a routine duplicated at its own window | refused: a copy runs at another time (owner, 2026-12-06) |
| two devices apart set windows that share time | both kept; each routine names the other until one moves |
| a routine with no live step, an empty one (R221) too | shares time with nothing, so a window may be set beside it; a habit that would join it into shared time is refused, naming the other |
| that routine's habit restored from the Trash, its window and the one set beside it sharing time | restored; each routine names the other until one moves |

**Evidence:** Owner, 2026-12-06, ruling against overlap. `RoutineWindow.overlaps`, `ItemDao.refuseOverlap` (throws `RoutinesOverlap`), `HabitIf.overlaps` and the `habit_if` trigger; `HabitIfTest`. Not checked: how the Habits screen shows a refusal or the mark.

**Acceptance:** `HabitIfTest.routinesNeverShareTime` refuses a new routine and a move into Morning's time, makes one starting at Morning's end, an all-day Saturday routine, and a Sunday one beside it, and refuses a second all-day Saturday one, then sets a window beside Morning while its habit is in the Trash and flags both once it is restored; `windowsSetApartThatShareTimeAreFlagged` keeps two windows set apart that share time, flags both on both devices, and clears the flag when one moves; `joiningAnEmptiedRoutineIntoAnothersTimeIsRefused` refuses a habit whose joining would bring a routine with no live step back into another's time; `aRoutineIsDuplicatedAtAnotherWindow` refuses a copy at its own window and one sharing Morning's time.

**Not:** Refusing a synced window that shares time: merges are silent and a refused row would be lost. Moving a window by itself to clear an overlap.

**Since:** 2026-12-26 · builder · an empty routine (R221) shares time with nothing, and a habit is refused where joining it would; before, not said

### O-R244 · A step's timing

**Rule:** Each step has a timing in its routine, the step row's `timing` group: at its time, a step comes up in a run at its own time, as a dose that must be taken at 08:00; in its turn, it comes up after the step before it whatever its time, as washing the face. A step with no timing set comes up at its time when it has a set time and in its turn when it has none, and one habit can be at its time in one routine and in its turn in another.

**Why:** The owner (2026-12-06): some meds must be taken at exact times, where time wins, while an action such as washing the face should come up by order regardless of its set time, where order wins; at its time is the owner's default for a timed step.

**Evidence:** Owner, 2026-12-06. Built 2026-12-06: `StepTiming` (`AT_TIME`, `IN_ORDER`), `HabitRepository.setTiming`, `Step.timing`, copied by `duplicate`; a trigger refuses another value. The runner (R232), which reads it, is not built. Mutants of slice `window` are killed: `a timed step comes up in its turn by default`, `a step moved first goes after`.

**Acceptance:** `HabitIfTest.aStepsTimingAndPlaceAreItsRoutines` reads a timed step at its time and untimed ones in their turn, switches and clears a step's timing, moves steps first, last and between two, and refuses a timing or membership that is not one; `aRoutineIsDuplicatedAtAnotherWindow` copies a step's timing.

**Since:** 2026-12-06 · owner · ruling of 2026-12-06, wording the builder's

### D-R245 · A routine's reminder

**Rule:** A routine whose window has times can remind the person when its run starts, once a run, at the window's start on each of its days moved by the reminder's offset, saying the routine's name, or its if when it has no name, and how many steps its run holds. A routine whose window has days and no times runs all day (R243) and has no reminder of its own, and one with no live step (R221) stays quiet until it has one. The steps keep their own reminders, so a dose at its time still fires on its own.

**Why:** A routine tells the person what is ahead (R243); its start is when that is useful. The builder's proposal, built with R221's windows when the reminder pipeline can name an if.

**Evidence:** Builder, 2026-12-06. Not built: the reminder pipeline fires on items (`Firing(reminderId, itemId)`, read by `AlarmReceiver`, `Notifier` and `ReminderPictures`), so a routine's reminder needs a firing that names an if.

**Acceptance:** When built, `ReminderRoutineTest` fires Morning's reminder at 07:30 on its days, once a run, with its step count, and leaves its steps' own reminders as they are; calls a routine with no name by its if; and gives an all-day routine none, nor an empty one until a habit joins it.

**Not:** A reminder for an all-day routine at an hour of its own, as a whole-day item's takes (R250): its window names no hour, and a step can carry its own reminder.

**Since:** 2026-12-26 · owner · answer 22 of `decisions/21-rule-answers.md`, wording the builder's

### D-R246 · Steps outside their routine

**Rule:** A step whose every occurrence its routine's window misses, as one left outside after a yes (R242), stays a step and is marked outside in that routine (`HabitIf.outside`), so the person sees it will not run there. The app never moves or drops it: it loses the mark when its times or the window bring an occurrence inside, or the person takes it out (R221).

**Why:** A yes to a step falling outside keeps it a step; without a mark the routine would show a step its runs never hold.

**Evidence:** Builder, 2026-12-06, following R242. Built 2026-12-06: `HabitIf.outside`, from `ItemEntity.missedBy`. Mutants of slice `window` are killed: `no step is marked outside`. Not checked: the mark on the Habits screen, track B's.

**Acceptance:** `HabitIfTest.aRoutineIsDuplicatedAtAnotherWindow` marks meds at 08:00 outside an evening copy, and `aHabitIsAStepOfSeveralRoutinesEachHoldingItsOwnOccurrences` marks no step outside Morning or Evening.

**Since:** 2026-12-06 · builder · following R242, to be confirmed by the owner

## 10. Time

### D-R97 · Activities

**Rule:** An activity is an item of kind ACTIVITY, with no dates and optionally an icon and a colour. An activity or a habit has a manual `sort_order`, fractional as Tendril's, in the details group (R48). Activities are listed in it; the planner follows a habit's inside a block, then its id.

**Evidence:** ADR 07 (`decisions/07-timelog.md`), activity-item; `com.hazia.factotum.data.time`. The planner places habits only (`planWeek` in `Planner.kt`); activities list by `sort_order`, an empty one last, then id (`ItemDao.liveActivities`); checked 2026-11-24.

**Acceptance:** `TimeCasesTest.activitiesKeepTheirOrderAndTheirColumnsStayTheirs` makes and orders activities, `reorderingAnActivityMovesItBetweenItsNewNeighbours` moves one to a fractional key between two others, and `PlannerTest.habitsInABlockFollowTheirManualOrderThenTheirId` orders a block's habits by `sort_order`, then id.

**Not:** An `archived` flag: dropped with schema 24 (owner, 2026-10-09), as the Trash replaces archiving (R29). The planner placing activities: an activity has no dates to place (owner, 2026-11-24).

**Since:** 2026-12-26 · owner · Evidence names the query; before, a line that had moved, agreed

### D-R98 · One span table, several timers

**Rule:** All tracked time is in one `time_span` table on `item_id`, and several timers can run at once. Manual entry and editing of spans apply to every owner.

**Evidence:** ADR 07.

**Acceptance:** The 9 cases of `decisions/cases/07-timelog.jsonl` pass (`TimeCasesTest`), two of them as later rulings changed them: `chronicle-activity-delete-refused` as R104, and `chronicle-activity-and-category-totals` without its category half (R117).

**Since:** 2026-10-01 · owner · migrated

### D-R99 · Span field groups

**Rule:** A span has five field groups, one per thing written apart: its start (with its owner, planned run and limit), its end, its deletion, when a long run was last kept, and its comment. Times are kept to the second, and a span stays on its owner, which is a task, habit or activity. A deleted span, or one on a deleted owner, is not edited again; an edit writes only the parts it is given, a blank comment taking the comment away, and a stopped span runs again only when the person asks for that, never on a finished task.

**Why:** Each write touches only what it changes, so a stop, a deletion, a keep, a start time and a comment made on different devices all survive the merge, and nothing revives a deleted span or reopens a stopped one unasked.

**Evidence:** Running again is `TimeRepository.reopen`; no screen offers it yet. The limit (R107) is `run_limit` in the start group since Schema 29: it is written with `started_at` and never apart, as the planned run is, so it needs no group of its own, and an edit of the start copies it unchanged (the note over `START` in `TimeSpan.kt`).

**Acceptance:** `TimeCasesTest.anEditBegunWhileATimerRanLeavesTheStopMadeSince_SPEC_R99`, `anEditLeavesThePartsItIsNotGiven_SPEC_R99`, `aSpanOfAFinishedTaskOrADeletedOneIsNotSetRunningAgain_SPEC_R99`, `aDeletedSpanOrOneOnADeletedOwnerIsNotEditedAndDeletingTwiceChangesNothing` (deleting twice changes nothing), `aCommentWrittenOnOneDeviceDoesNotReopenATimerStoppedOnAnother`, `aStaleKeepOrStartEditDoesNotReopenOrReviveASpan` and `eachOfASpansFiveGroupsWrittenOnADifferentDeviceSurvives` (five devices, one group each, the start's limit kept through its edit) pass.

**Since:** 2026-12-26 · builder · an edit writes only the parts it is given, and running again is its own request

### D-R100 · A span's end is checked where it is written

**Rule:** That a span ends no earlier than it starts is checked where it is written, not in the database. Totals count a span that breaks it as nothing.

**Why:** Start and end merge apart, and a row the database refused would stop every later import.

**Evidence:** Both times are the wall clock's (R66), so a clock changed while a timer runs changes its span: put back an hour, it counts an hour short, and as nothing when it is stopped at a time before its start; put forward, an hour over. An edit of the span sets it right. Not built: keeping the start's moment in time as well, which needs a new column.

**Acceptance:** `TimeCasesTest.tendrilExactlyOneOwner_aSpanHasOneOwnerOfAKindThatIsTimed` refuses an end before the start locally, and `aMergedSpanEndingBeforeItStartsCountsAsNothing` counts a span merged to end before its start as nothing.

**Since:** 2026-12-26 · builder · what a changed clock does to a running timer's span; the Rule unchanged since 2026-11-21 (migrated)

### D-R101 · Day totals

**Rule:** A span counts wholly for the personal day it started, and a running span counts up to the moment the total is read. A day's total is the union of the spans started that day plus the sum of its amounts (R102); a week's total is the sum of its days. A span whose owner is deleted, or a habit's whose tracker is deleted, does not count; seconds are kept and minutes shown rounded down, once at the end.

**Evidence:** ADR 07; decision 19 T3b.5e (owner, 2026-10-16) adds the amounts. `dayTotals` adds a day's amounts to the union of its spans (`TimeTotals.kt:51`), and `TimeRepository.total`, an activity goal's progress and an activity's chart series read them; an amount on a deleted activity does not count (`TimeDao.countedAmounts`); built 2026-11-29.

**Acceptance:** `TimeTotalsTest` and `TimeCasesTest` pass, among them `TimeTotalsTest.aDaysAmountsAddToTheUnionOfItsSpans` and `TimeCasesTest.anAmountOnAPickedDaySyncsToAPeerAndCountsInThatDaysTotal`, which reads one day's spans and amounts through the total, a week goal and a chart on a peer.

**Since:** 2026-11-29 · owner · migrated

### D-R102 · Time is an activity's: spans and amounts

**Rule:** An activity holds spans and untimed amounts ("+1 h 45", on a picked day, today by default). Time is always an activity's, so there is no Duration tracker, and a tracker's typed unit is never time.

**Evidence:** Decision 19 T3b.5e (owner, 2026-10-16). Amounts are rows of the synced `time_amount` table (Schema 28, `TimeAmount.kt`): an activity, a personal day and whole seconds, written once in one group, with the deletion in a group apart. `TimeRepository.addAmount` takes today's personal day when none is picked and refuses an owner that is not a live activity; the triggers refuse an amount that is not an activity's, of nothing, part of a second or longer than a day (at most 24 h, `DAY_SECONDS`; owner, 2026-11-29), or changed once written. An amount on a deleted activity does not count and comes back with its restore, as R104's delete leaves it as it is; Delete forever takes it by the foreign key. `HOURS` has left Chronicle's unit list (`TRACKER_UNITS`, `TrackerDao.kt:23`): `TrackerRepository` refuses a time unit on a new tracker, a habit's included, and the tracker rules refuse one unless the row already holds it, so a HOURS tracker a database held before is not migrated and can still be trashed and restored (owner, 2026-11-29). No database holds one: the only tracker a shell makes is a new habit's, with no unit (R251), and R198 imports no source data. Built 2026-11-29.

**Acceptance:** `TimeCasesTest.anAmountOnAPickedDaySyncsToAPeerAndCountsInThatDaysTotal` adds amounts on two picked days that a peer reads in each day's total, a week goal and a chart; `anAmountGivenNoDayCountsOnTodaysPersonalDay`, `onlyAnActivityHoldsAnAmountOfMoreThanNothingWrittenOnce` and `aDeletedAmountOrOneOnATrashedActivityDoesNotCount` pass; and `HabitCasesTest.noTrackerTakesATimeUnitAndAnOldHoursTrackerIsLeftAsItIs` refuses HOURS on a new tracker, a habit's tracker and an update, and trashes and restores a version 27 HOURS tracker.

**Not:** Rewriting an old HOURS tracker as CUSTOM "hours" on upgrade: no database holds one, the unit would still be time, and an upgrade rewrites rows without a new stamp, so devices would disagree (owner, 2026-11-29).

**Since:** 2026-12-15 · owner · Evidence brought up to date by the builder 2026-12-15; the Rule unchanged since 2026-11-29 (migrated)

### D-R103 · Goals on tracked time

**Rule:** A goal on an activity names the activity item. Its windows are Chronicle's, built from day totals: the day, the week from Monday, the month from the 1st, and a milestone over the last 400 days.

**Acceptance:** `TimeTotalsTest.goalWindowsAreTheDayTheWeekFromMondayTheMonthFromThe1stAndAMilestones400Days` checks each window's bounds, and `TimeCasesTest.aGoalIsReachedInEachWindowThroughTheRepository` reaches a day, week, month and milestone goal through `ActivityRepository`, each counting only its window.

**Since:** 2026-11-21 · builder · migrated

### D-R104 · Deleting an activity

**Rule:** Deleting an activity moves it to the Trash with its live spans and goals, in one write and one stamp, after its running timers stop; a restore brings them back, ended. Delete forever purges it and its goals, and its spans go by the foreign key, including a span another device logged before they synced.

**Evidence:** Owner, 2026-10-09: the owner chose Delete forever over the rule of 2026-10-02.

**Acceptance:** `TimeCasesTest.deletingAnActivityStopsItsRunningTimerAndARestoreBringsItBackEnded` deletes and restores one with a running timer, and `chronicleActivityDelete_anActivityGoesToTheTrashWithItsTimeAndIsDeletedForeverOnlyFromThere` purges one with a span and a goal. `FolderSyncTest.timeLoggedForAnActivityDeletedForeverElsewhereGoesWithIt` purges one another device had logged time for before they synced. `TimeCasesTest.anActivityWithAVeryLongHistoryComesBackFromTheTrash` restores one with more spans than SQLite binds in one query (mutant `a restore reads every span in one query`).

**Not:** An activity never deleted forever, and a trigger refusing to delete one with spans (owner, 2026-10-02): replaced on 2026-10-09.

**Since:** 2026-12-26 · builder · Acceptance names the test of each part; the Rule unchanged since 2026-12-07

### D-R105 · What ends a running timer

**Rule:** The events below end the owner's running timers in the same write. A device that learns of a finished task or a deleted owner from a peer ends its timers when it imports it (`endFinished`, run after each import).

**Values:**

| Event | Ends its running timers |
|---|---|
| a task marked done or skipped | yes |
| an occurrence resolved | yes; a past occurrence of a repeating task leaves a timer started after it running |
| a task or habit deleted | yes |
| a habit's tracker deleted | yes |
| an activity deleted | yes |
| a database row trashed from the page side | yes, its row task's timer (R163) |
| a habit's Log | no |

**Evidence:** Owner's answers 2026-10-02.

**Acceptance:** `TimeCasesTest` and `RowTasksTest` run each event with a timer running, locally and through an import.

**Since:** 2026-10-10 · owner · migrated

### D-R106 · A timer past its limit asks

**Rule:** A span running past its limit, since it started or since the person last kept it, asks the person to keep it, end it at a time they pick, or end it at the limit, and counts as running until answered. The ask is made on Today the next time the app opens. The limit is the span's own, set when its timer starts (R107, R108).

**Evidence:** Owner's answers 2026-10-02; decision 19 T3b.3 (owner, 2026-10-16). `TimeRepository.runningLong` and `stopAtLimit` (`TimeRepository.kt`) read each span's own `run_limit`, and the PERSONAL setting only for a span with none (R108); built 2026-11-29. Not built: the ask on Today, which comes with the running timers' cards (T3b.3).

**Acceptance:** A span past its own limit is listed by `runningLong`, and each answer ends or keeps it as its words say (`TimeCasesTest`).

**Not:** One PERSONAL limit of 12 hours for every timer (owner, 2026-10-02): reversed by the owner on 2026-10-16; the setting is kept only as R108's limit.

**Since:** 2026-12-26 · owner · Evidence: the ask on Today is not built, agreed

### D-R107 · An item's usual length

**Rule:** An item's usual length is the median length of its counted spans: the last 10 by start that have ended, are not deleted and last at least a minute, timed live or entered by hand, once it has 3; with an even count, the mean of the middle two. A timer's limit is worked out when it starts, from the first row below that applies, and kept on its span; a later span, edit or setting never moves it. Tasks, habits and activities follow the same rule, each over its own spans.

**Why:** The median keeps one forgotten timer from moving the limit: among nine spans of 45 minutes, a forgotten one of 10 hours moves the mean to 100 minutes and its limit to 5 h, while the median stays at 45 minutes. A span under a minute is an accidental start or a timer ended as it began, and would pull the median toward nothing. A limit kept on the span is the same on every device, so they ask at the same moment and end it at the same point, as decision 09 wanted of the 12 h setting.

**Values:**

| A timer started | Its limit |
|---|---|
| on a paced run whose length reads | 3x the run's length |
| on an item with 3 counted spans or more | 3x the usual length |
| otherwise | R108 |

**Evidence:** `TimeRepository.kt:257`: timers run on tasks, habits and activities. `TimeRepository.add` (`TimeRepository.kt:236`) works the limit out for every span it writes, a span entered by hand too, since an edit can set one running again, and keeps it as `run_limit`, in whole seconds, in the span's start group (Schema 29; R99 settles the group). `TimeDao.lastCounted` (`TimeSpan.kt:145`) picks the counted spans, and `timerLimit` (`TimerLimit.kt:38`) takes the first row that applies, tripling an even count's middle two before halving them, so the limit is at most half a second short. `planned_run` holds Chronicle's `RunStamp` text, whose second field is the run's length in seconds; text it does not read gives none (`pacedRunLength`, `TimerLimit.kt:30`, after Chronicle's `RunStamp.kt:25`, which is not in this repository). Decision 19 T3b.3 scored the limit with a placeholder usual length of 45 minutes. Chronicle and Tendril compute no usual length, and no session data from either app is in the project. Built 2026-11-29. Not checked: the formula is not tried against real spans.

**Acceptance:** In `TimeCasesTest`, `aTimersLimitIsThreeTimesTheMedianOfItsItemsCountedSpans` gives an item with ended spans of 45, 45, 50 and 600 minutes, one of 30 seconds and a deleted one a timer whose limit is 142.5 minutes; `aPacedRunTakesThreeTimesItsLength` gives a paced run of 25 minutes 75 minutes; `aSpanKeepsTheLimitItStartedWithOnEveryDevice` keeps the limit on a second device that holds other spans of the item, and keeps a running span's limit when `long_run_hours` changes; `onlyTheLastTenCountedSpansByStartSetTheUsualLength` and `TimerLimitTest` pass.

**Not:**
- A mean of the spans: one forgotten timer moves it.
- A limit worked out on each check: two devices that have not synced every span disagree about when to ask.

**Since:** 2026-12-15 · owner · Evidence brought up to date by the builder 2026-12-15; the Rule unchanged since 2026-11-29 (agreed rewording)

### D-R108 · The limit before 3 spans

**Rule:** A timer on an item with fewer than 3 counted spans (R107) takes 3x its own `duration_min` (R85), a habit's or a task's, when it is above 0, otherwise the PERSONAL `long_run_hours` setting (R120), 12 h by default, as it reads when the timer starts. A span with no limit kept, started by a version before R107, reads the setting on each check.

**Why:** 12 h agrees on every device and seldom asks about a first span that was only long; it catches a forgotten first timer late.

**Evidence:** `Settings.kt:43` (`long_run_hours`, PERSONAL, 12 h, at least 1) and `TimeTotals.kt:83`; `ItemDao.kt:62` (`duration_min`), which the item rules keep above 0 or empty; a missing duration reads as 0, as `HabitRepository.kt:408` reads it. `TimeRepository.add` reads the setting as the timer starts and `timerLimit` falls back to it; `runningLong` and `stopAtLimit` read it on each check for a span with no `run_limit`. Built 2026-11-29. That a task's length counts too is the builder's, 2026-12-26; a task can hold one from Schema 37 on (R85), and no screen sets it yet. Not checked: how many items reach 3 spans, and how soon.

**Acceptance:** In `TimeCasesTest`, `beforeThreeSpansATimerTakesThreeTimesAHabitsLengthOrTheSetting` lists a habit with `duration_min` 20 after 60 minutes, and gives one with none and a new activity's first timer 12 h; a one-off task timed 3 times takes R107's limit on its fourth. `SettingsCasesTest.theLongTimerLimitIsOneSettingForEveryDevice` lists a timer after 2 h when the setting was 2 h as it started, and `aSpanWithNoLimitKeptReadsTheSettingOnEachCheck` reads the setting on each check for a span with no limit kept.

**Not:** A shorter fixed value: it asks about a first span that was only long.

**Since:** 2026-12-30 · builder · a task's own length counts too (R85), to be confirmed by the owner

## 11. Labels

### D-R109 · One label vocabulary

**Rule:** Labels are one vocabulary, the `label` table (name, colour, `sort_order`), and they sync as rows. A new label takes the first of the guided eight (R252), in their order, that no live label wears, or, when all eight are worn, the one worn least, the first of them in that order; its colour can then be changed.

**Evidence:** ADR 08 (`decisions/08-tagging.md`), one-vocab; `com.hazia.factotum.core.label`, `com.hazia.factotum.data.label`; the colour, owner 2026-12-26: `nextColour`, taken by `LabelRepository.create` inside its write. Two devices apart can each give a new label the same colour, as neither sees the other's; labels already made keep theirs.

**Acceptance:** The 10 cases of `decisions/cases/08-tagging.jsonl` pass: six in `LabelCasesTest`, `chronicle-applies-to-scope` as R110 changed it (`anyLabelGoesOnAnyElementAndEveryLiveLabelIsOffered`), and the page cases (`tendril-page-many-labels`, `tendril-page-delete-no-orphans`, the members half of `tendril-database-doorway`) in `PageCasesTest`. `LabelCasesTest` also makes eight labels one after another, which wear the eight colours of R252, and a ninth, which wears the first.

**Not:** A colour from the label's name, as Tendril gave: two labels can start with the same one while others are free (owner, 2026-12-26).

**Since:** 2026-12-26 · owner · answer 24 of `decisions/21-rule-answers.md`, wording the builder's

### D-R110 · Labels are global

**Rule:** The person chooses a label, and it ties elements across screens: any label goes on any element, and every live label is offered everywhere. Setting a label checks only that it is live.

**Evidence:** Owner, 2026-10-10; schema 25 drops `applies_to`, its stamp columns and the trigger that checked it.

**Acceptance:** `LabelCasesTest.anyLabelGoesOnAnyElementAndEveryLiveLabelIsOffered` passes.

**Not:** A label scope (`applies_to`, owner 2026-10-02): dropped by the owner on 2026-10-10.

**Since:** 2026-10-10 · owner · migrated

### D-R111 · How many labels each element carries

**Rule:** Each element carries labels as its row says. Where the row says one, choosing another replaces it, and a screen shows that one label.

**Values:**

| Element | Labels | Stored as |
|---|---|---|
| a page | many | `page_label` rows |
| any item kind | at most one | `label_id`, a group of its own |
| a tracker | at most one | `label_id`, a group of its own |
| a checklist | at most one | `label_id`, a group of its own, absent on a list made before labels until one is put on it |
| a page database | one, its doorway label | R156 |

**Evidence:** ADR 08; owner, 2026-10-09 (tasks, events, standalone reminders and checklists carry one too); schema 24.

**Acceptance:** `LabelCasesTest` (one label on a habit, activity, task, event, standalone reminder, tracker and checklist, a second replacing the first; `aStandaloneReminderCarriesOneLabelAndASecondReplacesTheFirst_SPEC_R111`), `PageCasesTest` (many on a page) and `DatabaseCasesTest` (the doorway) pass.

**Since:** 2026-12-26 · owner · answer 25 of `decisions/21-rule-answers.md`, wording the builder's

### D-R112 · Label names are unique

**Rule:** Label names are unique ignoring case, kept by the repository, not by an index. Names are compared trimmed, in one Unicode form (NFC), ignoring case.

**Why:** Two devices make the same name apart, and a database rule a merged row broke would stop every later import.

**Acceptance:** `LabelCasesTest` refuses a second label differing only in case or form.

**Since:** 2026-10-02 · owner · migrated

### D-R113 · Same-name labels merge

**Rule:** After every import, of the live labels with one name, all but the one with the lowest id (the one made first) are deleted with `merged_into` naming it, and it keeps its colour. Nothing that carried them is rewritten: readers take a merged label as the label it went into.

**Why:** A merge then never overwrites a label a person chose meanwhile on another device.

**Evidence:** Owner's answer 2026-10-02. ULIDs begin with the time.

**Acceptance:** `LabelCasesTest` makes one name on two devices, syncs, and reads one label everywhere.

**Since:** 2026-10-02 · owner · migrated

### D-R114 · Label field groups

**Rule:** A label has four field groups: name, colour, order and deletion. A rename and a recolour made apart both stand, and a label deleted on one device never brings back a tracker deleted on another.

**Acceptance:** `LabelCasesTest` renames and recolours on two devices and both stand.

**Not:** A fifth group for scope: gone with schema 25.

**Since:** 2026-10-10 · builder · migrated

### D-R115 · No foreign key on a label

**Rule:** No `label_id` has a foreign key, on an item, a tracker, a checklist or a `page_label` row; readers take a missing or deleted label as none. `page_label` has a key to its page, which a purge of the page cascades through, and its id names both, so two devices putting one label on one page write one row. Deleting a label leaves the page rows as they are, read as none.

**Why:** A key would only add a table rebuild (Tendril's habit label had none either); taking the page rows off would count as an edit to every trashed page carrying the label, and bring each one back (R145).

**Acceptance:** `PageCasesTest` deletes a label carried by a trashed page, and the page stays trashed.

**Since:** 2026-10-03 · builder · migrated

### D-R116 · A label in the Trash

**Rule:** A deleted label goes to the Trash, and its deletion takes it, and any label merged into it, off the items, trackers and checklists that carried them in an automatic stamp just above its own (a page keeps its row, read as none: R115), so a restore gives it back to exactly those, unless they were labelled otherwise since; when two devices deleted the label apart, it goes back only to what the later deletion took it off. A restore is refused while a live label has its name. After Delete forever, whatever still names it (an item, a page's label row, a doorway) reads it as none.

**Evidence:** Owner, 2026-10-09; `LabelRepository.delete` and `restore`; `LabelCasesTest.aLabelDeletedOnTwoDevicesApartGoesBackToWhatTheLaterDeletionTookItOff_SPEC_R116`.

**Acceptance:** `LabelCasesTest.aRestoredLabelIsBackOnWhatItsDeletionTookItOffAndOneDeletedForeverReadsAsNone`, `deletingASurvivorClearsWhatCarriedTheLabelsMergedIntoItAndADeadLabelIsNotEdited` and `VocabularyTest` pass.

**Since:** 2026-12-26 · owner · a label deleted on two devices goes back to what the later deletion took it off; before, not said, agreed

### D-R117 · What a label counts

**Rule:** A label counts the live elements carrying it, or carrying a label merged into it, each once: items, trackers, checklists, pages (not a template) and databases by their doorway (`LabelRepository.carrying`). It adds up to nothing else.

**Evidence:** Owner, 2026-10-10.

**Acceptance:** `VocabularyTest.aLabelCountsTheLiveElementsCarryingItEachOnce` counts each kind once, `LabelCasesTest` reads a merged label's elements, and `VocabularyTest.aTemplateCarryingALabelIsNotCounted_SPEC_R117` leaves a template out.

**Not:** A label time total, and the category half of `chronicle-activity-and-category-totals`: removed by the owner on 2026-10-10.

**Since:** 2026-11-24 · owner · agreed rewording

### D-R252 · The guided label colours

**Rule:** A label's colour is chosen from eight that stay apart for colour-blind eyes too, each shown with the labels wearing it and the label's own ringed; or a custom colour, which is never refused: under it a line names each label it would be close to, and every kind of eyes it is close for (`closeLabels`). Close means a CIEDE2000 difference under 10 between the two dots as either scheme draws them (R109's dot), seen with normal vision or with protan, deutan or tritan vision at full severity (Machado 2009), the same sums as `docs/screens/m1/colour_cvd.py`.

**Why:** M1 step 5: the colour sheet of T1.7 D (owner, 2026-12-03): colour names what a label means at a glance only while no two labels look alike, and a person who is colour-blind sees pairs as one that others tell apart.

**Values:**

| Choice | Value | Provisional |
|---|---|---|
| the eight | Navy #212F82, Orange #FFA659, Sky #90C9D3, Brown #54301F, Lilac #B180FC, Grey #717171, Sage #8FA782, Rust #A14206 | no: T1.7 D |
| close | ΔE2000 under 10 | no |
| the close line | "Close to Home" when close for normal vision, whatever else it is close for; else "… for red-green colour blindness" (protan or deutan), "… for blue-yellow colour blindness" (tritan), or "… for red-green and blue-yellow colour blindness" | the normal-vision one and the one naming both: yes |
| a custom colour | a colour wheel with the eight marked on it, hue by the angle and strength by the distance from the centre, and a lightness slider under it; it opens at the label's own colour, and a tap on a marked one picks that colour, its lightness too. A screen reader gets hue, strength and lightness as three sliders | the wheel with its presets: no (owner, 2026-12-26); the rest: yes |
| a new label's colour | the first of the eight that no live label wears, or the one worn least (R109) | no |

**Evidence:** T1.7 D and M1's colour sheet (`docs/m1-phone-app.md`, `docs/screens/m1/colour-m3-light-412.png`); `docs/screens/m1/colour_cvd.py`. Built 2026-12-13: `LabelColours.kt`, `ColourSheet`. Not built: the wheel, as the sheet has two sliders, for hue and lightness.

**Acceptance:** `LabelColoursTest` matches Sharma's CIEDE2000 pairs and `colour_cvd.py`'s simulated colours, names the eight, finds red-green closeness the other way missed, names every vision a colour is close for (`aColourCloseForBothKindsOfColourBlindnessNamesBoth_SPEC_R252`), keeps Navy apart from Brown and Orange, and names a colour close only as the other scheme draws it. `LabelScreensTest` rings the label's own swatch, names the labels wearing each, picks one, names a close custom colour without refusing it, and words each kind of closeness. On the wheel, a tap on a marked colour picks that one, and a drag moves hue and strength, which the three sliders do too.

**Since:** 2026-12-26 · owner · answer 24 of `decisions/21-rule-answers.md`, the wheel's working the builder's

### D-R254 · Settings › Labels and a label's page

**Rule:** Settings › Labels lists every live label in its order with its dot, its name and what carries it, by kind and how many (`LabelRepository.carriers`: what R117 counts, each with its kind and name). The edit glyph moves a label up or down, changing only its own order unless its new neighbours share one (two devices each made a label last), when the labels are numbered again. A label's page renames it in place, refused while another label has the name (R112), and a name typed and left without Done is still saved; opens the guided colours (R252); names three of what carries it and how many more; and Delete sends it to the Trash with Undo on the list.

**Why:** M1 step 5: T1.7 D's legend, approved 2026-11-30 (`docs/m1-phone-app.md`).

**Values:**

| Choice | Value | Provisional |
|---|---|---|
| a row | "Items and habits · 6", "Items · 3", "Items and pages · 4" | no |
| Carried by | "Dentist, Water, Stretch and 3 more" | no |
| reordering | Move up and Move down on each row while the edit glyph is on | yes |
| what has no name | "Untitled", or for a page its journal day, "2026-10-04" | yes |
| the other words | "Nothing yet", "No labels yet. A label is made where it is first put on something.", "Another label has this name.", "Label deleted" | yes |

**Evidence:** `docs/screens/m1/labels-list-m3-light-412.png`, `label-page-m3-light-412.png`. Built 2026-12-13: `LabelsScreen`, `LabelPage`, `LabelRepository.carriers`, `move`, `nameFree`.

**Acceptance:** `TrashTest` names a label's carriers by kind and counts them as `carrying` does, names a page with no title by its journal day or "Untitled", and a task with none as "Untitled" (`aPageWithNoTitleIsNamedByItsJournalDayAmongALabelsCarriers_SPEC_R254`), and moves a label before another, to the end, and between two sharing a place. `LabelScreensTest` says each row's carriers, opens a label's page, moves labels and not past the ends, names the colour and what carries it, refuses a taken name, saves a name left without Done, closes a page whose label went, closes the page on Delete, and restores with Undo.

**Since:** 2026-12-26 · builder · a page, a task or anything else with no name shown as one, to be confirmed by the owner

## 12. Settings

### D-R118 · Settings by scope

**Rule:** Every setting key is declared once with one of the scopes below. The device id is not a setting (R32).

**Values:**

| Scope | Stored | In the backup |
|---|---|---|
| PERSONAL | synced live through the `setting` table | yes |
| DEVICE_PREF | local | yes |
| DEVICE_STATE | local, never leaves the device | no |
| SECRET | the Keystore or DPAPI | no: neither in the settings part (R123) nor in a full backup (R217) |

**Evidence:** ADR 09 (`decisions/09-settings.md`), scoped-live, the owner's pick against the recommendation; `com.hazia.factotum.core.settings`, `com.hazia.factotum.data.settings`. The backup is the app's own (R213); Android's own backup is off (R214). The Android SECRET store is built (2026-11-30): `KeystoreSecretStore` keeps each secret in a file of its own under `secrets/` in the app's no-backup files, sealed with AES-GCM under a key the Android Keystore makes and keeps (`AndroidKeystoreSeal`); a file the key no longer opens reads as no secret, to be entered again. `AndroidDataLayerTest.aSecretIsKeptSealedAndReadBack`, which reads the database and its write-ahead log, kills mutants `a secret written in the clear` and `a secret written to the database as well` (`tools/mutants.py`, slice `android`); a Keystore failure other than a lost key or a changed file is thrown, not read as no secret, so it cannot let another backup passphrase in (R218), and `aDeviceStateValueIsKeptAcrossStarts` keeps a DEVICE_STATE value; `KeystoreSealOnDeviceTest`, run by `tools/device/run.sh`, passed on the OnePlus 9 Pro (API 34), 2026-11-30. Not checked: the DPAPI store, which waits for the Windows screens (R205).

**Acceptance:** The 9 cases of `decisions/cases/09-settings.jsonl` pass (`SettingsCasesTest`): A and B share a folder, and C is a phone restored from A's backup.

**Not:** The four source apps' settings stores: replaced by this one.

**Since:** 2026-11-30 · owner · migrated

### D-R119 · A typed registry

**Rule:** A typed registry names each setting's key, scope, default and the values it takes; a number has an upper bound, or a list of the values it takes, only where its row in R120 gives one (`burnout_threshold`, `snooze_length`, `upcoming_lead`, `alarm_length`). A stored value this version does not take, unreadable or out of range, reads as the default, even when a later version wrote it. Setting a value to its default clears it, so a later default reaches it, except a DEVICE_PREF's, which is kept as this device's own choice (R123).

**Evidence:** `core/src/commonMain/kotlin/com/hazia/factotum/core/settings/Settings.kt`; `SettingsRepository.set`. Not checked: a stored value above an upper bound.

**Acceptance:** `SettingsCasesTest.aValueThatDoesNotReadReadsAsTheDefaultAndOneOutOfRangeIsRefused` reads a day start of 25:99, a long-run limit of 0 hours and a threshold that is no number as their defaults, refuses to set a value out of range, and takes a limit of 72 hours. `SettingsCasesTest.aPersonalSettingChangedOnTwoDevicesKeepsTheLaterAndTheDefaultClearsIt` clears a PERSONAL value set to its default; a case of its own keeps a DEVICE_PREF set to its default.

**Since:** 2026-12-26 · owner · answer 26 of `decisions/21-rule-answers.md`

### D-R120 · Setting keys

**Rule:** The settings below are declared with the scope and default their row gives.

**Values:**

| Setting | Key | Scope | Default | Rules |
|---|---|---|---|---|
| the personal day boundary | `day_start` | PERSONAL | midnight | R94 |
| a timer's limit before its item has 3 spans | `long_run_hours` | PERSONAL | 12 h | R108 |
| standalone reminders on the day view | `show_reminders_on_day` | DEVICE_PREF | off | R55 |
| app lock | `app_lock` | DEVICE_PREF | off | R123 |
| app lock grace | `app_lock_grace_seconds` | DEVICE_PREF | 0 s | R123 |
| the app lock PIN | `app_lock_pin` | SECRET | none | R123 |
| the regulation onboarding answer | `onboarding_answer` | PERSONAL | `MIXED` | R135 |
| Mixed mode | `mixed_mode` | PERSONAL | `EVERY_TIME` | R135 |
| where sleep is read from, an activity or a number tracker | `sleep_tracker` | PERSONAL | none | R139 |
| Tendril's AI key | `ai_key` | SECRET | none | R121 |
| Equipoise's endpoint key | `llm_endpoint_key` | SECRET | none | R121 |
| the burnout threshold, 0 to 1 | `burnout_threshold` | PERSONAL | 0.5 | R139 |
| crisis contacts, as written | `crisis_contacts` | PERSONAL | none | R20 |
| whether a new reminder is a notification or an alarm: NOTIFICATION or ALARM | `default_alert_kind` | DEVICE_PREF | `NOTIFICATION` | R53, R250 |
| how long an unanswered alarm sounds, in minutes: 5, 10, 15, 30, 60, or 0 for until answered | `alarm_length` | PERSONAL | 0 | R262 |
| first-run questions asked here | `first_run_done` | DEVICE_STATE | off | R121 |
| this device's sync folder | `sync_folder` | DEVICE_STATE | none | R45 |
| the desktop window's place and size | `window_frame` | DEVICE_STATE | none | R121 |
| this device's language model | `llm_model` | DEVICE_STATE | none | R06 |
| this device's backup folder | `backup_folder` | DEVICE_STATE | none | R215 |
| the passphrase this device's backups are sealed with | `backup_passphrase` | SECRET | none | R218 |
| the device that set the force-stop sentinel | `force_stop_sentinel` | DEVICE_STATE | none | R206 |
| the habits' energy filter, with the personal day it was set on | `habit_energy_filter` | PERSONAL | High | R223 |
| how long a new reminder snoozes, 1 to 120 minutes | `snooze_length` | PERSONAL | 10 min | R226 |
| how long before a firing a new reminder's upcoming notice comes, 5 minutes to 24 hours | `upcoming_lead` | PERSONAL | 60 min | R225 |
| how loud a new reminder's upcoming notice is: QUIET, SOUND or POP_UP | `upcoming_loudness` | PERSONAL | QUIET | R225 |
| the theme: SYSTEM, LIGHT or DARK | `theme` | DEVICE_PREF | `SYSTEM` | R188 |
| the dark theme's black background, on the phone only | `oled` | DEVICE_PREF | off | R188 |
| the typeface: PHONE, ATKINSON or GROTESK | `typeface` | DEVICE_PREF | `PHONE` | R192 |
| the spacing: STANDARD or COMPACT | `spacing` | DEVICE_PREF | `STANDARD` | R192 |
| the Hub's Pinned and recent | `hub_pinned_recent` | DEVICE_PREF | off | R191, R209 |
| the order of "Still open from earlier days", one of the six orders of day, time and importance | `earlier_order` | PERSONAL | day, time, importance | R231 |

**Evidence:** Owner, 2026-10-02, 2026-11-24, 2026-11-27, 2026-11-28 and 2026-12-26; decision 14. `Settings.kt` in `:core`; `SettingsCasesTest` reads each key's scope and default. Not built: anything that reads `theme`, `oled`, `typeface`, `spacing` or `hub_pinned_recent`, which the code only declares.

**Acceptance:** `SettingsCasesTest.eachSettingKeyHasItsScopeAndDefaultAndThePersonalOnesSync` reads each key's scope and default in the table and syncs the PERSONAL ones to a second device.

**Not:** Crisis contacts kept per device, out of the folder: the owner chose to have them on every device (2026-11-24); the folder reaches only the person's own devices (R20).

**Since:** 2026-12-26 · owner · answer 3, 7 and 27 of `decisions/21-rule-answers.md`, the keys the builder's

### D-R121 · Where each scope lives

**Rule:** PERSONAL settings are rows of the synced `setting` table, one field group each, the later stamp winning, with the id `setting:<key>`, so two devices that set one key apart write one row; a key this version does not know travels as it came. DEVICE_PREF and DEVICE_STATE live in a local `device_setting` table no sync export reads; a backup takes the DEVICE_PREF values from it (R123). SECRET keys go to a `SecretStore`, backed by the Keystore and DPAPI in the shells.

**Evidence:** Tendril's `SecretStore` and `FileAiKeyStore` are the code to port; Tendril's AI key and Equipoise's endpoint key are two secrets. `SettingsCasesTest.aDevicePreferenceNeverReachesTheFolder` kills mutant `a device preference written to the synced table` (`tools/mutants.py`, slice `gapA`), 2026-11-21. The phone keeps its secrets through `KeystoreSecretStore`. Not built: the DPAPI store (R205).

**Acceptance:** `SettingsCasesTest.aPersonalSettingChangedOnTwoDevicesKeepsTheLaterAndTheDefaultClearsIt` sets one key on two devices and reads one row, `aDevicePreferenceNeverReachesTheFolder` finds no DEVICE_PREF value in the folder or the `setting` table, and `mnemoBackupRestoresPrefs_aRestoredPhoneGetsTheDeviceChoicesOfTheBackup` reads them back from a backup.

**Since:** 2026-12-25 · builder · which stamp wins, and what the backup reads, stated

### D-R122 · Repositories read settings on every call

**Rule:** Repositories read the day boundary and R108's timer limit on every call, through a required constructor parameter: `PersonalSettings`, or the `SettingsRepository` that implements it where the repository reads other settings too.

**Why:** A change imported from another device then applies at once, and no repository can be built that ignores them.

**Evidence:** The constructor of `TimeRepository` takes both through `PersonalSettings`. Those of `LedgerRepository`, `RegulationRepository` and `TodayRepository` take `SettingsRepository`, as each also reads settings `PersonalSettings` does not have. Not checked: the constructors, which no test reads.

**Acceptance:** `SettingsCasesTest.theDayStartSetOnOneDeviceDecidesTheDayOnAnotherAtOnce` passes, and every repository that reads the day boundary takes it through a required parameter.

**Since:** 2026-12-25 · builder · `SettingsRepository` as the parameter stated

### D-R123 · The settings part of a backup

**Rule:** The settings part of a backup carries the PERSONAL rows with their stamps, and the DEVICE_PREF values this device keeps. A restore writes only settings this version knows, of those two scopes, with values they take, as the rows below say. App lock is never turned on by a restore, nor at all before this device has its PIN.

**Values:**

| A setting in the backup | What a restore does |
|---|---|
| PERSONAL | merges it by its stamp, so an old backup never outranks a newer value here or on a peer |
| DEVICE_PREF, set by the person on this device, to its default too | keeps what is set here |
| DEVICE_PREF, never set by the person on this device | takes the backup's, in place of one an earlier restore brought too (the builder's) |

**Evidence:** Owner, 2026-10-02 (app lock per device) and 2026-12-26 (what is set on this phone stays); `SettingsRepository.export` and `restore`; a value a restore brought is marked by a second `device_setting` row, `restored:<key>`, which the person's own choice removes. A value set before 2026-12-26 has no mark, so one an earlier restore brought counts as set here. Not built: the app lock.

**Acceptance:** `SettingsCasesTest` restores an old backup on a phone and keeps the newer values; a backup with app lock on leaves it off; a second restore replaces a preference the first one brought; a preference set on the device, to its default too, stays, and one never set comes from the backup.

**Since:** 2026-12-26 · owner · answer 26 of `decisions/21-rule-answers.md`, wording the builder's

## 13. Search

### D-R124 · One search index

**Rule:** Search is one local, rebuildable FTS4 index, `search_fts(text)`, beside a plain `search_key(doc, kind, row_key)` whose `doc` is each entry's FTS document id. It uses the `unicode61` tokenizer with `remove_diacritics=2`, which folds case and accents.

**Why:** A trigger removes an entry by its key in about 0.04 ms, where finding it by a column FTS4 does not index scanned the index (13 ms at 50,000 entries).

**Evidence:** ADR 10 (`decisions/10-search.md`); `com.hazia.factotum.data.search`. Spike 1, desktop (2026-10-03): the bundled SQLite is 3.50.1, has FTS5, and makes the FTS4 index with `remove_diacritics=2`.

**Acceptance:** The 7 cases of `decisions/cases/10-search.jsonl` pass: the item, tracker and Log cases in `SearchCasesTest`, the page and block halves in `PageCasesTest`.

**Not:** Tendril's and Chronicle's separate FTS tables. FTS5: Room's annotations do not generate it, and it could replace FTS4 only if every target SQLite build has it (R197).

**Since:** 2026-10-03 · owner · migrated

### D-R125 · What search indexes

**Rule:** The index holds the texts below. A deleted row and a blank text leave it by trigger.

**Values:**

| Source | Text |
|---|---|
| an item | its title |
| an item's notes | their text, shown under the item's title |
| a tracker | its name |
| a tracker's reading, a Log too | its label and note |
| a session | its comment |
| a page | its title; a journal day's date too, as 2026-10-05, renamed or not |
| a block | its text |
| a canvas card or frame | its text |
| a database's text cell (text, link, email or phone) | its text, shown under its row's title |
| a checklist | its name, then its items' text |

**Evidence:** Owner, 2026-10-03 and 2026-12-26; decision 14 (checklists); `SearchIndex.kt`. Not built: a cell with nothing typed in it, which shows the picks its column left when it was a Multi-select.

**Acceptance:** `SearchCasesTest`, `PageCasesTest`, `CanvasCasesTest`, `DatabaseCasesTest` and `ChecklistChartTest` find each source, and `JournalLinksTemplatesTest` finds a journal day by its date, renamed or not.

**Not:** Check-in notes: kept out of search (owner, 2026-10-03).

**Since:** 2026-12-26 · owner · answer 28 and 30 of `decisions/21-rule-answers.md`, wording the builder's

### D-R126 · Kept current by triggers

**Rule:** Triggers on every source table keep the index current, import writes included, and they are made again on every open. The index is rebuilt on open when it holds a different number of entries than rows belong in it: after an upgrade (whose triggers were dropped for it), a restore or a recovery.

**Acceptance:** `SearchCasesTest` finds a row written by an import, and an index emptied by hand is rebuilt at the next open.

**Since:** 2026-10-03 · owner · migrated

### D-R127 · What a search shows

**Rule:** Nothing deleted, or under something deleted, shows: a deleted tracker's Logs, a deleted task's sessions, a subtask under a deleted parent, a habit whose tracker is deleted, and a cell of a deleted column or of a database in the Trash are read as deleted when searching. A page, and a block, card or other cell on it, shows while the page itself is live, as in the tree, where a live page left under one in the Trash stands at the top (R148). Done or skipped tasks and reminders, and one-off events that have ended, show marked as finished, and templates are kept out (R181).

**Evidence:** Owner, 2026-10-03 and 2026-12-26; `SearchRepository`.

**Acceptance:** `SearchCasesTest` and `PageCasesTest` search under each deleted parent and find nothing, find a live page left under one in the Trash, and find a done task marked.

**Since:** 2026-12-26 · owner · answer 29 of `decisions/21-rule-answers.md`, wording the builder's

### D-R128 · Queries

**Rule:** A query is words of letters and digits (an accent typed apart included), each a prefix, all required, from two letters on. Names come first, then text inside, newest first by its own time; a name's time is its item's date, and block hits get snippets. Hits are read in chunks under SQLite's 999 variables.

**Evidence:** Owner's answers 2026-10-03 (two letters; names first, then newest).

**Acceptance:** `SearchCasesTest` orders names before text, ignores one letter, and finds a word with its accent typed apart mid-word.

**Since:** 2026-10-03 · owner · migrated

## 14. Check-in and regulation

### D-R129 · One check-in table, mood on its own axis

**Rule:** Check-ins are one `check_in` table with mood as its own axis: `mood` is 1 to 5, `energy` and `pleasantness` are 0 to 1 and nullable, and `source_levels`, `stability` and `note` are stored too.

**Evidence:** ADR 05 (`decisions/05-checkin.md`), own-axis: the owner chose it against the recommendation, and ADR 05 records the loss accepted. `com.hazia.factotum.core.checkin`, `com.hazia.factotum.data.checkin`.

**Acceptance:** The 7 cases of `decisions/cases/05-checkin.jsonl` pass (`CheckInCasesTest`).

**Since:** 2026-10-01 · owner · migrated

### D-R130 · No numbers on the check-in screen

**Rule:** The check-in screen shows no numbers: no averages, counts or curves. Equipoise's engines still compute on demand.

**Evidence:** ADR 05. Not checked: the check-in screen is not built.

**Acceptance:** The check-in screen's mockup and build show no number, average, count or curve.

**Since:** 2026-10-01 · owner · migrated

### D-R131 · A check-in about a past day

**Rule:** A check-in may be about a past day: it keeps the moment it was made and, optionally, the day it is about, which is no later than the personal day it was made on. It counts for the day it is about, else the personal day it was made on.

**Evidence:** Owner's answer 2026-10-03.

**Acceptance:** `CheckInCasesTest` makes a check-in about yesterday and finds it on yesterday, and refuses one about tomorrow.

**Since:** 2026-10-03 · owner · migrated

### D-R132 · Check-in field groups

**Rule:** A check-in has three field groups: what it says (its moment, the day it is about, its values), written once; its note; and its deletion. A check-in is undone, not changed, and several a day are kept.

**Why:** A note edited on another device then never brings back a check-in undone here (Tendril: delete wins).

**Acceptance:** `CheckInCasesTest` edits a note on one device while the other undoes the check-in, and it stays undone.

**Since:** 2026-10-03 · builder · migrated

### D-R133 · Check-in scales

**Rule:** Each source's taps are stored on the scales below, and the rules (a whole mood from 1 to 5, axes from 0 to 1, a whole step count on an axis, a well-formed moment and day) sit on the group written once.

**Values:**

| Source | Energy values | `source_levels` |
|---|---|---|
| a Tendril energy tap | (k − 0.5) / 5 | 5 |
| Equipoise's widget | 0.15, 0.5, 0.85, the values it has always stored | 3 |

**Acceptance:** `CheckInScalesTest` finds each step in the middle of its band and reads it back as itself. `CheckInCasesTest.equipoiseWidgetEnergyOnly_pleasantnessAndMoodStayEmpty` taps the widget's three levels and reads 0.15, 0.5 and 0.85, each with 3 levels, `tendrilEnergyRoundtrip_lowIsStoredOnTheSharedAxisAndReadsBackLow` a Tendril tap with 5, and `aCheckInOutsideItsScalesIsRefused` has the database refuse each value outside the rules.

**Since:** 2026-12-26 · builder · the tests that read the stored values named

### D-R134 · Check-in engines

**Rule:** Equipoise's LowMoment and StabilityTrend are ported unchanged, with their tests, and the stability trend is said in words only. An engine reads the moment a check-in was made, not the day it is about: its history is every two-axis check-in made before the one judged, by its personal day.

**Evidence:** Owner's answer 2026-10-03 (the trend in words only). Not checked: the check-in shapes are not ported; they come with the screens.

**Acceptance:** `LowMomentTest`, `StabilityTrendTest` and `CheckInCasesTest.aCheckInMayBeAboutAPastDayButNotAFutureOneAndTheEnginesReadTheMoment` pass.

**Since:** 2026-10-03 · owner · migrated

### D-R135 · The direction engine

**Rule:** Which way to regulate is worked out on demand from the live outcomes on live two-axis check-ins, so an undone check-in stops teaching, and outcomes are taken only for a check-in with both axes. Equipoise's direction engine is ported with its tests and simulators. The onboarding answer and Mixed mode are PERSONAL settings (R120).

**Evidence:** Decision 14 (`decisions/14-sole-owner-modules.md`); built 2026-10-04 in `com.hazia.factotum.core.checkin` and `com.hazia.factotum.data.checkin`.

**Acceptance:** `DirectionEngineSpikeTest`, `OnboardingTest`, `MixedModeTest` and `RegulationLedgerTest` pass.

**Since:** 2026-10-04 · builder · migrated

### D-R136 · Outcome at the next open

**Rule:** A tool done away from the phone is owed on this device alone (`pending_outcome`, never synced), asked once at the next open, and lapsed as "not now" after that or when another tool is chosen. Each step is one transaction. One owed for a check-in since undone is dropped without a word.

**Acceptance:** `OutcomeAtNextOpenTest` passes for the order of asking and lapsing. On the real database, `RegulationLedgerTest.anOutcomeOwedIsAskedOnceAtTheNextOpenAndLapsesAsNotNow` reads the outcomes recorded, `anOutcomeOwedForACheckInUndoneIsDroppedAndOutcomesNeedBothAxes` undoes a check-in with one owed, and `anOutcomeOwedIsNeverSynced_SPEC_R136` starts a tool on one of two devices and finds it asked there alone.

**Since:** 2026-12-26 · builder · tested on two devices

### D-R137 · The masking ledger

**Rule:** A ledger day is one row, `masking:<day>`, made with one fixed app stamp, so two devices write one row and making it never undoes a clearing. Its three scales are field groups, empty until tapped; a clearing empties them, and a tap brings the day back afresh.

**Acceptance:** `RegulationLedgerTest` makes one day on two devices, clears it on one, and taps it back.

**Since:** 2026-10-04 · builder · migrated

### D-R138 · Sensory logs

**Rule:** A sensory log is five channels from 0 to 1, said once and undone, not changed.

**Acceptance:** `RegulationLedgerTest` writes and undoes a sensory log.

**Since:** 2026-10-04 · builder · migrated

### D-R139 · The burnout index

**Rule:** The burnout index is never stored: `LedgerRepository.burnout` works it out on demand over the fourteen personal days up to the one being read, reweighing over the terms present. Its terms are those below.

**Values:**

| Term | A day's value |
|---|---|
| energy | the mean of the energy values of the check-ins made that day, one-axis taps included, whatever day they are about (R134) |
| masking load | counted only when all three scales are set |
| sensory load | the mean of its logs' channel means |
| sleep | that day's hours from the source named in `sleep_tracker`: a live activity's total, spans and amounts (R101), counted once that day is over and none of its spans runs, as its night starts late in it (the builder's), or the sum of a live number tracker's readings, each read as hours; none on a day with nothing logged |

**Evidence:** Decision 14 (2026-10-03); sleep from an activity or a typed number, whichever the person names (owner, 2026-12-26). `LedgerRepository.burnout` and `sleepHours`, `BurnoutIndex`. Not built: the once-only alert. Provisional until the check-in screens: a partly answered day adds no masking load. Known limit: one ledger day or one sensory log alone can cross the threshold.

**Acceptance:** `BurnoutIndexSpikeTest`, `MaskingLoadSpikeTest` and `RegulationLedgerTest` pass; `RegulationLedgerTest` reads the same short nights from an activity's spans, from its amounts and from a number tracker, and no short night from one still running.

**Since:** 2026-12-26 · owner · answer 34 of `decisions/21-rule-answers.md`, wording the builder's

### O-R230 · An offer after a low check-in

**Rule:** After a check-in that counts for today (R131) and gives it an allowance of 1 (R229), made on this device, while the energy filter (R223) is above Low, the app offers once to set it to Low for the day, and never sets it unasked. A declined offer is not made again that personal day on that device, kept in the DEVICE_STATE key `low_offer_day`.

**Why:** A low day is when fewer habits help, and the filter is the person's to set (R223).

**Evidence:** How We Feel's suggestions after a check-in (P4); owner, 2026-12-05: yes. Not built: R120 gains `low_offer_day` (DEVICE_STATE, none) when it is.

**Acceptance:** `CheckInOfferTest` offers after a low check-in with the filter at High, sets Low only on yes, offers nothing after a declined offer that day, with the filter at Low, for a check-in synced from a peer or for one about yesterday, and offers again the next personal day.

**Not:** Setting the filter from the check-in.

**Since:** 2026-12-05 · owner · yes of 2026-12-05 to P4, wording the builder's, confirmed by the owner 2026-12-05

### O-R237 · Patterns

**Rule:** Patterns are worked out on demand and never stored, as R139's index is: between the check-in's axes and the readings of a tracker no habit uses or an activity's time on the same personal days, said in words ("on days with over 30 minutes walking, energy was higher"). One is said only when it passes the tests below, which hold over every pair tried together, so chance alone shows one in at most one look out of twenty. They show in Review (T3c.1), never on the check-in screen (R130), read no check-in notes, labels, habits' Logs or regulation logs, and come after v1.

**Why:** A pattern from a few days or by chance misleads; a label adds up to nothing (R117), and "days without the habit" is the missed-day signal R81 keeps out.

**Values:**

| Test | What it asks |
|---|---|
| days with both values | at least 14 |
| the split | the source's median over those days, or yes against no, with at least 5 days on each side |
| a day's value | on an axis, the mean of its check-ins; for a source, what R186 gives for the day |
| the difference | measured against the axis's own spread over those days, beyond the largest that shuffling the days gives over every pair tried, in 95 of 100 draws |

**Evidence:** Daylio's and Perfice's correlations (P5); owner, 2026-12-05: yes, some after v1; which ones is the builder's cut, confirmed by the owner 2026-12-05. Sure over everything compared: owner, 2026-12-26; the numbers and tests in Values are the builder's. Not built.

**Acceptance:** `PatternTest` says a pattern planted over 30 days, says none for 13 days, for 4 days on one side of the split, or for thirty pairs of shuffled data tried together, in at least 95 of 100 seeds, and reads no note, label or Log.

**Not:** Habits and labels in patterns (R81, R117). Numbers on the check-in screen (R130).

**Since:** 2026-12-26 · owner · answer 35 of `decisions/21-rule-answers.md`, wording the builder's

## 15. Pages

### D-R140 · Page parts are rows

**Rule:** Pages, blocks, property values, canvas cards and lines, and database views are rows with R21's stamps and tombstones, merged per row and per field group. The property schema is upserted by its id.

**Evidence:** ADR 12 (`decisions/12-page-merge.md`), per-row+revive; `com.hazia.factotum.core.page`, `com.hazia.factotum.data.page`.

**Acceptance:** The 8 cases of `decisions/cases/12-page-merge.jsonl` pass: five in `PageCasesTest`, the two cell cases in `DatabaseCasesTest`, and `shared-canvas-nodes` in `CanvasCasesTest`.

**Since:** 2026-10-01 · owner · migrated

### D-R141 · Page and block field groups

**Rule:** A page and a block merge in the field groups below, so edits to different parts of one block both stand.

**Values:**

| Row | Groups |
|---|---|
| page | its making; its title and icon; its place under a parent; its deletion |
| block | its making (which page; a trigger keeps it there); its type; its text with Tendril's formatting spans; its place (parent block and sort key); its attributes; its picture, on a block given one (R168); its deletion |

**Acceptance:** `PageCasesTest.twoGroupsOfOneBlockEditedOnTwoDevicesBothStand_SPEC_R141` changes a block's type and text on one device and its attributes and place on another, and all four stand. `ImagesTest` (R168) replaces a picture on two devices.

**Since:** 2026-12-25 · builder · the picture's group added

### D-R142 · Block order

**Rule:** A block's sort key is text: base-36 digits compared character by character (fractional indexing after Greenspan). There is always a key between two neighbours, so placing a block never re-keys its siblings, and two blocks placed at one key read in id order.

**Acceptance:** `PageCasesTest.blocksNestAndKeepTheirOrderAfterTheKeysRunOutOfRoom`, `placingBlocksNeverWritesOverAMoveOrADeletionMadeElsewhere` and `OutlineTest` pass.

**Not:** A Double key: it ran out of room after about fifty inserts at one spot, and re-keying the siblings wrote over moves and deletions made on other devices.

**Since:** 2026-10-03 · owner · migrated

### O-R143 · Later text wins, earlier is kept

**Rule:** On a clash within one keep-loser group (a page's title, a block's text, a cell, a card's text, a line's label, a picture), the later version wins and the replaced one is kept. The merge hands every version that both sides changed since their base to a local `sync_lost` table, its base being the newest version read from a peer, not the winner. After every import, each becomes a MERGE version in that device's History and a synced notice (R144), unless the text it lost to says the same.

**Why:** Nothing typed is lost to a sync: the replaced text stays in History, and a notice says so. With the base read from a peer, every replaced text is kept on at least one device, with three devices too.

**Acceptance:** `PageCasesTest.theLaterTextWinsAndTheEarlierIsKeptInHistoryWithOneNoticeDismissedEverywhere` (two devices), `KeepLoserMergeTest.withThreeDevicesEveryReplacedTextIsLostSomewhereWhateverTheOrder` (three, in memory) and `PageCasesTest.withThreeDevicesEveryReplacedTextIsKeptInAHistoryAndNoticedEverywhere_SPEC_R143` (three, on the real database, read from History) pass.

**Since:** 2026-11-24 · owner · agreed rewording

### D-R144 · The replaced-by-a-sync notice

**Rule:** A "replaced by a sync" notice (`page_notice`) syncs, shows everywhere until it is dismissed once, and counts a title clash. It carries the replaced text, so a device that never held it can bring it back, and it is stamped with the replaced version's own stamp, so two devices write one notice and the second never undoes a dismissal.

**Evidence:** Owner's answers 2026-10-03.

**Acceptance:** `PageCasesTest` makes a clash on two devices, dismisses the notice on one, and it stays dismissed on both.

**Not:** Tendril's `.tendril-lost` folder files (R200).

**Since:** 2026-10-03 · owner · migrated

### O-R145 · Revive

**Rule:** A later edit to any part of a trashed page brings it back, for pages only. After every import, a trashed page comes back when its title, its place, a block, a label, or a live sub-page moved or made under it carries a stamp later than its deletion, and brings back its trashed parents; a deleted block comes back when one of its groups does. A revival is stamped just above the deletion it undoes (that stamp's time, its device followed by `~`).

**Why:** A later edit brings a page back from the Trash, as Tendril does, and nothing typed is lost; it can be trashed again. The revival's stamp makes every device write the same row, and a purge made after the edit still holds.

**Evidence:** Owner's answers 2026-10-03 (a later edit brings back a deleted block; revive brings back trashed parents).

**Acceptance:** `PageCasesTest.aLaterEditBringsATrashedPageBackAndAnEarlierOneDoesNot`, `aLaterEditToASubPageBringsBackItsTrashedParents` and `aLaterEditBringsADeletedBlockBack` pass, and `aMoveALabelOrASubPageMadeUnderItAfterTheTrashBringsAPageBackStampedJustAboveTheTrash_SPEC_R145` brings pages back by a place, a label and a sub-page and reads each revival's stamp as the trash's time and device followed by `~`.

**Not:** A deletion beating a later edit to another part of the page, as R21's group rule has it for other rows: the edit would sit in the Trash.

**Since:** 2026-11-24 · owner · agreed rewording

### D-R146 · The app's own writes are marked

**Rule:** A write the app makes itself carries `~` after its stamp's device where revive or a restore must tell it from a person's; the cases below give each write's stamp and say which carry no mark. Revive reads only by-hand stamps, those without the mark: on pages and their labels, blocks, cells, links, columns, options, views, cards, lines and row tasks, and on the Logs of a tracker's choices (R203).

**Why:** The mark keeps the app's write from being read as a person's edit; without it, two devices deleting a card and its parent always brought one back. A stamp taken from another write ranks just above that write and is the same on every device, as a fixed stamp is.

**Values:**

| The app's write | Its stamp |
|---|---|
| what a write brings with it, such as the lift of a deleted card's children, a carried card's move, a tidy, a deleted label taken off what carried it (R116), a live page moved to the top when the one above it is deleted for good (R147), a row's task renamed, trashed or restored with its page | the stamp of that write |
| what undoes or replaces a version, such as a revival, a database's last view given back (R157), a merge of options or of a tracker's choices (R203), the items a list's deletion takes (R184) | the stamp of the version it undoes or replaces |
| a row made ahead of any edit: a journal day (R177), a row's task (R162), a ledger day (R137), a Table for a database left with no view at all (R157) | one fixed stamp, the lowest there is; a day or such a Table this device knows was deleted for good is made again with a fresh one, the day's unmarked (R177) |
| a row's task retired, brought back or retitled after an import or a change to which pages are rows, to match what its page has become (R163) | a fresh one on each device, so the later stands |
| the parts that go to the Trash or come back with their whole: a page's sub-pages, an item's subtasks, a card's lines and frames, a tracker's habits | the whole's own, with no mark: it is the person's delete or restore |
| a write revive and restore need not tell apart: duplicate labels merged (R113), a timer ended after an import (R105), a standalone reminder brought back (R59), the default time blocks (R89) | an ordinary one, or for the blocks one fixed stamp, with no mark |

**Evidence:** `automatic` in `PageRepository.kt`; the fresh stamp in `RowTasks.kt` (`settle`); the unmarked writes in `Factotum.kt`'s `afterImport` and `HabitBlock.kt`. Not checked: one row's task retired on two devices.

**Acceptance:** `CanvasCasesTest.aCardAndItsParentDeletedOnTwoDevicesBothStayDeleted` finds that neither comes back, and `CanvasCasesTest.aCardCarriedOrTidiedAfterItWasDeletedElsewhereStaysDeleted` that the app's own move brings no card back. `PageCasesTest.aMoveALabelOrASubPageMadeUnderItAfterTheTrashBringsAPageBackStampedJustAboveTheTrash_SPEC_R145` reads a revival's stamp as its deletion's with `~`, and `aDeleteForeverBringsBackNoPageTrashedElsewhereMeanwhile_SPEC_R146` keeps a page in the Trash though another device's "delete forever" moved it to the top. `RowTasksTest.aPageThatStopsBeingARowHasItsTaskTrashed` trashes a row's task and brings it back. `DatabaseCasesTest.aDatabaseWhoseLastTwoViewsAreDeletedForeverGetsOneTableTheSameEverywhere_SPEC_R157` has two devices make one row.

**Since:** 2026-12-26 · builder · the move to the top by a delete forever, a view given back, and one made for a database with none

### D-R147 · Trash, restore and delete forever for pages

**Rule:** Trashing a page trashes its live sub-pages with one stamp, and restoring it brings back the pages trashed with it. Delete forever works only from the Trash and purges the page and the trashed pages under it; a live page a sync left under them moves to the top.

**Evidence:** Owner's answers 2026-10-03.

**Acceptance:** `PageCasesTest` and `VocabularyTest` trash, restore and purge a page tree.

**Since:** 2026-10-03 · owner · migrated

### D-R148 · What a merge can leave

**Rule:** A page left under a trashed page, or two pages moved under each other on two devices, is shown at the top of the tree. A trashed cycle is listed once in the Trash, by its lowest id.

**Acceptance:** `PageCasesTest` makes a cycle on two devices and reads both pages at the top.

**Since:** 2026-10-03 · builder · migrated

### D-R149 · Page History

**Rule:** A page's History is this device's own (`page_revision`), with the versions below, last meaning last kept, whatever the clock said. A page keeps its last fifty EDIT and RESTORE versions and, counted apart, its last fifty MERGE ones, and any older MERGE until its notice is dismissed. Restoring a version sets back the title and, each by its id, the blocks, cells, cards and lines it held, and deletes the blocks, cards and lines it did not have.

**Why:** Many texts replaced by one sync must push out neither one another, while a notice still points at them, nor the edits before them.

**Values:**

| Version | Written |
|---|---|
| EDIT | before a change to the page's title; before a block is added, deleted or moved, or its text, kind, picture or details change (a tick, a code block's language, a callout's look, the page or block it names, a toggle open or shut); before a change to a cell a version holds, or to a card, a line or the layout of its canvas; at most one every ten minutes, one dated ahead (kept before the clock was set back) holding up none |
| MERGE | for a version a sync replaced, linked to its notice |
| RESTORE | when a version is brought back, of the page as it was before |
| none | for a change to the icon, the labels, the place in the tree, a relation's links or a cell showing a task field, which no version holds, or to the title from its row's task (R162) |

**Acceptance:** `PageCasesTest.historyKeepsAnEditAtMostEveryTenMinutesFiftyKeptAndRestores` keeps fifty and restores one. `manyTextsReplacedByOneSyncAreAllKeptUntilTheirNoticesAreDismissed_SPEC_R149` has one sync replace sixty texts and finds all sixty and every edit kept, then only those past fifty with a dismissed notice gone; `aChangedKindOrTickKeepsThePageAsItWasFirst_SPEC_R149` and `aClockSetBackLeavesHistoryKeepingAVersionEveryTenMinutes_SPEC_R149` pass. `DatabaseCasesTest` and `CanvasCasesTest` restore cells, picks and cards, `DatabaseCasesTest.aVersionsPicksComeBackInPlaceOfAValueWrittenSince_SPEC_R149` a cell's picks over a value written since. `DatabaseCasesTest.aRelationsLinksKeepNoVersionOfEitherPage_SPEC_R149` and `RowTasksTest.aCellShowingATaskFieldKeepsNoVersion_SPEC_R149` find none kept.

**Since:** 2026-12-26 · builder · replaced versions counted apart, the clock's part, and every change that keeps a version or none

### D-R150 · Database tables

**Rule:** A database is a page with the tables below, each of their groups written apart. Properties and views name the database page.

**Why:** Every synced row's id is unique across tables, since the merge stages rows by id alone.

**Values:**

| Table | Holds | Id |
|---|---|---|
| `page_database` | the shell: doorway label; hue; blocked-by (R180); the rows-as-tasks switch (R162) | `database:<page>` |
| `property` | its making, with a relation's database and pair (R179); name; type; place; a formula or rollup (R159); the task field it shows (R162); deletion | its own |
| `property_option` | name; colour; place; deletion with `merged_into` | its own |
| `property_value` | one per page and property | `pv:<page>:<property>` |
| `value_pick` | one per Multi-select pick | `pick:<page>:<property>:<option>` |
| `relation_link` | one per link of two rows (R179) | `link:<column>:<row>:<target>` |
| `page_view` | name; layout, with the columns it groups or dates by; shown columns; sort; filter; place; deletion | its own |

**Evidence:** `Database.kt`, `Links.kt` and `DatabaseRepository.kt` in `com.hazia.factotum.data.page`.

**Acceptance:** `DatabaseCasesTest.aCellAndTheBodyEditedApartBothStand` and `aCellSetApartKeepsTheLaterAndTheEarlierIsInHistoryWithANotice` pass (`shared-cell-and-body`, `shared-cell-loser-recoverable`), `DatabaseCasesTest.aSortAndAFilterChangedApartBothStand` keeps two groups of one view, and `JournalLinksTemplatesTest.aRelationIsTwoColumnsReadingOneLinkAndLinksMadeApartBothStay` keeps two links made apart.

**Since:** 2026-12-25 · builder · the table brought up to R159, R162, R179 and R180

### D-R151 · Cell values and type changes

**Rule:** A value is text in one form per type: a decimal, `true` or `false`, an ISO date, a Select's option id. A type change writes no value; the stored value is read for what it can be under the new type (an option's id or name for a Select, the first pick of a Multi-select changed into a Select, a number, a date). A change to a Select or a Multi-select makes an option for each text no live option names.

**Evidence:** Owner's answers on databases 2026-10-03 (a type change keeps the stored values).

**Acceptance:** `DatabaseCasesTest` changes a column's type both ways and reads the same stored values.

**Since:** 2026-10-03 · owner · migrated

### D-R152 · A cell is kept when replaced

**Rule:** A cell is a keep-loser group (R143): History holds the page's cells and picks, and the notice names a Select's option. A cell row made on two devices meets as a clash, so it starts with no merge base, and clearing a cell nobody filled here writes nothing. A Multi-select cell merges its picks, one `value_pick` row each.

**Evidence:** Owner's answers on databases 2026-10-03.

**Acceptance:** `DatabaseCasesTest` (`shared-cell-loser-recoverable`) passes, and two picks made apart both stand.

**Since:** 2026-10-03 · owner · migrated

### D-R153 · A property in the Trash

**Rule:** A deleted property goes to the Trash: it reads as gone everywhere but the Trash, and keeps its values, options and links, which a restore brings back. A relation goes with its pair, in one stamp, and a by-hand edit made elsewhere after the deletion brings it back after an import. Delete forever purges it with its pair, and its values, options and links go by the foreign keys.

**Evidence:** Owner, 2026-10-09; schema 24 gives `property` a deletion group, absent on a column never deleted.

**Acceptance:** `VocabularyTest` and `DatabaseCasesTest` delete, restore and purge a column and a relation pair.

**Since:** 2026-10-09 · owner · migrated

### D-R154 · Select options

**Rule:** A deleted option reads as none and keeps its picks; a later pick of it, or of an option merged into it, brings it back, and Restore and Delete forever come from the Trash. Options of one property with one name merge into the lowest id, the one made first, and a restore is refused while a live option of the property has its name. A merge or a revival is stamped just above the option's own stamps, so it is never an edit that brings back a trashed database.

**Evidence:** Owner's answers on databases 2026-10-03; owner, 2026-10-09 (the Trash).

**Acceptance:** `DatabaseCasesTest` deletes, picks again, merges and restores options.

**Since:** 2026-10-09 · owner · migrated

### D-R155 · Renames take the later name

**Rule:** A renamed property, option or view takes the later name silently, and a view's sort, filter and visible columns sync.

**Evidence:** Owner's answers on databases 2026-10-03.

**Acceptance:** `DatabaseCasesTest.aPropertyOptionAndViewRenamedOnTwoDevicesTakeTheLaterNameSilentlyAndShownColumnsSync_SPEC_R155` (the later names, with no notice or question, and the shown columns synced) and `aSortAndAFilterChangedApartBothStand` pass.

**Since:** 2026-11-24 · owner · agreed rewording

### D-R156 · A database's rows

**Rule:** A database's rows are its page's sub-pages and the live pages carrying its doorway label. Trashing a database trashes the rows made in it, its sub-pages; a page that only carries its label stays where it is. A revived page brings back the pages trashed with it, and a cell, a pick or an edit to the database's schema counts as an edit to its page; a trashed database's schema is not edited.

**Evidence:** Owner, 2026-10-03 (what its rows are) and 2026-12-26 (a page that only carries its label stays); `DatabaseRepository.members`, `trashPage`.

**Acceptance:** `DatabaseCasesTest` and `PageCasesTest` read the members, trash and revive a database, and keep a page that only carries its label.

**Since:** 2026-12-26 · owner · answer 33 of `decisions/21-rule-answers.md`, wording the builder's

### D-R157 · Views

**Rule:** A view keeps Tendril's single sort and single filter, compared by type: numbers as numbers, dates as dates, a Select by its options' order, text ignoring case, an empty cell last either way. A filter naming an option merged since reads as the option it went into, and a setting naming a deleted property reads as none. A Board shows a column for no option first, then the live options in order, and is empty without a Select to group by; a database keeps at least one view, and a deleted view is restored or deleted forever from the Trash.

**Evidence:** Text sorts compare in lower case (`compare` in `DatabaseRepository.kt`), and "is" and "contains" ignore case (`passes` there); the test kills mutants `a text sort minds case`, `a text filter minds case` and `a text contains filter minds case` (`tools/mutants.py`, slice `gapC`), 2026-11-24.

**Acceptance:** `DatabaseCasesTest.aViewSortsByTypeWithEmptyLastAndFiltersByType`, `aSelectSortsByItsOptionsOrderTextIgnoresCaseAndADateFilterReadsDates_SPEC_R157` and `aDatabaseKeepsOneViewAndATrashedOnesSchemaIsNotEdited` pass; the second sorts text in mixed case and filters it with "is" and "contains" typed in capitals.

**Since:** 2026-12-15 · owner · Evidence brought up to date by the builder 2026-12-15; the Rule unchanged since 2026-11-24 (agreed rewording)

### D-R158 · Databases in pages

**Rule:** Besides the database page, a page can hold a DATABASE block (a database made inside a page, its sub-page, shown in place and moving and trashing with it) and a VIEW block (a view of any database, owned by the block, with its own layout, sort and filter, including this page; removing it never touches its pages). A saved query on properties sits beside the doorway label, and views over items (tasks, events, habits) select by label.

**Evidence:** Decision 16 (`decisions/16-databases.md`, owner 2026-10-05): O6; `tools/dbview_sim.py` and `decisions/16-databases-survey.json`. Growth: 2 block kinds and 3 columns; nothing built changes. Not checked: not built; a data-layer slice is owed before the T5 screens.

**Acceptance:** The cases of `decisions/cases/16-databases.jsonl` pass against the real database.

**Since:** 2026-10-05 · owner · migrated

### D-R159 · Formulas and rollups

**Rule:** A COMPUTED column holds, in a field group of its own taking the later stamp, a formula stored with property ids for keys (typed and shown with names, so a rename never breaks it) or a rollup (a relation of its database, a value property of the related one, an aggregation). Computed values are worked out when rows are read, so a view sorts and filters on them, numbers before dates before text. A rollup reads the live related rows only, and the related rows without their own rollups, so two databases reading each other never loop.

**Evidence:** Tendril's formula engine (lexer, parser, type checker, dependency graph, evaluator) in `com.hazia.factotum.core.formula`, its 73 tests ported; decision 14.

**Acceptance:** `FormulaLexerTest`, `FormulaParserTest`, `FormulaTypeCheckerTest`, `FormulaDependencyGraphTest`, `FormulaEvaluatorTest`, `FormulaKeysTest` and `FormulaColumnsTest` pass.

**Since:** 2026-10-04 · owner · migrated

### D-R160 · A formula is checked when written

**Rule:** A formula is checked with every other formula of its database when it is written, and refused in the cases below, with the message in names. The refusal points at what was typed only where its row says so. It is not checked again when a column it names later changes type or goes to the Trash: the first is read under its new type and the second as blank, until either is put back, and the expression stays as written.

**Values:**

| Refused for | The refusal points at |
|---|---|
| an error in it: its syntax, its types, an unknown name, a relation | where the error is |
| a cycle through itself | the first character of the formula |
| a name two columns share | nothing; the message gives the name |
| an edit that breaks a formula naming it | nothing; the message names that formula |
| a cycle a sync made among other formulas | nothing; the message gives the cycle |

**Evidence:** `checkedFormula` in `DatabaseRepository.kt`. No screen says which formulas read a column before its type changes or it goes to the Trash. Not checked: where a cycle through itself points, and that the last three point at nothing.

**Acceptance:** `FormulaColumnsTest.aFormulaWithAnErrorIsRefusedWithItsMessageInNames` is refused for each error, a cycle through itself and a shared name; `aFormulaReadsARollupAndAnErrorPointsAtWhatThePersonTyped` reads where two errors are; `aFormulaNamingItselfIsACycleInNamesAndAnEditMayNotBreakAFormulaNamingIt` is refused for the formula it breaks, by name; and `aCycleASyncMadeLeavesNothingToCheckAgainstSoANewFormulaIsRefused` for a cycle a sync made. `aFormulaReadsAColumnChangedOrTrashedSinceUnderWhatItIsNow_SPEC_R160` changes and trashes a column a formula names, and puts it back.

**Since:** 2026-12-26 · builder · what a column changed or trashed since reads as, and that no screen names the formulas reading it

### D-R161 · Where formulas differ from Tendril

**Rule:** Formulas follow Tendril's engine except in the cases below, which Factotum changed.

**Values:**

| Case | Factotum |
|---|---|
| a box never ticked | reads unchecked (Tendril read it blank) |
| a formula reading a rollup | allowed |
| a rollup reading a relation, a rollup, or a formula that reads a rollup, itself or through another formula | refused when made |
| a rolled-up formula that came to read a rollup since, by an edit or a sync | reads blank in the rollup, and as usual in its own database |
| a template's copy | keeps its formulas working |

**Acceptance:** `FormulaColumnsTest` covers each row; `aRollupReadsNoRollupAndTwoDatabasesReadingEachOtherDoNotLoop` the last three about rollups.

**Since:** 2026-12-26 · builder · a rollup of a formula that reads a rollup

### D-R162 · Database rows as tasks

**Rule:** A database's rows-as-tasks switch is a field group on its shell, and the task field a column shows (done, date, due date, repeat) is a group on the column, the latest binding winning when a sync leaves two. While the switch is on, every row is a task, `rowtask:<page>`, one per page whatever databases it is a row of, seeded with one fixed app stamp so two devices seeding it make one. The title is one: a rename of the page or the task renames both in one write.

**Evidence:** Decision 14, the owner's answers 15 to 30; `RowTasks.kt` in `com.hazia.factotum.data.page`.

**Acceptance:** `RowTasksTest` passes.

**Since:** 2026-10-04 · owner · migrated

### D-R163 · A row task's life is its page's

**Rule:** Deleting a row's task trashes the row; trashing, restoring or deleting a page for good does the same to its rows' tasks, and a database's Trash takes its rows' tasks. A task edit made after its row was trashed elsewhere brings the row back. A page that stops being a row has its task trashed and that task's live subtasks stand on their own, on its day when they have none; that, and a row trashed from the page side, stops the task's running timer.

**Why:** The task let go of is in no Trash, as its page lives, so a subtask that went with it could not be found again.

**Acceptance:** `RowTasksTest` trashes, restores and purges from each side; `aPageThatStopsBeingARowHasItsTaskTrashed` moves a row out of its database with its timer running, and finds the task trashed and the timer stopped; `aSubtaskStandsOnItsOwnWhenItsPageStopsBeingARow_SPEC_R163` finds its subtasks on their own on both devices, and one under a trashed row still with it; `RowTasksTest.aDatabaseWithVeryManyRowsGoesToTheTrash` trashes one with more rows than SQLite binds in one query (mutant `a database trash reads every running timer in one query`).

**Since:** 2026-12-30 · builder · the subtasks of a task let go of by its page stand on their own

### D-R164 · Row-task clashes

**Rule:** A clash between a trash or restore and a person's schedule edit asks nothing: the person's fields stand, and the later of the two says whether the task is deleted (`Merger.settle`). Two people's edits still ask, with no "keep both". A task whose page is deleted for good goes on each device alone, with no purge of its own, so a page a later edit brings back finds its task again.

**Acceptance:** `RowTasksTest` makes each clash on two devices.

**Since:** 2026-10-04 · owner · migrated

### D-R165 · Bound columns read the task

**Rule:** Bound columns read the task, so formulas, rollups, sorts and filters see it, and they are set through the task. Binding a column gives the tasks its values, and unbinding it (or turning the switch off) leaves the task's values in the cells, all stamped as the app's, so none of it brings back a row trashed elsewhere.

**Acceptance:** `RowTasksTest.bindingOnADeviceThatHadNotSeenATrashDoesNotBringTheRowBack` and `unbindingOrTurningTasksOffOnADeviceThatHadNotSeenATrashDoesNotBringTheRowBack_SPEC_R165` pass.

**Since:** 2026-11-24 · owner · agreed rewording

### D-R166 · Repeating rows and intervals

**Rule:** A repeating row shows its next open occurrence, and ticking resolves it; its date moves the series or the next occurrence, as the screen asks every time. An interval is "every n days, weeks or months" (`n:UNIT`, n from 1), the plain rule `FREQ=…;INTERVAL=n`, so a monthly one begun on the 31st skips the months without one; a richer rule shows read-only and freezes empty. Setting an interval on an undated row starts it today.

**Evidence:** `com.hazia.factotum.core.recurrence.Interval`.

**Acceptance:** `IntervalTest` and `RowTasksTest` pass.

**Not:** Tendril's monthly interval, which drifted to the 28th.

**Since:** 2026-10-04 · owner · migrated

### D-R167 · Rows changed

**Rule:** A local write to a table that says which pages are rows (pages, their labels, the labels themselves, databases) is followed at once by the rows' tasks (R163): the data layer does it, and no screen has to ask. What the after-import rules write is left to the rows' own rule there (R33), which runs after them. A row's own edits seed its task first, so nothing is refused meanwhile.

**Evidence:** `LocalWrites.afterWrite`, set by `Factotum`, calls `RowTaskRepository.settleIfOn`, which does nothing while no database has rows as tasks on. A stop between the write and the tasks is made good by the next such write or the next import.

**Acceptance:** `RowTasksTest.aWriteThatChangesWhichPagesAreRowsIsFollowedByTheirTasks_SPEC_R167` makes, moves, labels and unlabels a page, sets and clears a doorway, and deletes and restores a label and the database. `aRowBroughtBackByALaterEditKeepsItThoughLabelsMergeInTheSameImport_SPEC_R167` holds the order after an import (mutants `a row's task waits for the next sync`, `a deleted label leaves its rows' tasks` and `tasks follow in the middle of an import`, slice `fe_store`).

**Not:** `rowsChanged()`, called by each screen after such a write: no screen called it, and one that forgot would leave a row without its task until the next sync.

**Since:** 2026-12-26 · builder · the data layer matches the tasks itself

### D-R168 · Pictures in pages

**Rule:** An image block's caption is its text, and its picture is a keep-loser group of its own (`block_image`: the blob's name and size), so a picture replaced on two devices keeps the later and puts the earlier in History with a notice. A picture is stored once by the SHA-256 of its bytes as stored (`<sha256>.jpg` or `.png`), so the same picture inserted twice on one device is one file, and a template's copy names the same one; inserted on the phone and again on the PC it can be two, as each encodes it its own way. A picture taken away that loses offers nothing back.

**Evidence:** Decision 14, the owner's answers 24-25 and 31-34; `com.hazia.factotum.core.image`, `com.hazia.factotum.data.image`.

**Acceptance:** `ImagesTest` passes.

**Since:** 2026-12-26 · owner · one picture inserted on the phone and the PC can be two files; before, always one, agreed

### D-R169 · Inserting a picture

**Rule:** On insert, a picture is turned upright as its EXIF says, scaled to at most 2048 px on its longest edge, and re-encoded with no metadata, location included: a JPEG at quality 85, or a PNG when a pixel is transparent; an animation keeps its first frame. Scaling is platform code behind `ImageScaler`, reading the formats in the values below.

**Values:**

| Platform | Reads | Refuses |
|---|---|---|
| desktop | what the JDK's ImageIO reads: JPEG, PNG, GIF, BMP, TIFF, WBMP; its size before its pixels | WebP, HEIC, CMYK JPEGs, over 100 million pixels |
| Android | what `ImageDecoder` reads | what `ImageDecoder` cannot read; there is no limit on pixels |
| both | | a file over 64 MB, before it is scaled |

**Evidence:** Decision 14, answers 24, 33 and 34; `DesktopImageScaler`, `AndroidImageScaler`, `MAX_PICKED_BYTES` (64 MB); `ImagesTest`. A CMYK JPEG is refused because the JDK would store it black. Not checked: on Android, a turned photo with a target size, and HEIF with transparency.

**Acceptance:** `ImagesTest.aPictureIsScaledToAt2048TurnedUprightAndStrippedOfItsMetadata` and `aGifABmpAndAnAnimationAreReadWebpHeicAndCmykRefusedAndAJpegIsWrittenAtQuality85_SPEC_R169`, which also reads a TIFF and a WBMP, pass on the desktop; the device check passes on Android.

**Since:** 2026-12-26 · owner · what Android refuses, and 64 MB as the most on both; before, not said, agreed

### D-R170 · Pictures through the folder

**Rule:** Each device keeps its own copy of a picture (`BlobStore`); the folder only carries them, in `blobs/` beside `devices/`. A picture is published before the logs that name it are exported and fetched after an import (`BlobSync.exchange`), and kept only when its bytes match its name; a damaged copy, here or in the folder, is replaced from a device holding a good one, and Syncthing's conflict copies are removed. Until its bytes arrive a picture reads as waiting, with its size for a placeholder.

**Acceptance:** `ImagesTest` syncs a picture to a peer, damages a copy, and reads a waiting placeholder.

**Since:** 2026-10-04 · owner · migrated

### D-R171 · Collecting pictures

**Rule:** The folder's copy of a picture goes once a device has named it in no live block, open notice or item out of the Trash (R220) for 30 days, so a block or item revived within them keeps its picture. A device's own copy stays while anything there names it, History, deleted blocks and items in the Trash included.

**Evidence:** Decision 14, answers 31 and 32. Known limit: a picture that only History or a deleted block names travels no more once its folder copy is collected, so a device away longer than 30 days restores that version without it until a device holding it names it live again.

**Acceptance:** `ImagesTest` collects the folder copy after 30 days unnamed and keeps the device copy History names; `ItemPictureTest` does the same for an item's picture replaced or in the Trash. `FolderSyncTest.aPassForgetsMoreTrackedPicturesAndFilesThanOneStatementTakes` clears what a pass no longer tracks, pictures and read positions, a chunk at a time under the 999 variables SQLite allows on Android 11 (mutants `pictures forgotten in one statement`, `read positions forgotten in one statement`).

**Since:** 2026-12-02 · owner · agreed rewording

### D-R172 · Canvas tables

**Rule:** `page_canvas` makes a page a canvas (`canvas:<page>`, the board's layout). A `canvas_node` is a text card, a page card or a frame, with its position, size (a card's width only; its height follows its text), text, hue, mind-map parent, fold, layout and stacking key each a field group; a `canvas_edge` is a line with an id of its own, its direction and its label. Neither a page card's page nor a card's parent has a foreign key, so a purge never deletes a card, and a card read under a missing, deleted or cycled parent is a root.

**Evidence:** `CanvasRepository` in `com.hazia.factotum.data.page`.

**Acceptance:** `CanvasCasesTest` (`shared-canvas-nodes`) passes.

**Since:** 2026-10-03 · builder · migrated

### D-R173 · Moving cards

**Rule:** A card moved on two devices takes the later position, and a frame and a card in it moved apart each keep their own later position. A move is written when a card is dropped, carrying its mind-map subtree; frames do not ride along. Frame membership is geometric, worked out by the screen that draws the boxes, so carrying a frame's contents is a bulk move of the cards it holds.

**Evidence:** Owner's answers on the canvas 2026-10-03, confirmed 2026-11-24. `CanvasRepository.kt:108` (`moveNode`) carries only the mind-map subtree; `CanvasRepository.kt:129` (`moveNodes`) is the bulk move. Not checked: no screen works out frame membership yet; `moveNodes` is the bulk move it calls.

**Acceptance:** `CanvasCasesTest.aCardMovedOnTwoDevicesTakesTheLaterPosition` and `aFrameAndACardInItMovedApartEachKeepTheirOwnLaterPosition_SPEC_R173` pass. Dragging a frame on the canvas screen moves the cards inside its box through one `moveNodes` call.

**Since:** 2026-11-24 · owner · agreed rewording

### D-R174 · Deleting a card

**Rule:** Deleting a card deletes, in one stamp, its lines, the frames that follow it and their lines, and lifts its children to its parent. A later edit to it on any device, a line drawn to it, or a child put under it brings it back with all of that, its children moved back under it; so does a restore from the Trash. Delete forever purges the card, the frames deleted with it, and every line touching them, and its lifted children stay.

**Evidence:** Owner's answers on the canvas 2026-10-03; owner, 2026-10-09 (the Trash).

**Acceptance:** `CanvasCasesTest` and `VocabularyTest` delete, revive, restore and purge a card with lines and children.

**Since:** 2026-10-09 · owner · migrated

### D-R175 · Page cards

**Rule:** A page card keeps showing its page: live, marked as in the Trash, as a placeholder when it is deleted for good (in the purge registry), or as not on this device yet. A purge never deletes a card.

**Evidence:** Owner's answers on the canvas 2026-10-03.

**Acceptance:** `CanvasCasesTest` reads a page card in each of the four states.

**Since:** 2026-10-03 · owner · migrated

### D-R176 · Canvas History

**Rule:** History holds a canvas's cards and lines, each group as a record line encodes it, and gives them back by id. A card's text and a line's label are kept when replaced, with a notice.

**Evidence:** Owner's answers on the canvas 2026-10-03. The viewport, the stacking verbs and re-tidying after a sync wait for the screens.

**Acceptance:** `CanvasCasesTest` replaces a card's text on two devices and restores it from History.

**Since:** 2026-10-03 · owner · migrated

### D-R177 · The journal

**Rule:** The journal is one page, `journal:root` ("Journal"), with one page per personal day under it, `journal:<date>`, with an empty title of its own until renamed, for which every screen shows the date; a day is found by its id, whatever its title, and starts empty. Both are made with one fixed app stamp, the lowest there is, so two devices that open a day write the same rows and opening a day never outranks a trash, a move or a rename made elsewhere. A day this device knows was deleted for good is made again with a fresh stamp, and a purge it has not heard of holds against what it writes there meanwhile, as for any page.

**Evidence:** Owner, 2026-10-03; `JournalRepository`. Writing in a day trashed elsewhere brings it back (R145); a day this device has in the Trash is restored from there, by the screen.

**Acceptance:** `JournalLinksTemplatesTest` opens one day on two devices and finds one page, and `TrashTest` lists a deleted day with no title of its own by its date.

**Since:** 2026-12-26 · owner · a journal day's stored title is empty until renamed, and every screen shows its date; before, titled with the date, agreed

### D-R178 · Road Map links

**Rule:** A Road Map link is one undirected `page_relation` row per pair (`relation:<lower>:<higher>`), removed and made again by its deletion. A link made, or made again, counts for both pages in revive, so a link made to a trashed page brings it back; one taken off does not. A link to a page in the Trash shows it marked, and a page deleted forever takes its links with it.

**Evidence:** Owner, 2026-10-03 and 2026-12-26; `RelationRepository.related`, which says of each linked page whether it is live or in the Trash. Not built: the map that marks it.

**Acceptance:** `JournalLinksTemplatesTest` removes and remakes a link, links a trashed page, shows a linked page in the Trash marked, and finds its links gone once it is deleted forever.

**Not:** Add-only relations, as ADR 12 had them: the owner chose removable links on 2026-10-03.

**Since:** 2026-12-26 · owner · answer 31 of `decisions/21-rule-answers.md`, wording the builder's

### D-R179 · Database relations

**Rule:** A database relation is always two-way: two RELATION columns, each naming its database and its pair, made in one write, the reverse named after the source. Their links are `relation_link` rows held under the pair's lower-id column, from its side (`link:<column>:<row>:<target>`), so the two columns read one row and never disagree; a column whose pair was deleted forever on another device keeps its links under its own id, while a pair in the Trash still counts; a link is removed and made again by its deletion, as a Road Map link is. Neither page of a link has a foreign key, so a page deleted for good reads as a placeholder from either side and a trashed one shows marked; a type never changes to or from a relation, and deleting either column deletes both.

**Evidence:** Owner's answers 2026-10-03.

**Acceptance:** `JournalLinksTemplatesTest` and `DatabaseCasesTest` link rows from either side, remove and remake a link, and delete one column.

**Not:** Add-only links, as ADR 12 had them: the owner chose removable links on 2026-10-03.

**Since:** 2026-12-26 · owner · a pair in the Trash still holds the links; before, any deleted pair left them to the other column, agreed

### D-R180 · Blocked-by

**Rule:** A database's blocked-by is a relation within it; a row is blocked while a linked row is live and, where the database's rows are tasks, neither done nor skipped (a repeating one is done only when no occurrence of it is left, R166; the builder's); a trashed blocker does not block. Choosing it is a schema edit for revive.

**Evidence:** Owner, 2026-10-03 and 2026-12-26; `DatabaseRepository.blocked`, `finishedRows`.

**Acceptance:** `JournalLinksTemplatesTest` blocks a row, and unblocks it by trashing the blocker and, where rows are tasks, by ticking or skipping it; unticking it blocks the row again, and a repeating blocker with an occurrence left goes on blocking.

**Since:** 2026-12-26 · owner · answer 32 of `decisions/21-rule-answers.md`, wording the builder's

### D-R181 · Templates

**Rule:** A template carries `is_template` in its page's making. It is kept out of the tree, rows, links, pickers and search, can be no page's parent, and is listed apart (`templates()`); the Trash shows it.

**Evidence:** Owner's answers 2026-10-03.

**Acceptance:** `JournalLinksTemplatesTest.aTemplateIsNotFoundNorAParentAndATrashedOneIsInTheTrash` makes a template and finds it only in `templates()` and the Trash, and `aTemplateIsNoDatabaseRowAndNoBoardOffersIt_SPEC_R181` keeps it out of a database's rows and a board's page picker.

**Since:** 2026-11-24 · owner · agreed rewording

### D-R182 · Copying a template

**Rule:** A copy is made in one write, with new ids throughout, and is independent of its template; it takes the structure below. A relation column's copy relates to the same database with a new matching column there, made only for a page, never for a template, which stays out of every database. A new database row starts empty.

**Values:**

| From | Copied |
|---|---|
| a page | its blocks, their nesting and the references inside them |
| a database | its shell colour, properties, live options and views, their settings; a filter naming source rows is dropped |
| a canvas | its board, with its mind-map links |

**Evidence:** Owner's answers 2026-10-03 (structure only; days and new rows start empty).

**Acceptance:** `JournalLinksTemplatesTest` copies each kind and edits the copy without touching the template.

**Since:** 2026-10-03 · owner · migrated

### O-R233 · The journal day's record

**Rule:** A journal day (R177) shows, folded at its foot, the tasks done and skipped and the habits Logged on that personal day, read from the completion log (R50), the occurrence skips (R71), the resolved one-off tasks dated that day and the Logs, and never written into the page; a one-off keeps no time it was resolved, so an undated one is not listed. The record is not searched, not in the page's History and not copied by a template.

**Why:** The day's page and the day's doing side by side, without a second way to tie items to pages.

**Evidence:** Logseq's and jtxBoard's journals (P13); T3: "a collapsed line at the foot of Journal (tbd)"; owner, 2026-12-05: yes. Known limit: a one-off done on another day than its date shows on its date (review, 2026-12-05); a resolved day on the item would fix it. Not built.

**Acceptance:** `JournalRecordTest` lists a day's done and skipped occurrences, one skipped from an upcoming notice or the runner among them, its resolved one-off tasks dated that day and its Logs by the personal day, leaves out an undated one, and finds the page's blocks, History and search unchanged.

**Not:** A link from an item to a page (review, 2026-12-05): a second tie beside labels (R110) and a second link kind beside R178.

**Since:** 2026-12-05 · owner · yes of 2026-12-05 to P13, wording the builder's, confirmed by the owner 2026-12-05

### O-R234 · Backlinks

**Rule:** A page lists, folded at its foot, the pages linked to it by Road Map links (R178) and the live pages whose live PAGE_MENTION or BLOCK_REFERENCE blocks name it or its blocks, each page once. The list is read when shown and never stored; a page in the Trash, linking or mentioning, is listed marked as R178 marks it, and a template (R181) is never listed.

**Why:** A page should show what points to it.

**Evidence:** Obsidian's backlinks (P12); owner, 2026-12-05: yes. Not built.

**Acceptance:** `BacklinksTest` lists a Road Map link, a mention and a block reference once each, a page with two mentions once, a trashed page marked, and neither a purged page's mention, a deleted block's nor a template's.

**Since:** 2026-12-05 · owner · yes of 2026-12-05 to P12, wording the builder's, confirmed by the owner 2026-12-05

### O-R239 · A canvas saved as JSON Canvas

**Rule:** A canvas (R172) can be saved as a `.canvas` file in the open JSON Canvas format: text cards, page cards as file links, frames as groups and lines as edges, with position, width and colour, each height measured from its text. Mind-map parents, folds, layouts and stacking, which the format lacks, are left out, and the app says so. It is saved only after R236's warning that the file is not encrypted, and comes after v1.

**Why:** A board another app can open.

**Evidence:** Obsidian's JSON Canvas (P11); owner, 2026-12-05: yes, some after v1; which ones is the builder's cut, confirmed by the owner 2026-12-05. Not built.

**Acceptance:** `JsonCanvasTest` saves a canvas with each card kind, a frame and a labelled line, and reads back their kinds, places, widths, colours and edges.

**Since:** 2026-12-05 · owner · yes of 2026-12-05 to P11, wording the builder's, confirmed by the owner 2026-12-05

### O-R241 · Recordings in pages, and a page as a PDF

**Rule:** A block can hold a recording, kept as recorded (AAC in `.m4a`, at most 30 minutes, no metadata) and stored, named by its digest, travelling and collected as a picture is (R168, R170, R171), and a backup carries it beside the pictures (R217). Recording asks for the microphone permission when first used, beside R208's. A page can be saved as a PDF, after R236's warning that the file is not encrypted; both come after v1.

**Why:** A spoken note where typing is hard.

**Evidence:** OpenJot (P22); the review of 2026-12-05 found R168 and R169 picture-only and the new permission; owner, 2026-12-05: yes, some after v1; which ones is the builder's cut, confirmed by the owner 2026-12-05. The format and cap are the builder's; R169's scaling does not apply. Not built: when it is, R168 and R217 gain `.m4a` names.

**Acceptance:** `RecordingBlockTest` stores a recording once by its digest, carries it to a peer and through a backup, and collects it 30 days after its block is gone; on a phone, the first recording asks for the microphone.

**Since:** 2026-12-05 · owner · yes of 2026-12-05 to P22, wording the builder's, confirmed by the owner 2026-12-05

## 16. Checklists and charts

### D-R183 · Checklists

**Rule:** A checklist is a one-off list, such as packing or shopping, while steps done again each day are a routine (R221). Its name, place, label, last reset and deletion are field groups, and so are an item's text, tick, place and deletion; a deletion wins over an edit made apart. A reset, to use a list again, is one stamp, and an item reads ticked only when ticked after it, so a tick made before a reset is cleared whenever it syncs.

**Evidence:** Chronicle's checklists; decision 14; owner, 2026-10-13 (`decisions/19-screens-t3.md`: checklists remain only as one-off lists); `com.hazia.factotum.data.checklist`.

**Acceptance:** `ChecklistChartTest` passes.

**Since:** 2026-12-26 · owner · a checklist is a one-off list, and steps done again each day are a routine (owner, 2026-10-13), agreed

### D-R184 · Deleting a checklist

**Rule:** A list's deletion takes its items with a stamp just above each one's own, so a restore brings back exactly the items the deletion took, on any device, and an item deleted by hand meanwhile stays deleted. An item deleted by hand comes back from the list's Trash.

**Acceptance:** `ChecklistChartTest.aDeleteWinsOverAnEditMadeApartAndARestoreBringsBackItsItems` deletes a list with an item deleted by hand, restores it, and finds that item still deleted. `ChecklistChartTest.anItemDeletedByHandComesBackFromTheTrashAndAListsRestoreTakesBackOnlyWhatItsDeletionTook` does the same with the list deleted on two devices, and brings an item back from the list's Trash. `VocabularyTest` deletes, restores and deletes forever a list with no items.

**Since:** 2026-12-25 · builder · Acceptance: which test does what

### D-R185 · Checklist order and text

**Rule:** Lists and charts have a manual order, a new one first; items are added last. A checklist's name and an item's text are never blank; a chart may have no name.

**Acceptance:** `ChecklistChartTest` adds lists, charts and items and refuses a list with a blank name and an item with a blank text.

**Since:** 2026-12-26 · owner · a chart may have no name; before, no name might be blank, agreed

### D-R186 · Saved charts

**Rule:** A saved chart's type is written once, its name, range and place are field groups, and its sources are rows (`chart_source:<chart>:<kind>:<source>`), so two devices adding one each keep both, and one taken off comes back when added again. Its series run over the personal days up to the one being read, each source's day as below, with Chronicle's moving average, which leaves out a day with no value, and its goal line, both in `:core`. No screen lists or makes one, as Review replaces them (owner, 2026-10-18); the tables stay until it is picked whether Review keeps sets of items the person saves (T3c.1).

**Values:**

| Source | A day's value |
|---|---|
| an activity | its day's total in whole minutes, spans on the day they started and untimed amounts on theirs (R101); none when nothing was logged, never 0 (owner, 2026-10-18) |
| a number tracker | the sum of its readings, or their mean when the person said that they do not add up (weight, temperature); none when it had no reading, never 0 (owner, 2026-10-18) |
| a rating or yes/no tracker | the mean of its readings; none when it had no reading, never 0 |
| a choice tracker | none, as an option is not a number |
| a deleted source | nothing drawn |
| a live recurring goal | a daily line, the goal edited last when there are several; not drawn on Review (owner, 2026-10-28) |

**Evidence:** `com.hazia.factotum.data.chart`, `com.hazia.factotum.core.chart`; decision 19 (T3b.5d, T3c.1). Not built: whether a tracker's readings add up, so every number tracker is averaged.

**Acceptance:** `ChecklistChartTest` and `ChartsTest` pass, with a counted tracker summed, a weight averaged and an empty day left empty.

**Not:** Chronicle cut sessions at midnight.

**Since:** 2026-12-26 · owner · a counted day is its sum, a day with nothing logged is none and never 0, and no screen lists a saved chart (2026-10-18), agreed

### O-R236 · Saving readings and spans as CSV

**Rule:** A tracker's readings or an activity's spans can be saved as a CSV file where the person chooses, after the app says that the file is not encrypted and anyone who can open it can read it. Check-ins, regulation logs and journals are not offered, the sync and backup folders are refused as R215 refuses them, and saving writes nothing back.

**Why:** Readings for a spreadsheet or a doctor; check-ins stay as private as R218 keeps backups.

**Values:**

| Source | Columns |
|---|---|
| a tracker | the reading's local date-time, its value or choice, its unit, its note |
| an activity | the span's start and end in local time, its whole minutes, its comment |
| an activity's untimed amount (R102) | its day, its whole minutes, no start or end |

**Evidence:** Perfice's CSV (P7); owner, 2026-12-05: agreed, with a warning. Not built.

**Acceptance:** `CsvTest` saves a tracker's readings and an activity's spans with the columns above, quotes a note holding a comma or a line break, refuses the sync and backup folders, and offers no check-in.

**Not:** Check-ins in a plain file: R218 encrypts backups to keep them private.

**Since:** 2026-12-05 · owner · ruling of 2026-12-05 on P7, wording the builder's, confirmed by the owner 2026-12-05

### O-R238 · A goal over several sources

**Rule:** A goal can name several trackers or activities, met when all are or when any is, as the goal says, over its window (R103), with its sources as rows as a chart's are (R186), each holding its own target. A source's row goes to the Trash, comes back and is purged with its source, and a goal with no live source reads as in the Trash, worked out when read, so it comes back with any source restored, even when two devices deleted its last two apart, and it is purged in the same write as its last source's row; for such a goal R84 and R104 delete only the deleted source's row. R83's DAY goal stays one tracker's, and this comes after v1.

**Why:** "Walk or swim 30 minutes" is one goal.

**Evidence:** Perfice's goals (P6); Chronicle's goals move as they are (R06, R79) unless a rule says otherwise, which this one does; owner, 2026-12-05: yes, some after v1; which ones is the builder's cut, confirmed by the owner 2026-12-05. Not built: when it is, R18 gains the synced table `goal_source` (`goal_source:<goal>:<kind>:<source>`, with its target), and `goal` gains `match` (ALL or ANY, a group of its own).

**Acceptance:** `MultiGoalTest` meets an ALL goal only when every source is met and an ANY goal when one is, keeps a goal through a source deleted and finds the source's row back on its restore, deletes the goal with the last and brings it back with that source's restore, reads a goal whose last two sources two devices deleted apart as in the Trash, purges the goal with its last source's row, and carries two sources added on two devices apart.

**Since:** 2026-12-06 · owner · yes of 2026-12-05 to P6, wording the builder's, confirmed by the owner 2026-12-05, amended 2026-12-06 after a check and confirmed by the owner 2026-12-06

## 17. Screens

### D-R187 · Screens are settled tier by tier

**Rule:** Screens are settled with the owner tier by tier, from the T0 frame to T6, mocked in HTML beside the source apps, and built only once agreed. M1's screens belong to no tier: they are settled with the owner in `docs/m1-phone-app.md`. Each cluster of screens gets its own wording register, set in its tier.

**Evidence:** Decision 15 (`decisions/15-screens.md`, owner 2026-10-05); the brief `docs/screens-workflow-prompt.md`. M1's screens are built in `:android` (`com.hazia.factotum.ui`), their approvals in `docs/m1-phone-app.md` (owner, 2026-11-30, and the batch of 2026-12-03) and their mockups in `docs/screens/m1/`. The October screens return as the look of the app, in their greys, in place of M1's Material look; they go in the shared `:ui` module (R11), on the phone, and the Windows app does not copy the phone's layout (owner, 2026-12-25). `:ui` does not exist yet. Not checked: the screenshots against the mockups.

Built without a mockup or as a placeholder (read from the code, 2026-12-25):
- the reminder sheet (R250): no mockup, kept for M1 by the owner on 2026-12-12;
- About (R255): no mockup;
- the folder and passphrase settings (`FolderSettings.kt`): a placeholder for the approved layout;
- the alarm notices under every screen's header (`AlarmNotices.kt`): a placeholder for the approved banner;
- the ringing screen (`RingingActivity.kt`): a placeholder for the approved layout;
- the custom colour's sliders (R252): no mockup;
- the question before a routine loses a step (R242, `NewHabitSheet.kt`): no mockup.

**Acceptance:** Every screen built has its approval recorded in `decisions/`, or for M1 in `docs/m1-phone-app.md`, and a mockup under `docs/screens/`, and a screenshot of the running app matches it. The parts Evidence lists as built without a mockup or as a placeholder do not meet this yet.

**Since:** 2026-12-25 · builder · M1's place and the screens built without a mockup named, to be confirmed by the owner; before, 2026-10-05 · owner · migrated

### D-R188 · Dark mode

**Rule:** The theme is System, Light or Dark, each device its own (R120). On the phone only, an OLED switch beside it makes the dark theme's background black, whether dark was chosen or follows the system. Its greys are R192's.

**Evidence:** Decision 15 (owner, 2026-10-05); a switch, not a fourth theme (owner, 2026-12-26). `ui/Theme.kt` draws M1's Material scheme, light or dark as the system is, until R192's greys take its place, with the black background ready as `oledOf`; `ThemeTest` holds its text at 7:1 and its outlines at 3:1. Seen on a OnePlus 6T (Android 11) in both modes. Not built: the theme setting and the OLED switch; M1's Settings screen (R255) shows neither.

**Acceptance:** The settings offer System, Light and Dark on the phone and on Windows, and the OLED switch on the phone only; with it on, the light theme does not change.

**Since:** 2026-12-26 · owner · answer 27 of `decisions/21-rule-answers.md`, wording the builder's

### D-R189 · Settings in two sections

**Rule:** Settings that follow the person are one section, "On every device", and this device's are another, "On this device".

**Evidence:** Decision 15 (owner, 2026-10-05). The sections follow the scopes of R118. Not built: the two headings; M1's Settings (R255) shows its folders, passphrase and backups without them.

**Acceptance:** Every setting the Settings screen shows is under "On every device" when it is PERSONAL (R118) and under "On this device" when it is not. A setting whose feature is not built, or that is set on its own screen, as the energy filter is on Habits (R223), is not shown there.

**Since:** 2026-12-26 · owner · Acceptance asks for the settings the screen shows, not for every key, agreed

### D-R190 · Fixed words

**Rule:** The words below are fixed, and their meanings are not used for anything else.

**Values:**

| Word | Means | Not used for |
|---|---|---|
| "Label" | the one label vocabulary (R109) | Tendril's Select property, which keeps "Tag" |
| "Log" | marking a habit (R80), or recording a tracker's reading (R79) | a check-in |
| "check-in" | a mood and energy record (R129) | a habit |

**Evidence:** ADR 05, ADR 06, ADR 08; decision 15.

**Acceptance:** The screens' wording uses each word only in its meaning.

**Since:** 2026-12-26 · owner · "Log" is the word for recording a tracker's reading too (owner, 2026-10-13), agreed

### D-R191 · Navigation

**Rule:** The phone's bar is Today · Calendar · Hub · Pages · a fifth slot, and Windows shows the same destinations in a rail. The Hub opens a sheet that holds every module's screens on cards, the six behind the Settings glyph apart; the header holds Search, edit and Settings, top right. What each part holds is below; the Hub's groups, its switch's scope and the icons are R209.

**Values:**

| Part | Holds |
|---|---|
| The bar | Today · Calendar · Hub · Pages · the fifth slot, which is "Check-in" by default and can be pinned to any screen in Edit home, on each device apart, as Edit home is |
| The Windows rail | the bar's five down the left, with Settings at its foot |
| The Hub's own symbol | a hexagon with a centre dot, on a card-grey pill with an outline, so it reads as a button; the current tab's pill has none |
| The current tab | its icon filled on a card-grey pill, and its label in the text's own grey at weight 600; the others' labels are in the quieter grey |
| The Hub sheet | the capture line (T1.3 v4, decision 17), then one column of cards, one per group, each listing its screens; every screen shows above the bar. On Windows it is a panel beside the rail, and hides nothing either |
| The Hub's Pinned and recent | the person's choice, off by default: a switch in the Hub's ⋯ |
| A long press on the Hub | goes straight to capture |
| The header, top right | the Search glyph, the edit glyph (a selection, and the screen's own edits, such as Edit home on Today) and the Settings glyph |
| The Settings glyph | Settings (one tap from Today), Labels, Time blocks, Calendars, Trash and About (two taps) |

**Evidence:** Decision 15 (`decisions/15-screens.md`, owner 2026-10-07: the bar and the Hub's symbol); decision 17 (`decisions/17-screens-t1.md`: T1.1 A′, owner 2026-10-07; T1.4 A0, owner 2026-10-08; T1.8 N, owner 2026-10-09); decision 19 T3b.6c (owner 2026-10-27: Pinned and recent off by default). `docs/screens/t0/nav-home.md` scores this bar at 279.5 steps a week with 30 screens within two taps, against 276.0 for the best scored; `tools/screens/nav_score2.py` weighs each screen by R04's cadences (several a day 35, daily 7, weekly 1, when noticed 2). The Windows rail and panel are as drawn in T1.1 A′ and T1.4 A0 (`tools/screens/kit.py`, `tier_t1.py`), which also draw Ctrl+1 to Ctrl+5 on the rail; no ruling names those keys. The phone's header and bar are built as header and bar B (owner, 2026-11-30, `docs/m1-phone-app.md`): `Shell` (`android/src/main/kotlin/com/hazia/factotum/ui/Shell.kt`) draws the 64 dp header with Search, edit and Settings, and the 80 dp bar with the five destinations in this order in equal places, the Hub a 44 dp circle that opens its sheet and captures on a long press; in M1 the sheet holds the capture line, Reminders and Habits (R255), and Calendar, Pages and Check-in say "Coming in a later version." (owner, 2026-11-30); labels capped at 15.6 sp (`barLabelSize`) and the header title at 28.6 sp (`headerTitleSize`, T2); those three are empty screens, and each icon is its initial (R209). The Hub's symbol and the current tab of the values are T1.1 A′'s, back with the October look (owner, 2026-12-25); M1's are built until then: the Hub a filled 44 dp circle in primary, the current tab the secondary-container pill with a 1.5 dp outline. `ShellTest` checks each of these. Not built: Search, Edit home (the edit glyph works on Labels and Trash only) and the Windows rail.

**Acceptance:** On a fresh install the bar reads Today · Calendar · Hub · Pages · Check-in, and Edit home pins the fifth slot to another screen. The Hub opens from the bar with the capture line and every group's screens above the bar, and no Pinned and recent until its switch is on. The Settings glyph's screens are one tap (Settings) or two from Today.

**Not:**
- Routines in the fifth slot: drawn by the 2026-10-06 re-score; the owner made Check-in the default on 2026-10-07.
- An App card on the Hub: its screens moved behind the Settings glyph (2026-10-08).
- P7's module grid as a tab: 59 more steps a week than the bar it was scored against, and 7 screens within two taps (decision 15).
- The Hub on a pill with no outline: it is the current tab's own, so the Hub read as the current tab on every screen (owner, 2026-11-30, `docs/m1-phone-app.md`).

**Since:** 2026-12-26 · owner · the Hub's symbol and the current tab as the October screens draw them; the Rule unchanged since 2026-11-30 (agreed rewording)

### D-R209 · The Hub's groups, its switch and the icons

**Rule:** The Hub's sheet has a card for each purpose of the purpose map that has a screen, in the map's order. Its Pinned and recent switch stays on the device (R120). The icons are one set drawn for Factotum, each as the values say, filled where its screen is the one open.

**Why:** The owner ruled on 2026-10-13 that the purpose map decides the Hub's groups. Android's own icons beside Factotum's looked like two hands: a set drawn once, on Android's familiar shapes, does not.

**Values:**

| What | Value |
|---|---|
| the cards | What's next, Daily basics, Measuring, Looking back, Noticing myself, Writing and knowing |
| Planning the week | no card until it has a screen |
| left out | Catch and find (the Hub itself and capture) and Looking after the app (behind the Settings glyph) |
| how the icons are drawn | a 24 dp grid, lines of 2 with round ends |
| Today | a sun |
| Calendar | a calendar's leaf |
| the Hub | its hexagon (R191) |
| Pages | a sheet of paper, a placeholder until the owner picks one closer to a page of blocks |
| Check-in | a lotus |
| Settings | a gear |
| Noticing myself | a dial |

**Evidence:** `decisions/20-look.md` (owner, 2026-12-26); `docs/screens/purpose-map.md`. The gear and the Hub's hexagon are 89% alike by shape; the owner kept the gear, since the two stand far apart. Four other icons for Pages are drawn in `docs/screens/look/pages-icon.html`, none picked. Not built: M1's bar and header show initials; `tools/screens/icon_set.py`, which holds the set, comes with `:ui` (R11).

**Acceptance:** The Hub's sheet shows a card for each of the six purposes once one of its screens is built, and no empty card. `icon_set.py --check` finds the app's icons as they are drawn.

**Not:**
- Five cards by module, as T1.4 drew: the purpose map took their place (owner, 2026-10-13).
- Seven cards, one of them with no screen to open (owner, 2026-12-26).
- A switch that follows the person: it would turn the list on for the phone and the desktop at once.
- Sliders for Settings: the gear is known, and far from the Hub (owner, 2026-12-26).
- A dial for Check-in: the owner chose the lotus (2026-12-26).

**Since:** 2026-12-26 · owner · picked from the drawn options

### D-R255 · M1's Hub sheet and the screens behind the Settings glyph

**Rule:** M1's Hub sheet is the capture line, then the purpose map's groups M1 has, each a card: What's next › Reminders and Daily basics › Habits (R209). Settings is behind the Settings glyph only; it lists Labels, Trash and About first, then the settings. Screens open over the bar's destination in a stack: the header's back arrow and Back close the top one, a tab on the bar closes them all, and the stack outlives the app being stopped in the background.

**Why:** M1 step 5: the Hub sheet and Settings approved 2026-11-30 and 2026-12-03 (`docs/m1-phone-app.md`).

**Values:**

| Choice | Value | Provisional |
|---|---|---|
| Settings' first rows | "Labels · 3 labels, and what each colour means", "Trash · 2 items, kept until you empty it", "About · Version" | About's line: yes |
| the settings under them | M1's folders, passphrase and backups; the full list of On every device and On this device later in M1 | yes |
| About | the app's name and version; its licences later | yes |

**Evidence:** `docs/screens/m1/hub-m3-light-412.png`, `settings-m3-light-412.png`. Built 2026-12-13: `HubSheet`, `Over`, `SettingsScreen`, `AboutScreen`.

**Acceptance:** `ShellTest` puts Reminders and Habits in their groups' cards, leaves Settings out of the sheet, and goes back with the back arrow. `ScreensTest` saves and restores the stack and gives the back arrow only to the screens behind the Settings glyph. `LabelScreensTest` opens Labels, Trash and About from Settings.

**Since:** 2026-12-13 · builder · M1 step 5, to be confirmed by the owner

### D-R192 · Palette, type, shapes and density

**Rule:** The app is drawn in the October screens' greys, its rows on cards. Its only colours are the person's own: a label's dot (R109) and a picture. The person picks one of two spacings and one of three typefaces, for each device apart (R120).

**Why:** Cards sit 2.4 dE from the page in light, hard to see without an edge, and 4.9 in dark. A tap aimed at a row's middle lands on the row beside it 20.7% of the time at 48 dp, 17.1% at 52 and 14.1% at 56, and 52 shows ten rows on a 360 × 804 dp phone. Space Grotesk is 19% wider than the phone's own typeface and tells I from l worst of the three (0.045), so it is for titles only.

**Values:**

| What | Value |
|---|---|
| light | page `#F4F4F2`, card `#FBFBF9`, raised on a card `#EBEBE7`, text `#1C1C1A`, quieter text and outlines `#4D4D48` |
| dark | page `#121315`, card `#1C1D1F`, raised `#26272A`, text `#E6E5E1`, quieter `#B5B3AD` |
| the OLED option (R188) | page `#000000`, card `#0E0E0F`, raised `#18191A`, text `#DCDBD7`, quieter `#A6A49E` |
| a card's edge | a hairline `#D3D3CE` in light; none in dark or OLED |
| contrast | every text 7:1 or more on every ground it lies on; a mark, a dot or a control's outline 3:1 |
| "Standard" spacing, the default | rows of 52 dp, 12 between cards, 8 above and below a card's rows |
| "Compact" spacing | rows of 48 dp, 4 between cards, 2 above and below a card's rows |
| typefaces | the phone's own, the default; Atkinson Hyperlegible; Space Grotesk, for titles and headings, with the phone's own for the rest |
| sizes, before the system's text size | a title 18 sp, a sentence 20 (the builder's; drawn at 17 to 18), a row 15, a time or a line under a title 13, a heading 12 in capitals |
| corners | cards and the capture line 14 dp, sheets 20; other boxes to type in 12 (the builder's); chips, buttons and the bar's marks round at their ends |
| what is tapped | 48 dp or more across and down, however small it is drawn |

**Evidence:** `decisions/20-look.md` (owner, 2026-12-25 and 2026-12-26), with the measures; the options drawn side by side in `docs/screens/look/look-options.html` and the picks in `look-choice.html`. Not built: M1's screens keep their Material look (R188) until they are rebuilt in `:ui` (R11).

**Acceptance:** `KitTest` reads every text at 7:1 on every ground, every label dot at 3:1 and every control at 48 dp to touch, in light, dark and OLED. A screenshot of each screen matches its drawing in both spacings.

**Not:**
- The phone's wallpaper colours, M1's Material look: the October greys return (owner, 2026-12-25).
- Rows of 56 dp: fewest slips, and nine rows in view where the owner asked for a middle ground.
- Space Grotesk for every word: titles only (owner, 2026-12-26).
- One spacing and typeface for all of a person's devices: each device its own (owner, 2026-12-26).

**Since:** 2026-12-30 · builder · the sentence's size and the corners of the other boxes to type in are the builder's, to be confirmed by the owner; the rest 2026-12-26 · owner · picked from the drawn options

### D-R261 · An item opens as a sheet

**Rule:** A tap on a row that stands for a task, an event, a reminder or a habit opens its page as a bottom sheet over the screen, on every screen that lists it. A field with more to set opens inside the same sheet, with a back arrow, so one sheet at most is open. Closing it loses nothing typed.

**Why:** Opened in place, an item's controls lie among the rows that follow and look like them (owner, 2026-12-25). Of taps aimed at the page's tick, 9.3% landed on Delete and 5.3% on another task; of taps aimed at its Notes, 5.9% landed on another task. In the sheet each is 0%, and a tap aimed at Notes lands on Delete 1.0% of the time.

**Values:**

| Choice | Value | Provisional |
|---|---|---|
| what closes it | its handle, Back, and a tap outside | no |
| Back on a field's own page | goes to the item, as the arrow does | no |
| the order in it | the title with its Done, the fields, then Delete under a line | yes |
| what was typed when it closes | saved, with Undo in the toast (R258, R259) | no |
| the toast while it is open | above the sheet's top edge, covering none of it | yes |
| the screen under it | dimmed, neither tapped nor read by a screen reader | yes |

**Evidence:** `decisions/20-look.md` (owner, 2026-12-25 and 2026-12-26). Not built: M1's Today and Reminders list open an item in place.

**Acceptance:** `KitTest` closes a sheet by its handle, by Back and by a tap outside and not by a tap in it, goes back from a field's page to the item, leaves the rows under it out of what a screen reader finds, and puts the toast above it.

**Not:**
- Opening in place, T2's pick of 2026-10-12 (decision 18): its figures are above.
- A second sheet over the first for a field: the owner chose one, with a back arrow (2026-12-26).

**Since:** 2026-12-26 · owner · asked for by the owner 2026-12-25; what it holds the builder's

## 18. Phasing and validation

Background, not a rule: Equipoise runs llama.cpp on Android only, and only in the foreground, so the on-device LLM on Windows is a risk for the move of R06.

### D-R193 · Build order

**Rule:** The data layer goes first, in the steps below, in order; no screens are built before step 4.

**Values:**

| Step | Builds | Done when |
|---|---|---|
| 1 | the skeleton: the modules of R11 building on Android and Windows, and the corruption guard (R13) | the modules build on both platforms, and the guard's tests cover both drivers |
| 2 | the schema slices of R194 | each slice's ADR cases pass as tests |
| 3 | the sole-owner modules, in the order of R195 | not stated |
| 4 | M1, the phone's first screens, in `:android` (`docs/m1-phone-app.md`) | every screen of M1 has its approval (R187) and its rules' tests pass |
| 5 | `:ui` (R11), with M1's screens moved into it in the October screens' look (owner, 2026-12-25), on the phone only | the phone draws every screen from `:ui` |
| 6 | the screens left, tier by tier as R187 settles each: T2, T3, T4, T5, T6, on the phone only | each tier's screens are approved before they are built, and T5's wait for the data slice of R158 |

**Evidence:** Owner, 2026-10-01. Steps 1 to 3 were built by 2026-10-04. M1 was decided on 2026-11-30. `:ui`, the October look and the phone alone: owner, 2026-12-25. T4 and T5 have no drawings (checked 2026-12-26).

**Acceptance:** No screen code exists before step 4 begins; after step 5 no screen is outside `:ui` except one that only Android can show, such as the ringing alarm; no page or database screen (T5) exists before R158's cases pass; and every slice of step 2 has its cases passing (R194).

**Since:** 2026-12-26 · owner · answer 38 of `decisions/21-rule-answers.md`, wording the builder's

### D-R194 · Schema slices

**Rule:** The schema is built in ADR dependency order: 01, 02, 03, 04, 11, 06, 07, 08, 09, 10, 05, 12. A slice is done when its ADR's behaviour cases (`decisions/cases/<nn>-*.jsonl`) pass as tests against the real implementation.

**Evidence:** Every decision was scored against its owners' behaviour cases, with a control option that failed, and picked by the owner; three audits checked the records (`docs/fresh-eyes-2026-09-30.md`, `docs/fresh-eyes-2026-10-01.md`, `docs/fresh-eyes-2026-10-01b.md`). `tools/mutants.py` checks that a test fails when its code is broken.

**Acceptance:** Every case of `decisions/cases/01-sync.jsonl` to `13-folder.jsonl` has a passing test, read as a later rule changed it: in 06, `tendril-counting-and-undo` by R82 and `tendril-planner-fields` by R85; in 06, `tendril-counting-and-undo` by R82, on a number tracker and not a habit, and `tendril-planner-fields` by R85, as a task can have a length too, though still no time block; in 07, `chronicle-activity-delete-refused` by R104 and `chronicle-activity-and-category-totals` by R117; in 08, `chronicle-applies-to-scope` by R110; in 09, `mnemo-mode-per-device` and `mnemo-backup-restores-prefs` by R53, with `default_alert_kind` (R120) in the mode's place. The cases of `16-databases.jsonl` pass once R158 is built. The passes are counted fresh from the JUnit XML (`tools/test_summary.py`), which does not match a case to its test.

**Since:** 2026-12-26 · owner · Acceptance names files 01 to 13, the three cases later rules changed, and 16 with R158, agreed

### D-R195 · Sole-owner module order

**Rule:** The sole-owner modules are built simplest first: formulas and rollups, then checklists and saved charts, regulation, database rows as tasks, and images.

**Evidence:** Decision 14 (`decisions/14-sole-owner-modules.md`, owner 2026-10-03).

**Acceptance:** none: an order of work, met by 2026-10-04 (history rows of R159, R183, R135, R162, R168).

**Since:** 2026-10-04 · owner · migrated

### D-R196 · Triggers on the Android driver

**Rule:** The app's triggers, installed from a database callback as Chronicle does on Android, install and fire on the Android driver as they do on the desktop one.

**Evidence:** Spike 3: on the desktop it holds (every trigger test runs on the bundled driver). Device half, on the API 32 emulator (SQLite 3.32.2), 2026-11-26: `TriggersOnDeviceTest` opens the app's database as the app does (`openFactotumDatabase(context)`, the framework driver).
- After an open, the database holds exactly the triggers `SchemaTriggers.names` lists (183 on 2026-11-26).
- A trigger dropped by hand is back after the next open.
- A rule trigger and the span-owner trigger refuse their rows.
- A raw write, as an import makes, reaches the outbox and the search index.
- `tools/device/mutants.py` breaks each install in turn, and the named tests fail every time.

Not checked: a phone, and Android 11.

**Acceptance:** `tools/device/run.sh <serial>` passes `TriggersOnDeviceTest` on a device.

**Since:** 2026-12-25 · builder · the trigger count dated

### A-R197 · The search index on the phones

**Rule:** The phones' own SQLite (3.28 on Android 11, the minimum) makes the FTS4 index with `remove_diacritics=2`.

**Evidence:** Spike 1, desktop half (2026-10-03). Device half, on the API 32 emulator, 2026-11-26 (`SearchIndexOnDeviceTest`): its SQLite 3.32.2 makes the index and folds "Café Müller Hồ" for "cafe", "CAFÉ", "MULLER" and "ho". The "ồ" carries two marks, which only `remove_diacritics=2` folds. The index entry follows a rename and leaves with a delete, read from the index itself, since the search also hides deleted rows. Not checked: Android 11's SQLite 3.28 itself, which the owner left for the emulator to stand in for (SQLite added `remove_diacritics=2` in 3.27.0); a phone.

**Not:** FTS5 in place of FTS4: the API 32 emulator's SQLite has no FTS5 ("no such module: fts5").

**Since:** 2026-11-26 · builder · migrated

## 19. Backup

### D-R213 · The app's own backup

**Rule:** The Android backup is not what the app's backup will be based on, the app itself will create JSON backups in a user-selected folder on the device, that will be able to be picked up by apps like Syncthing-fork.

**Evidence:** Owner, 2026-11-28. R123 rules the settings part of a backup; `decisions/09-settings.md` item 3 left a full backup to the shells. Android's own backup is off (R214). What the folder is, when a backup is made, what it carries, whether it is encrypted and how a backup restore meets the data a device holds are R215 to R219, built in the data layer (`com.hazia.factotum.data.backup`) on 2026-11-29. The phone offers it in Settings: the folder, "Back up now" and "Restore from a backup" (R215, R216, R219). Windows offers none yet.

**Acceptance:** A backup made on one device and restored on another, through a folder Syncthing-fork shares, brings back what R217 says it carries.

**Since:** 2026-12-15 · owner · Evidence brought up to date by the builder 2026-12-15; the Rule unchanged since 2026-11-29 (own words)

### D-R215 · The backup folder

**Rule:** The backup folder is one of its own: never the sync folder (R45), inside it or holding it; the app refuses each. On Android it is chosen with the system's folder picker, as the sync folder is; on Windows it is a folder path, chosen in the screens, so the Windows app before them (R205) makes no backup. Either is kept as a DEVICE_STATE value `backup_folder` (R118), so no backup and no other device carries it.

**Why:** In the sync folder the importer would meet backup files beside the devices' logs (R36), and a folder lost or damaged would take the backups with the logs; a backup folder holding the sync folder nests one Syncthing share inside another. The cost: two Syncthing shares to set up, not one.

**Evidence:** Owner, 2026-11-28: the proposed default, as it suits real cases and contradicts no rule; owner, 2026-11-29: the Windows app makes no backup before the screens, rather than take the folder as an argument and bring the DPAPI store early. Built 2026-11-29: `folderClash` (`BackupFolders.kt`) reads a Windows path or a SAF tree URI as its drive or volume, then each name, without case, and `Backups.chooseFolder` refuses each clash and saves `backup_folder` (R120). `BackupTest.aBackupFolderThatIsSitsInOrHoldsTheSyncFolderIsRefused` kills mutants `a folder holding the sync folder is allowed`, `folders compared with their case` and `the folder chosen is not checked` (`tools/mutants.py`, slice `r213`). Not checked: a SAF tree URI on a device; a sync folder chosen later that sits in or holds the backup folder, which nothing refuses.

**Acceptance:** `BackupTest.aBackupFolderThatIsSitsInOrHoldsTheSyncFolderIsRefused` refuses the sync folder, a folder inside it and one holding it, on Windows paths and SAF tree URIs, and saves a folder that is none of them; every later backup on that device uses it.

**Not:** The sync folder for both: its importer would meet the backups among the logs.

**Since:** 2026-11-29 · owner · agreed rewording

### D-R216 · When a backup is made, and how many are kept

**Rule:** The app makes a backup at the first start or sync pass more than 24 hours after its last one, and only when something a backup carries (R217) changed since; a check that found nothing changed holds for an hour in the same backup folder, while the app runs, so a change made in that hour is backed up at the first pass after it. The hour does not hold once none of this device's automatic backups are left in the folder, or once the clock is set back to before that check. A manual export, made whenever the person asks from Settings, is written the same way. Each device keeps its own newest 7 automatic backups and deletes its older ones; it never deletes a manual export or anything another device wrote.

**Why:** A daily backup bounds what a loss costs to a day. Skipping a day with no change keeps 7 backups from being 7 copies of a week the app sat unused, which would push out the older ones. Each check reads the whole database, and the phone makes a pass at every return to the app, so one that found nothing changed holds for an hour. Several devices may share one backup folder through Syncthing, which would carry a deletion of another device's backups to every device. 7 undo a mistake noticed within a week, at 7 times the space.

**Evidence:** Owner, 2026-11-28: the proposed default, with the two changes above (skip when unchanged; each device rotates its own), as it suits real cases and contradicts no rule; the owner's words for R206 name "a previous automatic backup or manual export". Built 2026-11-29 as `Backups.backupIfDue` and `Backups.export`: the day counts from the name of this device's newest automatic backup, and a change is told by a digest of what a backup would carry against the one in that backup's plain header (R218), so a folder emptied by hand gets a backup at once. `BackupTest.nineChangedDaysAndTwoUnchangedOnesLeaveSevenAutomaticBackups` kills mutants `an unchanged day is backed up`, `a backup less than a day old is due`, `eight automatic backups kept`, `a manual export rotated out` and `another device's backups taken as this one's` (slice `r213`). The Android app calls `backupIfDue` in its pass at each start and each return to the foreground (`devicePass`, 2026-11-30), after the sync and whether or not the sync folder was reached; `DevicePassTest.aPassMakesABackupWhenOneIsDueAndNotAgainTheSameDay` kills mutant `the phone's pass makes no backup` (slice `r45`). The Windows app makes no backup before the screens (R215). The manual export is "Back up now" in the phone's Settings. The hour between checks is the owner's choice of 2026-12-09, in the Rule since 2026-12-16; since 2026-12-15 the phone keeps the last check in memory for as long as the app runs (`BackupCheck`, held by `DeviceCore`), as `devicePass` builds the data layer anew at each pass. `DevicePassTest.aPassWithinTheHourOfOneThatFoundNothingChangedDoesNotLookAgain` kills mutant `each pass forgets the last backup check`, and `AndroidDataLayerTest.theLayerKeepsTheLastBackupCheckFromOnePassToTheNext` kills `the phone's layer forgets the last backup check` (slice `r45`). `BackupTest.aFolderEmptiedOrAClockSetBackWithinTheHourIsBackedUpAtOnce` kills `a folder emptied within the hour waits` and `a clock set back holds the last check` (slice `perf`). Not checked: on a phone.

**Acceptance:** `BackupTest.nineChangedDaysAndTwoUnchangedOnesLeaveSevenAutomaticBackups` makes backups on 9 days with a change each day and on 2 days with none: 7 automatic backups remain, none for the unchanged days; one asked for under a day after the last is not made; a manual export and a backup another device wrote into the same folder are kept. `DevicePassTest.aPassWithinTheHourOfOneThatFoundNothingChangedDoesNotLookAgain` makes a change after a pass that found none: a pass within the hour makes no backup, one in another backup folder does, and the first after the hour does. `BackupTest.aFolderEmptiedOrAClockSetBackWithinTheHourIsBackedUpAtOnce` empties the folder, then sets the clock back, each within the hour after such a check, and each next pass makes a backup.

**Not:** A backup after every change: the sync folder over again.

**Since:** 2026-12-19 · owner · agreed rewording

### D-R217 · What a backup carries

**Rule:** A backup is one file of JSON, encrypted as R218 rules, named by its time, the device that made it, and whether it is automatic or a manual export. It holds every row of every synced table with its stamps, the Trash and the purge registry (R27) included, and the settings part R123 rules (the PERSONAL rows and the DEVICE_PREF values), but no DEVICE_STATE (R118), no SECRET, and no local table, History (R149) included. Pictures go as files in `pictures/<device id>/` beside the backups, shared by that device's backups, so each is written once; one that none of them names any more is deleted.

**Why:** The file leaves the device through Syncthing, so secrets stay on the device and are entered again after a backup restore; History is the device's own (R149) and can be large. Pictures inside the JSON would make every file a third larger and copy them whole each day. Each device keeps its own pictures because it encrypts with its own passphrase (R218), so it could neither read another device's pictures nor tell which of them that device's backups still name.

**Evidence:** Owner, 2026-11-28: the proposed default, with pictures no backup names deleted and kept per device, as it suits real cases and contradicts no rule. This rules R118's cell for SECRET in a full backup. Built 2026-11-29 (`Backups.kt`): the name is `factotum-<auto|export>-<device id>-<yyyymmddThhmmssmmmZ>.fbak`, in UTC; the JSON holds `factotum_backup` (its format, 1), `device`, `made`, `kind`, `device_prefs`, `pictures`, and `records`, each a line as the sync folder writes it (R36), from `FolderSync.records`, which a snapshot also writes. `BackupTest.aBackupHoldsEverySyncedRowThePurgesAndTheSettingsPartAndNothingOfTheDevicesOwn` kills mutant `a backup leaves the purges out`, and `BackupTest.picturesAreWrittenOncePerDeviceAndCollectedWhenNoBackupOfItsNamesThem` kills `pictures shared by every device` and `an unnamed picture is kept` (slice `r213`).

**Acceptance:** `BackupTest.aBackupHoldsEverySyncedRowThePurgesAndTheSettingsPartAndNothingOfTheDevicesOwn` finds every synced row with its stamps, the purge registry and the settings part, and no DEVICE_STATE, SECRET or History row; `BackupTest.picturesAreWrittenOncePerDeviceAndCollectedWhenNoBackupOfItsNamesThem` writes a picture two backups of one device name once, deletes it when neither is kept, and never touches another device's pictures in the same folder.

**Not:**
- Secrets in a backup: the file leaves the device through Syncthing.
- History in a backup: R149 keeps it to its device.

**Since:** 2026-11-29 · owner · agreed rewording

### D-R218 · Encrypting a backup

**Rule:** A backup and its pictures are encrypted with a key made from a passphrase the person sets on each device at its first backup, kept as a SECRET (R118), so later backups ask for nothing. When it is set, the app says that a forgotten passphrase loses the backups, and that one passphrase on every device keeps every backup readable on each. A backup restore tries this device's passphrase and asks for one only when it does not open the file.

**Why:** A backup leaves the device through Syncthing to other machines and holds check-ins, journals and crisis contacts, and Android's shared storage can be read by other apps given access to it. The cost: a forgotten passphrase loses the backups, and a file cannot be read or mended by hand.

**Values:**

| Part of a sealed file | Read without the passphrase |
|---|---|
| its format, the key derivation's iterations and salt, the nonce | yes, and a change to any stops it opening |
| a backup's header: its format, a digest of what it carries, and its pictures' names | yes, and a change stops it opening; R216 reads the digest and R217 the names |
| a backup's JSON, and every picture | no |

**Evidence:** Owner, 2026-11-28: the proposed default, with the pictures encrypted too and a restore trying this device's passphrase first, as it suits real cases and contradicts no rule. Built 2026-11-29 (`PassphraseCipher.kt`, builder's choice): AES-256-GCM, its key derived with PBKDF2-HMAC-SHA256 at 600,000 iterations (OWASP's 2023 count), both in `javax.crypto` on every JVM the app runs on (Android since API 26; `minSdk` 30), so no library is added; one salt per run (`Backups` takes a new cipher for each backup, export and restore), so a backup and its pictures share one derivation, and a 12-byte nonce per file; everything before the ciphertext is its additional data. `Backups.setPassphrase` takes the passphrase once and refuses a different one later: a picture is sealed once and named by every later backup, which under a new passphrase would restore without it. `BackupTest.aBackupAndItsPicturesReadAsNeitherJsonNorAPictureWithoutThePassphrase` kills mutant `a picture written in the clear`, `BackupTest.aRestoreTriesThisDevicesPassphraseFirstAndAsksOnlyWhenItFails` kills `a restore asks before trying this device's passphrase`, and `BackupTest.thePassphraseIsSetOnceAndEachRunTakesItsOwnCipher` kills `the passphrase changed after the first backup` (slice `r213`). On the phone, 2026-12-14, "Restore from a backup" asks for a passphrase only after this device's did not open the file, keeps the prompt open after a wrong one, and keeps none it is given (`RestoreFlow`, `AndroidDataLayer.restoreBackup`; tests and mutants under R219, slice `r219`). Known limit: a picture's name is the hash of its bytes, so someone holding a picture can tell that a backup names it. Not checked: changing the passphrase, which no rule covers; the warning's words, which are the owner's (R07) and come with the screens; how long a derivation takes on a phone; the DPAPI store, without which the Windows shell can't keep the passphrase (R205). The phone keeps it through `KeystoreSecretStore` (R121).

**Acceptance:** `BackupTest.aBackupAndItsPicturesReadAsNeitherJsonNorAPictureWithoutThePassphrase` finds neither the JSON body nor a picture readable without the passphrase, and a changed header, like a wrong passphrase, not opening; `BackupTest.aRestoreTriesThisDevicesPassphraseFirstAndAsksOnlyWhenItFails` restores on a device holding the same passphrase with nothing asked, and on one holding another only once it is given; `BackupTest.thePassphraseIsSetOnceAndEachRunTakesItsOwnCipher` refuses a second passphrase and gives each run a cipher of its own.

**Not:** A plain JSON file: anyone who can read the folder reads the person's journals.

**Since:** 2026-12-15 · owner · Evidence brought up to date by the builder 2026-12-15; the Rule unchanged since 2026-11-29 (agreed rewording)

### D-R219 · Restoring a backup

**Rule:** A backup restore merges the backup's rows by their stamps into what the device holds, as an import from the sync folder does, on an empty database and on one in use alike. So an old backup never outranks a newer edit here or on a peer, as R123 rules for settings, and a row the device holds a later purge of stays purged (R27), and a backup this device made is read as its own folder files are (R34), so its own past asks nothing and moves no base. The merged rows then sync to the other devices as an import's do, and rows of a table this version does not have are left out, which the app says.

**Why:** A merge never loses a newer edit, and a device's own backup asks the person nothing; another device's may ask about a schedule both changed, as an import does (R23). Replacing everything would bring back the backup's day exactly, but undo newer edits, which a peer would then bring back at the next sync.

**Evidence:** Owner, 2026-11-28. `Backups.restore` over `FolderSync.restore`; on the phone, `RestoreFlow` and `AndroidDataLayer.restoreBackup`, from "Restore from a backup" in Settings; `BackupTest`, `FolderSettingsTest`, `DocumentPathTest`, `AndroidDataLayerTest`. Checked on a OnePlus 9 Pro (Android 14), 2026-12-15 (`docs/m1-phone-app.md`). Not checked: a device whose storage is really full; a file provider whose ids are not paths. The app's words are provisional (R07).

**Acceptance:** `BackupTest.anOldBackupKeepsNewerEditsAndLaterPurgesAndFillsAnEmptyDatabase` restores an old backup over newer edits and keeps them, keeps a row purged after the backup purged, and fills an empty database with every row and picture of the backup; `BackupTest.aRestoreLeavesOutUnknownTablesAndSettingsAndNeverTurnsAppLockOn` counts the lines of a table this version lacks, writes no unknown setting, and leaves app lock off; `BackupTest.aDamagedOrOtherFormatOrPathNamingFileIsNoBackup` merges nothing from a damaged file, another format, a body with no records or a maker that is a path; `BackupTest.aDevicesOwnBackupRestoredOverItsLaterEditsAsksNothing` restores a device's own backup over its later schedule edit and asks nothing. `FolderSettingsTest` refuses unread a file picked outside the backup folder, runs a sync pass once a restore has merged or stopped part way, starts nothing on a second tap, and keeps the prompt open after a wrong passphrase.

**Not:** Replacing everything with the backup: it undoes newer edits.

**Since:** 2026-12-26 · owner · only a device's own backup asks nothing; another device's may ask about a schedule, agreed

### O-R235 · When automatic backups stop

**Rule:** When an automatic backup is due (R216) on a device whose own earlier backups are in its backup folder (R215) and its passphrase (R218) reads as no secret, the app writes none and says so at each start, until the passphrase is entered again or a new one is set. Either makes the backup that was due; a new one, after the app says that this device's earlier backups then open only with the old passphrase, writes its pictures again under the new one beside the old files, which stay until no backup names them (R217), so an earlier backup keeps its pictures.

**Why:** A passphrase lost while the device keeps its folder (a cleared Keystore or DPAPI store) would otherwise stop backups without a word. A reinstall loses the folder too (R215) and asks for both at the first backup, as a new device does.

**Evidence:** Payanam's backup warnings (P21); the review of 2026-12-05 narrowed it; owner, 2026-12-05: yes. R218 refuses a second passphrase so that a picture is never sealed under one its backup lacks; that refusal stands while this device can read its passphrase, and this rule applies only when it cannot, keeping each backup's pictures under its own. So R217's "written once" holds per passphrase: a picture is written once under each passphrase a kept backup uses. Built 2026-12-08 in the data layer: `backupIfDue` and `export` say `PassphraseLost` when the passphrase reads as no secret and this device's own backups are in the folder, and `NoPassphrase` on a device that never made one; a picture's file in `pictures/<device id>/` is `<key id>-<blob name>`, the key id (`BackupCipher.keyId`) 8 bytes of a key derived from the passphrase under a salt naming the device (so no list of guesses worked out once checks every device's), which a backup's plain header carries, so the two copies never share a name; a backup written before key ids has none in its header, and its pictures keep their blob names, read and kept as before. `BackupTest.aLostPassphraseStopsBackupsAndSaysSoUntilItIsEnteredAgain` kills mutant `a lost passphrase reads as never set`, `BackupTest.aNewPassphraseInPlaceOfALostOneKeepsEachBackupsPictures` kills `a new passphrase's pictures take the old one's files`, and `BackupTest.aBackupFromBeforeKeyIdsKeepsItsPictures` kills `an older backup's pictures looked for under a key` and `an older backup's pictures collected`, and `BackupTest.aKeyIdIsTheSameAtEachRunAndDiffersByPassphraseAndDevice` kills `a key id's salt shared by every device` (slice `r213`). The Android settings screen says it (`FolderSettings.kt`), and before a new passphrase asks for the old one and warns that earlier backups then open only with it, in the owner's words of 2026-12-08 (R07). Since 2026-12-26 a passphrase entered in place of a lost one is checked against this device's last backup and refused when it does not open it, so a slip is not taken for a new one, which has a button of its own; `BackupTest.aSlipInTheLostPassphraseIsRefusedAndNotTakenAsANewOne_SPEC_R235` kills mutants `a slip in the lost passphrase becomes the new one` and `a backup that cannot be read lets any passphrase in` (slice `fe_store`). Owner, 2026-12-08: saying it at each start outside the settings screen waits for the screens. Not checked: that; on a phone.

**Acceptance:** `BackupTest` makes no backup and reports it at each start when a device's passphrase is gone after an earlier backup, says nothing on a device that never made one, makes the due backup once the passphrase is entered, and, with a new passphrase set instead, makes it and restores the new backup with the new passphrase and an earlier one with the old, each with its pictures.

**Since:** 2026-12-06 · owner · yes of 2026-12-05 to P21, wording the builder's, confirmed by the owner 2026-12-05, amended 2026-12-06 after a check and confirmed by the owner 2026-12-06

## Acceptance list

- R01 · Source behaviour survives: Every case R194 asks for passes as a test against the real implementation.
- R02 · One home per concept: The data model (R18) holds one table family per concept, and no second table stores items, rules, labels, search text or sync state.
- R03 · Source defects fixed: The ADR cases that encode a fix pass as tests (R194).
- R04 · Jobs and how often: The navigation scoring (`tools/screens/nav_score2.py`, decision 15) weighs each screen by the cadences of this table, and no screen puts a weekly job above a daily one.
- R05 · Platforms: `./gradlew --offline :android:assembleDebug :windows:assemble` passes from the repository root.
- R06 · Every sole-owner module moves across: Each module in the table has its rules built and their tests passing; the features in the third sentence each have a screen or entry point once their tier is settled.
- R08 · App id and packages: `applicationId` is `com.hazia.factotum` with no suffix, and every Kotlin package starts with `com.hazia.factotum`.
- R09 · Personal use, one signing key: The installed APK's signing certificate has SHA-256 starting `20:FB:3E:76`, and every build type uses `signingConfigs.debug`.
- R11 · Modules split by layer: `:core` has no Room dependency, `:data` depends only on `:core`, and `./gradlew --offline :android:assembleDebug :windows:assemble` passes.
- R12 · One write path: Every DAO in `:data` is `internal`, and the two-device tests through the composition root (R33) pass.
- R13 · Corruption guard: `KeepFileOnCorruptionDriverTest` and `BundledDriverCorruptionTest` cover the two drivers, with a control showing that the stock Android driver deletes a corrupt file; `DatabaseRecoveryTest` checks the order of build, probe and set-aside. `FactotumApplicationTest.aDamagedDatabaseStartedAgainIsSaidUntilClosed_SPEC_R13` and `aDatabaseThatDoesNotOpenIsSaidAndTriedAgain_SPEC_R13` read the two messages.
- R14 · Committed schema files: `tools/schema_check.py` passes, and `tools/schema_check_test.py`, which CI runs before it, finds in a small repository a file rewritten uncommitted, one of `main`'s rewritten and committed, and a new version's rewritten or taken away after the commit that added it.
- R15 · Upgrades drop the app's triggers first: A test upgrades a version 9 file holding the triggers and its child rows (`OldSchema.kt`).
- R17 · Licensing: The `:llm` build links only `llama` and `ggml` on both platforms, and the About screen shows llama.cpp's MIT notice.
- R204 · Where each device keeps its files: `DEVICE_ID_FILE` is `device-id`, and `AndroidBackupRulesTest` finds that name excluded from every Android backup; the Windows app gives `DeviceFiles.inFolder` the folder `%LOCALAPPDATA%\Factotum`; `AndroidDataLayerTest.theDatabaseTheDeviceIdAndThePicturesSitWhereR204AndR212PlaceThem` and `theDeviceIdIsMadeAtTheFirstStartAndKeptAtEveryLaterOne` pass.
- R205 · The Windows app before the screens: `SyncPassTest` passes: `aPassWithNoFolderOnlyOpensTheDatabaseAndMakesTheDeviceId`, `aFolderGivenOnceIsSavedAndEveryLaterPassSyncsWithIt`, `aRelativeFolderIsSavedAsAWholePath`, `aFolderThatDoesNotExistIsRefusedNeitherMadeNorSaved`, `aSecondPassWhileOneRunsIsRefused`, `aLockFileAnotherProgramHoldsRefusesThePass`, `aClonedIdFoundByTheImportIsRenewedAndEverythingPublishedUnderTheNewOne`, `aDebtLeftByAStoppedPassIsPaidByTheNext`, `aDebtIsPaidBeforeTheImportSoTheClonesWritingArrivesInTheSamePass`, `aRecoveredDatabaseGetsItsRowsBackAtTheFirstPassThatKnowsTheFolder` and `theShellsSecretStoreHoldsNoneAndRefusesToSaveOne`. `MainTest` (`:windows:test`, run in CI) checks every printed line and exit code above.
- R212 · Where Android keeps pictures: The Android data layer gives its `BlobStore` the folder `pictures` in `Context.filesDir`.
- R214 · Android's own backup is off: `AndroidBackupRulesTest` finds `allowBackup="false"` in the manifest, and in each of the three rule sets every domain excluded, no include, and the device-id file named (R32).
- R18 · Synced tables: `FactotumDatabase.kt:235` checks at open that every synced table has its `RowTable`, and `FolderSyncTest.everySyncedTableIsQueuedForExportAndRoundTrips` makes a row in every synced table, finds each table in the outbox, and reads the same rows on a peer after sync. Two devices that make one row apart hold one: a setting in `SettingsCasesTest.aPersonalSettingChangedOnTwoDevicesKeepsTheLaterAndTheDefaultClearsIt`, the time blocks in `PlannerCasesTest.twoDevicesSeedTheSameBlocksAndAnEditOnOneReachesTheOther`, and a journal day in `JournalLinksTemplatesTest.twoDevicesOpeningOneDayMakeOneDayUnderOneJournal`.
- R19 · Local stores, never synced: No export trigger names a store in this table: `FolderSyncTest.everySyncedTableIsQueuedForExportAndRoundTrips` finds the synced tables in the outbox and no other (R18), and `SettingsCasesTest.aDevicePreferenceNeverReachesTheFolder` finds no DEVICE_PREF value in the folder.
- R20 · Folder sync for one person: `FolderSyncTest` syncs two devices through a shared folder and nothing else.
- R21 · Identity and stamps: The 10 cases of `decisions/cases/01-sync.jsonl` pass as tests on both targets (`SyncCasesTest`): 8 hold, two of them cases that call for a question, and 2 ask a person where the case calls for none, as hybrid+ scored (R23).
- R22 · Group values: `RecordCodecTest.aLineThatIsNotARecordIsRefused` refuses a value of another type, `ClockAndIdTest.aGroupRefusesADoubleThatNeverEqualsItself` a NaN, and `RecordCodecTest.aLineCarryingANaNOrAnInfiniteDoubleIsRefused` a line carrying NaN or an infinite Double.
- R23 · When a person is asked: Four of the ten cases of `decisions/cases/01-sync.jsonl` ask (`chronicle-tie-converges`, `shared-converges`, `mnemo-same-time-shown`, `mnemo-delete-vs-edit-shown`), and the other six merge without a question (`SyncCasesTest`); `FolderSyncTest.aDevicesOwnChangePassedBackAsksNothing_SPEC_R23` changes or deletes an item twice on one device.
- R24 · Answers settle the clash everywhere: `ResolutionTest` checks each answer, `ResolutionTest.takingTheOlderVersionWinsOnAThirdDeviceToo` an older version taken reaching a third device, `FolderSyncTest.anAnswerSettlesTheQuestionOnBothDevices` an answer settling the question on both devices, and `FolderSyncTest.keepingBothTimesOfATaskKeepsBothRinging_SPEC_R24` a reminder at both times kept.
- R260 · A clash on Today: `ClashesTest` reads each device's own version first, gives each answer on two devices and finds both agreed and no question left, changes nothing for an answer to a version that has been replaced or a question settled, words a deletion and a skip and offers no "Keep both" with either, asks nothing when both sides deleted the item or skipped the occurrence, or when it was set by hand to the other's version, reads a skip against a move as "Skipped" with no "Keep both" and gives either answer on both devices, holds back a clash on an occurrence while its item is in the Trash and asks once it is restored, names the occurrence of a clash on one (R73) and the first day of a pattern's, asks once about a side that moved it twice, asks about a third device's version after the first two, reads the later first on a device that made neither, tells apart versions the sentence reads alike, and lets no difference in the sentences hide another; over 24 weeks of random edits on two and three devices, each card's words are what its answer leaves. `ClashCardTest` opens and folds the card under the capture line with each version under its own name, sends each answer for the versions shown, offers "Keep both" only where it can be answered, and keeps the card open on the new versions when an answer did not hold.
- R25 · The clock never goes back: `ClockAndIdTest` sets the wall clock back and gets a newer stamp. `AndroidDataLayerTest.aChangeAfterAPassThatStoppedIsStampedAfterWhatItMerged_SPEC_R25` stops a pass after its import and stamps the next change after the peer's (mutant `a stopped pass keeps the old clock`, slice `fe_store`).
- R26 · Old versions do not move the base: `ResolutionTest.aReplayedOldVersionIsNotAskedAbout`, `aPendingQuestionIsNotReplacedByAnOlderReplay` and `anImportThatBringsNothingNewDoesNotHideALaterClash` replay in memory; `FolderSyncTest.anOldVersionReadAgainFromTheFolderMovesNoBaseAndNoQuestion` replays an older version of the other side through the folder: the base and the pending question stay as they were, and the other side's next change is still asked.
- R27 · A permanent purge registry: The purge case of `decisions/cases/01-sync.jsonl` passes (`SyncCasesTest.tendrilPurgeHolds`), `FolderSyncTest.anImportTouchingOnePurgedIdReadsOneRegistryRow` reads one registry row for an import touching one of 30 purged ids, `FolderSyncTest.aPurgeAlreadyHeldOrAnEarlierOneChangesNothingAndALaterOneRaisesIt` imports a purge already held and an earlier one with nothing changed, and a later one that raises the entry, `FolderSyncTest.aRowDeletedForeverAgainAfterAnEditBroughtItBackStaysGoneEverywhere` deletes a row forever on one device, edits it on a second that had not seen that, deletes it forever again on a third that saw both, and finds it gone on all four devices once a fourth hears from the third and only later from the first two (an end-to-end check, which R28's re-read also holds), and `FolderSyncTest.twoDeletesForeverInOneFileKeepTheLater` reads both purges and the edit between them from one file with the row staying gone.
- R28 · A purge undone by a later edit: After a purge is undone by a peer's later edit, both devices hold the same rows under the revived one (`PageCasesTest.aPurgeUndoneByALaterEditBringsBackWhatThePurgeTookOnThisDevice`). The device's own files are still read again by a data layer built anew after the restore that took the purge back (`BackupTest.aRestoreTakingBackAPurgeIsFollowedByAReadOfOwnFilesInADataLayerBuiltAnew_SPEC_R28`), after a kill before the read (`AndroidDataLayerTest.aRestoreTakingBackAPurgeKilledBeforeItsPassReadsOwnFilesAgainAtTheNextStart_SPEC_R28`) and after one during it (`BackupTest.aReadAgainOwedByARestoreOutlivesAKillDuringIt_SPEC_R28`, `PageCasesTest.aReadAgainCutShortByAKillIsDoneAtTheNextStart_SPEC_R28`).
- R29 · One deletion vocabulary: `VocabularyTest` walks every kind through Delete, its Trash, Restore, Delete again and Delete forever; a kind missing one does not compile or fails.
- R30 · What Delete and Restore take: `VocabularyTest.everyDeletableKindGoesToTheTrashComesBackAndIsDeletedForever` takes each kind to the Trash, back, and out for good. What the deletion took comes back, and what was deleted by hand before does not, in `ItemCasesTest.aRestoredTaskBringsBackTheSubtasksItsDeletionTookAndNotOneDeletedBefore`, `FolderSyncTest.aSecondLevelMadeApartGoesWithTheTopTask_SPEC_R51` (at every level), `HabitCasesTest.aRestoredTrackerBringsBackTheHabitsAndGoalsItsDeletionTook`, `PageCasesTest.trashTakesSubPagesAndRestoreBringsBackOnlyThoseTrashedTogether` and `ChecklistChartTest.anItemDeletedByHandComesBackFromTheTrashAndAListsRestoreTakesBackOnlyWhatItsDeletionTook`. What it took comes back in `ReminderCasesTest.aRestoredStandaloneReminderFiresAgainWithTheReminderItsDeletionTook`, `TimeCasesTest.chronicleActivityDelete_anActivityGoesToTheTrashWithItsTimeAndIsDeletedForeverOnlyFromThere`, `CanvasCasesTest.aRestoredCardBringsBackItsLinesAndChildrenAndOneDeletedForeverIsGone`, `JournalLinksTemplatesTest.aRelationNeverChangesTypeAndGoesWithItsPair`, `DatabaseCasesTest.trashingADatabaseTakesItsRowsAndDeletingItForeverTakesEverything`, `RowTasksTest.deletingTheTaskTrashesTheRowAndTheRowCarriesItsTask` and `LabelCasesTest.aRestoredLabelIsBackOnWhatItsDeletionTookItOffAndOneDeletedForeverReadsAsNone`.
- R31 · Delete forever: `VocabularyTest` checks that Delete forever of a live row of each kind is refused.
- R253 · The Trash: `TrashTest` lists every kind by group and the latest first, a journal day with no name by its date, a task, a page and a chart with none as "Untitled" (`whatHasNoNameIsListedAsUntitled_SPEC_R253`), empties only what was shown and by the deletion shown, a lone habit too, passes over a habit gone with its tracker, restores a habit's tracker with it, and keeps a label whose name was taken. `TrashScreenTest` says the day each row went, groups the rows, empties on a hold but not a tap and only what was shown, selects on a long press, restores the selection, names a label kept back, deletes forever on a hold, and drops the actions to a second line at 320 dp.
- R32 · The device id: `SyncStorageTest.anUnreadableDeviceIdIsSetAsideAndReplaced` sets an unreadable id file aside and makes a new id; `AndroidBackupRulesTest` finds the file excluded from Auto Backup, cloud backup and device transfer.
- R33 · The composition root: Every two-device test runs through `Factotum` (`World.Device` delegates to it).
- R34 · Recovery re-reads its own files: `SettingsCasesTest.aDeviceWhoseDatabaseWasRecoveredGetsItsSettingsBackFromItsOwnFiles` recovers a device alone and finds its PERSONAL settings again, and `aRecoveredDeviceGetsItsRowsBackFromItsOwnFilesAndItsDeviceSettingsStartAtTheirDefaults` finds its rows again and its DEVICE settings at their defaults. `SyncPassTest.aRecoveredDatabaseGetsItsRowsBackAtTheFirstPassThatKnowsTheFolder` finds them at a later run, and `aFirstImportStoppedPartWayReadsItsOwnFilesAgain` after a first import stopped part way. `ResolutionTest.aDevicesOwnChangeReadBackDoesNotHideALaterClash` still asks about a peer's later change after the device reads its own back, and `aDevicesTwoOwnChangesReadBackAskNothing` asks nothing about the device's own two edits.
- R35 · Device logs in the folder: The 4 cases of `decisions/cases/13-folder.jsonl` pass through the real importer and exporter under a Syncthing double (`FolderSyncTest`), and so do `aFolderEmptiedByHandGoesOnPastTheNamesItWrote` and `aFolderEmptiedInPartDoesNotLowerTheNamesItGoesOnFrom`.
- R36 · Folder requirements: `ExportTimingTest.aBurstOfWritesExportsOnceThirtySecondsAfterTheLast` (debounce), `DirectorySyncFolderTest.aReplaceLandsWholeAndLeavesNoTemporaryFile` (atomic replace), `RecordCodecTest.aRecordIsOneCompactLine` (compact JSON) and `FolderSyncTest.aReminderFiringLeavesTheOutboxEmpty` (a firing writes nothing) pass. In each shell, every export after a local write starts through `exportAfterQuiet` (R38); the only other production calls to the export close a sync pass: the phone's (R45) and Windows' (R205). The Android manifest's `dataExtractionRules` and `fullBackupContent` both exclude the device-id file (R32).
- R37 · Conflict copies: `FolderSyncTest.aClonedDeviceIdsClashIsMergedAndTheCopyRemoved` merges and deletes a conflict copy. `FolderSyncTest.aClonedIdIsOwedANewOneUntilTheDeviceRunsUnderAnother`: after one in its own folder the device owes a new id across imports; built again under a new id it owes none, its folder starts with a snapshot, and the clone and a third device hold every row with no further clash. `FolderSyncTest.aClonedIdIsOwedBeforeItsConflictCopyIsDeleted`: an import stopped at the copy's delete leaves the debt held. `SyncStorageTest.anOwedIdOutlivesAReopen` and `SyncStorageTest.aRenewedDeviceIdReplacesTheOldOneForGood` cover the debt and the id file. Each shell asks `newIdOwed` at start and after each import and, while owed, renews and builds again.
- R38 · A local outbox decides what to export: A write through any repository, and an import that changes a row, each leave the row queued for export.
- R39 · Imports in chunks: `FolderSyncTest.aBigFileIsMergedInChunksEachWithItsReadPosition` stops the import of a file of 2,500 lines after its first 2,000, finds the read position there, and resumes to the end.
- R40 · Read positions: `FolderSyncTest.aPeerFileIsReadOnlyWhenItHasGrown`, `aLineStillBeingWrittenWaitsForItsNewline`, `aFileThatShrankIsReadAgainFromTheStart` and `aFileRewrittenUnderANameReadPartWayIsReadFromItsStart` pass.
- R41 · Lines this version cannot read: `FolderSyncTest` skips an unreadable line, applies it after the table set changes, applies a group an older version dropped after the schema changes (`aGroupAnOlderVersionReadPastIsAppliedAfterTheUpgrade`, mutant `a new schema reads no file again`), fills in the fields one dropped from a Log and a completion (`fieldsAnOlderVersionDroppedAreBackAfterTheUpgrade_SPEC_R41`), and drops a line that breaks its table's rules.
- R42 · A row whose parent has not arrived waits: `FolderSyncTest.aSubtaskThatArrivesBeforeItsParentWaitsForIt` and `aCompletionThatArrivesBeforeItsItemWaitsAndIsDroppedOnceTheItemIsPurged`: a line waits, applies once its parent arrives, and is dropped once the parent is purged. `aReminderWaitsWhileItsHabitWaitsForTheTracker` and `aChainOfPagesWhoseTopHasNotArrivedWaitsWhole` keep a line whose parent waits too, and `aRefusedLineCostsNoPageListedBeforeItsParent` drops only the line its table refuses (`tools/mutants.py`, slice `fe_store`).
- R43 · A deleted row takes its merge state: Purging a row with a pending question leaves no base or question behind.
- R44 · Tables reach the importer through RowTable: Every synced table of R18 has its `RowTable`, and a snapshot of a large table is written with bounded memory.
- R45 · Folder implementations: `DirectorySyncFolderTest`, `SafSyncFolderTest`, `DevicePassTest`, `ImagesTest.aPassClearsTheCopySetAsideForAPictureInItsPlace_SPEC_R45`, `SyncPassTest.aLogAPhoneHasSetAsideIsReadOnceItsSwapIsFinished_SPEC_R45` and `FactotumApplicationTest.startedBeforeTheFirstUnlockEachReturnToTheAppStillSyncs_SPEC_R45` pass; on the phone, a folder chosen with the system folder picker carries a change to the PC at the next pass.
- R46 · One item table: The 9 cases of `decisions/cases/02-task.jsonl` pass as tests against the real database: eight in `ItemCasesTest`, and `tendril-reminder-fk` in `ReminderCasesTest`.
- R47 · Names in code: No class, table or column in `core/` or `data/` that stands for a row of `item` or a tracker reading has Entry in its name; `MaskingEntry`, `HabitEntry` and `OutlineEntry` name other things.
- R48 · Item field groups: `FolderSyncTest.anAnswerSettlesTheQuestionOnBothDevices` asks for a schedule clash, and `theDetailsAndStatusGroupsChangedOnTwoDevicesMergeWithNoQuestion` merges the details, status and notes groups changed on two devices with no question, the later write standing.
- R49 · Kind rules are triggers: `ItemCasesTest.sharedEventHasNoTaskState_theDatabaseRefusesIt` and `theKindRulesHoldAfterAReopen` (updates), `PlannerCasesTest.plannedAndBlockRulesHold` (inserts), `HabitCasesTest.aTaskWithoutAStatusIsRefused`, `ReminderCasesTest.aStandaloneReminderNeedsATime` and `TimeCasesTest.activitiesKeepTheirOrderAndTheirColumnsStayTheirs` pass.
- R50 · The completion log: `FolderSyncTest.oneOccurrenceResolvedOnTwoDevicesReadsOneResultTheLater` resolves one occurrence on two devices, keeps two log rows and reads one result, the later. `TodayTest` ticks a daily task at 08:00, sets it to 20:00, finds it done today and puts it back, and does the same for one skipped and one moved; with two times a day it keeps only the time that stayed, and leaves that one open when the one done is taken away. `ReminderCasesTest` finds no firing before 20:00 the next day, and none that night for one done at 08:00 and set to 01:00 with the day starting at 04:00; `HabitCasesTest` finds the same after a Log.
- R51 · Subtasks go with their parent: `ItemCasesTest.tendrilSubtaskCascade_aDeletedParentTakesItsSubtasks`, `ItemCasesTest.aRestoredTaskBringsBackTheSubtasksItsDeletionTookAndNotOneDeletedBefore` and `ItemCasesTest.tendrilSubtaskCascade_aPurgedParentTakesItsSubtasksAndCompletions` delete, restore and purge a parent with subtasks. `ItemCasesTest` also refuses a subtask under a subtask and a task with subtasks under another, and `FolderSyncTest` deletes a second level that two devices made apart, shows on their own two tasks put under each other and one put under a task ticked Done apart, finds the two with Search, and finds no firing for a task put under one deleted apart until that one is restored. `RowTasksTest.aRowDeletedForGoodLeavesATaskThatStandsOnItsOwn_SPEC_R51` deletes a row forever.
- R263 · A bundle of tasks: `BundleTest` gathers three tasks under a new one, finds one row on Today and a count of 1 (R229), keeps a gathered task's reminder firing, refuses a repeating task and one with subtasks, takes everything back with Undo, takes one task out onto its own day, and marks the open ones done with the bundle and back.
- R52 · The capacity query: `ItemCasesTest.equipoiseCapacityQuery_oneSlotGetsTheRankOneTask` reads a day's tasks by rank, and `ItemCasesTest.equipoiseCapacityIgnoresEvents_theQueryNeverScansTheTable` finds `item_kind_date` and no table scan in the query plan.
- R227 · Someday and Waiting for: `TaskHoldTest` puts a dated task with a reminder on Someday and finds it off Today with its reminder quiet, then back with both when the hold is cleared; shows a Waiting for task on its date and, once missed, in the earlier days' zone marked waiting; lists the Inbox as the open top-level tasks with no day, label or hold, one with a deadline until its day; sends a captured line with no day, time, repeat or label there, and one with a label to today; refuses a hold on an event or a habit; keeps a Done on one device and a hold set apart on another; and carries a hold to a peer, kept through a line written without it.
- R228 · The weekly walk-through: `WalkthroughTest` lists each step's items in order from a fixture, a missed Waiting for task in Waiting for only, empties a step once its items are handled, writes nothing when a step is skipped, and offers the walk-through on the set weekday only.
- R229 · How full a day is: `DayLoadTest` counts P10's days as the rule's table of them says, reads the allowance from the day's latest check-in by each row above and a low moment as 1, keeps the morning's allowance after a later check-in with no energy, ignores a later check-in about yesterday, takes `duration_min` before the usual length, and counts nothing for a subtask, a whole-day event, a habit, a held task or one from earlier days.
- R231 · Importance within Today's zones: `EarlierOrderTest` compares by each of the six orders' factors in turn, by day, time and importance unless told otherwise, and a time from the start of the day. `TodayOrderTest` orders the earlier days by the default and by an order picked, which a database opened again still has; orders the Agenda's untimed tasks by importance; keeps a 09:00 task above an important 17:00 one, an event running since the evening before above both and a 01:00 task of a day that starts at 04:00 below them; and leaves an important task from an earlier day in its own zone. `SettingsCasesTest` syncs the order picked to a second device.
- R247 · The capture line: `ShorthandCasesTest` passes the 51 cases of `docs/screens/t1/shorthand-cases.jsonl`, decision 17's 48 and three names with accents; `CaptureTest` reads the day, time, label and repeat words, a bare hour in "dentist tomorrow 9 #health" and none in "dentist tomorrow 3", "buy tomorrow 3 loaves" or "buy tomorrow 8 eggs", leaves kept pieces in the title, files a time before the day starts, starts `*weekdays` on a weekday, gives one at 01:00 the nights of Monday to Friday, and repeats from the 29th to the 31st through the shorter months; `TodayTest` makes a task on today from a plain line and at 01:00 for tonight, an event from `ev` on its day and time, a label once by name whichever way its accent is typed, a weekly repeat, nothing from `j`, and "meds 01:00" typed at 22:00 on the next date when the day starts at 04:00.
- R248 · Today in M1: `TodayTest` keeps a task from yesterday in the earlier zone until ticked; folds a ticked task into "Done today" and puts it back; resolves only today's occurrence of a daily task; deletes every completion of an occurrence and none of another's; shows a three-day event on its middle day, with no Done, and a weekly one's occurrence on each day it spans, one an edit made longer than its series too, a timed one ending at midnight on its own day alone; places a 01:00 task, and an event ending at 02:00, by the day start; writes nothing for a second tap on Done before the row has moved; shows a standalone reminder of the day only with the setting, and one of an earlier day in the earlier zone until it is Done; shows a task on the day it is due, marked due; and leaves subtasks and deleted items out. `HabitsScreenTest.todaysRoutinesZoneListsTheDaysOpenHabitsFlatAndLogsThem` passes.
- R53 · Reminders on any item: The 11 cases of `decisions/cases/03-reminder.jsonl` pass: ten in `ReminderCasesTest`, and `chronicle-standalone-repeats` in `RecurringItemTest`, where `shared-one-recurrence-home` is also checked across every synced table.
- R54 · Reminder field groups: `FolderSyncTest.aSnoozeOnOneDeviceAndAnAlertChangeOnAnotherBothStayWithoutAQuestion`, `FolderSyncTest.aSnoozeLengthReachesThePeer_SPEC_R226` and `ReminderCasesTest.theUpcomingGroupReachesThePeerAndALineWithoutItKeepsIt_SPEC_R225` pass.
- R55 · Standalone reminders on the day view: `ReminderCasesTest` reads the day with the setting off and on.
- R56 · Fire time: `ReminderCasesTest.tendrilFollowsItem_aReminderMovesWithItsTask` and `tendrilAnchorDateOnly_theDayBeforeAtNine` compute fire times from the start and from the anchor; `tendrilQuietWhenDone_aDoneTasksReminderNoLongerFires`, `aSkippedTasksReminderNoLongerFires_SPEC_R56`, `mnemoStandaloneDone_theRowStaysAndStopsFiring` and `tendrilCascade_aDeletedTaskSilencesItsReminderAndAPurgedOneRemovesIt` find no firing for an item done, skipped or deleted; `anOffsetIsWallClockMinutesOnTheDaysTheClocksChange_SPEC_R56` keeps 13:55 on both days the clocks change and reads the skipped 02:55 as 03:55; `FolderSyncTest.aReminderFiringLeavesTheOutboxEmpty` finds the firing at 13:55 and no synced row written. `ReminderCasesTest` takes the time off an item with a reminder 10 minutes before, and it fires at 08:50. `ReminderCasesTest.aRungOneOffIsAnsweredOnceItsItemIsDoneSkippedOrDeleted_SPEC_R56` and `aRungOccurrenceIsAnsweredByItsOwnResolutionOnly_SPEC_R56` tell a rung firing that is answered from one that is not, `anUnknownReminderIsNotAnsweredAndAPurgedOneIs_SPEC_R56` one never held from one purged with its item or its row's page, `AlarmsTest.aReminderShowingGoesOnceItsOccurrenceIsDone_SPEC_R56` and `anAlarmSnoozedOnAnotherDeviceGoesHereAndRingsAgain_SPEC_R57` take its notification down, and `anAlarmOfAReminderThisDatabaseNeverHeldRingsOn_SPEC_R56` leaves it up; `AlarmsTest.aFiringInTheHourAClockSkipsRingsOnceAfterIt_SPEC_R56` rings one in the hour a change of the clocks skips, once.
- R57 · Snooze syncs: `ReminderCasesTest` snoozes on one device, reads the snooze on the other, then reschedules and gets the new time; `aSnoozedFiringSnoozedAgainMovesAgain` snoozes a snoozed firing again and gets the later time.
- R58 · A reminder needs a start date: `ReminderCasesTest` is refused in each of the three cases and keeps the synced reminder silent.
- R59 · A standalone reminder's last reminder: `ReminderCasesTest` deletes the last reminder; `FolderSyncTest.keepingBothTimesOfAStandaloneReminderKeepsBothFiring` keeps both on a clash; `FolderSyncTest.aStandaloneRemindersLastTwoRemovedOnTwoDevicesLeaveTheOneRemovedLast_SPEC_R59` removes one of the last two on each of two devices and both keep the same one.
- R60 · Alarms and missed occurrences: On each platform an alarm set before the app is closed rings (Android) or is shown at the next start (Windows), and a missed NOTIFICATION fires once. On Android an alarm set before a reboot rings after it, before the phone is unlocked too, and says its name; one missed 5 hours ago rings, and one missed 7 hours ago does not ring and is listed in the quiet notification with when it was due; a daily one missed for four days, the last time 5 hours ago, rings once (`AlarmsTest`). `ReminderCasesTest.ofTheFiringsMissedEachRemindersLatestCounts_SPEC_R60` finds the latest missed firing beside a snooze of one that came and of one to come.
- R262 · How long an alarm sounds: `AlarmsTest` keeps an alarm sounding with the setting as it comes, stops one after 5 minutes with the setting at 5, leaves its item open and one silent notification naming it, does not ring it again at the next refresh, and rings it again after a snooze.
- R61 · A force-stopped app says so: On a device, force-stopping the app and opening it again shows the notice, and the alarms are set again.
- R206 · How a force-stop is told: `ForceStopTraceOnDeviceTest`, run by `tools/device/run.sh`, finds the job gone after a force-stop of a running and of an idle app, and pending after a plain end, an update and a reboot. On a device, the app shows R61's notice after either force-stop, and not after a reboot, an update, a first start, "Clear data" or an import of a previous automatic backup or manual export of the app's settings and contents, from the device's memory files.
- R207 · The exact-alarm permission: On Android 13 or later, a fresh install sets an alarm through `setAlarmClock` without asking for anything. On Android 12 with a reminder set and exact alarms turned off in Settings, the next start says so, and turning them on again sets the alarms again.
- R208 · Notification and full-screen permissions: On Android 13 or later, a fresh install asks for notifications when its first reminder is set, and not before; a fresh install that syncs a folder already holding reminders asks at the first open after the import. With a reminder set and notifications, or on Android 14 full-screen alarms, turned off in Settings, the next start says which is off. With the phone's alarm volume at 0 and a reminder set, the next start says that an alarm makes no sound.
- R220 · A picture on a reminded item: `ItemPictureTest` shows a picture at each firing with Keep, hides it with Until done once an occurrence of its day or later (both by the day start) is resolved after it, brings it back when that is undone, keeps it through a resolution before it or an older occurrence resolved after it, keeps the later of two set at once, keeps it through an older peer's line without it, carries it to a peer, and collects the folder copy 30 days after it is replaced or its item is trashed; `BackupTest.anItemsPictureIsCarriedByABackupAndComesBack` restores it; `ReminderPicturesTest` shows it in both kinds of notification and on the ringing screen. On a phone, a reminder with a picture shows it in its notification and, as an alarm, on the ringing screen.
- R225 · The upcoming notification: On Robolectric, `AlarmsTest` posts a QUIET notice an hour before a repeating alarm made with the defaults, with "Skip for today", whose skip writes an occurrence skip so the alarm does not ring; names Tuesday in the text and the button of a Monday notice about Tuesday's bins; posts a one-off's with "Open"; posts none for a NOTIFICATION reminder until its notice is turned on, then one at its own lead and loudness; posts one merged notice for two merged alarms, and two for alarms kept apart, where "Skip this alarm" silences one and the other rings; posts none for a firing set inside its lead or missed across a reboot; posts a notice set a day ahead at most 90 seconds after its moment, and never before it, on a phone that holds each alarm back by three quarters of the time it was set ahead; and takes a notice away when its firing rings and when its occurrence is Logged on a peer; "Later" takes the notice away and the alarm rings at its time plus the reminder's snooze length, its occurrence unmoved, while a merged alarm at the time the next day keeps its time. `ReminderCasesTest` asks about merging when a second reminder with its notice on is added, and carries the `upcoming` group to a peer, kept through a line written without it. On a phone, each loudness shows as its row says.
- R226 · A reminder's snooze length: `ReminderCasesTest` makes a reminder with the setting's length, changes it on the reminder, and reads a line written without it as 10 minutes; `FolderSyncTest.aSnoozeLengthReachesThePeer_SPEC_R226` carries it to a peer; on Robolectric, `AlarmsTest` snoozes a heads-up by the reminder's length.
- R250 · The Reminder field: `ReminderEditorTest` adds a reminder with the setting's snooze length and removes it with Undo; saves an edit in one change and puts it back with Undo; writes nothing on Done with no change, nor on a whole-day reminder set without a time; brings a removed reminder back with Undo; adds, retimes and removes a standalone reminder's reminders but offers no Remove on its last; gives an item with no date its date, then opens its reminder; takes a custom time and snooze as typed. `ReminderCasesTest.aReminderIsSavedInOneChangeAndARemovedOneComesBack` and `ReminderCasesTest.aPageNeverRemovesAStandaloneRemindersLastReminder_SPEC_R250` pass.
- R256 · Delete on an item's page: `ItemPageTest` deletes once and closes the page, brings the item back on Undo, offers no Undo after a failed write, and words a repeating item's Delete for every repeat. `ItemCasesTest` brings a restored task's subtasks back with it; `ReminderCasesTest` silences a deleted task's reminder and fires a restored standalone reminder again.
- R257 · The Reminders list: `RemindersListTest` lists items by their soonest firing from the day's start, one row each, with an earlier firing today still listed, one at the very start too; moves a ticked or skipped occurrence to Done today or to the next one; keys a moved occurrence by where it was, so ticking it from the list takes it away; lists a snoozed reminder's item at the occurrence it snoozed; keeps a pending one-off whose reminders all fired before the day, first, until it is done, but not an overdue task or standalone reminder; and leaves out a deleted reminder, a deleted item and a task done with no reminder. `RemindersScreenTest` heads the rows Today, Tomorrow, This week and Later with their days; folds Done today under Today; opens a row's page; offers "Skip for today" only on a repeating row under Today, skips that occurrence and takes the skip away with Undo; brings a reminder removed from a row's page back with Undo and never removes a standalone reminder's last. `ItemPageTest` offers "Skip for today" on Today's page of a repeating item's open occurrence, not on a one-off, a done occurrence or one from an earlier day, and takes the skip away with Undo. `ScreensTest` opens the list from the Hub's card.
- R258 · An item's title and label on its page: `ItemFieldsTest` saves a title once on the keyboard's Done and puts the old one back on Undo, saves one typed and left by opening When, a reminder or the label picker, by closing the page or by leaving the screen or the app, keeps the one being typed when another arrives, makes a pasted line break a space, keeps the field's line clear of the text at the largest text size, does the same from the Reminders list (R257), writes nothing for a blank one, and offers no Undo after a failed write, which leaving tries again; marks the item's label in the picker, replaces it with Undo, takes it off with a tap, filters by the box, makes a label only of a name none has, and leaves the item's own when one could not be made. `AndroidDataLayerTest.anItemsTitleAndLabelAreChangedFromItsPage_SPEC_R258` trims a title, refuses a blank one and one for an item in the Trash, finds a label by its name in any case, and replaces and takes off an item's label as Today shows it.
- R259 · An item's notes: `ItemNotesTest` trims notes and takes them away with a blank text, keeps them through the Trash and refuses them for an item in it, merges notes changed on one device with a title changed on another, lets the later of two notes stand with no question, keeps them through a line from a version before notes, copies them with "Keep both", and opens a database from before them (Schema 35) with its items. `ItemFieldsTest` saves notes typed by leaving the page and by going to the title or the label, offers Undo after notes written and after notes cleared, keeps what was typed and offers no Undo after a failed write, saves notes typed before Delete and before "Skip for today" does its work, lets notes put back during a write stand, reads only spaces as none, ends the screen above the keyboard, and saves notes from the Reminders list too (R257). `AndroidDataLayerTest.anItemsNotesAreChangedFromItsPage_SPEC_R259` writes, reads and clears them through the phone's layer.
- R62 · Recurrence kinds: The 11 cases of `decisions/cases/04-recurrence.jsonl` pass (`RecurrenceCasesTest`): the 9 fixed rules match, occurrence by occurrence, the truth `tools/recurrence_sim.py` computes from the owner apps' rules (written as a fixture by `tools/recurrence_fixtures.py`), Mnemo's three through the cron converter.
- R63 · Random forms: `RandomKindsTest` and `WhenKindsTest` pass.
- R64 · Seeded random draws: `RecurrenceCasesTest` compares the draws with the spike's own SplitMix64 in Python and in its Java, and checks the random kinds' properties.
- R65 · DTSTART and set times: `RecurrenceCasesTest.theNineFixedRulesGiveTheOwnerAppsOccurrences` and `aStartTheRuleDoesNotMatchIsNotAnOccurrence` cover an unaligned start, a cron rule from midnight and a month end, and `CronTest.severalLinesAreOneRuleTheirUnion` a rule set.
- R66 · Times are floating: `RecurrenceCasesTest.anUntilEndingInZIsReadAsLocal_SPEC_R66` reads an `UNTIL` ending in `Z` as the same local time without it, and expands it to that day.
- R67 · The expander: `RecurrenceCasesTest.aRuleWithAPartTheExpanderLacksIsRefusedNotGuessed` and `aRuleThatCouldNeverOccurOrOverflowsIsRefused` refuse a rule of each row, but for a numbered weekday past the fifth, which no test covers; `RecurrenceCasesTest.theNineFixedRulesGiveTheOwnerAppsOccurrences` passes the fixed rules, and `RecurrenceCasesTest.aRareMinutelyRuleSkipsTheDaysItExcludes` a rare one.
- R68 · Cron is input only: `CronTest` passes.
- R69 · One recurrence engine: Tasks, events, reminders and habits all expand through `com.hazia.factotum.core.recurrence`, with no second expander in `core/` or `data/`.
- R70 · Reminders on a repeating item: `RecurringItemTest` passes, including a whole-day item reminded before its anchor after a firing has passed.
- R240 · Calendar files: `IcsTest` writes an RRULE item whose start the rule does not match, and a RULE_SET of two set times, each with a moved and a cancelled occurrence, and a one-off with a time and one for the whole day, reads them back with an RFC 5545 parser to the same occurrences over two years, and leaves out and names an item with a FROM edit and a ROLLING habit.
- R264 · Outside calendars: `OutsideCalendarsTest` on Robolectric shows events of a picked calendar only, writes one changed field and leaves the others, writes nothing to an event that changed meanwhile or to a calendar that is read-only, puts a change and a deleted event back with Undo, shows nothing without the permission to read and writes nothing without the one to write, changes one occurrence without the series, and finds no line in the folder and no item after all of it.
- R249 · The When sentence: `WhenTest` writes each row's sentence, reads it back to the same sentence and words (but for "for [n] days", which it only stores as R63's until), expands day 31, 29 February, minutes in a window, a night on named days, the last night before an until and two times a day to the occurrences they say, reads out the next and the last of them, that last night included, reads a window its step does not fill back to its last time and one with one time as that time a day, keeps random times within their window's minutes, reads the approved mockups' sentences ("Once on Tue 1 Dec at 10:30", "Every 2 weeks on Mon, Thu at 09:00, until 30 Jun"), reads a planner habit and a cron rule set as "Repeats by its own rule", offers none of the options not offered, and shows the year of a date a year and a day away but not of one a year away; `WhenWriteTest` writes a sentence to a task in one change that keeps its due date, and an event's overnight span with its end on the next day; `ItemPageTest` writes nothing on Done when the sheet opened on a rule the sentence cannot say and nothing was chosen.
- R71 · The occurrence-edit log: Nine of the 10 cases of `decisions/cases/11-occurrence-edits.jsonl` pass on the engine (`OccurrenceEditsTest`, with `tools/occurrence_sim.py`'s fixture), and the tenth, `shared-one-mechanism`, in `OccurrenceEditSyncTest`, which also runs the concurrent moves, the concurrent field edits and the clash across two syncing devices.
- R72 · What each scope reaches: `OccurrenceEditsTest` applies each scope over moved and added occurrences, as `tools/occurrence_sim.py` does: `fromNowOnReachesOccurrencesWhereTheyAreNow`, `aNewWeeklyPatternFromADate`, `aNewRuleFromADateRepeatsDifferentlyFromThen`, `aLaterCreatedRuleWithAnEarlierDateEndsTheEarlierCreatedOne`, `anAddedOccurrenceAtASeriesTimeKeepsBoth` and `aConfirmedWeekReplacesTheSeriesDaysAndKeepsWhatWasMovedOrAddedThere`. With the series' time changed from 08:00 to 20:00, a skipped, a moved and a renamed day stay so, and with two times a day only the edits at a time that stayed do. Its `aSkipTakesTheAddedOccurrencesAtItsDateTime_SPEC_R72` skips the added ones, which the simulator leaves. `OccurrenceEditSyncTest.eachOccurrenceKeptByKeepBothCanBeSkipped_SPEC_R72` and `anAddedOccurrenceAtTheSeriesTimeIsSkippedWithIt_SPEC_R72` skip one on two devices and undo it. `HabitsScreenTest.twoOccurrencesAtOneTimeAreTwoRowsOnTodayAndInHabits_SPEC_R72` draws the two. Not tested: `week_days` over a rule with an until or a count.
- R73 · A clash on one occurrence asks: `OccurrenceEditSyncTest` makes the clash on two devices and a third that saw only one, and asks exactly once; it asks the same way when one device skips an occurrence the other moves, and keeping the move undoes the skip on both.
- R74 · Answers are edits: `OccurrenceEditSyncTest` answers each way, keeps an edit without the other's day or time, keeps the earlier of two pattern changes, answers differently on two devices, and is refused an update. `ClashesTest` keeps an edit without the other's time on a whole-day item and without the other's length on a habit, and keeps both versions' lengths, and on both the title the earlier one set.
- R75 · Series edits: `OccurrenceEditsTest` renames a series with a moved occurrence, and `OccurrenceEditSyncTest.thisWeekAndFromNowOnWorkOnTasksToo` retimes one week of a repeating task and renames it from a later week on.
- R76 · Habit fields in an edit: `OccurrenceEditSyncTest.habitFieldsThisVersionDoesNotApplyReachAPeerAndComeBackAsWritten_SPEC_R76` sends an edit with `sort_order`, `rule_patch` and `pause` to a second device, which undoes the edit and sends it back, and the three are as they were written.
- R77 · Edits reach reminders: `OccurrenceEditSyncTest.aSkippedOccurrenceDoesNotFireAndAMovedOneFiresAtItsNewTime`, `anAddedOccurrenceOnAWholeDayItemFiresAtTheAnchor`, `aRetimedOccurrenceFiresAtItsNewTimeWithoutBeingMoved` and `anAddedOccurrenceGivenATimeOnAWholeDayItemFiresAtThatTime` pass.
- R79 · Trackers move across as they are: `HabitCasesTest.trackerAndReadingRulesHold` refuses a row breaking each rule: a reading with two values or none, a rating of 0 or 6 on a reading or a default, a unit on a yes/no or rating tracker, and a default of any kind on a CHOICE tracker. `LabelCasesTest.aLabelDeletedOnOneDeviceDoesNotReviveATrackerDeletedOnAnother` deletes the label a tracker carries on one device and the tracker on another: the tracker stays deleted, with no label.
- R203 · A choice tracker's choices: `TrackerChoicesTest` adds, renames, recolours and moves choices and refuses a taken name, a blank one and a choice on a NUMBER tracker, and on a trashed tracker until its restore; refuses a Log of a deleted choice or another tracker's; restores and deletes forever from the Trash, with Logs keeping the id; merges two choices of one name made on two devices into the first on both, refuses to restore or delete forever the merged one, and Logs it as the first, which still names those Logs once deleted forever; brings back a choice Logged after its delete, directly or through a choice merged into it, but not one Logged before it or Logged and undone; keeps a rename made elsewhere when a move lands; and renumbers when a move falls between two tied places.
- R80 · A habit is an item over a tracker: The 8 cases of `decisions/cases/06-habit.jsonl` pass (`HabitCasesTest`), with the owner's answers and as later rules changed them: `tendril-counting-and-undo` on a number tracker alone (R82), and `tendril-planner-fields` with a length allowed on a task (R85).
- R81 · No streaks in Habits: No table or column stores a streak or missed-day count, and presence (R82) returns none.
- R82 · Presence: `HabitPresenceTest` counts a habit's "yes" Logs and none of its "no" ones, for the days this month, the last date and the usual time; `HabitCasesTest` refuses a habit on any tracker but a yes/no one (R83).
- R83 · Habit types and Logs: `HabitCasesTest` Logs a yes/no habit without a value and refuses a habit on a number and a rating tracker, and `aYesNoHabitLoggedWithAnExplicitValueKeepsIt` keeps an explicit no and an explicit yes; `aHabitTakesOnlyALiveTrackerItCanLog_SPEC_R83` refuses a choice tracker, a deleted one and one that does not exist; `ofTwoDailyGoalsMadeApartTheLastEditedCountsOnBothDevices_SPEC_R83` reads one goal on both devices.
- R84 · Deleting a tracker: `HabitCasesTest` and `VocabularyTest` delete, restore and purge a tracker with habits and goals. `HabitCasesTest.undoTakesTheLogMadeLastNotTheLatestTime` takes back a tracker's reading made last.
- R85 · Habit columns: `HabitCasesTest.habitColumnsChangedOnTwoDevicesAskOnlyForTheSchedule` changes a details column on two devices with no question, then a schedule column on two devices with one. A task takes a length and refuses a pause and a block.
- R86 · Pause: `PlannerCasesTest.twoHabitsOnOneTrackerPauseOnTheirOwn` passes, and a habit paused until a day is quiet on that day and due the day after.
- R87 · Rolling habits: `HabitCasesTest` rolls a habit by days, and `HabitPresenceTest.aRollingMonthIsACalendarMonth` by a month.
- R88 · Logged occurrences are quiet: `HabitCasesTest.aLogNamingNoOccurrenceQuietsOnlyOneOfTheDays` Logs one dose of three, the other two still fire that day, and the next day's first fires as usual. A pill Logged at 08:00 and then set to 09:00 stays quiet that day.
- R89 · Time blocks: `PlannerCasesTest` makes a database on two devices and finds the same five blocks.
- R90 · The week planner: `PlannerTest` and `PlannerCasesTest` pass. `HabitIfTest.aHabitIsAStepOfSeveralRoutinesEachHoldingItsOwnOccurrences` finds no occurrence a routine holds in the week's plan, and the dose no routine holds in it.
- R91 · A confirmed week: `PlannerCasesTest.aConfirmedWeekTakesTheSkipMadeBeforeItAndTheTimeSetAfter_SPEC_R91` skips a Wednesday, confirms Monday, Wednesday and Saturday, then moves Monday to 07:00: the week has Monday at 07:00 and Saturday. `PlannerTest.editsMadeBeforeAWeekIsConfirmedReachItsDays` does the same with a FROM edit's block.
- R92 · PLANNED habits: `PlannerTest` and `PlannerCasesTest` pass.
- R93 · Placing an occurrence: `PlannerCasesTest` (a set time in a block, an edit's block, a slot's block) and `PlannerTest` (a set time outside every block, the habit's block, `overlappingBlocksAreReportedOncePerOverlappingPair`) pass.
- R94 · Timed and whole-day occurrences: `PlannerCasesTest.aWholeDayOccurrenceIsPausedOnItsOwnDateWhenTheDayStartsLater` and `aTimedOccurrenceBeforeTheDayStartBelongsToTheDayBefore` (a pause and its reminder read an occurrence before the day start as the day before's), `PlannerTest.aTimeBeforeTheDayStartIsPlacedLastOnTheDayBefore_SPEC_R94` (the week ends at 04:00 on Monday), `HabitsDayTest.habitsAfterMidnightAreTheEndOfTheirPersonalDay_SPEC_R94` (the list, two routines and a Log), `HabitPresenceTest.aRollingHabitBeforeTheDayStartIsDueThePersonalDaysAfterItsLastLog_SPEC_R94` (an edit's time too, which leaves it on the date it was due) and `HabitsDayTest.aHabitAfterMidnightDueAfterItsLastLogCountsPersonalDays_SPEC_R94` (its list, its reminder and its routine's run), `HabitCasesTest.aDaysProgressAndUndoReachItsHoursPastMidnight_SPEC_R94`, and `TodayTest` and `TodayOrderTest` (Today's rows) pass.
- R95 · An occurrence's block and order: `OccurrenceEditSyncTest.anOccurrencesBlockMovedOnTwoDevicesMergesWithoutAQuestion` moves an occurrence's block on one device while the other retimes it, and moves another's block on both, with no question and one result on both devices; `PlannerTest.habitsInABlockFollowTheirManualOrderThenTheirId` passes.
- R96 · Reminders on an "n a day" habit: `PlannerCasesTest` fires each occurrence at its block's start and an unblocked one at the anchor.
- R221 · A habit's if, and routines: `HabitIfTest` takes the last habit out of a routine, finds the routine empty with its name and window, joins a habit to it again, deletes it once empty and finds it gone on a peer, and leaves a habit that joined it on the peer standing alone. `HabitIfTest.anIfIsSharedOnlyWhenTakenFromTheList` makes two ifs from the same words and a routine from one taken from the list, its new step last; `aStepKeepsItsOwnTimesInItsRoutine` gives a routine its window when made and later, keeps each step's own days and times when it joins, changes on the Habits screen or as an item, comes back from the Trash and leaves, and clears a window; `aWindowHoldsTheOccurrencesThatFallInIt` holds a pill's 08:00 dose in Morning and not its 20:00 one, an untimed step, and past midnight the day the window started; `aHabitIsAStepOfSeveralRoutinesEachHoldingItsOwnOccurrences` makes eye drops a step of Morning and Evening, each holding its own dose, keeps both out of the planner, plans the 21:00 dose once Evening is left, and joins it again last; `aRoutineIsDuplicatedAtAnotherWindow` copies a routine's words, steps and timing; `anIfGoesForeverWithTheLastHabitNamingIt` keeps an if while a habit in the Trash is its step, deletes it and every step row forever with the last such habit and with a tracker's, and finds it gone on a peer; `anIfNoLiveHabitNamesIsKeptForAHabitRestored` hides an if whose habit is in the Trash and finds it again on restore; `anIfsWordsAndNameChangeForEveryStep` rewords and names a routine once for its steps; `ifsAndEnergyReachAPeerAndAnOlderLineLeavesThem` carries a routine, its steps and its window to a peer and keeps them through a later line written without ifs; `aHabitIsMidUnlessSetAndOnlyAHabitTakesEnergyOrAnIf` refuses a window with no day, no length, a time that is not one, or a start without an end; `aDatabaseUpgradedFrom31MakesEachHabitsIfItsStep` makes a step row from each habit's if, in its order, under its stamp; `anOlderVersionsIfMovesTheSteps` reads an older device's line joining one habit and clearing another's if as those steps, and keeps a step written after the line.
- R222 · A habit's energy: `HabitShapeTest.aHabitsDefaultEnergyIsMid` passes; `HabitIfTest.aHabitIsMidUnlessSetAndOnlyAHabitTakesEnergyOrAnIf` reads a habit made without a level, and one with no energy group, as Mid, and refuses an energy or an if on a task; `ifsAndEnergyReachAPeerAndAnOlderLineLeavesThem` keeps a peer's Low through a later line written without energy.
- R223 · The energy filter: `HabitShapeTest.theEnergyFilterIsCumulativeFromLow`, `theEnergyFilterIsHighOnAnyDayButTheOneItWasSetOn` and `theEnergyFilterReadsBackAndRefusesWhatNoVersionWrote` pass; `HabitIfTest.theEnergyFilterFollowsThePersonAndIsHighTheNextDay` carries Low to a peer for that day only, High the next, and shows a routine's 1, 2 and 3 steps under Low, Mid and High; `aHabitIsAStepOfSeveralRoutinesEachHoldingItsOwnOccurrences` counts the steps of Evening's run that day.
- R224 · A habit's several "at" times: `HabitShapeTest.aHabitsDaysAndTimesWriteTheScheduleAndReadBack` and `aRuleThatIsNotDaysAndTimesReadsAsNone` pass; `HabitIfTest.aHabitWithSeveralTimesHasAnOccurrenceAtEachLoggedOnItsOwn` gives a habit at 08:00 and 20:00 two occurrences a day, and a Log naming the first leaves the second.
- R232 · The routine runner: `RoutineRunTest` pauses a 10-minute step at minute 6 and says its length is up 4 minutes after it is resumed; runs a three-step routine with Done, Skip and Back and finds a Log naming its occurrence, an occurrence skip and nothing; starts a step's timer and ends it on each way of leaving the step; passes over a step whose occurrence is Logged and not one with a later dose due; Dones one step on two devices apart and finds the habit's 20:00 dose still due; resumes a run on a peer at its step after the filter changed; makes one row when two devices start it; runs Morning once a day, Logging a pill's 08:00 dose and leaving its 20:00 one; keeps a Friday 22:00 to 01:00 run going at 00:30 on Saturday and reads it as ended after 01:00; and reads yesterday's run as ended, its timer ended at the step's length, the minutes before a pause counted.
- R242 · A routine asks before it would lose a step: `HabitIfTest.joiningARoutineThatWouldNeverHoldTheHabitAsks` joins a pill at 08:00 and 20:00 and an untimed step to Morning without a question, asks about a run at 18:00, showing its schedule and the window, writes nothing and makes no habit or tracker without a yes, asks again when a yes was to times since changed, and joins on a yes; `theQuestionShowsAnEndingSchedule` shows a daily rule's UNTIL; `aRoutineChangeAsksBeforeAStepItHeldFallsOutside` moves Morning without a question while meds still falls in it, asks before a move that would miss it and writes nothing until a yes, never asks about an untimed step or a window that never held the step, and asks before meds's new time falls outside, from the Habits screen and the item's When sheet, but not when it was already outside; `aWindowHoldsTheOccurrencesThatFallInIt` reads a planned habit's days, a random habit's window and an untimed roll, and never asks about a rule it cannot tell; `aRoutineIsDuplicatedAtAnotherWindow` asks before a copy would miss meds and makes nothing without a yes.
- R251 · The Habits screen and the New habit sheet: `HabitsDayTest` places habits by block, one at 06:00 above Morning, one at 23:45 after Night, and one with no time at any time; a routine's steps under its header in the block its window starts in, and a windowless routine's where its first step falls; folds a Logged occurrence into Done and takes back only its own Log; takes every Log naming an occurrence, and an unnamed Log for the occurrence it counted; takes back a moved occurrence by a Log naming where it was moved to, and by an unnamed Log of that day; hides habits above the filter, the routine saying how many show, a habit taken twice as one step; keeps a habit due after its last Log on the day it is Logged; and lists a habit at 01:00 last on the day before when the day starts at 04:00. `HabitsScreenTest` names the default blocks, draws a line between a block and a habit no block holds after it, shows a routine's name over its if and "2 of 3 steps", Logs and takes back with Undo and from Done today, sets the filter, adds under a new if and joins a chosen one, steps the sentence back and forward, adds after the routine's question on a yes and keeps the sheet on a no, makes one habit from a second tap on Add while the first saves, keeps the sheet when an Add did not save, and lists Today's Routines zone.
- R243 · Routines never share time: `HabitIfTest.routinesNeverShareTime` refuses a new routine and a move into Morning's time, makes one starting at Morning's end, an all-day Saturday routine, and a Sunday one beside it, and refuses a second all-day Saturday one, then sets a window beside Morning while its habit is in the Trash and flags both once it is restored; `windowsSetApartThatShareTimeAreFlagged` keeps two windows set apart that share time, flags both on both devices, and clears the flag when one moves; `joiningAnEmptiedRoutineIntoAnothersTimeIsRefused` refuses a habit whose joining would bring a routine with no live step back into another's time; `aRoutineIsDuplicatedAtAnotherWindow` refuses a copy at its own window and one sharing Morning's time.
- R244 · A step's timing: `HabitIfTest.aStepsTimingAndPlaceAreItsRoutines` reads a timed step at its time and untimed ones in their turn, switches and clears a step's timing, moves steps first, last and between two, and refuses a timing or membership that is not one; `aRoutineIsDuplicatedAtAnotherWindow` copies a step's timing.
- R245 · A routine's reminder: When built, `ReminderRoutineTest` fires Morning's reminder at 07:30 on its days, once a run, with its step count, and leaves its steps' own reminders as they are; calls a routine with no name by its if; and gives an all-day routine none, nor an empty one until a habit joins it.
- R246 · Steps outside their routine: `HabitIfTest.aRoutineIsDuplicatedAtAnotherWindow` marks meds at 08:00 outside an evening copy, and `aHabitIsAStepOfSeveralRoutinesEachHoldingItsOwnOccurrences` marks no step outside Morning or Evening.
- R97 · Activities: `TimeCasesTest.activitiesKeepTheirOrderAndTheirColumnsStayTheirs` makes and orders activities, `reorderingAnActivityMovesItBetweenItsNewNeighbours` moves one to a fractional key between two others, and `PlannerTest.habitsInABlockFollowTheirManualOrderThenTheirId` orders a block's habits by `sort_order`, then id.
- R98 · One span table, several timers: The 9 cases of `decisions/cases/07-timelog.jsonl` pass (`TimeCasesTest`), two of them as later rulings changed them: `chronicle-activity-delete-refused` as R104, and `chronicle-activity-and-category-totals` without its category half (R117).
- R99 · Span field groups: `TimeCasesTest.anEditBegunWhileATimerRanLeavesTheStopMadeSince_SPEC_R99`, `anEditLeavesThePartsItIsNotGiven_SPEC_R99`, `aSpanOfAFinishedTaskOrADeletedOneIsNotSetRunningAgain_SPEC_R99`, `aDeletedSpanOrOneOnADeletedOwnerIsNotEditedAndDeletingTwiceChangesNothing` (deleting twice changes nothing), `aCommentWrittenOnOneDeviceDoesNotReopenATimerStoppedOnAnother`, `aStaleKeepOrStartEditDoesNotReopenOrReviveASpan` and `eachOfASpansFiveGroupsWrittenOnADifferentDeviceSurvives` (five devices, one group each, the start's limit kept through its edit) pass.
- R100 · A span's end is checked where it is written: `TimeCasesTest.tendrilExactlyOneOwner_aSpanHasOneOwnerOfAKindThatIsTimed` refuses an end before the start locally, and `aMergedSpanEndingBeforeItStartsCountsAsNothing` counts a span merged to end before its start as nothing.
- R101 · Day totals: `TimeTotalsTest` and `TimeCasesTest` pass, among them `TimeTotalsTest.aDaysAmountsAddToTheUnionOfItsSpans` and `TimeCasesTest.anAmountOnAPickedDaySyncsToAPeerAndCountsInThatDaysTotal`, which reads one day's spans and amounts through the total, a week goal and a chart on a peer.
- R102 · Time is an activity's: spans and amounts: `TimeCasesTest.anAmountOnAPickedDaySyncsToAPeerAndCountsInThatDaysTotal` adds amounts on two picked days that a peer reads in each day's total, a week goal and a chart; `anAmountGivenNoDayCountsOnTodaysPersonalDay`, `onlyAnActivityHoldsAnAmountOfMoreThanNothingWrittenOnce` and `aDeletedAmountOrOneOnATrashedActivityDoesNotCount` pass; and `HabitCasesTest.noTrackerTakesATimeUnitAndAnOldHoursTrackerIsLeftAsItIs` refuses HOURS on a new tracker, a habit's tracker and an update, and trashes and restores a version 27 HOURS tracker.
- R103 · Goals on tracked time: `TimeTotalsTest.goalWindowsAreTheDayTheWeekFromMondayTheMonthFromThe1stAndAMilestones400Days` checks each window's bounds, and `TimeCasesTest.aGoalIsReachedInEachWindowThroughTheRepository` reaches a day, week, month and milestone goal through `ActivityRepository`, each counting only its window.
- R104 · Deleting an activity: `TimeCasesTest.deletingAnActivityStopsItsRunningTimerAndARestoreBringsItBackEnded` deletes and restores one with a running timer, and `chronicleActivityDelete_anActivityGoesToTheTrashWithItsTimeAndIsDeletedForeverOnlyFromThere` purges one with a span and a goal. `FolderSyncTest.timeLoggedForAnActivityDeletedForeverElsewhereGoesWithIt` purges one another device had logged time for before they synced. `TimeCasesTest.anActivityWithAVeryLongHistoryComesBackFromTheTrash` restores one with more spans than SQLite binds in one query (mutant `a restore reads every span in one query`).
- R105 · What ends a running timer: `TimeCasesTest` and `RowTasksTest` run each event with a timer running, locally and through an import.
- R106 · A timer past its limit asks: A span past its own limit is listed by `runningLong`, and each answer ends or keeps it as its words say (`TimeCasesTest`).
- R107 · An item's usual length: In `TimeCasesTest`, `aTimersLimitIsThreeTimesTheMedianOfItsItemsCountedSpans` gives an item with ended spans of 45, 45, 50 and 600 minutes, one of 30 seconds and a deleted one a timer whose limit is 142.5 minutes; `aPacedRunTakesThreeTimesItsLength` gives a paced run of 25 minutes 75 minutes; `aSpanKeepsTheLimitItStartedWithOnEveryDevice` keeps the limit on a second device that holds other spans of the item, and keeps a running span's limit when `long_run_hours` changes; `onlyTheLastTenCountedSpansByStartSetTheUsualLength` and `TimerLimitTest` pass.
- R108 · The limit before 3 spans: In `TimeCasesTest`, `beforeThreeSpansATimerTakesThreeTimesAHabitsLengthOrTheSetting` lists a habit with `duration_min` 20 after 60 minutes, and gives one with none and a new activity's first timer 12 h; a one-off task timed 3 times takes R107's limit on its fourth. `SettingsCasesTest.theLongTimerLimitIsOneSettingForEveryDevice` lists a timer after 2 h when the setting was 2 h as it started, and `aSpanWithNoLimitKeptReadsTheSettingOnEachCheck` reads the setting on each check for a span with no limit kept.
- R109 · One label vocabulary: The 10 cases of `decisions/cases/08-tagging.jsonl` pass: six in `LabelCasesTest`, `chronicle-applies-to-scope` as R110 changed it (`anyLabelGoesOnAnyElementAndEveryLiveLabelIsOffered`), and the page cases (`tendril-page-many-labels`, `tendril-page-delete-no-orphans`, the members half of `tendril-database-doorway`) in `PageCasesTest`. `LabelCasesTest` also makes eight labels one after another, which wear the eight colours of R252, and a ninth, which wears the first.
- R110 · Labels are global: `LabelCasesTest.anyLabelGoesOnAnyElementAndEveryLiveLabelIsOffered` passes.
- R111 · How many labels each element carries: `LabelCasesTest` (one label on a habit, activity, task, event, standalone reminder, tracker and checklist, a second replacing the first; `aStandaloneReminderCarriesOneLabelAndASecondReplacesTheFirst_SPEC_R111`), `PageCasesTest` (many on a page) and `DatabaseCasesTest` (the doorway) pass.
- R112 · Label names are unique: `LabelCasesTest` refuses a second label differing only in case or form.
- R113 · Same-name labels merge: `LabelCasesTest` makes one name on two devices, syncs, and reads one label everywhere.
- R114 · Label field groups: `LabelCasesTest` renames and recolours on two devices and both stand.
- R115 · No foreign key on a label: `PageCasesTest` deletes a label carried by a trashed page, and the page stays trashed.
- R116 · A label in the Trash: `LabelCasesTest.aRestoredLabelIsBackOnWhatItsDeletionTookItOffAndOneDeletedForeverReadsAsNone`, `deletingASurvivorClearsWhatCarriedTheLabelsMergedIntoItAndADeadLabelIsNotEdited` and `VocabularyTest` pass.
- R117 · What a label counts: `VocabularyTest.aLabelCountsTheLiveElementsCarryingItEachOnce` counts each kind once, `LabelCasesTest` reads a merged label's elements, and `VocabularyTest.aTemplateCarryingALabelIsNotCounted_SPEC_R117` leaves a template out.
- R252 · The guided label colours: `LabelColoursTest` matches Sharma's CIEDE2000 pairs and `colour_cvd.py`'s simulated colours, names the eight, finds red-green closeness the other way missed, names every vision a colour is close for (`aColourCloseForBothKindsOfColourBlindnessNamesBoth_SPEC_R252`), keeps Navy apart from Brown and Orange, and names a colour close only as the other scheme draws it. `LabelScreensTest` rings the label's own swatch, names the labels wearing each, picks one, names a close custom colour without refusing it, and words each kind of closeness. On the wheel, a tap on a marked colour picks that one, and a drag moves hue and strength, which the three sliders do too.
- R254 · Settings › Labels and a label's page: `TrashTest` names a label's carriers by kind and counts them as `carrying` does, names a page with no title by its journal day or "Untitled", and a task with none as "Untitled" (`aPageWithNoTitleIsNamedByItsJournalDayAmongALabelsCarriers_SPEC_R254`), and moves a label before another, to the end, and between two sharing a place. `LabelScreensTest` says each row's carriers, opens a label's page, moves labels and not past the ends, names the colour and what carries it, refuses a taken name, saves a name left without Done, closes a page whose label went, closes the page on Delete, and restores with Undo.
- R118 · Settings by scope: The 9 cases of `decisions/cases/09-settings.jsonl` pass (`SettingsCasesTest`): A and B share a folder, and C is a phone restored from A's backup.
- R119 · A typed registry: `SettingsCasesTest.aValueThatDoesNotReadReadsAsTheDefaultAndOneOutOfRangeIsRefused` reads a day start of 25:99, a long-run limit of 0 hours and a threshold that is no number as their defaults, refuses to set a value out of range, and takes a limit of 72 hours. `SettingsCasesTest.aPersonalSettingChangedOnTwoDevicesKeepsTheLaterAndTheDefaultClearsIt` clears a PERSONAL value set to its default; a case of its own keeps a DEVICE_PREF set to its default.
- R120 · Setting keys: `SettingsCasesTest.eachSettingKeyHasItsScopeAndDefaultAndThePersonalOnesSync` reads each key's scope and default in the table and syncs the PERSONAL ones to a second device.
- R121 · Where each scope lives: `SettingsCasesTest.aPersonalSettingChangedOnTwoDevicesKeepsTheLaterAndTheDefaultClearsIt` sets one key on two devices and reads one row, `aDevicePreferenceNeverReachesTheFolder` finds no DEVICE_PREF value in the folder or the `setting` table, and `mnemoBackupRestoresPrefs_aRestoredPhoneGetsTheDeviceChoicesOfTheBackup` reads them back from a backup.
- R122 · Repositories read settings on every call: `SettingsCasesTest.theDayStartSetOnOneDeviceDecidesTheDayOnAnotherAtOnce` passes, and every repository that reads the day boundary takes it through a required parameter.
- R123 · The settings part of a backup: `SettingsCasesTest` restores an old backup on a phone and keeps the newer values; a backup with app lock on leaves it off; a second restore replaces a preference the first one brought; a preference set on the device, to its default too, stays, and one never set comes from the backup.
- R124 · One search index: The 7 cases of `decisions/cases/10-search.jsonl` pass: the item, tracker and Log cases in `SearchCasesTest`, the page and block halves in `PageCasesTest`.
- R125 · What search indexes: `SearchCasesTest`, `PageCasesTest`, `CanvasCasesTest`, `DatabaseCasesTest` and `ChecklistChartTest` find each source, and `JournalLinksTemplatesTest` finds a journal day by its date, renamed or not.
- R126 · Kept current by triggers: `SearchCasesTest` finds a row written by an import, and an index emptied by hand is rebuilt at the next open.
- R127 · What a search shows: `SearchCasesTest` and `PageCasesTest` search under each deleted parent and find nothing, find a live page left under one in the Trash, and find a done task marked.
- R128 · Queries: `SearchCasesTest` orders names before text, ignores one letter, and finds a word with its accent typed apart mid-word.
- R129 · One check-in table, mood on its own axis: The 7 cases of `decisions/cases/05-checkin.jsonl` pass (`CheckInCasesTest`).
- R130 · No numbers on the check-in screen: The check-in screen's mockup and build show no number, average, count or curve.
- R131 · A check-in about a past day: `CheckInCasesTest` makes a check-in about yesterday and finds it on yesterday, and refuses one about tomorrow.
- R132 · Check-in field groups: `CheckInCasesTest` edits a note on one device while the other undoes the check-in, and it stays undone.
- R133 · Check-in scales: `CheckInScalesTest` finds each step in the middle of its band and reads it back as itself. `CheckInCasesTest.equipoiseWidgetEnergyOnly_pleasantnessAndMoodStayEmpty` taps the widget's three levels and reads 0.15, 0.5 and 0.85, each with 3 levels, `tendrilEnergyRoundtrip_lowIsStoredOnTheSharedAxisAndReadsBackLow` a Tendril tap with 5, and `aCheckInOutsideItsScalesIsRefused` has the database refuse each value outside the rules.
- R134 · Check-in engines: `LowMomentTest`, `StabilityTrendTest` and `CheckInCasesTest.aCheckInMayBeAboutAPastDayButNotAFutureOneAndTheEnginesReadTheMoment` pass.
- R135 · The direction engine: `DirectionEngineSpikeTest`, `OnboardingTest`, `MixedModeTest` and `RegulationLedgerTest` pass.
- R136 · Outcome at the next open: `OutcomeAtNextOpenTest` passes for the order of asking and lapsing. On the real database, `RegulationLedgerTest.anOutcomeOwedIsAskedOnceAtTheNextOpenAndLapsesAsNotNow` reads the outcomes recorded, `anOutcomeOwedForACheckInUndoneIsDroppedAndOutcomesNeedBothAxes` undoes a check-in with one owed, and `anOutcomeOwedIsNeverSynced_SPEC_R136` starts a tool on one of two devices and finds it asked there alone.
- R137 · The masking ledger: `RegulationLedgerTest` makes one day on two devices, clears it on one, and taps it back.
- R138 · Sensory logs: `RegulationLedgerTest` writes and undoes a sensory log.
- R139 · The burnout index: `BurnoutIndexSpikeTest`, `MaskingLoadSpikeTest` and `RegulationLedgerTest` pass; `RegulationLedgerTest` reads the same short nights from an activity's spans, from its amounts and from a number tracker, and no short night from one still running.
- R230 · An offer after a low check-in: `CheckInOfferTest` offers after a low check-in with the filter at High, sets Low only on yes, offers nothing after a declined offer that day, with the filter at Low, for a check-in synced from a peer or for one about yesterday, and offers again the next personal day.
- R237 · Patterns: `PatternTest` says a pattern planted over 30 days, says none for 13 days, for 4 days on one side of the split, or for thirty pairs of shuffled data tried together, in at least 95 of 100 seeds, and reads no note, label or Log.
- R140 · Page parts are rows: The 8 cases of `decisions/cases/12-page-merge.jsonl` pass: five in `PageCasesTest`, the two cell cases in `DatabaseCasesTest`, and `shared-canvas-nodes` in `CanvasCasesTest`.
- R141 · Page and block field groups: `PageCasesTest.twoGroupsOfOneBlockEditedOnTwoDevicesBothStand_SPEC_R141` changes a block's type and text on one device and its attributes and place on another, and all four stand. `ImagesTest` (R168) replaces a picture on two devices.
- R142 · Block order: `PageCasesTest.blocksNestAndKeepTheirOrderAfterTheKeysRunOutOfRoom`, `placingBlocksNeverWritesOverAMoveOrADeletionMadeElsewhere` and `OutlineTest` pass.
- R143 · Later text wins, earlier is kept: `PageCasesTest.theLaterTextWinsAndTheEarlierIsKeptInHistoryWithOneNoticeDismissedEverywhere` (two devices), `KeepLoserMergeTest.withThreeDevicesEveryReplacedTextIsLostSomewhereWhateverTheOrder` (three, in memory) and `PageCasesTest.withThreeDevicesEveryReplacedTextIsKeptInAHistoryAndNoticedEverywhere_SPEC_R143` (three, on the real database, read from History) pass.
- R144 · The replaced-by-a-sync notice: `PageCasesTest` makes a clash on two devices, dismisses the notice on one, and it stays dismissed on both.
- R145 · Revive: `PageCasesTest.aLaterEditBringsATrashedPageBackAndAnEarlierOneDoesNot`, `aLaterEditToASubPageBringsBackItsTrashedParents` and `aLaterEditBringsADeletedBlockBack` pass, and `aMoveALabelOrASubPageMadeUnderItAfterTheTrashBringsAPageBackStampedJustAboveTheTrash_SPEC_R145` brings pages back by a place, a label and a sub-page and reads each revival's stamp as the trash's time and device followed by `~`.
- R146 · The app's own writes are marked: `CanvasCasesTest.aCardAndItsParentDeletedOnTwoDevicesBothStayDeleted` finds that neither comes back, and `CanvasCasesTest.aCardCarriedOrTidiedAfterItWasDeletedElsewhereStaysDeleted` that the app's own move brings no card back. `PageCasesTest.aMoveALabelOrASubPageMadeUnderItAfterTheTrashBringsAPageBackStampedJustAboveTheTrash_SPEC_R145` reads a revival's stamp as its deletion's with `~`, and `aDeleteForeverBringsBackNoPageTrashedElsewhereMeanwhile_SPEC_R146` keeps a page in the Trash though another device's "delete forever" moved it to the top. `RowTasksTest.aPageThatStopsBeingARowHasItsTaskTrashed` trashes a row's task and brings it back. `DatabaseCasesTest.aDatabaseWhoseLastTwoViewsAreDeletedForeverGetsOneTableTheSameEverywhere_SPEC_R157` has two devices make one row.
- R147 · Trash, restore and delete forever for pages: `PageCasesTest` and `VocabularyTest` trash, restore and purge a page tree.
- R148 · What a merge can leave: `PageCasesTest` makes a cycle on two devices and reads both pages at the top.
- R149 · Page History: `PageCasesTest.historyKeepsAnEditAtMostEveryTenMinutesFiftyKeptAndRestores` keeps fifty and restores one. `manyTextsReplacedByOneSyncAreAllKeptUntilTheirNoticesAreDismissed_SPEC_R149` has one sync replace sixty texts and finds all sixty and every edit kept, then only those past fifty with a dismissed notice gone; `aChangedKindOrTickKeepsThePageAsItWasFirst_SPEC_R149` and `aClockSetBackLeavesHistoryKeepingAVersionEveryTenMinutes_SPEC_R149` pass. `DatabaseCasesTest` and `CanvasCasesTest` restore cells, picks and cards, `DatabaseCasesTest.aVersionsPicksComeBackInPlaceOfAValueWrittenSince_SPEC_R149` a cell's picks over a value written since. `DatabaseCasesTest.aRelationsLinksKeepNoVersionOfEitherPage_SPEC_R149` and `RowTasksTest.aCellShowingATaskFieldKeepsNoVersion_SPEC_R149` find none kept.
- R150 · Database tables: `DatabaseCasesTest.aCellAndTheBodyEditedApartBothStand` and `aCellSetApartKeepsTheLaterAndTheEarlierIsInHistoryWithANotice` pass (`shared-cell-and-body`, `shared-cell-loser-recoverable`), `DatabaseCasesTest.aSortAndAFilterChangedApartBothStand` keeps two groups of one view, and `JournalLinksTemplatesTest.aRelationIsTwoColumnsReadingOneLinkAndLinksMadeApartBothStay` keeps two links made apart.
- R151 · Cell values and type changes: `DatabaseCasesTest` changes a column's type both ways and reads the same stored values.
- R152 · A cell is kept when replaced: `DatabaseCasesTest` (`shared-cell-loser-recoverable`) passes, and two picks made apart both stand.
- R153 · A property in the Trash: `VocabularyTest` and `DatabaseCasesTest` delete, restore and purge a column and a relation pair.
- R154 · Select options: `DatabaseCasesTest` deletes, picks again, merges and restores options.
- R155 · Renames take the later name: `DatabaseCasesTest.aPropertyOptionAndViewRenamedOnTwoDevicesTakeTheLaterNameSilentlyAndShownColumnsSync_SPEC_R155` (the later names, with no notice or question, and the shown columns synced) and `aSortAndAFilterChangedApartBothStand` pass.
- R156 · A database's rows: `DatabaseCasesTest` and `PageCasesTest` read the members, trash and revive a database, and keep a page that only carries its label.
- R157 · Views: `DatabaseCasesTest.aViewSortsByTypeWithEmptyLastAndFiltersByType`, `aSelectSortsByItsOptionsOrderTextIgnoresCaseAndADateFilterReadsDates_SPEC_R157` and `aDatabaseKeepsOneViewAndATrashedOnesSchemaIsNotEdited` pass; the second sorts text in mixed case and filters it with "is" and "contains" typed in capitals.
- R158 · Databases in pages: The cases of `decisions/cases/16-databases.jsonl` pass against the real database.
- R159 · Formulas and rollups: `FormulaLexerTest`, `FormulaParserTest`, `FormulaTypeCheckerTest`, `FormulaDependencyGraphTest`, `FormulaEvaluatorTest`, `FormulaKeysTest` and `FormulaColumnsTest` pass.
- R160 · A formula is checked when written: `FormulaColumnsTest.aFormulaWithAnErrorIsRefusedWithItsMessageInNames` is refused for each error, a cycle through itself and a shared name; `aFormulaReadsARollupAndAnErrorPointsAtWhatThePersonTyped` reads where two errors are; `aFormulaNamingItselfIsACycleInNamesAndAnEditMayNotBreakAFormulaNamingIt` is refused for the formula it breaks, by name; and `aCycleASyncMadeLeavesNothingToCheckAgainstSoANewFormulaIsRefused` for a cycle a sync made. `aFormulaReadsAColumnChangedOrTrashedSinceUnderWhatItIsNow_SPEC_R160` changes and trashes a column a formula names, and puts it back.
- R161 · Where formulas differ from Tendril: `FormulaColumnsTest` covers each row; `aRollupReadsNoRollupAndTwoDatabasesReadingEachOtherDoNotLoop` the last three about rollups.
- R162 · Database rows as tasks: `RowTasksTest` passes.
- R163 · A row task's life is its page's: `RowTasksTest` trashes, restores and purges from each side; `aPageThatStopsBeingARowHasItsTaskTrashed` moves a row out of its database with its timer running, and finds the task trashed and the timer stopped; `aSubtaskStandsOnItsOwnWhenItsPageStopsBeingARow_SPEC_R163` finds its subtasks on their own on both devices, and one under a trashed row still with it; `RowTasksTest.aDatabaseWithVeryManyRowsGoesToTheTrash` trashes one with more rows than SQLite binds in one query (mutant `a database trash reads every running timer in one query`).
- R164 · Row-task clashes: `RowTasksTest` makes each clash on two devices.
- R165 · Bound columns read the task: `RowTasksTest.bindingOnADeviceThatHadNotSeenATrashDoesNotBringTheRowBack` and `unbindingOrTurningTasksOffOnADeviceThatHadNotSeenATrashDoesNotBringTheRowBack_SPEC_R165` pass.
- R166 · Repeating rows and intervals: `IntervalTest` and `RowTasksTest` pass.
- R167 · Rows changed: `RowTasksTest.aWriteThatChangesWhichPagesAreRowsIsFollowedByTheirTasks_SPEC_R167` makes, moves, labels and unlabels a page, sets and clears a doorway, and deletes and restores a label and the database. `aRowBroughtBackByALaterEditKeepsItThoughLabelsMergeInTheSameImport_SPEC_R167` holds the order after an import (mutants `a row's task waits for the next sync`, `a deleted label leaves its rows' tasks` and `tasks follow in the middle of an import`, slice `fe_store`).
- R168 · Pictures in pages: `ImagesTest` passes.
- R169 · Inserting a picture: `ImagesTest.aPictureIsScaledToAt2048TurnedUprightAndStrippedOfItsMetadata` and `aGifABmpAndAnAnimationAreReadWebpHeicAndCmykRefusedAndAJpegIsWrittenAtQuality85_SPEC_R169`, which also reads a TIFF and a WBMP, pass on the desktop; the device check passes on Android.
- R170 · Pictures through the folder: `ImagesTest` syncs a picture to a peer, damages a copy, and reads a waiting placeholder.
- R171 · Collecting pictures: `ImagesTest` collects the folder copy after 30 days unnamed and keeps the device copy History names; `ItemPictureTest` does the same for an item's picture replaced or in the Trash. `FolderSyncTest.aPassForgetsMoreTrackedPicturesAndFilesThanOneStatementTakes` clears what a pass no longer tracks, pictures and read positions, a chunk at a time under the 999 variables SQLite allows on Android 11 (mutants `pictures forgotten in one statement`, `read positions forgotten in one statement`).
- R172 · Canvas tables: `CanvasCasesTest` (`shared-canvas-nodes`) passes.
- R173 · Moving cards: `CanvasCasesTest.aCardMovedOnTwoDevicesTakesTheLaterPosition` and `aFrameAndACardInItMovedApartEachKeepTheirOwnLaterPosition_SPEC_R173` pass. Dragging a frame on the canvas screen moves the cards inside its box through one `moveNodes` call.
- R174 · Deleting a card: `CanvasCasesTest` and `VocabularyTest` delete, revive, restore and purge a card with lines and children.
- R175 · Page cards: `CanvasCasesTest` reads a page card in each of the four states.
- R176 · Canvas History: `CanvasCasesTest` replaces a card's text on two devices and restores it from History.
- R177 · The journal: `JournalLinksTemplatesTest` opens one day on two devices and finds one page, and `TrashTest` lists a deleted day with no title of its own by its date.
- R178 · Road Map links: `JournalLinksTemplatesTest` removes and remakes a link, links a trashed page, shows a linked page in the Trash marked, and finds its links gone once it is deleted forever.
- R179 · Database relations: `JournalLinksTemplatesTest` and `DatabaseCasesTest` link rows from either side, remove and remake a link, and delete one column.
- R180 · Blocked-by: `JournalLinksTemplatesTest` blocks a row, and unblocks it by trashing the blocker and, where rows are tasks, by ticking or skipping it; unticking it blocks the row again, and a repeating blocker with an occurrence left goes on blocking.
- R181 · Templates: `JournalLinksTemplatesTest.aTemplateIsNotFoundNorAParentAndATrashedOneIsInTheTrash` makes a template and finds it only in `templates()` and the Trash, and `aTemplateIsNoDatabaseRowAndNoBoardOffersIt_SPEC_R181` keeps it out of a database's rows and a board's page picker.
- R182 · Copying a template: `JournalLinksTemplatesTest` copies each kind and edits the copy without touching the template.
- R233 · The journal day's record: `JournalRecordTest` lists a day's done and skipped occurrences, one skipped from an upcoming notice or the runner among them, its resolved one-off tasks dated that day and its Logs by the personal day, leaves out an undated one, and finds the page's blocks, History and search unchanged.
- R234 · Backlinks: `BacklinksTest` lists a Road Map link, a mention and a block reference once each, a page with two mentions once, a trashed page marked, and neither a purged page's mention, a deleted block's nor a template's.
- R239 · A canvas saved as JSON Canvas: `JsonCanvasTest` saves a canvas with each card kind, a frame and a labelled line, and reads back their kinds, places, widths, colours and edges.
- R241 · Recordings in pages, and a page as a PDF: `RecordingBlockTest` stores a recording once by its digest, carries it to a peer and through a backup, and collects it 30 days after its block is gone; on a phone, the first recording asks for the microphone.
- R183 · Checklists: `ChecklistChartTest` passes.
- R184 · Deleting a checklist: `ChecklistChartTest.aDeleteWinsOverAnEditMadeApartAndARestoreBringsBackItsItems` deletes a list with an item deleted by hand, restores it, and finds that item still deleted. `ChecklistChartTest.anItemDeletedByHandComesBackFromTheTrashAndAListsRestoreTakesBackOnlyWhatItsDeletionTook` does the same with the list deleted on two devices, and brings an item back from the list's Trash. `VocabularyTest` deletes, restores and deletes forever a list with no items.
- R185 · Checklist order and text: `ChecklistChartTest` adds lists, charts and items and refuses a list with a blank name and an item with a blank text.
- R186 · Saved charts: `ChecklistChartTest` and `ChartsTest` pass, with a counted tracker summed, a weight averaged and an empty day left empty.
- R236 · Saving readings and spans as CSV: `CsvTest` saves a tracker's readings and an activity's spans with the columns above, quotes a note holding a comma or a line break, refuses the sync and backup folders, and offers no check-in.
- R238 · A goal over several sources: `MultiGoalTest` meets an ALL goal only when every source is met and an ANY goal when one is, keeps a goal through a source deleted and finds the source's row back on its restore, deletes the goal with the last and brings it back with that source's restore, reads a goal whose last two sources two devices deleted apart as in the Trash, purges the goal with its last source's row, and carries two sources added on two devices apart.
- R187 · Screens are settled tier by tier: Every screen built has its approval recorded in `decisions/`, or for M1 in `docs/m1-phone-app.md`, and a mockup under `docs/screens/`, and a screenshot of the running app matches it. The parts Evidence lists as built without a mockup or as a placeholder do not meet this yet.
- R188 · Dark mode: The settings offer System, Light and Dark on the phone and on Windows, and the OLED switch on the phone only; with it on, the light theme does not change.
- R189 · Settings in two sections: Every setting the Settings screen shows is under "On every device" when it is PERSONAL (R118) and under "On this device" when it is not. A setting whose feature is not built, or that is set on its own screen, as the energy filter is on Habits (R223), is not shown there.
- R190 · Fixed words: The screens' wording uses each word only in its meaning.
- R191 · Navigation: On a fresh install the bar reads Today · Calendar · Hub · Pages · Check-in, and Edit home pins the fifth slot to another screen. The Hub opens from the bar with the capture line and every group's screens above the bar, and no Pinned and recent until its switch is on. The Settings glyph's screens are one tap (Settings) or two from Today.
- R209 · The Hub's groups, its switch and the icons: The Hub's sheet shows a card for each of the six purposes once one of its screens is built, and no empty card. `icon_set.py --check` finds the app's icons as they are drawn.
- R255 · M1's Hub sheet and the screens behind the Settings glyph: `ShellTest` puts Reminders and Habits in their groups' cards, leaves Settings out of the sheet, and goes back with the back arrow. `ScreensTest` saves and restores the stack and gives the back arrow only to the screens behind the Settings glyph. `LabelScreensTest` opens Labels, Trash and About from Settings.
- R192 · Palette, type, shapes and density: `KitTest` reads every text at 7:1 on every ground, every label dot at 3:1 and every control at 48 dp to touch, in light, dark and OLED. A screenshot of each screen matches its drawing in both spacings.
- R261 · An item opens as a sheet: `KitTest` closes a sheet by its handle, by Back and by a tap outside and not by a tap in it, goes back from a field's page to the item, leaves the rows under it out of what a screen reader finds, and puts the toast above it.
- R193 · Build order: No screen code exists before step 4 begins; after step 5 no screen is outside `:ui` except one that only Android can show, such as the ringing alarm; no page or database screen (T5) exists before R158's cases pass; and every slice of step 2 has its cases passing (R194).
- R194 · Schema slices: Every case of `decisions/cases/01-sync.jsonl` to `13-folder.jsonl` has a passing test, read as a later rule changed it: in 06, `tendril-counting-and-undo` by R82 and `tendril-planner-fields` by R85; in 06, `tendril-counting-and-undo` by R82, on a number tracker and not a habit, and `tendril-planner-fields` by R85, as a task can have a length too, though still no time block; in 07, `chronicle-activity-delete-refused` by R104 and `chronicle-activity-and-category-totals` by R117; in 08, `chronicle-applies-to-scope` by R110; in 09, `mnemo-mode-per-device` and `mnemo-backup-restores-prefs` by R53, with `default_alert_kind` (R120) in the mode's place. The cases of `16-databases.jsonl` pass once R158 is built. The passes are counted fresh from the JUnit XML (`tools/test_summary.py`), which does not match a case to its test.
- R196 · Triggers on the Android driver: `tools/device/run.sh <serial>` passes `TriggersOnDeviceTest` on a device.
- R213 · The app's own backup: A backup made on one device and restored on another, through a folder Syncthing-fork shares, brings back what R217 says it carries.
- R215 · The backup folder: `BackupTest.aBackupFolderThatIsSitsInOrHoldsTheSyncFolderIsRefused` refuses the sync folder, a folder inside it and one holding it, on Windows paths and SAF tree URIs, and saves a folder that is none of them; every later backup on that device uses it.
- R216 · When a backup is made, and how many are kept: `BackupTest.nineChangedDaysAndTwoUnchangedOnesLeaveSevenAutomaticBackups` makes backups on 9 days with a change each day and on 2 days with none: 7 automatic backups remain, none for the unchanged days; one asked for under a day after the last is not made; a manual export and a backup another device wrote into the same folder are kept. `DevicePassTest.aPassWithinTheHourOfOneThatFoundNothingChangedDoesNotLookAgain` makes a change after a pass that found none: a pass within the hour makes no backup, one in another backup folder does, and the first after the hour does. `BackupTest.aFolderEmptiedOrAClockSetBackWithinTheHourIsBackedUpAtOnce` empties the folder, then sets the clock back, each within the hour after such a check, and each next pass makes a backup.
- R217 · What a backup carries: `BackupTest.aBackupHoldsEverySyncedRowThePurgesAndTheSettingsPartAndNothingOfTheDevicesOwn` finds every synced row with its stamps, the purge registry and the settings part, and no DEVICE_STATE, SECRET or History row; `BackupTest.picturesAreWrittenOncePerDeviceAndCollectedWhenNoBackupOfItsNamesThem` writes a picture two backups of one device name once, deletes it when neither is kept, and never touches another device's pictures in the same folder.
- R218 · Encrypting a backup: `BackupTest.aBackupAndItsPicturesReadAsNeitherJsonNorAPictureWithoutThePassphrase` finds neither the JSON body nor a picture readable without the passphrase, and a changed header, like a wrong passphrase, not opening; `BackupTest.aRestoreTriesThisDevicesPassphraseFirstAndAsksOnlyWhenItFails` restores on a device holding the same passphrase with nothing asked, and on one holding another only once it is given; `BackupTest.thePassphraseIsSetOnceAndEachRunTakesItsOwnCipher` refuses a second passphrase and gives each run a cipher of its own.
- R219 · Restoring a backup: `BackupTest.anOldBackupKeepsNewerEditsAndLaterPurgesAndFillsAnEmptyDatabase` restores an old backup over newer edits and keeps them, keeps a row purged after the backup purged, and fills an empty database with every row and picture of the backup; `BackupTest.aRestoreLeavesOutUnknownTablesAndSettingsAndNeverTurnsAppLockOn` counts the lines of a table this version lacks, writes no unknown setting, and leaves app lock off; `BackupTest.aDamagedOrOtherFormatOrPathNamingFileIsNoBackup` merges nothing from a damaged file, another format, a body with no records or a maker that is a path; `BackupTest.aDevicesOwnBackupRestoredOverItsLaterEditsAsksNothing` restores a device's own backup over its later schedule edit and asks nothing. `FolderSettingsTest` refuses unread a file picked outside the backup folder, runs a sync pass once a restore has merged or stopped part way, starts nothing on a second tap, and keeps the prompt open after a wrong passphrase.
- R235 · When automatic backups stop: `BackupTest` makes no backup and reports it at each start when a device's passphrase is gone after an earlier backup, says nothing on a device that never made one, makes the due backup once the passphrase is entered, and, with a new passphrase set instead, makes it and restores the new backup with the new passphrase and an earlier one with the old, each with its pictures.
- R198 · Importing data from the source apps: No code in `core/`, `data/`, `android/` or `windows/` reads a source app's database or sync files.
- R199 · A sync server, accounts or cloud storage: No code opens a network connection for sync.
- R200 · Source mechanisms not carried over: No table or column of those names exists in `data/schemas/`.
- R202 · Tendril's Claude text verbs: No code calls the Claude API.

## Out of scope

### D-R198 · Importing data from the source apps

**Rule:** No data is migrated from the four source apps, and nothing is built to read their databases or sync files. Migration cost is never a reason for a design.

**Why:** Factotum is a fresh start (owner, 2026-09-30).

**Acceptance:** No code in `core/`, `data/`, `android/` or `windows/` reads a source app's database or sync files.

**Since:** 2026-09-30 · owner · migrated

### D-R199 · A sync server, accounts or cloud storage

**Rule:** Factotum has no sync server, accounts or cloud storage.

**Why:** Folder sync for one person needs none (R20).

**Acceptance:** No code opens a network connection for sync.

**Since:** 2026-09-30 · owner · migrated

### D-R200 · Source mechanisms not carried over

**Rule:** The source-app mechanisms below are not carried over; their behaviour is kept where the row says.

**Why:** One home per concept (R02).

**Values:**

| Mechanism | Kept by |
|---|---|
| Tendril's `.tendril-lost` folder files | the notice and History (R144, R149) |
| Tendril's Entry exception columns and `HabitScheduleEdit` | the occurrence-edit log (R71) |
| Tendril's stored streak columns and `show_habit_streaks` | nothing (R81) |
| the four settings stores | the scoped registry (R118) |
| Tendril's and Chronicle's separate FTS tables | the one index (R124) |
| Equipoise's parked `greyDay` column | nothing (ADR 09) |

**Acceptance:** No table or column of those names exists in `data/schemas/`.

**Since:** 2026-10-01 · owner · migrated

### D-R201 · Waking a powered-off phone

**Rule:** Factotum does not wake a powered-off phone to ring an alarm.

**Why:** No third-party app can do it.

**Acceptance:** none: a platform limit, with nothing to build.

**Since:** 2026-10-01 · unrecorded · migrated

### D-R202 · Tendril's Claude text verbs

**Rule:** Tendril's opt-in Claude text verbs do not move across.

**Why:** The owner accepted this exception to R06 (decision 15, `docs/screens/t0/jobs.md`).

**Acceptance:** No code calls the Claude API.

**Since:** 2026-10-05 · owner · migrated
