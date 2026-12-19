# Consistency audit, 2026-12-15: `main` at 8085d97

Asked for by the owner: "make main current and without conflicts, contradictions, gaps or inconsistencies". One reader that had not seen the project read the whole spec against the code; each of its findings was then checked again in the code before anything changed. Unlike the audits of 2026-09-30 and 2026-10-01, no defects were planted to measure the reader, so its catch rate is not known. A second reader then checked every statement the fixes had added: 12 needed a correction, all made.

Mechanical checks, run apart from the reader:

| Check | Result on 8085d97 |
|---|---|
| `python tools/mutants.py --check` | failed: 4 of 877 planted faults matched nothing in the code |
| `speccheck.py` | 0 BLOCK, 0 ASK, 10 REPORT |
| Rule citations in code and docs | every cited rule exists; no rule id is used twice |
| Test classes the spec names | every missing one belongs to a rule marked not built |

## For the owner

| # | Where | The disagreement | Proposed |
|---|---|---|---|
| D1 | R231, Today | The rule orders "Still open from earlier days" as the other zones: untimed tasks by importance, timed ones by time. The code (`TodayRepository.zone`) sorts every task there by importance, then by its day, and ignores the time. No screen sets an importance yet, so today it only shows on two timed tasks from one day. | Keep importance then day, add the time within a day, and say so in the rule |
| D2 | R242, New habit sheet | The rule wants the question to show the step's schedule beside the routine's window. The dialog names the routine only: "Its times fall outside “Morning routine”, so it would not show in that routine's run." The data layer already hands both over (`Leaving`). | Show both, for example "18:00 every day falls outside “Morning routine” (07:30 to 08:30), so it would not show in that routine's run." |
| D3 | GitHub, the ruleset on `main` | "Android and Windows shells build" was not among the required checks, so a pull request that broke the Android tests could be merged. | Make it required. **Done: agreed by the owner 2026-12-15**, set on GitHub and in `.github/rulesets/main.json` |

The rules whose own text changed here, each to what a later rule or the code already said: R29, R30, R48, R84, R248, R251 and R253.

## Fixed

| Rules | What was wrong |
|---|---|
| R29, R30 against R253 | Empty Trash "purges everything", and a habit waits for its tracker; R253 and the code purge only what was shown and restore the tracker first |
| R248, R256 against R257 | both were written before "Skip for today" |
| R84 against R251 | Undo of a Log: the day's last for a number habit, the occurrence's for the rest |
| R251 | a habit's Log is R88's, not R50's completion |
| R253 | a subtask deleted by hand is listed on its own |
| R18, R19, R33, R48, R85, R249 | tables, groups, after-import steps and options not offered that the code has and the lists lacked |
| R06, R17, R37, R45, R56, R61, R102, R121, R123, R187, R188, R191, R205, R206, R213, R216, R218, R221, R223, R226, R231, R242 | parts called not built or not checked that have been built or checked since |
| R53, R120 | a reminder's nag, sound, vibration, mode, skin and `exact`, and `default_alert_mode`, are read by nothing yet, and neither rule said so |
| R60 | the heads-up's "Snooze 10 min" is the reminder's own length (R226) |
| R18, R37, R48, R50, R79, R97, R106, R107, R108, R157 | line references that had moved |
| `decisions/register.md` | decisions 14, 18 and 19 missing; 15 and 17 with old statuses; "no feature is dropped" without its exceptions (R29, R81, R202) |
| `decisions/19-screens-t3.md` | its first line gave the status of 2026-10-13 |
| `docs/m1-phone-app.md` | said neither app had a usable screen; now lists what is approved and not built |
| `tools/mutants.py` | the 4 planted faults, pointed at the code as it is |
| code comments (9 files) | the snooze's fixed 10 minutes, screens said to be still to come, and an after-import step left out; no code changed |

## Known, not changed

- R216: a backup check that found nothing changed should wait an hour before the next, as each reads the whole database. The wait is kept in the data layer, which each of the phone's passes builds anew (`devicePass`), so every return to the app checks again once the last backup is a day old and nothing has changed. No data is at risk. It needs a code fix and a test of its own. **Done 2026-12-16** (pull request 54): the phone keeps the last check for as long as the app runs.
- Restoring a subtask whose parent is in the Trash is refused (R30), and it stops the restore of the rest of a selection without a word. No screen makes a subtask yet; it has to be settled with the screen that does. R253 says so.
- R09 signs every build with Tendril's shared debug key. The owner is making a new shared key; the rule changes when it exists.

## Not covered

- The `decisions/` files were checked for their status only. Many of their references point into the source apps, which are not in this repository.
- The When sheet's wording (R249) was not compared with the rule; the options it leaves out were.
- Nothing was checked on a phone.
