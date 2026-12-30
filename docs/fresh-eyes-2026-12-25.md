# Fresh-eyes audit, 2026-12-25: `main` at 7026109 with the clash card

Asked for by the owner: a fresh look at the project's status, its SPEC and everything that could be improved or fixed, with the current rules put to the test. Readers who had not seen the project each read one part of the code or the documents against the rules. Before that, 20 defects were planted in a copy to measure them: they found all 20. The readers brought 387 findings. Each then went to a second reader told to refute it, and those that held were read again in the code before anything changed. Six more readers then tried to break the fixes, and two of the fixes' own second readers tried to break the corrections.

This file holds what was fixed and what was left. The rules the owner changed on 2026-12-26 and the new screens come in the pull requests after it.

## For the owner

These rules carry the owner's name, so their text was not touched. In each the code does what the proposal says, and it asks only for the words.

| # | Rule | What the rule does not say yet | Proposed words |
|---|---|---|---|
| P1 | R41 | A row whose date or time cannot be read is skipped too | Add "or a date or time that is none" to the examples of a row that does not fit |
| P2 | R57 | A snooze that would end in the repeated autumn hour rings at that hour's end | "10 minutes from 02:55 rings at 03:00 on the clock, 65 minutes later" |
| P3 | R60 | The soonest 200 alarms and 200 notices are set at once; an alarm swiped away comes back without a sound; one ringing screen serves every alarm; a screen reader dismisses by an action named "Dismiss" | One row in Values for each |
| P4 | R61 | The message after a force stop can be closed and stays gone | "The message goes when closed." |
| P5 | R105 | When a tick from another device ends a running timer | "A tick made before the timer was started, set running again or last kept leaves it running" |
| P6 | R107 | Its Evidence says an edit can set a stopped timer running again | Only "Continue" does (`reopen`) |
| P7 | R126 | The search index is also rebuilt when its triggers are an older version's | "or when the triggers that kept it are not this version's" |
| P8 | R128 | Which time a found line shows | A line of a page has its journal day's, else the time it was made; names of pages, trackers and checklists have none |
| P9 | R151, R154 | A value written over the picks of a former Multi-select takes them out, and History keeps them | As said here |
| P10 | R157 | What happens when two devices together delete a database's last views | "It gets back the view deleted last, or one new Table, the same on every device" |
| P11 | R170 | A picture's copy set aside by a stopped replacement is deleted at the next pass | As said here |
| P12 | R205 | `E:` given as a folder gets its backslash back | "since `E:` alone means the folder last open on that drive" |
| P13 | R208 | The app also says when the Alarms kind is off or silent, or the Reminders kind is off | Name both |
| P14 | R216, R217 | A backup dated ahead of the clock counts as the oldest; a picture left out of a backup makes the next one due; a picture sealed before stays named though its copy here is gone | One sentence for each |
| P15 | R235 | What is entered for a lost passphrase is refused when it does not open the last backup; a new one has its own button | As said here |

One decision is open. When a backup passphrase was lost and replaced, a picture that only the old one opens is deleted once no backup under the old passphrase is left. Proposed: keep it that way, as nothing can open it without the old passphrase.

## Fixed in the code

111 findings, the most serious first in each part. Nearly all have a test, and most a planted fault (`tools/mutants.py`, slices `fe_store`, `fe_items`, `fe_alarms`, `fe_pages`); all 151 were run by 2026-12-29 and each is caught. The last two came with the warning below.

### Sync, backups, pictures and the Trash

| Rule | What was wrong |
|---|---|
| R42 | A waiting grandchild line is deleted before its parent arrives |
| R45 | The phone repairs half-finished swaps inside other devices' folders |
| R216 | After a fast clock, a new daily backup can be deleted at once |
| R169 | Android stores opaque PNGs as PNG, against the transparency rule |
| R58 | No test for a synced reminder whose item has no date |
| R217 | A damaged picture is sealed into the backup and never replaced |
| R205 | Two lock refusals have no exit code test |
| R13 | Comment says the app makes no backups |
| R253 | "Lists every kind" test leaves out trackers, activities and charts |
| R26 | No test replays an old version through the folder, as Acceptance says |
| R42 | Waiting rows are tested with a subtask, never a completion |
| R120 | Two of the eleven synced settings are not synced in the test |
| R170 | Same-size damage in the folder is never repaired |
| R167 | Every screen must remember to call rowsChanged() |
| R57 | R57's acceptance names the wrong test file for two devices |
| R104 | R104's acceptance overstates its two tests |
| R25 | A sync that fails half way can set the clock back |
| R217 | Pictures offered back by a notice are left out of backups |
| R36 | An interrupted backup leaves a temp file in the folder forever |
| R171 | Every sync pass parses all page History, twice |
| R169 | 16-bit PNGs with transparency are saved as opaque JPEGs |
| R205 | A quoted drive root may sync the wrong folder |
| R177 | A trashed journal day has no name in the Trash |
| R216 | Backup checks read whole files for a short header |

### Tasks, habits, reminders in the data and timers

| Rule | What was wrong |
|---|---|
| R248 | Overnight event from yesterday sits at the foot of today's agenda |
| R247 | A time before the day start is captured into the previous day |
| R56 | R56's test list claims clock-change and skipped-item tests that do not exist |
| R249 | Night windows on chosen days ring on the wrong night |
| R249 | Window end shrinks to the last occurrence when read back |
| R249 | A window holding one time reads as "its own rule" |
| R249 | Short minute windows read back as set times or "own rule" |
| R65 | Captured *monthly on the 31st skips the shorter months |
| R249 | Six random times in a five-minute window crash the sheet |
| R94 | Planner and Habits file early-morning habits by date, not personal day |
| R257 | Reminders list crashes past 999 reminded items on Android 11 |
| R257 | A midnight reminder is never listed under Today |
| R249 | Windows ending just after midnight read as "its own rule" |
| R247 | Accented label names are cut short on Windows |
| R247 | Capture looks labels up differently from the item page |
| R247 | "*weekdays" typed on a Saturday is confirmed for a day without it |
| R46 | The timeline case leaves out its recurring task |
| R65 | Random gaps of months drift to the 28th |
| R72 | An added occurrence shares its tick with the series' one |
| R76 | No test sends the habit fields through the folder |
| R93 | Overlapping time blocks are only compared with their neighbour |
| R91 | R91's acceptance test does not exist as described |
| R251 | A rolling habit vanishes when Logged instead of folding into Done |
| R223 | A routine counts doses, not steps, in "2 of 3 steps" |
| R99 | Saving an edit opened while running reopens a stopped timer |
| R83 | "One per tracker" daily goal fails across two devices |
| R105 | R105 claims import tests it does not have |
| R105 | An occurrence resolved on another device leaves this one's timer running |
| R41 | One malformed date from a peer crashes Today |
| R83 | A habit can be made on a choice or trashed tracker |
| R112 | Capture can miss an existing label and then fail |
| R231 | After-midnight tasks sort to the top of the day |
| R248 | An event made longer for one day vanishes on later days |
|  | A number habit's daily progress reads its whole history |
| R73 | Edit KDoc describes a base stamp the code does not store |
|  | Purge KDoc speaks of label time totals that do not exist |

### Alarms and the phone

| Rule | What was wrong |
|---|---|
| R60 | Tapping the system's next-alarm shortcut can snooze an alarm not yet rung |
|  | Leaving a screen during a sync silently cancels the write |
| R60 | A second alarm rings behind the first one's screen |
| R60 | Slide to dismiss cannot be worked by screen-reader or keyboard steps |
| R60 | Ringing screen can push Snooze and the slide off the screen |
| R60 | A ringing or posted reminder stays after its item is done |
| R208 | The Alarms channel turned off silences alarms with no warning |
|  | Tapping a reminder notification rebuilds the open app and loses typing |
| R60 | An alarm notification can be swiped away on Android 14 and later |
| R60 | More than 500 alarms would throw and make late reminders repeat |
| R57 | A snooze across the autumn clock change is lost |
| R61 | The force-stop message cannot be closed and stays until the app ends |
| R57 | A snoozed alarm shows its time with seconds and fractions |
| R13 | A database that fails to open shows only an empty app |

### Pages, databases, search and check-ins

| Rule | What was wrong |
|---|---|
| R128 | Text found in pages is listed oldest first, not newest |
| R157 | Two devices can leave a database with no view |
| R143 | Fifty-version cap drops replaced texts after a long absence |
| R163 | A row that stops being a row leaves its timer open |
| R146 | Purge moves a kept page with a by-hand stamp |
| R149 | Block type, attributes and page icon changes take no History version |
| R151 | Clearing a Select that was a Multi-select does nothing |
| R252 | Close line names one kind of colour blindness when several apply |
| R254 | A label on an untitled page names it as a blank |
| R126 | An upgrade that changes what is indexed is not noticed |
| R127 | No search test covers a habit whose tracker is deleted |
| R133 | Named test does not check the widget's three stored values |
| R136 | Acceptance for owed outcomes names a test that cannot show it |
| R149 | A clock set back stops History versions |
| R161 | A rollup of a formula that reads a rollup is always blank |
| R142 | Block keys grow by one character every five appends |
| R252 | closeLabels names the first vision listed, not the closest |
| R166 | A row repeating less often than every eight years stops when ticked |
| R156 | Clearing a sort or filter is allowed in a trashed database |
| R145 | Every import reads every deleted block whole |
|  | Comment says options are rarely read, but every import reads them |

### Build, tests and tools

| Rule | What was wrong |
|---|---|
| R14 | The schema check passes once the damage is committed |
| R194 | No job runs the planted-fault pattern check, and 4 are stale now |
| R214 | Backup-rules test can be skipped as up to date when those rules change |
| R196 | Device planted-fault script stops at once on a Windows checkout |
| R194 | test_summary.py exits 0 with failed tests, or with no tests at all |
| R05 | apicheck passes silently over calls it cannot resolve |
| R14 | schema_check.py passes from another folder and fails a staged new version |
| R21 | Core tests run on the desktop target only, not on Android |
|  | Device test logs are not ignored by git |
|  | CodeQL never compiles the Windows app |
|  | Failed Android and Windows tests leave no report in CI |
|  | Shells job runs five Gradle builds in a row and stops at the first failure |
| R05 | Android lint is described as a check but nothing runs it |
| R05 | No CI job runs on Windows, the desktop target's only real platform |
| R14 | Gradle does not know Room writes the schema folder |
| R194 | Each planted fault runs a whole module's tests on one worker |

### Added on 2026-12-29

On a OnePlus 6T an alarm rang over the lock screen without a sound: the phone's own alarm volume was at 0, and the app did not say so. It now does (R208, owner). The volume is read at a start, a return, a write and a sync pass, so one changed while the app stays open is noticed at the next of these.

A OnePlus 9 Pro (Android 14) ran the build of that day, installed over the older one: its data was kept and the app did not crash. Every alarm, reminder and clash card check that could be made there passed, among them the lock screen, snooze, two alarms at once, a restart, a forced stop, and the four answers of a clash. What it found:

| Rule | What was wrong |
|---|---|
| | A Done circle told TalkBack "done" or "not done", but not of what. Fixed, with every other control the screen tests then showed to have no name: the Trash's checkboxes, the colour sliders and the number fields |
| | Signs such as "▾" and a tab's placeholder letter were read as text. Fixed |
| | The Title and Notes fields gave their name in a way that can hide the typed text from a screen reader. Fixed |
| | At twice the text size the bar cut off its letters and the Hub's circle. Fixed |
| R60 | In landscape, the pop-up of an alarm stays over the ringing screen after "Open" and hides the time and part of "Snooze"; the slide stays free. Not changed: see below |

A check after every screen test (`Spoken`) now fails on a control without a name; the planted faults are in slice `fe_spoken`.

### Added on 2026-12-30

Two last reviews by readers who had not seen the fixes found faults that the fixes themselves had brought. Planted faults: slice `fe_last`, and one in `fe_spoken`. A planted fault of the clash card (R260) also got past its test: two versions with one rule of their own that differ only in the time. The code told them apart; the test now asks for it.

| Rule | What was wrong |
|---|---|
| | "Cancel" in the New habit sheet, tapped while "Add" waited for a sync pass, no longer cancelled: the habit came without a word or an "Undo". It is now taken back, as with "Undo", also when the screen is left before the pass ends |
| R235 | With the backup passphrase lost and no backup due yet, a new one was refused with "or set a new one", but the button for it was not shown. It now is, after that answer and after "Back up now" |
| | At a text size below two thirds of the normal one, which Android's settings do not offer but another app can set, the app stopped as it opened. Fixed |
| R41 | A date that is none is refused as it arrives. The check also ran on saving, so a row an earlier version had stored with one could be neither ticked nor deleted, and a change to it from another device stopped every later sync and backup. A stored row is now written back as it is |
| | The colour sliders, once named, no longer told Android that a keyboard had reached them. They do again |

### Found while checking the fixes

The readers of the fixes brought 44 further points: 35 were fixed, and the other 9 needed no change here or are listed below. The first row was found later, by timing a slow test. The ones that could have cost the person something:

| Rule | What was wrong |
|---|---|
| | A database of tens of thousands of rows could not be deleted for good, and took minutes to go to the Trash: one list bound more ids than SQLite takes |
| R217 | A picture backed up earlier was dropped from later backups once its copy on the device was gone, and so in the end deleted |
| R149 | Bringing back an earlier version of a row left a newer value in front of the one it held |
| R72 | Skipping one occurrence left a second one at the same time standing alone |
| R94 | A habit every few days, set for the hours after midnight, fell due a day late |
| R56 | An alarm of a reminder this device had not received yet was taken down as answered |
| | "Undo all" and two other changes stopped half done when the screen was left |
| R235 | A slip in the lost backup passphrase was taken as a new one |

## Fixed in the documents

The SPEC, the briefs and the other documents had 98 findings, nearly all of them sentences the code had overtaken. The ones that would have misled the next session:

| Rule | What was wrong |
|---|---|
| R187 | Screens brief restarts at T0 and settles look first |
| R187 | Screens brief knows nothing of M1 or its boundaries |
| R193 | Build brief sends sessions to work finished in October |
|  | Briefs say local commit, CLAUDE.md says pull request |
| R11 | Shared Compose for :ui is not chosen or available |
| R193 | Build order stops before M1 and the next screens |
| R192 | Palette question blocks screens against a later owner ruling |
| R19 | Calendar links are listed as a store that does not exist |
| R18 | Not every synced table has a ULID or deleted_at |
| R194 | Passing every decision case is not true today |
| R05 | The build check command builds nothing |
| R187 | Screen acceptance contradicts what is built |
| R156 | Trashing a database does not trash pages carrying its label |
| R248 | A ticked task from earlier leaves no row, against the Rule |
| R257 | An overdue one-off reminder shows nowhere |
| R88 | Changing a habit's time makes an already Logged day due again |

## Known, not changed

- R60: in landscape an alarm's pop-up stays over the ringing screen after "Open". Taking it down means posting the alarm's notification again, which can change its sound, so it waits for the next work on alarms and a phone to try it on.
- R72: an occurrence added by "Keep both" has no name but its date and time. Skipping one that was moved away from that time takes the added one too, and moving an added one does nothing or moves the wrong one. It needs a name of its own, which is a decision.
- R94: a rolling habit's day follows its own time, not one given by "this and later". No screen makes such an edit yet.
- R157: a database opened when only half of it has arrived gets a Table of its own, so two may show until one is deleted. No data is lost.
- R149: replaced versions of a page are kept without limit. Keeping is the safe side; it costs space.
- R73: two devices that move the same series to other week days from the same date are not asked which holds. "Keep earlier" on one device and "keep both" on the other can leave one occurrence twice.
- R24: a question about an item that both devices deleted is hidden, and returns if the item does. Choosing the living version over a deletion brings back the item, not its subtasks.
- R100, R101: a clock or a time zone changed while a timer runs changes what the timer shows, and can leave it no time at all. Telling the two apart needs a column of its own; the rules now say what happens.
- R160: a formula goes blank, without a word, when a column it reads changes type or goes to the Trash. The rule now says so; the warning belongs to the database screen.
- R65: a random repeat counted in months that started on the 29th, 30th or 31st no longer drifts to an earlier day, so its dates move once with this version. One ticked just before may come once more, and two devices agree again once both have it.
- R41: a date that is none, stored by a version before this one, stays until a new date is given; the app itself never writes one.
- A line typed in the capture sheet or a sentence in the New habit sheet is lost when the phone is turned. Older than this work; it waits for the new screens.
- `tools/screens/`: five of October's drawing tools hold the path of a plugin on one computer, and `screen_score.render` needs a module that is not in the repository. They made pictures that are kept; nothing runs them now.
- `tools/brief/run_briefs.py` and `tools/workflow-brief/run_briefs.py` run an older model, `claude-sonnet-5-5`, unless told otherwise.

Withdrawn: "a Ledger tap made after an unseen clearing stays hidden" is what R137 and R145 say.

## Not covered

- On the 9 Pro two things were not tried: the phone's next-alarm shortcut, and the warning for an alarm volume of 0, as that phone's lowest is 1. The restart and the late reminder were tried once each, the latter with the screen off for under six minutes.
- On the 9 Pro (2026-12-30) TalkBack said the names given to the circles, the fields and the Trash's checkboxes, but not the colour sliders': Material's slider put the name on another node. They now say it on their own, which has not been heard yet; nor has the Habits circle. The alarm's slider has the same gap, left for the work on alarms.
- Android lint could not run on this PC without the network; GitHub runs it on the pull request.
- The source apps were read only where a rule names them.
