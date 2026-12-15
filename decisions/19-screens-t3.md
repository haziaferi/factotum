# 19. Screens T3: habits, trackers, time, goals, charts and checklists

Status: **re-cut by purpose (owner, 2026-10-13): T3a Daily basics, T3b Measuring, T3c Looking back; see `docs/screens/purpose-map.md`. T3a approved (2026-10-13); T3b.1d, the Paced timer sheet and the running view approved; T3c (Review) defined and still being scored: the last Status line in this file is the current one.** The method is decision 15's: every screen, one at a time, before colour, each scored with a control that must lose.

**Already settled in the SPEC, and not asked again:**
- **Habits (§3.6):**
  - no streaks;
  - the verb is "Log";
  - presence is the days this month, the last date and the usual time (withheld below 3);
  - pause;
  - rolling habits;
  - "n a day" in time blocks.
- **Timed intervals (§3.7):**
  - several timers at once;
  - a span counts for the day it started;
  - the 12-hour question;
  - finishing a task stops its timer.
- **Goals (§3.7):** a day, a week from Monday, a month from the 1st, or a milestone over the last 400 days.

The Hub's Routines card already lists Habits, Trackers, Activities, Checklists, Charts and Goals (T1.4). Review adds Time totals, and Calendar adds the habits' week Planner.

## The owner's answers (2026-10-13)

| Question | Answer |
|---|---|
| Which screens | **All four groups:** <br>• Habits, Planner and Log (the Habits list, a habit's page, the week Planner, and the Log sheet for a rating or a number); <br>• Trackers and Goals (the Trackers list, a tracker's page with its readings, Goals); <br>• Activities and time (Activities, running timers, editing a session, Time totals); <br>• Checklists and Charts |
| How a habit shows its presence | **Score all:** days this month, a month of dots, the last date with the usual time, and combinations, against a control |
| Where running timers show | **Score all:** a strip on Today, an ongoing notification, a mark on the bar, the Activities screen only, against a control |
| Where charts and goals live | **Score all:** on each tracker's or activity's page, a Charts screen, both, against a control |

**Defaults taken without a question.** They follow T2's practice, and the owner can change them at any screen:
- **How a Log is entered.** A rating or a number gets every form scored: chips, a stepper, a keypad, a slider.
- **How a goal shows its progress.** Every form is scored, a plain number among them. Nothing guilt-laden: no red, no "missed".
- **Axes:** T2's axes, plus the register: these screens are ambient and non-judgmental (`app-register-layout`, `register_fit`). Windows too.
- **References:**
  - the four source apps;
  - open-source habit and tracker apps installed through Droid-ify (Loop Habit Tracker first);
  - others through Aurora, only if a gap remains.
  - Placeholder data only, geometry only for the owner's own apps.

## Survey samples left on the phone (to delete when T3's survey ends)

**Removed 2026-10-17** (owner: “Proceed with removing earlier samples inside my own apps”): Loop's Walk and Water deleted; Tendril's Walk and Water moved to its Trash (kept there until purged); Chronicle's tracker Water deleted (Sleep, Reading and the archived activity untouched); Track & Graph's Water deleted. The survey-only apps (Timety, Streak, aTimeLogger, openScale, OpenTracks, drip, Waistline, FitoTrack, Gadgetbridge, Habitify) uninstalled the same day; Daylio's entry deleted, the app kept. Still on the phone from T3b.4: Zazen, Goodtime, Meditation and Time Planner's empty schedule.

- **Loop Habit Tracker** (installed for the T1 survey on 2026-10-05): the sample habits "Walk" (from T1, with today ticked on 2026-10-13) and "Water" (measured: 8 glasses a day, added 2026-10-13).
- **Tendril debug:** the sample habits "Walk" (Morning) and "Water" (any time, counts glasses, 8 a day), added 2026-10-13.
- **Chronicle debug** (Data tab): the sample tracker "Water" (a number, no unit) with one reading of 1, added 2026-10-13. The tracker "Sleep", the activity "Reading" and one archived activity were there before and are not ours.
- **Track & Graph** (already installed, never opened before): its intro and logging tutorial seen once; the sample tracker "Water" with one reading of 1, added 2026-10-13.

## T3.1 The Habits list: scored (2026-10-13)

**References** (`docs/screens/t3/t3-references.json`; screenshots in `_screens-sources/t3/`):
- **Loop Habit Tracker:**
  - a score ring on each row;
  - the last 4 days as 48 dp cells, a cross on each day not done;
  - a tap on a day opens a tick, cross and note picker.
- **Tendril:**
  - one day at a time, grouped by time block;
  - a checkbox, or + for a counted habit;
  - no presence in the list.
  - Tendril's own rule, on its add-habit sheet: a daily number "is shown once, in the sheet, and never as a fraction, a bar or a percentage".

**The space** (`tools/screens/t3_opt.py`): 60 options plus the control.
- presence: none / count / last / dots / count + last;
- grouping: blocks / flat;
- Log: on the row / day cells / the habit's page;
- a count's amount: plain ("3 glasses today") / fraction ("3 of 8").

The sample is six placeholder habits on Tue 13 Oct.

**The measures:**
- the actions and the reach to Log;
- the share of habits whose presence a row states, and the marks read for it;
- guilt marks: empty past dots, crosses, and a fraction below its number;
- rows seen, titles cut;
- clutter, on the phone and on Windows;
- whether Log sits where Today's rows have it.

**The control:** Loop-like, with a streak and a percentage on every row, and the last 4 days as ticks and crosses. It loses, at 349.5.

**Result.** "None" ranks first, but only by showing nothing, so it does not answer the question. Among the options that show presence:

| Option | Sum | Log actions | Presence marks | Guilt marks | Titles cut | Like Today's rows | On the front |
|---|---|---|---|---|---|---|---|
| count, flat, page, plain | 272.5 | 3 | 1 | 0 | 0 | no | yes |
| **count, flat, row, plain** | **282.5** | **1** | 1 | 0 | 0 | **yes** | yes |
| last, flat, page, plain | 284 | 3 | 1 | 0 | 0 | no | no |
| count, blocks, row, plain | 306 | 1 | 1 | 0 | 0 | yes | yes |
| count, flat, row, fraction | 316.5 | 1 | 1 | 2 | 0 | yes | no |
| count, flat, cells, plain | 329 | 1 | 1 | 7 | 2 | no | yes |

Averaged over each dimension's options, lower being better:

| Dimension | Averages |
|---|---|
| presence | count 325 < last 340 < count + last 369 < dots 389 |
| grouping | flat 342 < blocks 369 |
| Log | page 338 < row 349 < cells 377 |
| amount | **plain 343 < fraction 368** |

**What the averages say:**
- **Presence:** a count of days reads best. Dots cost 13 marks per row, and their empty past days read as misses.
- **The amount:** plain beats the fraction everywhere, which supports Tendril's rule over T1's approved "3 of 8".
- **Log:** the page wins on reach and calm, at 3 actions to Log, against 1 on the row.

## Consistency across screens; T1's counted-habit row amended (owner, 2026-10-13)

Asked whether T1's approved Today row for a counted habit should drop its fraction ("3 of 8") for the plain amount ("3 glasses today"), so that Today and Habits read alike:
> "Yes, let's aim for consistency across elements between screens."

**A standing rule from now on.** The same element reads and acts the same on every screen:
- its wording;
- its marks;
- where its action sits.

An option that breaks this needs a measured reason that outweighs it, and the owner decides.

**Applied:**
- **T1's Today row for Water** now reads "3 glasses today · next block 14:00" (`tier_t1.KINDS`). T1's page was rebuilt.
- **The T0 exploration tools that drew the old text** (`frames_all`, `colour_roles`, `module_palettes`, `module_personality`, `palette_groups`) now draw the new text too. Their pages are regenerated when the palette work resumes.
- **T3.1, the Habits list, recorded as approved** on that rule: days this month, flat, Log on the row (where Today's rows have it), plain amount.
  - It is on the front with a sum of 282.5: 1 action to Log, 0 guilt marks.
  - The habit's page as the place to Log scored lower (272.5), but takes 3 actions and breaks the rule.

## T3 re-cut by purpose (owner, 2026-10-13)

The owner observed that screens had been grouped and scored by the app they came from rather than by what they do ("Habits resembles Equipoise more than it does Calendar or Trackers"), and asked which screens share a purpose, and which have no parent app.

The answer is the **purpose map**:
- `docs/screens/purpose-map.json` holds it as data;
- `docs/screens/purpose-map.md` renders it, through `tools/screens/purpose_map.py`.

The script fails if any navigation screen or Hub entry is left unplaced, and a negative test showed it does.

**The map:** 55 screens under 9 purposes; 5 have no parent app; 9 are approved. It shows six overlap groups:
- three strong: daily basics; measuring; looking back;
- two medium: planning the week; recording myself;
- one weak and settled: what's next.

**The owner's answers:**
1. **T3 and T4 are re-cut by purpose:** T3a Daily basics, T3b Measuring, T3c Looking back. The cut is refined as the tiers go.
2. **Checklists split.** Routine checklists join Daily basics; one-off lists (packing, shopping) stay lists.
3. **The purpose map, once settled, decides how the Hub's elements are grouped.**

**Habits, as the owner defines them (2026-10-13).** Very basic daily things that are easy to forget:
- making the bed, brushing teeth, washing the face, showering;
- held as if-then cues;
- a clear reference on a day of depression or dissociation;
- the least judgment possible.

Quantities (water, exercise, studying, knitting) are trackers.

**What this means for T3.1:**
- Its approval stands for the rule it set: Log on the row, exactly Today's button. (The owner, 2026-10-13: "the Log button should be the same as the Today's page"; one consistency pass across screens comes later.)
- Its scoring is redone as T3a on the axes proposed: Judgment, Cue, Day flow, Low-capacity ease, Consistency. Amount is dropped.
- The three questions put to the owner are still open:
  - whether habits are yes/no only;
  - what the "if" is (a block, a written cue, or both);
  - whether "a clear reference" is the list itself.

## T3a Daily basics: the owner's answers (2026-10-13)

1. **Habits are yes/no only.** Anything counted or rated is a tracker. **Trackers appear on Today**: Water stays on Today as a tracker row ("Today screen might need future tinkering").
2. **The "if" is (c), both:**
   - the time block sets the order;
   - a short cue written per habit sets the wording ("After breakfast").
3. **"A clear reference" is the list itself**, with no history on it. And a new feature:
   > "when creating a Habit the user will select an energy level (low/mid/high) and in Today and the Habits screen they will have a filter to only show the habits they are able to handle at that moment. The filter resets every day at midnight."

**Read as follows; each point is checked with the owner at the screen that shows it:**
- **The filter is cumulative.** Low shows the low habits; Mid shows low and mid; High shows all. Unset means all.
- **"Midnight" is the personal day boundary** (§3.6). It defaults to midnight, so the filter resets when the person's day starts.
- **Where the filter's state lives is open.** It is either per device (DEVICE_STATE) or for the person on every device (PERSONAL). It is put to the owner with the filter.

**Owed in the data layer**, built once T3a's screens settle the field shapes:
- **Habits:** a HABIT is yes/no only. A rating or number habit becomes its tracker alone, and §3.6's number-habit rules (amount per Log, the DAY goal, today's and the month's amounts) move to trackers. Existing rows need a migration path.
- **A habit's cue:** short text, synced in the item's details group.
- **A habit's energy:** LOW, MID or HIGH, synced.
- **The energy filter:** a PERSONAL setting (owner): High by default, reset to High at the personal day's start.
- **Today lists trackers:** which ones (a daily goal, pinned, or all) is part of the "future tinkering".
- The SPEC amendment for all of the above.

## T3a.1 Habits as Daily basics: scored (2026-10-13)

**Part `basics` in `tools/screens/t3_opt.py`.** The first scoring is kept in git (`git show c3ce4ec:docs/screens/t3/t3-habits-v1.json`; the file left the folder 2026-10-26).

**Fixed in every option:**
- yes/no habits;
- T1's own Log button at the row's right;
- no history on the list;
- each habit's written cue, ordered by its block;
- an energy filter (cumulative).

The sample is eight placeholder basics: Make the bed, Take meds, Brush teeth, Shower, Tidy the desk, Put a wash on, Wash face, Floss.

**The 54 options:**
- **layout:** blocks with the cue under the title / flow, one list in the day's order / sentence ("After breakfast, brush teeth");
- **filter:** chips (Low · Mid · High) / a single "Low energy only" switch / a menu under ✎;
- **energy mark:** none / dots / a word;
- **done:** folds into "Done today" as on Today / stays, ticked.

**Axes:**
- Judgment (history marks);
- Cue (cue shown, day order);
- Low capacity (words per row, actions and reach to filter, reach to Log);
- Choice (the filter can say Mid);
- Consistency (done folds as on Today);
- Density;
- Calm.

**The control, changed once.** The first control was Loop-like: alphabetical, no cue, no filter, streaks and crosses. **It reached the front on Calm alone**: with no cue lines and no filter row, it drew the least. Making "no judgment" a gate would not do, because the machinery rightly counts a gated control as not lost. The new control is the leading design with history added ("streak 3 · 62%" on every row), so it isolates what the owner's rule forbids. It loses at 451.5: 14 history marks, 9.6 words per row against 4.6, and more clutter.

**The front, lowest sums:**

| Option | Sum | Words per row | Filter actions | Filter says Mid | Done like Today | Clutter, phone / Windows |
|---|---|---|---|---|---|---|
| flow, chips, none, stay | 291 | 4.6 | 1 | yes | no | 0.045 / 0.020 |
| **blocks, chips, none, fold** | **300.5** | 4.6 | 1 | yes | **yes** | 0.047 / 0.021 |
| flow, chips, none, fold | 311 | 4.6 | 1 | yes | yes | 0.043 / 0.020 |
| blocks, chips, none, stay | 333 | 4.9 | 1 | yes | no | 0.049 / 0.021 |

Averaged over each dimension, lower being better:

| Dimension | Averages |
|---|---|
| filter | chips 364 < switch 391 < menu 416 |
| energy mark | none 357 < dots 391 < word 424 |
| layout | flow 367 ≈ blocks 375 < sentence 430 |
| done | fold 390 ≈ stay 391 |

**Recommended: blocks, chips, no energy mark, fold.**
- Chips are the cheapest filter that can also say Mid.
- An energy mark on the row only adds to read; the filter already does the sorting.
- Fold keeps a Logged habit doing what it does on Today (the consistency rule).
- Blocks show the "if" order the owner chose (answer c), at 7.5 above flow on the average.

## T3a.1 Habits as Daily basics: approved (owner, 2026-10-13)

**The pick:** blocks, chips, no energy mark, fold, with two changes from the owner:
- **The "if" sits above the habit:** the cue is a small line above the title.
- **The energy filter:**
  > "Default filter is High (High + Medium + Low). Medium only includes Low. Low is standalone."

  So High (the default) shows all, Mid shows low and mid, and Low shows low only. It resets to High when the personal day starts.
- **Its setting is "one setting for you, on every device"** (PERSONAL, synced).

Both changes are drawn, and the part is rescored with them.

**Next, at the owner's ask: the Add Habit screen.** Since habits are daily, the habit Planner (a weekly re-assessment that confirms "n a week" habits into days) may be removed or repurposed.

Rescored with the approved drawings (the cue above the title, High on by default):
- the approved option sits on the front at 301;
- the control loses at 450.5;
- the order is unchanged.

## The Add Habit screen and the Planner: the owner's answers (2026-10-13)

1. **The habit Planner is dropped:**
   > "Currently dropped, its empty structure might be repurposed for something other than habits in the future."

   - Habits no longer use "n a week" or "n a day" (PLANNED). A habit twice a day is two habits, each with its own cue.
   - The structure is kept, not deleted: the PLANNED kind, `core.plan` and `habit_block`'s planner columns stay in the data layer, unused by habits, for a possible later use.
   - This is an owner-accepted exception to §0.1.5, as Tendril's Claude text verbs were. It drops a Tendril feature from habits.
2. **A habit repeats daily, or on chosen weekdays.** Nothing else; rolling ("again N days after the last Log") is not offered for habits.
3. **Adding a habit: both forms are scored, with a control:**
   - the capture line, then the row growing in place with its fields (as an item's page, T2);
   - a dedicated sheet (as Tendril's Add habit).
4. **A habit's reminder is off by default.** When on, it is either at the start of its block or at a set time.

**Owed in the data layer:**
- a HABIT's recurrence is daily or chosen weekdays only;
- PLANNED and ROLLING are not offered for habits, and rows that have them need a migration path;
- a reminder at the block's start or at a set time (both exist in §3.6b and §3.3).

## T3a.2 Adding a habit: scored (2026-10-13)

**Part `addhabit`.** The fields come in the owner's order:
- the name;
- If (the cue);
- Block;
- Energy (Low · Mid · High);
- Repeat (Every day, or chosen days);
- Reminder (off; at the block's start or at a set time);
- Label;
- Notes.

**The 8 options:**
- **form:** in place (the T1.3 capture line takes the name, then the new row grows in place, autosaved, as an item's page) / sheet (all fields, with Cancel and Add pinned at its foot);
- **the If:** free text / suggested anchors as chips plus "Write your own";
- **block:** chips / set by the chosen anchor.

**The walk:** adding "Brush teeth", after breakfast, Morning, Low, every day.

**The control:** Tendril's sheet as it is, with the cue last. It loses at 63, behind seven of the eight options.

| Option | Sum | Taps | Keyboards | Reach | Hidden targets | Lost on leaving | Like an item's page | Clutter, phone / Windows |
|---|---|---|---|---|---|---|---|---|
| **in place, suggest, from the cue** | **47.5** | **4** | 1 | 3.45 | 0 | no | yes | 0.053 / 0.025 |
| in place, suggest, chips | 48 | 5 | 1 | 3.08 | 0 | no | yes | 0.056 / 0.027 |
| sheet, suggest, chips | 50.5 | 6 | 1 | 2.95 | 1 | yes | no | 0.041 / 0.021 |
| in place, text, chips | 52.5 | 5 | 2 | 3.37 | 0 | no | yes | 0.048 / 0.023 |
| sheet, suggest, from the cue | 52.5 | 5 | 1 | 3.02 | 1 | yes | no | 0.042 / 0.021 |
| in place, text, from the cue | 55.5 | 6 | 2 | 3.42 | 0 | no | yes | 0.045 / 0.021 |
| sheet, text, chips | 61 | 6 | 2 | 3.13 | 1 | yes | no | 0.038 / 0.021 |
| sheet, text, from the cue | 64.5 | 7 | 2 | 3.16 | 1 | yes | no | 0.034 / 0.021 |
| control (Tendril's sheet) | 63 | 5 | 2 | 1.72 | 1 | yes | no | 0.042 / 0.021 |

All eight options are on the front; the control is not.

**Reading the table:**
- **The sheet** is calmer and nearer the thumb. But one target sits below its fold, leaving loses the habit, and it is not how an item's page works.
- **Suggested anchors** save a keyboard and set the block for free.

**Recommended: in place, suggested anchors, the block set by the anchor.**

## Routines, and adding a habit as a sentence (owner, 2026-10-13)

**The owner's proposal.** Instead of suggested anchors, which fit only once or twice a day and add to the screen, a habit is added as an open fill-in sentence:
> If/After/Before/When/During [premise] then [habit], daily / days of the week (several), no set time / at [time] / from [start] to [end].

And an "if" can be a parent: a routine the user names (e.g. "Morning routine") holds habits in the user's order. It shows that they belong to one sequence, and how much the series asks of the person, "an invisible 'what to expect' layer". The owner: "a 'complexity' addition to the creation step is worth it if it enhances the user's experience overall."

**Assessed:**
- **The sentence is T1.5 and T1.6's approved "When" sentence pattern.** It is consistent, not new. Defaults are filled (every day, no set time), so the minimum is two blanks.
- **A routine is a behaviour chain:** each step cues the next.
- **The routine's name replaces the block header.** It does not add a layer, and its header can carry a forecast, not history.
- **A user's routine of ordered habits is a routine checklist,** so the strong overlap group O1 (Daily basics) resolves into one concept.

**The owner's answers:**
1. **The routine carries the "if" and the time.** The habits inside are ordered steps that inherit it. A habit outside any routine keeps its own sentence.
2. **Routine checklists merge into routines.** Checklists remain only as one-off lists (packing, shopping).
3. **With the energy filter on, steps above the level are hidden.** The routine stays, and its header says how many steps show ("2 of 3 steps").
4. **The routine header's "what to expect" preview: score the forms.** None, steps, steps with the highest energy, steps with time, against a control.

**Owed in the data layer:**
- **A routine:** a name, its sentence (connective, premise, days, no time, at a time, or from and to), its ordered habits, and a habit's place in at most one routine.
- **The merge with Chronicle's resettable checklists** (`checklist`, `checklist_item`): a routine checklist becomes a routine; a one-off list stays a checklist.
- **A habit's own sentence:** connective, premise, days, time.

The cue field recorded earlier becomes the premise; the block is now set by the sentence's time.

## T3a.1b The Habits list with routines: scored (2026-10-13)

**Part `routines`.**
- **The sample:** two routines and three lone habits:
  - Morning routine (After waking · every day): Make the bed (done), Wash face, Brush teeth, Take meds;
  - Evening wind-down (Before bed · 22:00–23:00): Lay out clothes, Floss, Set the alarm;
  - lone: Shower, Tidy the desk, Put a wash on.
- **The 12 options:** preview (none / steps / steps with the highest energy / steps with time) × sequence (a line / numbers / plain).
- **The axes:**
  - Judgment;
  - Expect (forecast facts in the header, the order marked, and whether the Low-energy drawing says how many steps show);
  - Low capacity (words per unit);
  - Density;
  - Calm.
- **The control:** the routine as a checklist with progress ("1/4 done · 25%"). It loses at 83.5.

| Option | Sum | Forecast facts | Order marked | Words | Clutter, phone / Windows | On the front |
|---|---|---|---|---|---|---|
| none, numbers | 54.5 | 0 | yes | 4.3 | 0.048 / 0.021 | yes |
| steps, numbers | 55.5 | 1 | yes | 4.7 | 0.049 / 0.022 | yes |
| **energy, numbers** ("4 steps · up to Mid") | **59.5** | **2** | yes | 5.5 | 0.051 / 0.022 | yes |
| time, numbers ("4 steps · about 8 min") | 59.5 | 2 | yes | 5.5 | 0.051 / 0.023 | yes |
| none, line | 58.5 | 0 | yes | 4.3 | 0.050 / 0.022 | no |
| none, plain | 61.5 | 0 | no | 4.3 | 0.049 / 0.022 | no |

**What the scores say:**
- **Numbers mark the sequence** more calmly than a joining line, and both beat plain rows.
- **A fuller forecast costs words.** "None" is cheapest because it forecasts nothing, which is the owner's reason for the header.
- **Energy and time forecast equally on the measures.** The energy form names the "mental load" the owner asked to convey, and it matches the energy filter's own words.

**Recommended: energy, numbers.**

**Two changes from the owner (2026-10-13), drawn and rescored:**
- **No kind glyph on the Habits page.**
  > "Since we already are in the Habits page, could the icon/glyph be removed?"

  Every row there is a habit. The mark that tells kinds apart stays where kinds mix (Today, the Day screen, search). Steps keep their numbers, and lone habits line up with the routine headers.
- **The sentence line shows only the parts that are set.**
  > "If a habit has a set time or duration, it could be written next to the if, like days?"

  So the line reads: the if, then the days when chosen, then a set time or a window ("After the walk · 08:30", "Before bed · 22:00–23:00", "When I get home · Mon, Thu"). "Every day" is the default, so it is not written; it had been under Morning routine but not on the lone habits.

Rescored: energy and numbers stays on the front (60.5), and the control still loses (83).

## T3a.1b The Habits list with routines: approved (owner, 2026-10-13)

**Approved:**
- routines with the if-then sentence in the header;
- lone habits with their sentence line above;
- no kind glyph;
- energy chips, High by default;
- Today's Log button;
- done steps fold.

**The forecast is optional:**
> "the energy forecast with numbered steps should be optional, the user can set it to ON in Settings or by editing the page (to be determined). Default is OFF."

- **Default (OFF):** a routine's steps are plain rows under its header, with no forecast.
- **ON:** the header adds "4 steps · up to Mid", and the steps are numbered.
- Read as one switch for both; to confirm.
- Where the switch lives (Settings, or editing the page) is to be decided.

## T3a.2b Adding a habit as an open sentence: scored (2026-10-13)

**Part `addsent`.** It supersedes T3a.2's field form, which is kept here as the baseline.

**The sentence's words are tappable**, as in T1's approved When sheet:
> If/After… [premise] then [habit], [days], [time], plus energy and the routine.

**The 12 options:**
- **form:** the When sheet (fixed height, the sentence pinned at its foot, the chooser above) / the new row growing in place with the sentence inside / T3a.2's fields;
- **energy:** a word of the sentence / chips under it;
- **routine:** a word of the sentence / a row of its own.

**Two walks:**
- "Brush teeth" into Morning routine, Low. The routine sets the if, days and time.
- A lone "After breakfast then floss, Mon Wed Fri, at 08:30, Low".

The taps are walked per path as written in the docstring. The field form's lone walk first left out the days and the time, which every form needs; it was corrected before ranking.

**The control:** Tendril's sheet. It loses at 97.5.

| Option | Sum | Taps (routine / lone) | Reads as one sentence | Like T1's When | Clutter, phone / Windows | On the front |
|---|---|---|---|---|---|---|
| **When sheet, energy and routine as words** | **72.5** | 6 / 14 | yes | yes | 0.033 / 0.021 | yes |
| When sheet, energy chips, routine as a word | 73.5 | 5 / 13 | partly | yes | 0.034 / 0.021 | yes |
| When sheet, energy chips, routine row | 74 | 5 / 13 | partly | yes | 0.036 / 0.021 | no |
| in place, energy chips, routine as a word | 79 | 5 / 13 | partly | no | 0.055 / 0.025 | yes |
| in place, both as words | 79.5 | 6 / 14 | yes | no | 0.053 / 0.025 | yes |
| fields (T3a.2) | 92 | 4 / 13 | no | no | 0.055 / 0.025 | no |
| control (Tendril's sheet) | 97.5 | 6 / 7 | no | no | 0.042 / 0.021 | no |

**Reading the table:**
- **The When sheet** is the calmest form, and it is the pattern already approved for dates and repeats. Its fixed height keeps the sentence in one place.
- **Putting energy and the routine in the sentence** costs one tap each against chips. In return, the whole rule reads back as one line to check.
- **The fields form** is quickest only for a habit going into a routine (4 taps). It never shows the rule as a sentence.

**Recommended:** the When sheet, with energy and the routine as words of the sentence.

## Ifs and routines, one entity (owner, 2026-10-13)

> "From my understanding routines are just IFs with more than one habit under them. Am I mistaken?"

**Not mistaken, and simpler.** The one entity is an if: a connective, a premise, days and a time, holding ordered habits.
- An if with one habit shows as a lone habit.
- An if with two or more habits shows as a routine.
- A routine is never created as such. It appears when a second habit takes an if, and it disappears when only one habit is left on it.
- **Proposed** (to be confirmed by the owner): the same if means the same connective, premise, days and time, chosen from the existing ifs rather than retyped; an optional name; the order set by dragging.

## T3a.2c The New habit sheet: a prototype on the When sheet's pattern (owner, 2026-10-13)

**What the owner rejected in the earlier drawings:**
- Always-present chips of routines and ifs, which "could become numerous and excessively crowd the screen".
- "Put it in", "New routine", "in a routine…".
- The drawings themselves: "None of the screens proposed display the options available once each word is clicked, nor the text boxes for the user to fill in the blanks."

**What the owner asked for instead:**
- "a small line right above the picker sentence, e.g. 'Available IFs'". Choosing from it auto-fills the first part of the sentence, and the sheet grows upward only when needed.
- Consistency with T1.5 + T1.6, minding the different axes.

**Built:** the interactive prototype `docs/screens/t3/habit-prototype.html`, taking the When prototype's own parts:
- the foot anchored and the sheet growing upward only;
- the tappable words;
- the weekday row and its shortcuts;
- the dial with a typed field;
- Undo and Redo, and the readout line.

**New for habits:**
- the blanks are text boxes, sized to their text;
- "Available ifs · 5" opens upward, and choosing one fills the connective, premise, days and time;
- a chosen if's words read dotted, and changing one says it changes the if for its habits;
- the readout says what will happen: "Joins 'After waking' as step 5: 5 habits, shown as a routine", "A new if, with this one habit", or that a typed premise is already an if;
- Add appears once the premise and the habit are written.

The states are rendered from the prototype itself, as `when_page.py` renders the When sheet: `docs/screens/t3/habit/*.png`.

**Scored (part `hsheet`):**
- **The variant:** the blanks as text boxes in the sentence, or as words opening a text box above.
- **The walks:** joining After waking; a new "After breakfast then floss, Mon Wed Fri, at 08:30, Low".
- **The control:** Tendril's sheet, which cannot set weekdays or energy. It loses.

**Two measures were corrected on the way:**
- **The gate:** the "At" chip was 38 dp wide, under 48. It comes from the When prototype, which has the same defect. Chips get a 48 dp minimum here, and the When prototype goes on the consistency-pass list.
- **The stability measure:** it first read the sentence's top, which moves by design as blanks fill and the sentence gains a line. The When rule is the foot's bottom, which now stays at one pixel in every state.

| Variant | Join taps | New-if taps | Foot moves | Clutter |
|---|---|---|---|---|
| **text boxes in the sentence** | **5** | 15 | 0 px | 0.032 |
| words opening a box above | 6 | 15 | 0 px | 0.031 |
| control (Tendril's sheet) | 6 | cannot | n/a | 0.042 |

**Recommended:** text boxes in the sentence. It answers the owner's "text boxes for the user to fill in the blanks" directly, and a chosen if puts the cursor in the habit's box.

**The consistency pass (owner, 2026-10-13: "We will later discuss one consistency pass across screens") will take:**
- Today's Log button against the Habits page's;
- Today showing trackers;
- the forecast option's switch (Settings or editing the page).

## Two owner corrections (2026-10-13)

1. **One writable time box** in the habit sheet and in T1.5 + T1.6's When sheet. The display pill and the typed field merge (decision 17 amended). Checked in the browser: tapping the "to" box makes it the dial's target, and typing sets it.
2. **The 48 dp gate is not blanket:**
   > "The 48 dp minimum cannot be a blanket choice applied to input screens, as it would bulk up every visible element and create an issue in visual priority across different elements."

   **Proposed rule, applied from now on pending the owner's confirmation:**
   - primary actions keep 48 dp (the sentence's words, Add, Log, Done, the bar);
   - a control inside a chooser (a chip, a weekday, the dial's inner ring) needs WCAG 2.2 AA's 24 dp (2.5.8);
   - visual size follows the element's priority, not the gate.

   This is `tiered_small` in `t3_opt.py`. The earlier widening of the habit sheet's chips to 48 dp is withdrawn: the chips match the When sheet's again, and the "At" chip (38 dp) passes the tiered gate.

   The consistency-pass list drops "the When prototype's chips under 48 dp". It is no longer a defect under the tiered rule.

## T3a.2d What the premise box opens, and "+ time" (owner, 2026-10-13)

**The owner, on the prototype:**
> "When tapping the premise, either the available IFs do not open or only the same kind are shown. Score both options."

The axes are the owner's choice: Ease, Duplicate guard, Room with keyboard, Scan load.

**Part `premise`.** The Available ifs line stays in both variants. The walk is in the sentence's order: After, the premise box, then join "waking". Measured with the keyboard up, as a 280 dp block at the foot.

**The control:** the box opens every if, whatever the connective (the prototype as it was). It loses. With the keyboard up its list is cut after three rows.

| Box opens | Taps to join | Typed to join | Duplicate guard | Rows to scan | Sentence in view | Clutter |
|---|---|---|---|---|---|---|
| nothing (A) | 5 | yes ("waking", then the readout says it exists) | no | 0 | yes | 0.034 |
| **the same connective's ifs (B)** | **4** | **no** | **yes** | 3 | yes | 0.044 |

Both variants are on the front:
- **A** is calmer and has nothing to scan.
- **B** joins in one tap less with nothing typed, and shows an existing premise before it is typed twice.

The one-entity model depends on matching ifs: a retyped "waking" makes a second if instead of joining the routine. That makes the guard worth its three rows. **Recommended: B.**

**"+ time" on "at"** (the owner: "'at' lacks the '+ time' button"):
- "at" now takes "+ time" and "− time", as the When sheet's does: "at 08:00 and 20:30".
- Each time is its own writable box.
- **To confirm:** several times on one habit repeat it within the day, close to the "n a day" form dropped with the Planner.

## T3a.2 The New habit sheet: approved (owner, 2026-10-13)

**The owner's answers:**
1. **The premise box opens the ifs of the same connective (B),** with no message when there are none:
   > "B, but with no 'No "..." ifs yet: this one will be the first.' message when no other premise of the same kind exists yet."

   Nothing opens instead.
2. **Several "at" times are kept, with "and" between their boxes** so they read apart from "from–to":
   > "between time boxes there should be an 'and' or '&' to differentiate it from 'from-to'."

   - It is done in the habit sheet and in the When sheet. T1's rendered states are unaffected: none of them shows two times.
   - A habit with several times is **"same habit, shown twice (or more) in screens where time constraints matter"** (Today, the Day screen).
3. **The rest:**
   - **Tap size:**
     > "Tap size is fine on screen, might be adjusted once the app is phone tested."

     The tiered rule stands until the phone test.
   - **The sheet:** "This is the new habit sheet." It is approved: the blanks as text boxes in the sentence, Available ifs above it, B for the premise box, one writable time box per time.
   - **Matching ifs:**
     > "The same premise exists when the user selects the same IF, no need to work around it since the B option solves this."

     Two habits share an if when it is chosen from the list; nothing else matches them.
   - **Order:**
     > "Untimed Habits are in chronological order (older first), and can be dragged to reorder them."

**Asked again:** the optional name for a routine (an if with two or more habits). It would be a title such as "Morning routine" above its if ("After waking"); without it, the if is the header.

**Owed in the data layer, added:**
- a habit's several "at" times, each an occurrence shown on Today and the Day screen;
- an untimed habit's manual order, defaulting to its creation order.

## T3a.1c The Habits list: the optional name, and every if as a header (2026-10-13)

> "Score the Habits screen (not the New habit screen) with the optional name included and showing every habit with an if, against the current proposed screens."

**Part `habits2`.** Every form keeps the forecast OFF (the default), no glyph, the energy chips with High on, Today's Log and the fold. The control is every if as a checklist with progress. It loses at 36.

| Form | Sum | Every habit in one shape | Names in view | Words per row | Header px | Rows seen | Clutter, phone / Windows |
|---|---|---|---|---|---|---|---|
| headers for routines only, **named** | **23.5** | no | 2 | 5.3 | 104 | 8 | 0.047 / 0.021 |
| headers for routines only, no names (approved) | 24 | no | 0 | 4.8 | 68 | 8 | 0.045 / 0.020 |
| every if a header, no names | 24.5 | yes | 0 | 5.3 | 149 | 7 | 0.042 / 0.019 |
| every if a header, named | 27 | yes | 2 | 6.3 | 185 | 6 | 0.043 / 0.020 |

All four forms are on the front, within 3.5 of each other.

**What the scores say:**
- **The name** adds a line per routine (36 px) and a few words, and makes the routines recognisable by the person's own words.
- **Every if as a header** makes every habit one shape and is a little calmer. It costs header space: 149 px against 68, one row fewer in view.
- **Since the name is optional,** "headers for routines only" with and without names are one design: a routine shows its name when the person has written one.

## The options pages fold what was discarded (owner, 2026-10-13)

> "Also remove or collapse all discarded screens."

`toast_opt` takes two lists:
- `PICKED`: a decided part shows its picks, with the options not picked and the control folded under "Not picked".
- `SUPERSEDED`: a superseded part folds whole.

**Applied:**
- **T2:** all six parts show their picks (`t2_opt.T.PICKED`).
- **T3:** the routines, the sheet and the premise box show their picks. Daily basics' first list, adding a habit with fields, and the first sentence fold as superseded. The first T3.1 presence scoring has no options page entry, so it is not drawn at all.
- The scores pages keep every row.

## T3a.1c approved: headers for routines, named (owner, 2026-10-13)

"routines, named":
- An if with two or more habits is a routine, under a header.
- A routine shows the name the person wrote ("Morning routine") over its if ("After waking").
- A routine with no name shows its if as the header.
- A lone habit keeps its if as a small line above it.
- Everything else is as approved: no glyph; energy chips with High on; Today's Log; done steps fold; the forecast with numbered steps an option, OFF by default.

**Owed in the data layer, added:** a routine's optional name, kept on the if.

**T3a Daily basics is complete:**
- the Habits list (T3a.1c);
- the New habit sheet (T3a.2, `habit-prototype.html`).

Next: T3b Measuring (trackers, activities and timers, goals).

## T3b.1 The Trackers list: scored (2026-10-13)

Trackers are what is counted or rated; a habit is yes/no (T3a). The four kinds are Chronicle's: a number with a unit, yes/no, a rating 1-5, a choice. No goal shows on this list: goals are their own T3b screen, and an amount reads plain, never as a fraction (T3.1, Tendril's rule). **[Superseded 2026-10-16, T3b.5]** A goal shows on its Measuring row in words: “20 of 30 min/day” (owner).

**References** (`docs/screens/t3/t3-references.json`, `trackers_list`; screenshots in `_screens-sources/t3/`):
- **Chronicle** (source app), Data tab:
  - each tracker is a card with a kind glyph (# for a number), its name, a line under it, and a filled "+ Log" pill;
  - the line reads "no entries yet", then "1 today · last just now";
  - category headers with a count and a fold;
  - Checklists sit below on the same screen, and a folded Quick add line (typed logs) sits at the top;
  - "+ Log" opens a sheet with six controls: Quick presets with Set, a − value + stepper, Label, Note, When, Save;
  - its New tracker sheet: name; type (Number, Yes / No, Rating, Choice); unit chips; "Set a default value (1-tap logging)"; direction; category.
- **Track & Graph:**
  - two columns of cards: the name, the last time ("1 minuto fa"), never a value, and a + at the corner;
  - graphs and groups are cards in the same grid;
  - + opens a dialog: date, time, the value filled with 1 and the keypad up, label and note folded as chips, then Add.
- **Loop**, a measurable habit:
  - the last 4 days as cells with the amount and unit ("0 glasses");
  - a cell opens a popup with a note and the value on the system keypad.

**The space** (`tools/screens/t3_opt.py`, part `trackers`): 60 options plus the control. Nine placeholder trackers sit under four labels.
- layout:
  - rows: Today's and Habits' rows;
  - grid: Track & Graph's cards.
- what a row says:
  - none: the name only;
  - today: "3 glasses today";
  - last: "last 11:40";
  - today + last: Chronicle's line;
  - spark: today and the last 7 days as small bars, with a day with no reading drawn as a tick.
- what Log does:
  - sheet: Today's Log opens the Log sheet with the usual amount filled in, so 2 taps;
  - default: Log logs the usual amount at once, with a toast offering Change and Undo; a tracker with no usual amount opens the sheet;
  - stepper: − n + on the row for a number with a usual amount; the others keep Log.
- grouping:
  - flat;
  - labels.

**Axes:** T2's practice plus the register (decision 19's defaults):
- Ease: taps to log a usual glass; reach to the first Log.
- Predictable: whether Log acts alike on every row; writes made with no confirming step.
- Glance: the share of rows that say something.
- Judgment: empty-day ticks, fractions, percentages, streaks.
- Find: the rows read on average to find a tracker, a label header counting as one.
- Consistency: rows and Log as Today's.
- Density: rows seen, titles cut, words per row.
- Calm: clutter, Windows' clutter.
- Refs: distance from the three references.

**Control:** a dashboard. Each card shows today against its goal ("3/8 · 38%"), a progress bar, a streak and the 7-day bars; Log goes through the sheet. **It lost:** rank sum 528, last but for nothing, with 52 judgment marks against 0.

**Drawn** (`t3-options.html`): the best of each layout × Log family, plus the leader's family with each thing a row can say. The front holds 40 of 61, because eight axes leave room for many trade-offs.

| Option | Sum | Front | Ease | Predictable | Glance | Judgment | Find | Consistency | Density | Calm | Refs |
|---|---|---|---|---|---|---|---|---|---|---|---|
| rows · none · sheet · labels | 296.5 | ★ | 91.5 | 22 | 55.5 | 24.5 | 15.5 | 10.5 | 45.5 | 16.5 | 15 |
| rows · today · sheet · labels | 327.5 | ★ | 91.5 | 22 | 39 | 24.5 | 15.5 | 10.5 | 62 | 47.5 | 15 |
| rows · last · sheet · labels | 331 | ★ | 91.5 | 22 | 13 | 24.5 | 15.5 | 10.5 | 99.5 | 50 | 4.5 |
| grid · none · sheet · labels | 352.5 | ★ | 61 | 22 | 55.5 | 24.5 | 15.5 | 41 | 84.5 | 24.5 | 24 |
| rows · none · default · labels | 361.5 | ★ | 61 | 83 | 55.5 | 24.5 | 15.5 | 10.5 | 45.5 | 16.5 | 49.5 |
| rows · none · stepper · labels | 388 | ★ | 61 | 83 | 55.5 | 24.5 | 15.5 | 41 | 45.5 | 12.5 | 49.5 |
| rows · today + last · sheet · labels | 389.5 | | 91.5 | 22 | 13 | 24.5 | 15.5 | 10.5 | 111.5 | 96.5 | 4.5 |
| rows · spark · sheet · labels | 397.5 | ★ | 90 | 22 | 31.5 | 51.5 | 15.5 | 10.5 | 108.5 | 53 | 15 |
| grid · none · stepper · labels | 415.5 | ★ | 30.5 | 83 | 55.5 | 24.5 | 15.5 | 41 | 84.5 | 22.5 | 58.5 |
| grid · last · default · labels | 427.5 | ★ | 30.5 | 83 | 13 | 24.5 | 15.5 | 41 | 122 | 56.5 | 41.5 |
| control | 528 | | 61 | 22 | 13 | 61 | 46 | 41 | 147 | 122 | 15 |

**What the scores say:**
- **Labels win on Find:** 4.1 rows read on average against 5.0.
- **Rows win on Consistency and Density:** 9 rows seen against 7 cards.
- **What a row says** is the one real trade:
  - The name alone is calmest (clutter 0.033), but says nothing.
  - "today" leaves the three trackers with nothing today bare.
  - "last" says something on every row.
  - "today + last" doubles the words (5.4 a row).
  - The spark puts 15 empty-day ticks on screen, which counts as judgment.
- **What Log does** trades Ease against Predictable:
  - default and stepper log in 1 tap, but act differently on trackers with no usual amount, and write with no confirming step;
  - sheet always opens the sheet, at 2 taps.
- Today's Log button is the same pill in every option but the stepper. What Today's Log does on a counted row is decided here too, for the consistency pass.

Found on the way: `.tgrid` and `.trow` were already used by other scorers' styles; the cards collapsed to two. They are now `.kgrid`, `.krow` and `.kcard`.

Status: **scored, awaiting the owner's pick.**

## T3b.1b The Measuring list, taps first (2026-10-13)

The owner: trackers belong to P4 Measuring, "one of the screens that can be busy in exchange for least taps to log data or start a timer". T3b.1 is superseded.

**The owner's answers:**
- Score one merged list (trackers and activities, with ▶ / ■ on an activity's row) against two screens.
- A stray tap's write is an axis (Recovery).
- Today's tracker rows wait for the consistency pass.
- Judgment marks stay an axis.

**The space** (`t3_opt.py`, part `measure`): 160 options plus the control.
- scope: merged / apart;
- layout, what a row says and grouping: as T3b.1;
- Log: sheet / default / stepper / **inline**, a control per kind on the row:
  - "+ 1 glass" for a number with a usual amount;
  - Yes for yes/no;
  - the five ratings as chips;
  - the two most recent choices as chips, then …;
  - a number with no usual amount keeps Log.

**The walk:** a usual glass of water; 7.5 hours of sleep; Mood 4; Headache yes; Commute by bike; starting and stopping the Reading timer. A target out of view adds a scroll.

**Axes:**
- Taps (mean over the walk);
- Reach (mean Fitts over the walk's targets);
- Recovery (the share of logs written by one tap with no confirming step);
- Glance (rows that say something; a running timer shown);
- Judgment;
- Find;
- Refs.

**Gate:** no title cut; primary targets at 48 dp, chips at 24 dp. 16 options are out, all for cut titles.

**Found on the way:** reach to Water's Log alone put the control on the front, because its progress bar had pushed that one button nearer the thumb. Reach now averages the whole walk.

**The control is still on the front (the gate fails), and the reason is the weighting:**
- Recovery is exactly the price of fewer taps.
- Refs rewards the sheet, which all three reference apps use.
- With Calm and Density dropped, nothing charges the dashboard for its busyness.

Under equal weights a sheet leads again (merged · grid · last · sheet · flat, 2.5 taps).

**Taps-led previews** both pick **merged · grid · last · inline · labels**, at 1.67 taps against the control's 3.0:
- the fewest taps first (within 0.17), the other axes breaking ties;
- or Taps counted twice, with Refs dropped.

**The owner's weighting (2026-10-13):**
- **Fewest taps first:** only options within 0.17 taps of the best (one tap in the six-entry walk) reach the front; the other axes break ties among them (`T.LEAD`).
- **Refs is information only** on Measuring screens: shown in the tables, not ranked (`T.REFS_INFO`).

**Result:** the control (3.0 taps) lost. The front has three options, all merged, cards, a control per kind:

| Option | Taps | Rank sum | Reach (bits) | Find | Note |
|---|---|---|---|---|---|
| merged · grid · last · inline · labels | 1.67 | 387.5 | 3.05 | 4.33 | every row says when it was last logged |
| merged · grid · spark · inline · labels | 1.67 | 424.5 | 2.91 | 4.33 | 9 empty-day ticks in view |
| merged · grid · none · inline · flat | 1.50 | 547.5 | 3.03 | 6.5 | the names only; one scroll fewer |

Status: **scored, awaiting the owner's pick.**

## T3b.1c The Measuring list, scroll counted (2026-10-13)

The owner: fewer taps made the cards taller, which "increases the amount of scrolling needed to find the desired element and ... hides a lot of trackers that then need to be searched for".

**Why T3b.1b missed it:**
- Taps added at most one scroll per entry, over six entries near the top.
- Find read rows in list order, whatever their height.

**Changed:**
- **Taps:** every item's typical log, weighted by how often it is logged, plus the scrolls to bring its control into view from where it sits (a page is the list area's height), or a search (3) when cheaper. Folded labels add the tap that opens one.
- **Overview** replaces Find: the share of items in view, or behind a label header in view, and the screens the list spans.
- **Sizes:** scored with 12 items and with 30 (owner); the worse rank counts (`max:` axes in `toast_opt.ranked`).
- **Weights:** the logging frequencies are a placeholder profile (Water 6 a day … Weight 0.15). They are an assumption, not a measurement.

**New options (owner):**
- compact rows, where rating and choice chips fold into the row;
- folding labels, all closed at first, each with its count;
- most used first.

Log is narrowed to sheet and inline, because default and stepper cannot reach a taps-led front. The spark is dropped (it lost on Judgment). That leaves 288 options; 24 are gated out for cut titles.

**Found on the way:** the lead rule "within 0.1 taps of the best at both sizes" left the front empty: the best at 12 (merged · rows · flat · recent, 1.44) and the best at 30 (apart · grid · flat · recent, 2.00) are different designs. The lead is now the worse shortfall from each size's best, within 0.1 of the least.

**Result:** the control lost. The front holds seven options, all flat · most used first · inline:

| Option | Taps 12 / 30 | In view 12 / 30 | Says | Rank sum |
|---|---|---|---|---|
| apart · grid · last | 1.61 / 2.02 | 89% / 36% | every row | 905 |
| merged · compact · none | 1.60 / 2.24 | 83% / 33% | names only | 923 |
| merged · grid · last | 1.50 / 2.16 | 67% / 27% | every row | 1080 |
| apart · grid · none | 1.61 / 2.00 | 89% / 36% | names only | 1093 |
| merged · grid · today | 1.50 / 2.15 | 67% / 27% | 88% of rows | 1138 |
| merged · rows · none | 1.44 / 2.15 | 75% / 27% | names only | 1212.5 |
| merged · grid · none | 1.50 / 2.15 | 67% / 27% | names only | 1258.5 |

**The trade the owner raised stays open:**
- At 30 items, every leader shows about a third of the list.
- Folding labels show everything (100%), but every log pays the tap that opens its label (2.5–2.6 at 30).

**The owner's answers:**
- Score the hybrid: the most used open at the top with their controls, the rest under folded labels with counts.
- Score all three ways of choosing the open ones:
  - **fit:** as many as fit one screen above the labels;
  - **6:** the 6 most used;
  - **pinned:** six the person pins, scored as the 6 most used.

**Added with them:** Predictable, which is whether items move on their own as use changes. That covers most used first, and a hybrid whose open ones are chosen by use. Without it, 6 and pinned would score the same. It breaks ties only. There are now 576 options, 48 of them gated out for cut titles.

**Result:** the control lost. The front holds eleven options, all flat with controls on the row; manual order joins it, because it does not move. The hybrids miss the lead by 0.09 to 0.19 taps a log:

| Option | Taps 12 / 30 | In view 12 / 30 | Spans at 30 |
|---|---|---|---|
| hybrid fit (apart · rows · none · recent) | 1.78 / 2.28 | 100% / 100% | 0.97 screens |
| hybrid 6 (apart · rows · none · recent) | 1.69 / 2.33 | 89% / 64% | 1.24 |
| hybrid pinned (apart · rows · none · manual) | 1.71 / 2.33 | 89% / 73% | 1.24 |
| front leader (apart · grid · last · flat · manual) | 1.66 / 2.18 | 89% / 36% | 2.45 |
| fewest at 30 (apart · grid · none · flat · recent) | 1.61 / 2.00 | 89% / 36% | 2.35 |

**The trade:** the fit hybrid costs about 0.1 to 0.2 taps more a log (one more tap every 5 to 10 logs, on the rare items behind a label). For that, the whole list sits on one screen at both sizes.

**The owner widened the lead to 0.25 taps a log** (one tap more in four logs). The front now holds 32 options, with the hybrids leading:

| Option | Taps 12 / 30 | In view 12 / 30 | Spans at 30 | Moves |
|---|---|---|---|---|
| apart · rows · last · hybrid fit · recent | 1.83 / 2.39 | 100% / 100% | 0.91 | yes |
| apart · grid · last · hybrid pinned · manual | 1.72 / 2.37 | 89% / 73% | 1.22 | no |
| apart · grid · none · hybrid pinned · manual | 1.71 / 2.37 | 100% / 82% | 1.15 | no |
| apart · grid · last · flat · manual | 1.66 / 2.18 | 89% / 36% | 2.45 | no |
| merged · compact · last · flat · recent | 1.65 / 2.31 | 75% / 30% | 3.09 | yes |

"last" and "today + last" tie: nothing here counts words.

**Merged hybrids fall outside the lead** (2.68 at 30; best 2.00):
- the activities lengthen the list;
- a timer behind a folded label pays its tap twice, to start and to stop.

So every hybrid leader is apart: trackers here, Activities one tap away.

**T3b.1c approved (owner, 2026-10-13): apart · rows · last · inline · hybrid fit · most used first.**
- **The Trackers screen holds trackers only.** An "Activities ›" row opens the Activities screen, where ▶ / ■ are (T3b's next screen).
- **The most used trackers sit open at the top**, as many as fit one phone screen above the folded labels, each with its control:
  - "+ 1 glass" for a number with a usual amount;
  - Yes for yes/no;
  - the five ratings as chips;
  - the two most recent choices, then …;
  - Log (the sheet) for a number with no usual amount.
- **The rest sit under their labels**, folded, each label with its count.
- **Each row says when it was last logged** ("last 11:40").
- **A one-tap log writes at once**, and a toast offers Undo.

**Owed in the data layer, added:**
- a tracker's usual amount (Chronicle's default value) and usual answer for yes/no;
- a choice tracker's most recent choices;
- the logging frequency or recency that orders the list and fills the open top;
- which labels are open, as device state.

**For the consistency pass:** Today's tracker rows against these controls (owner: decided there).

Next: T3b.2 Activities (timers: where running timers show, several at once, the 12-hour question, editing a session).

## T3b.2 The Activities list (2026-10-13)

Taps first, as T3b.1c: within 0.25 a log, at 12 and 30 activities, the worse counting.

**The owner's answers:**
- **Axes for where a running timer shows** (T3b.3, next): taps to stop it, forgotten-timer risk, Today's calm, consistency.
- **Sessions:** half live, half added afterwards.
- **Running timers:** score every place for them in the list.
- **Chronicle's "Last used"** is an addition, to be named differently. Here it is drawn as "Same as last". It is Break Down Timer's timed run: a length and chimes at fractions of it, remembered per activity. In Chronicle it is the Start button's menu: Start now, and Last used (or Last used…, the planner, when there is none).

**The space** (`t3_opt.py`, part `acts`): 576 options plus the control.
- layout: rows / grid;
- says: last / today + last;
- arrange: flat / most used first / labels / the hybrid (Trackers' pick);
- running: pinned at the top / in place / a strip above the list;
- a past session: the activity's page / a "+ time" chip on the row / typed into the capture line;
- Same as last: a ▾ menu on ▶ / its own "↻ 25 min" chip / ▶ starts it (▾ holds Start now) / the page only.

**The walk:** how often a live start uses Same as last is unknown, so it is scored at 25% and at 75%, the worse counting. The frequencies are a placeholder profile.

**Result:** the control lost. 156 options are gated out, nearly all for cut titles: two chips beside ▶ squeeze a long name. The front holds 8 options:
- **every one adds a past session through the capture line;**
- **every one shows Same as last as its own chip.**

| Option | Taps 12 / 30 | In view at 30 | Moves | Rank sum |
|---|---|---|---|---|
| grid · last · flat · strip | 2.65 / 2.99 | 27% | no | 1205.5 |
| rows · last · hybrid · strip | 2.81 / 3.03 | 100% | yes | 1294.5 |
| rows · last · most used · top or place | 2.59 / 3.09 | 30% | yes | 1382.5 |
| grid · last · most used · strip | 2.56 / 2.86 | 27% | yes | 1402 |

"last" and "today + last" tie, as in T3b.1c. The hybrid with a strip is the one like Trackers' pick.

Status: **awaiting the owner's pick and the name for "Same as last".**

## T3b.1d Trackers and activities as one Measuring list, and T3b.4 the Paced timer (2026-10-14)

**The owner:**
- In Chronicle, trackers and activities were both Data; the names only said how each is measured (timers or logs; "water cannot be a timed activity"). They belong on one screen.
- T3b.1c and T3b.2 re-used the same examples, which showed they were one list scored from two sides.
- T3b.2 is superseded before its pick, and T3b.1c's pick shaped T3b.1d's space.

**The owner's answers:**
- **No data-layer change:** charts still need discrete readings and continuous spans.
- **Sizes:** 12 and 40 items (28 logged, 12 timed).
- **Re-score everything:** the full space, 10,368 options. `toast_opt.run_part` now scores in threads (`SCREENS_WORKERS`), and `screen_score`'s temp names carry the thread id.
- **The Paced timer:** Chronicle's "Last used" was misnamed. It is a more sophisticated kind of tracking: a beginning and an end, planned pauses, and the last interval remembered per activity. It is re-compared with Break Down Timer and scored as T3b.4.

**T3b.1d's walk:** T1.3's capture line is always there ("water 2", "Studying 40 min": 3 actions, no scroll), so an item costs the cheaper of its row and the capture line. Timed items: half live (plain or Paced, 25% and 75%), half afterwards.

### T3b.4 The Paced timer sheet

**Break Down Timer** (de.jepfa.bdt, captured 2026-10-14, screenshots in `_screens-sources/t3/bdt-*`):
- presets cycle with ‹ ›, with a pin for the default;
- a length / finish-time switch of two icons;
- a 60-slice ring: a tap toggles a numbered break, labelled with its time ("30 min", or a clock time in finish mode);
- the length is set through the system clock picker;
- Start's ▾ holds Repeat once / forever / No repeat;
- its breaks are instants (chimes).

**The owner's answers:**
- pauses of both kinds: a chime, or a rest with a length;
- the run set by length, by finish time, or from a later start;
- axes: Taps, Ease, Precision, Consistency with When, and target size as a gate;
- every way of placing pauses scored.

**The space** (part `pace`):
- setting the run: a switch / a sentence like When / fields;
- placing pauses: ring / line / presets / sentence / ring + presets / line + presets.

That is 18 options. The control is Break Down Timer as it is.

**The walk:**
1. 25 min, a chime halfway;
2. until 15:30, a chime every 15 min;
3. from 14:00 to 15:30, a 5-min rest in the middle.

**Result:**
- The control lost. Run 3 cannot be made in Break Down Timer: no later start, no rests.
- **Every ring option is gated out:** a 240 dp ring gives 12.6 dp of arc a slice, against a chooser's 24 dp floor. Break Down Timer's own ring has the same problem: it measures 12.6 dp, not gated (a gated control would not count as beaten).
- The front holds 9:

| Run · pauses | Taps | Keyboards | Exact minute (step) | Like When | Rank sum |
|---|---|---|---|---|---|
| fields · sentence | 19 | 2 | yes (1 min) | 1 | 30.5 |
| sentence · sentence | 14 | 5 | yes (1 min) | 2 | 31.5 |
| switch · sentence | 13 | 5 | yes (1 min) | 1.5 | 33 |
| sentence · line + presets | 12 | 4 | yes (1 min) | 1 | 38 |
| switch · line + presets | 11 | 4 | yes (1 min) | 0.5 | 41 |
| sentence · presets | 12 | 4 | no (9.4 min) | 1 | 50 |
| control (Break Down Timer) | 19 and run 3 impossible | 0 | no (2.5 min) | 0 | 49.5 |

Status: T3b.4 scored.

### T3b.1d result (2026-10-14)

**The run:**
- 10,368 options plus the control, all scored.
- 1,008 gated out, nearly all for cut titles.
- The control lost (2.52 / 3.19 taps).
- Scored through one kept-open browser (`tools/screens/cdp.py`), after a session end and the owner's CPU concern stopped the cold-start runs. 40 of 40 sampled options were identical across the two paths.

**The front holds 82 options**, within 0.25 taps a use of the best at both sizes. Every one has:
- **controls on the row** (inline);
- **the Paced timer's last interval as its own chip** ("↻ 25 min").

Most put running timers in **a strip at the top** (52 of 82), and **most used first** (64 of 82).

**How a past session is added does not move the score.** T1.3's capture line is always there and is the cheaper way, so page / row / capture tie. Whatever is chosen, the capture line is the path. "last" and "today + last" also tie: nothing counts words.

| Option | Taps 12 / 40 | In view 12 / 40 | Spans at 40 | Moves | Rank sum |
|---|---|---|---|---|---|
| grid · last · hybrid fit · most used · strip | 1.60 / 2.39 | 100% / 100% | 0.92 | yes | 30431 |
| rows · last · hybrid fit · most used · strip | 1.66 / 2.38 | 100% / 100% | 0.92 | yes | 31485 |
| grid · last · hybrid pinned · own order · strip | 1.66 / 2.31 | 75% / 38% | 1.41 | no | 35126 |
| control (dashboard) | 2.52 / 3.19 | 67% / 20% | 4.45 | no | lost |

**The leaders are the Trackers pick (T3b.1c: rows · last · inline · hybrid fit · most used) with the activities merged in,** running timers in a strip, and the Paced timer chip. Rows and grid are within 0.06 taps of each other.

**What "page" and "row" were** (asked by the owner):
- They are how a past session is added: on the activity's page, or a "+ time" chip beside ▶.
- They drew alike because the open top at 12 items holds only logged trackers; the chip appears only on timed rows (10 of them at 40 items).
- They score alike because the capture line is never slower.
- So the chip only adds width; page (with the capture line) is chosen.

**T3b.1d approved (owner, 2026-10-14): rows · last · inline · hybrid fit · most used · running strip · page · Paced chip.**
- One **Measuring** screen for trackers and activities.
- **Running timers in a strip at the top**, each with ■.
- **A "Recent" section** (the owner: it "needs to be collapsible like other labels, otherwise it always holds a part of the screen busy"):
  - the most used, as many as fit one screen;
  - **under its own collapsible header**, with its count, like every label.
- **Each row:**
  - says when it was last logged or run;
  - carries its one-tap control: "+ usual" / Yes / rating chips / recent choices / Log for a number with no usual amount;
  - a timed row has ▶ and its Paced timer's last interval as a "↻ 25 min" chip.
- **Every other item under folded labels** with their counts.
- **A past session:** the capture line ("Studying 40 min"), or the activity's page.

**Taken with it** (not asked):
- **Recent is a shortcut, not a place.** Its items also stay under their own labels, so folding Recent hides nothing (Health counts 12 with Water, not 11).
- **Recent starts open, and its state is remembered**, as the labels' is (device state).

**What the header costs, measured:**
- It takes one row, so one item fewer fits open: 2 at 12 items, 1 at 40.
- Taps rise from 1.66 / 2.38 to 1.75 / 2.44.
- Overview stays 100% at both sizes, and the list still spans 0.91 of a screen at 40.
- With Recent folded, its items cost the label's one tap, as any other.

**Owed in the data layer, added:**
- the logging frequency or recency that fills Recent;
- Recent's and each label's open state (device state);
- a Paced timer's remembered run per activity (what it keeps is asked with T3b.4).

**Superseded:** T3b.1c's separate Trackers screen (its pick lives on inside T3b.1d) and T3b.2's separate Activities list.

Status (then): **T3b.1d approved; T3b.4 (the Paced timer sheet) awaiting the owner's pick.**

### T3b.4 re-scored, a trial page, and T3b.4b where the timer lives (2026-10-14)

The owner asked for an interactive page to judge the Paced timer sheet, and set its axes:
- **Taps counted live, time to finish, errors and fixes;** Ease and Precision rated by the owner.
- **Consistency with When stops at the run's sentence.** It does not cover the pauses or the timer after the selection.
- **Tasks:** the scored walk's three runs, repeating the remembered run, and changing one pause.
- **Sheets:** the four best and Break Down Timer; every mode × place shown as an image.
- **Results** shown beside the scores, not replacing them.

**Two fixes to T3b.4's scoring:**
- the pause sentence no longer earns When credit (the owner's ruling above);
- the line was drawn with every mark and label at its left edge (`left:50%%` in a string never %-formatted), so its reach was measured on a broken drawing.

**Re-scored front, by rank sum** (the controls lost):

| Run · pauses | Taps | Keyboards | Step | Like When | Rank sum |
|---|---|---|---|---|---|
| sentence · sentence | 14 | 5 | 1 min | 1 | 33.5 |
| sentence · line + presets | 12 | 4 | 1 min | 1 | 36 |
| fields · sentence | 19 | 2 | 1 min | 0 | 37 |
| sentence · line | 20 | 4 | 1 min | 1 | 37.5 |
| switch · sentence | 13 | 5 | 1 min | 0.5 | 38.5 |
| switch · line + presets | 11 | 4 | 1 min | 0.5 | 39.5 |
| control (Break Down Timer) | 19, run 3 impossible | 0 | 2.5 min | 0 | 49.5 |

**The trial page** `docs/screens/t3/pace-try.html` (built by `tools/screens/pace_try.py` from `pace_try.tmpl.html`; drawings by `pace_imgs.py` through one kept-open browser):
- the first four rows above and the control, working: the sentence with a keypad, the fields with hour and minute grids, the line (tap to add, drag to move, tap a mark to change it), presets, and Break Down Timer's ring and pickers;
- six tasks: runs 1–3, repeat with ↻ remembering the whole run, repeat with ↻ remembering the interval only, and moving one pause;
- Start checks the run against the task, within half a minute for a pause (a line snaps to minutes). A wrong Start counts as an error and says what differs;
- taps and keystrokes are counted apart, as the scored walk counts a keyboard opened, not its keys. Scripted trials came within 2 taps of the walk (16 / 14, 14 / 12): the page also counts Start;
- results are kept in the viewer's browser and copied out as JSON.

**T3b.4b Where the Paced timer lives** (part `paceplace`). A sheet that stays up while the timer runs keeps the rest of the app out of reach (owner). The owner's axes:
- App free while running;
- Taps to reach (from Measuring to Start, and back on the list) and to return (from Today to Pause and Stop);
- Run seen elsewhere (the time left and the next pause, without a tap).

The control is Break Down Timer's own full screen.

The space:
- **place:** a sheet that stays up, a sheet to set and the strip to run, the activity's page, its own screen, the Measuring row;
- **elsewhere:** none, or a mark in every header (the time left; the next pause doesn't fit beside a title).

The notification is Android's, the same for every place, so it isn't counted.

| Place · elsewhere | App | Reach + return | Seen | Rank sum |
|---|---|---|---|---|
| sheet to set, strip to run · mark | free | 1 + 1 | 1 of 2 | 14.5 (front) |
| the Measuring row · mark | free | 1 + 1 | 1 of 2 | 14.5 (front) |
| the activity's page · mark | free | 2 + 1 | 1 of 2 | 20 |
| its own screen · mark | free | 2 + 1 | 1 of 2 | 20 |
| the Measuring row · none | free | 1 + 2 | 0 | 22.5 |
| a sheet that stays up | blocked | 2 + 0 | 0 | 28 |
| control (Break Down Timer's screen) | free | 2 + 3 | 0 | 30.5 |

The mark decides most of this. It overlaps the open item "where running timers show" (Today strip, notification, bar mark, Measuring only), which is still to be scored with its own axes.

Status (then): **T3b.1d approved; T3b.4 awaiting the owner's trial and pick; T3b.4b scored.**

### T3b.4 on the When sheet's pattern (owner, 2026-10-14)

> "The sentence is not pinned to the bottom and the sheet does not grow upwards only when needed, this is a consistency issue"

**The pattern, as in T1's When sheet and T3a.2c's habit sheet:**
- Cancel, the title and the action (Start) on top;
- the sentence and its readout pinned in the foot, with Undo and Redo;
- each chooser opening above the foot, so the sheet grows upward only while one is open: the keypad, the Where list, the fields' hour and minute grids, and the line or presets.
- **The placer becomes a chooser.** In the line and presets variants, a "with [1 pause]" word in the sentence opens it, as the When sheet's time word opens the dial. That costs one tap per run that places a pause, and the walk counts it.

**Checked in the browser:** the foot's bottom stays at 720 px in every state of every sheet; only the sheet's top moves.

**Two measurement fixes on the way:**
- `screen_score._edge` read `--dump-dom` in the locale's cp1252. The control's text-presentation selector (U+FE0E, added for greys) is a byte cp1252 cannot decode, and the measure failed. The DOM is now read as UTF-8.
- **The control reached the front through Ease:** run 3, which it cannot make, was scored with no keyboard. An impossible run now counts the worst keyboard count any sheet needs for it, and the control loses (47).

**Re-scored front, by rank sum:**

| Run · pauses | Taps | Keyboards | Mean reach | Step | Like When | Rank sum |
|---|---|---|---|---|---|---|
| sentence · sentence | 14 | 5 | 2.006 | 1 min | 1 | 31 |
| switch · sentence | 13 | 5 | 2.054 | 1 min | 0.5 | 33.5 |
| fields · sentence | 19 | 2 | 1.927 | 1 min | 0 | 34 |
| sentence · line + presets | 15 | 4 | 2.714 | 1 min | 1 | 36 |
| sentence · line | 23 | 4 | 2.312 | 1 min | 1 | 39 |
| control (Break Down Timer) | 19, run 3 impossible | 2 | 2.003 | 2.5 min | 0 | 47 |

**What changed:**
- Reach is worse for every sheet, because Start moved to the top row. That is the price of the pattern.
- The placers lost the most, because of the extra tap.
- The trial page's four sheets are now sentence · sentence, switch · sentence, fields · sentence and sentence · line + presets. The page gained the For | Until | From…to switch.

Status (then): **T3b.1d approved; T3b.4 (When pattern) awaiting the owner's trial and pick; T3b.4b scored.**

### T3b.4c The Paced timer sheet around a clock face (owner, 2026-10-15)

> "I would like to avoid few fixed presets and many chips to display time, rather, the round clock-face could be used instead, as a more intuitive option. … the circle in Break Down Timer lets the user pick breaks by selecting the slices on the screen, regardless of presets. Are there other real world screen examples that could inform our choices for this?"

**What T3b.4 taught about taps:** the saving came from a repeating rule ("every 15 min" places 9 chimes in 2 taps), not from presets. The ring lost on target size (12.6 dp slices), not on taps.

**References** (captured 2026-10-15, geometry only, `_screens-sources/t3/ref2/`; two captures holding the owner's own alarms and timers were deleted unread):

| App | How a run and its pauses are set | Taken |
|---|---|---|
| Break Down Timer (installed) | the ring is the run, 60 slices; a tap places a break | slices 14 dp at the rim, 10 dp mid-depth: tapping needs fewer, larger slices |
| SimpleReminder (installed) | Android's two-ring 24-hour dial (224 dp, 40 dp selector); the minute dial labelled every 5, dragged to any minute; a keyboard switch | the drag ring; the When dial's own pattern |
| Time Planner (installed) | start and end boxes (typed, a dial switch) over a two-handle range slider across 24 h | the timeline's two handles, with boxes for exactness; 0.2 dp a minute across a day, so the window must fit the run |
| Zazen (installed for this, MIT, 2.5 MB) | a length stepper; one interval bell per dialog on a 1-minute slider, with its sound; a typed repeating bell | a pause's kind chosen with it; a repeat landing on the end skipped |
| Goodtime (installed for this, 4.5 MB) | focus 25, break 5, long break 15, sessions 4 as typed boxes; gestures on the running timer | rhythm-first input; break time earned in stopwatch mode |
| Meditation, nyxkn (installed for this, 19.4 MB) | length from a list; one repeating interval in settings | the minimum |
| OnePlus Clock | wheels; saved named timers | the presets the owner wants to avoid |

**The owner's axes:** customization; clarity, legibility and ease (target size as a gate); consistency with When (at least partial); fewest taps; overview at a glance; recovery; long runs; the input type and order.

**The space** (part `pace3`, 82 options):
- **run:** typed in the When sentence's boxes, or dragged: the arc's ends on the face, a run ring's length swept, the timeline's two handles;
- **placer:** the real clock face (the When dial) / a ring of 24 slices / a drag ring / segment tabs / a timeline / the sentence;
- **exact:** the placer alone, or with the pauses also as words with typed boxes (each step takes the cheaper way);
- **rhythm:** none, or one rhythm word ("every [15] min", "rest [10] every [60] min");
- **face:** a chooser opened by the pauses word (the When pattern), or shown while the run has pauses. This was added after the control reached the front through Recovery alone (owner).

**The walk:**
- runs: (1) 25 min, a chime halfway; (2) until 15:30, a chime every 15 min; (3) from 14:00 to 15:30, a 5-min rest in the middle; (4) 4 h, a 10-min rest every hour;
- recovery: move run 1's chime 5 min, then delete it.

**How each axis is measured:**

| Axis | Measured as |
|---|---|
| Taps | taps and drags over runs 1–4 |
| Customization | impossible steps; the finest step on a 150-min run |
| Ease | keyboards, drags, mean reach |
| Clarity | controls in view at rest; a closed chooser counts none |
| Consistency | the run like When; the When pattern |
| Overview | the share of the face a run takes |
| Recovery | taps to move a pause, then delete it |
| Long runs | run 4 possible; its step |
| Order | changes of input type (tap, drag, typing) |

**Order is measured by switches alone.** Every sheet takes a rest's kind and length before its place, so counting inversions would give every option the same number.

**Fixes on the way:**
- **The walk had left out the tap that opens a chooser face.** It now counts one per task that uses the face.
- **The control kept the front through measures its impossible steps left at nothing.** An impossible step now counts the worst any sheet needs for one step on every measure: 9 taps, 2 keyboards, 9 drags, 3 switches.
- **Clarity first counted only the drawing's tagged targets.** It now counts each face's own slices, tabs, ring or line.
- **Drawing defects** that gated options were fixed: a 12 dp "+", the segment's box wrapping, and the control drawn with the wrong styles.

**Result:**

| # | Option (best of each placer) | Rank sum | Taps | Kb | Drags | Recovery |
|---|---|---|---|---|---|---|
| 1 | timeline · run dragged on two handles · words beside · face shown | 435 | 16 | 1 | 10 | 3 |
| 2 | ring of 24 slices · typed · words · chooser | 451 | 20 | 6 | 0 | 4 |
| 7 | segment tabs · typed · words · chooser | 472 | 19 | 7 | 0 | 4 |
| 8 | drag ring · typed · words · chooser | 473.5 | 20 | 6 | 3 | 4 |
| 14 | the sentence, with the rhythm word | 488.5 | 17 | 7 | 0 | 4 |
| 34 | real clock face · arc dragged · words · rhythm word · chooser | 536 | 18 | 2 | 5 | 4 |
| — | control (Break Down Timer) | 805.5 | 50, 3 steps impossible | 6 | 27 | 3 |

**Reading the result:**
- **The best placers all win with the words beside them.** The words make the exact steps (every 15 min, a 10-min rest, a later start), and the face gives the overview and the quick taps.
- **The real clock face loses** on overview (a 25-min run is 3.5% of a 12-hour face), on reach, and on its 12 hour targets.
- **A shown face** wins Recovery and Order, at the When pattern's cost.

**The trial page** `docs/screens/t3/pace-try.html` (rebuilt):
- **Sheets:** the best of the four top placers, the real clock face, and the control, all working.
- **Times:** every task follows the time Begin is pressed. Runs 1–4, repeat (whole run, interval only), moving a pause and removing one.
- **Counts:** taps, keystrokes and drags counted apart.
- **Mechanics, from the references:**
  - the timeline's window fits the run, holds still during a drag, and grows when an end is held at its edge;
  - a dragged end snaps to the nearer of the clock's and the run's 5 minutes;
  - tabs cover the whole run, the last one shorter;
  - the clock face places a pause by hour, then minute (drag or tap).
- **Checked:** 19 scripted trials, each correct on Start; Break Down Timer fails run 3, as it must.

**T3b.4 is superseded by T3b.4c.** Its sentence and the When pattern live on in it.

Samples left on the phone: Zazen, Goodtime and Meditation (installed for this); one empty day schedule in Time Planner. To be removed when T3's survey ends, with the others.

Status (then): **T3b.1d approved; T3b.4c scored, trial page rebuilt: awaiting the owner's trial and pick; T3b.4b scored.**

### T3b.4d A real dial for times; the ring as the whole run, for pauses as fractions (owner, 2026-10-15)

**The owner's trial of T3b.4c:**
- across five sheets, 1 drag in total: every run was typed;
- the drag ring cost 19 taps and 5 fixes on run 1, and the clock face 2 errors;
- Break Down Timer was marked "can't" on every task.

**The owner's reasons:**
1. With the sentence alone, numbers are typed with the phone's keyboard, not a keypad drawn on the screen.
2. With a clock face, the boxes stay writable, but a tapped box opens a real dial at once: until and from–to set hours first, then minutes; a length on one face, hours on the outer ring and minutes on the inner one, adding up (1 h + 30 min = 1 h 30). Intervals are reworked around fractions.
3. "The ring, in Break Down Timer especially, represents not 60 min but fractions of however long the timer is, no matter if it's 10 hours or 10 minutes." In T3b.4c the run was always a slice of something else (12 hours, a window, fixed tabs), "which is completely arbitrary and make it impossible for the user to adopt the visual selector over the sentence".
4. The control lacked Break Down Timer's presets, so every break had to be placed by eye, which the real app never asks of you. A control weaker than the real app proves nothing.

**The owner's answers:**
- the ring divided three ways, all scored: a chosen split, fraction presets, a drag snapping to fractions;
- rests as a span or as a point plus a length, both scored;
- the 24-hour two-ring dial;
- the eight axes, plus length-independence and visual adoption.

**Break Down Timer's presets** (from the 2026-10-14 captures, `_screens-sources/t3/bdt-0*`): a "Break presets" bar cycled with ‹ › ("1/2" places one break halfway), with a pin. The full list is assumed (1/2 1/3 1/4 1/5 1/6 1/8 1/10 1/12): cycling it on the phone would overwrite the run set there.

**The space** (part `pace4`, 50 options): time typed or by the dial × pauses by the sentence or the ring; the ring by division (chosen / presets / snap) × rest (span / point) × words beside × face (chooser / shown). The walk is T3b.4c's, with run 2's chimes as tenths of the run and the recovery moving a chime to 0.7 of it.

**Result** (the control lost at 564.5):

| # | Option | Rank sum | Taps | Kb | Drags | Without the keyboard |
|---|---|---|---|---|---|---|
| 1 | dial · ring · snap · span · words beside · chooser | 281 | 31 | 0 | 4 | 100% |
| 2 | the same, the ring shown | 281.5 | 29 | 0 | 6 | 100% |
| 3 | dial · ring · chosen split · span · words · chooser | 294.5 | 30 | 2 | 0 | 78% |
| 4 | dial · ring · presets · span · words · chooser | 306.5 | 30 | 3 | 0 | 78% |
| 10 | dial · the sentence only | 321.5 | 30 | 3 | 0 | 78% |
| — | Break Down Timer, with its presets | 564.5 | 46, 3 steps impossible | 6 | 27 | 57% |

**Reading the result:**
- the dial beats typing;
- a rest as a span of the ring beats a point plus a length;
- the snapping drag leads, with the chosen split and the presets close behind.

**The trial page** (rebuilt):
- **Sheets:** the best of each division, the sentence typed with the phone's keyboard (the owner's baseline), and Break Down Timer with its presets.
- **Boxes:** real fields (`inputmode="numeric"`) for the phone's keyboard. On the dial sheets a box opens the dial, and ⌨ types instead.
- **The ring is the run:** pauses are stored as fractions of it, so they keep their place when the length changes.
- **Snap:** a tap makes a chime, a drag makes a rest; tapping a chime removes it, and dragging one moves it.
- **Chosen split and presets:** tapping a line toggles a chime, tapping a slice makes a rest, and dragging across slices makes a longer rest.
- **Checked:** 19 scripted trials, each correct on Start.

T3b.4c is superseded by T3b.4d.

Status (then): **T3b.1d approved; T3b.4d scored, trial page rebuilt: awaiting the owner's trial and pick; T3b.4b scored.**

**The owner's first trial of T3b.4d (2026-10-15):**
- the snapping ring finished every task, and was the fastest on runs 1–3 with no typing; moving a chime still cost 11 taps and 38 s;
- the chosen split cost 36 taps on run 3 (splitting into 18 first), and the presets 21;
- the typed sentence was steady (8–24 s);
- Break Down Timer took 15 taps and 7 fixes to move one break.

**Three defects of the page, fixed:**
- **The dial's selected-hour disc swallowed taps.** The same hour could not be chosen again, so a time one minute off could only be corrected by picking another hour first (owner). The length dial's selected hour and minute had the same flaw. A face now takes taps only on the dial's surface and its slices; highlights, hands and marks let them through. The fix was checked against the committed page, where reopening the box and keeping the hour left the end a minute off.
- **On the split and presets sheets, a task that starts with a pause had no grid**, so the pause could not be moved, removed or kept on the ring. Such a task now sets the split or the preset the pause sits on.
- **Pauses made on the ring were missing from the words.** They are now listed there with their fraction and time, and can be removed with ×.

**The scripted tests had hidden the dial defect.** They fired events at the dial's surface directly. They now tap whatever is on top at that point (`elementFromPoint`), as a finger does.

Status (then): **T3b.1d approved; T3b.4d trial page fixed: awaiting the owner's second trial; T3b.4b scored.**

### T3b.4e N breaks evenly in the sentence; the ring shows and selects (owner, 2026-10-15)

**The owner, on the first trial of T3b.4d:**
> "It's really hard to guesstimate a number corresponding to a single line on a continuous ring, especially when the spans of time are longer."

> "I'm not good at math, and it gets harder when it deals with measurements with base 60 (time) rather than 10 (metrics). The 'split into N' is not meant to address 'every X minutes' but how many (N) breaks the user wants within that length of time, distributed evenly rather than arbitrarily."

**The owner's answers:**
- **Rests spread evenly take their length out of the run.** The stretches of work between them are equal.
- **One break moved to an exact time,** all three ways scored: the dial, a minute nudge, a magnified drag.
- **A free drag on the ring,** none or rough (snapping to fractions), both scored.
- **The sentence's design may be refined.**

**The refined clause:** "with [N] [chimes | rests of [X]] evenly", with exceptions "at [time]" or "at [fraction]". Every task is then a count, never a sum:

| Task | As a count |
|---|---|
| Run 1 | 1 chime |
| Run 2 | 9 chimes |
| Run 3 | 1 rest of 5 min |
| Run 4 | 3 rests of 10 min (work blocks of 52½ min) |
| Task 5 | one more chime at ⅓ |

**Moving one break of an evenly spread group** fixes the whole group where it stands ("placed by hand"), so the others do not jump.

**The space** (part `pace5`, 26 options): time typed or by the dial × the clause alone or with the ring; for the ring, the move (dial / nudge / magnify) × the drag (none / rough) × the face (chooser / shown).

**The walk:** runs 1–4 as counts; (5) run 1 plus a chime at ⅓; recovery: run 1's chime moved to 13:18, then removed.

**Result** (the control lost at 309):

| # | Option | Rank sum | Taps | Kb | Recovery |
|---|---|---|---|---|---|
| 1 | dial · ring · moved on the dial · rough · chooser | 174 | 37 | 2 | 6 |
| 2 | dial · ring · slowed drag · rough · chooser | 174 | 35 | 2 | 4 |
| 4 | dial · the clause alone | 177.5 | 38 | 3 | 5 |
| 6 | dial · ring · nudge · rough · chooser | 187.5 | 41 | 2 | 10 |
| 17 | typed · the clause alone | 211 | 27 | 11 | 5 |

**Reading the result:** with "N evenly" doing the spreading, the sentence alone comes within 3.5 points of the best ring. The ring's gains are the overview, the selection, and the snap to ⅓.

**The trial page** (rebuilt):
- **Sheets:** the best ring sheet for each move, the clause alone with the dial, the clause typed, and Break Down Timer with its presets.
- **Tasks:** they follow the real time.
- **Checked:** 41 scripted trials, each correct on Start, with taps hitting whatever is on top. A nudge from a half-minute break now goes to the next whole minute.

T3b.4d is superseded by T3b.4e.

Status (then): **T3b.1d approved; T3b.4e scored, trial page rebuilt: awaiting the owner's trial and pick; T3b.4b scored.**

### T3b.4e approved: the sentence and the dial, with − / + beside every box (owner, 2026-10-15)

**The owner's trial**, over the 9 tasks:

| Sheet | Time | Taps | Keystrokes | Fixes |
|---|---|---|---|---|
| **the sentence and the dial** | **88 s** | 55 | 2 | 4 |
| ring, moved with − / + | 90 s | 51 | 5 | 3 |
| the sentence typed | 95 s | 58 | 37 | 1 |
| ring, slowed drag | 119 s | 64 | 2 | 5 |
| ring, moved on the dial | 124 s | 59 | 3 | 3 |
| Break Down Timer | 5 of 9 done, 4 errors | | | 11 |

Every sheet of ours finished every task without an error.

**The ring's move tools went unused.** Moving a break took 5 taps on every sheet: the sentence's "at [time]" route, not the ring's.

**The pick:**
- the sentence and the dial: "For / Until / From [time boxes]", then "with [N] [chimes | rests of [X]] evenly", with exceptions at a time or at a fraction;
- every time box opens the dial (hours, then minutes; a length's hours outside and minutes inside), and ⌨ types instead;
- rests spread evenly take their length out of the run (equal work blocks);
- the ring is not part of it.

**The owner's refinement:** − and + beside every input box, "might improve small misclicks": time boxes move 5 min a step, counts 1. Taken with it:
- the steppers are always shown (owner);
- they are 48 dp each, so From–to and the break clause wrap onto a second line;
- the dial still sets any single minute;
- steppers turn the counts, the last thing typed on the dial sheet, into taps.

Checked on the trial page: 5 scripted tasks correct on Start, with counts set by +, a rest's length by +5 and a moved chime by +5. All 8 steppers are 48 dp and inside the sheet.

**The ↻ chip remembers the whole run** (owner): start and end, and the breaks. Repeating it took 1 tap in every trial, against 3 for the interval only.

**Owed in the data layer, added:**
- a Paced run as a run (start, end or length) with break groups, each a kind (chime or rest), a count spread evenly, a rest length, or one break at a time or at a fraction;
- the whole run remembered per activity, for ↻.

**Still open in T3b:**
- where the Paced timer lives while running (T3b.4b scored; its header mark overlaps "where running timers show");
- several running timers; goals; editing a session; time totals and charts.

Status (then): **T3b.1d and T3b.4e approved; T3b.4b scored (where it lives, pending).**

### T3b.4f The approved sentence: steppers at the boxes' height; flowing, or one part per line (owner, 2026-10-15)

> "the size of the buttons should not be bigger than the height of the time boxes nor the tappable words. I would also consider having each part of the sentence on a different line, to avoid it growing unexpectedly and breaking while tapping. Leave out all other options right now and try scoring these two."

**Part `pace6`:**
- **layout:** flowing (it wraps where it must) / one part per line (a word column and a column of [−][box][+]);
- **steppers:** 44 dp, the boxes' height, in both;
- **control:** the approved sheet as it was, flowing, with 48 dp steppers.

**Measured in the browser over a walk of 8 taps:** a length 45 → 50 min → 1 h 5 min; a count 1 → 9 → 10; a chime → rests of 5 → 15 min; For → Until → From…to.

| Measure | Flowing | One part per line | Control |
|---|---|---|---|
| Distance the tapped control moves | 118 px | **0** | 88 px |
| Distance other controls move | 931 px | **0** | 861 px |
| Largest single jump | 110 px | **0** | 283 px |
| Height at its tallest | 273 px | 311 px | **267 px** |
| Mean reach to the steppers | 2.00 | 2.36 | **1.87** |
| Stepper taller than its box | no | no | 4 dp |
| Like the When sentence | yes | partly | yes |

**One part per line holds still only with two fixes** found while measuring it:
- **boxes of a fixed width** (times wide, counts narrow): otherwise the + slid with its box's text;
- **the run's second row kept, blank until From…to:** otherwise the new row lifted every row above it, since the sheet is anchored at its foot.

**With two options and five axes, all three reach the front.** The control escapes only through space and reach (its larger steppers sit closer to the thumb), and it breaks the owner's box-height rule.

The comparison drawing is `docs/screens/t3/pace6-compare.png` (removed 2026-10-16, in git history): both layouts in three states.

Status (then): **T3b.1d and T3b.4e approved; T3b.4f (the sentence's layout) scored, awaiting the owner's pick; T3b.4b scored.**

**Follow-up (owner, 2026-10-15):** "There is a lot of empty space between words and buttons, 44 dp might still be too big. Try 32 dp", then "Is there a way to fit From-to in the same row? ... can [the blank space] be addressed regardless of button size (fixed at 32 dp for now)?"

**Added:**
- the stepper size as a dimension (44 / 32 dp);
- a third layout, **tight**: one part per line, each word right beside its controls, the For / Until / From word a fixed width (52 dp, it changes when tapped), the boxes fitted to their kind and fixed (times 56, lengths 84, counts 40), and From and to on one row (339 px of the sheet's 348).

**Found on the way:**
- the stepper group's class name clashed with a style used elsewhere in the drawings and padded each group by 28 px; it is renamed;
- the count box's class drew it grey; it is renamed too.

| Layout, stepper | Tapped control moves | Others move | Height | Reach |
|---|---|---|---|---|
| tight, 32 | **0** | 446 px (the end box once, when Until becomes From) | 259 px | 2.63 |
| tight, 44 | **0** | 518 px | 259 px | 2.25 |
| lines, 32 | **0** | **0** | 311 px | 2.70 |
| flow, 32 | 182 px | 3351 px | 219 px | 2.57 |
| control (flow, 48) | 128 px | 591 px | 258 px | 1.96 |

**What the tight layout's movement is.** Nothing moves while a stepper or a word is tapped. The end box moves once, when Until becomes From: the start box takes its place, and the end box goes beside "to".

Drawing: `docs/screens/t3/pace6-tight-32.png` (removed 2026-10-16, in git history).

Status (then): **T3b.1d and T3b.4e approved; T3b.4f scored (tight, 32 dp drawn), awaiting the owner's pick; T3b.4b scored.**

**Follow-up (owner, 2026-10-15):** "Could 'with [N]' and 'chimes/rests of [length of time]' fit in the same line as well?"

**Measured with the longest values** (a 2-digit count, "1 h 55 min"):

| Variant | Width (sheet: 348 px) |
|---|---|
| as is | 378 px |
| a 72 dp length box | 360 px |
| without "of" | 357 px |
| **B:** without "with" | 338 px |
| **A + C:** without "of", a 72 dp box with 14 px text, 4 px gaps | 339 px ("1 h 55 min" still fits) |

**Both B and A + C were added as layouts and drawn** (`docs/screens/t3/pace6-onerow.png` (removed 2026-10-16, in git history)). Neither overflows in any state, and each is 207 px tall at its tallest.

| Layout (32 dp) | Rank sum | Tapped control moves | Others move | Height | Reach |
|---|---|---|---|---|---|
| A + C ("with 10 rests 15 min") | 30 | 0 | 434 px (the end box, once) | 207 px | 2.47 |
| B ("10 rests of 15 min") | 33 | 0 | 446 px (the same) | 207 px | 2.53 |
| tight (two rows) | 40.5 | 0 | 446 px | 259 px | 2.63 |

Status (then): **T3b.1d and T3b.4e approved; T3b.4f scored (B and A + C drawn), awaiting the owner's pick; T3b.4b scored.**

**Follow-up (owner, 2026-10-15):**
> "the x to remove any chimes/rests is not somewhere clearly identifiable. A small 'Reset breaks' line could sit next to undo-redo (same height)? Also, the fractions should appear as selectable chips (above the sentence) rather than something that needs to be written in."

**Applied to B and A + C:**
- **Fraction chips:** ½ ⅓ ⅔ ¼ ¾ in a row above the sentence, 40 × 32 dp. A tap adds a break at that point of the run, and a second tap removes it.
- **"Reset breaks":** a text button beside Undo and Redo, at their 48 dp height, in place of the ×. The readout takes its own line above them, because readout, Reset, ↶ and ↷ wrapped on one line.
- **Measured:** nothing overflows, and Reset and Undo share a row and a height. The sentence is now 271 px at its tallest, up from 207.

Drawing: `docs/screens/t3/pace6-chips.png` (removed 2026-10-16, in git history).

Status (then): **T3b.1d and T3b.4e approved; T3b.4f scored (B and A + C with chips and Reset breaks), awaiting the owner's pick; T3b.4b scored.**

**Follow-up (owner, 2026-10-15):**
> "I think fractions and chips might be better taken off entirely, since 'evenly' already covers the spread of N breaks and 'at a time' covers a specific break. Also, 'evenly' and 'at a time' should switch like For/Until/From-to already do, without a list appearing above (less taps, less moving around the screen to tap)."

**Applied to B and A + C:**
- **No chips, and no fractions.**
- **The last word switches in place** like the mode word: "evenly" ↔ "at [− 17:30 +]". One tap, and nothing opens above.
- **At a time, the count shows 1 with its steppers dimmed,** rather than disappearing, so the length box does not slide.
- **The kind word has a fixed width** (B 72 dp, fitting "rests of"; A + C 48 dp), so "rests of" becoming "rest of" moves nothing.

**The walk gains** evenly → at a time → +5 min → evenly.

**Measured:**
- across all 12 states, nothing overflows the sheet in either layout (A + C first ran 6 px over and was narrowed);
- the tapped control never moves, and switching evenly ↔ at a time moves nothing;
- the only move left is the end box, once, when Until becomes From;
- the sentence is 231 px at its tallest (from 271 with chips);
- rank sums at 32 dp: A + C 34, B 36.5.

Drawing: `docs/screens/t3/pace6-where.png` (removed 2026-10-16, in git history).

Status (then): **T3b.1d and T3b.4e approved; T3b.4f scored (B and A + C, evenly ↔ at a time), awaiting the owner's pick; T3b.4b scored.**

### T3b.4f approved: A + C (owner, 2026-10-15)

**The Paced timer sheet's layout, approved:**
- **Row 1:** "For / Until / From" (a fixed-width word that switches in place), then [− box +]. From and to sit on this one row.
- **Row 2:** "with [− N +] chime(s) / rest(s) [− length +]". The kind word has a fixed width, and the length box is 72 dp with 14 px text.
- **Row 3:** "evenly", switching in place to "at [− time +]". At a time, the count shows 1 with its steppers dimmed.
- **Below:** the readout on one line (cut with "…"), then "Reset breaks" beside ↶ ↷ at 48 dp.
- **Sizes:** steppers 32 dp; boxes fixed per kind (times 56, lengths 72, counts 40); times and lengths step 5 min, counts 1.
- **Unchanged from T3b.4e:** time boxes open the dial (hours, then minutes; a length's hours outside and minutes inside).
- **Taken off:** the ×, the fraction chips, the Where list and "+ break".

**The trial page's approved sheet now carries it,** checked with taps that hit whatever is on top:
- runs 1–4, both repeats, moving a break (evenly → at, +5) and Reset breaks are all correct on Start;
- task 5 (a chime at a third) cannot be made here, as expected, since fractions were taken off;
- nothing overflows the sheet in any state;
- over a 15-tap walk, the tapped control never moves, and the only other move is the end box once, when Until becomes From.

**Found on the way:**
- the row "with − 1 + rest − 5 min +" ran 6 px over, so the kind word went to 44 dp and the gaps to 3 px;
- the readout wrapped to two lines with many breaks and moved the rows above, so it now keeps one line.

**What one clause cannot hold.** The sheet has one break clause: a spread, or one break at a time. A run with both (3 rests evenly plus one chime at 17:30) cannot be made on it. Whether that matters is the owner's to say.

Status (then): **T3b.1d, T3b.4e and T3b.4f approved; T3b.4b scored (where it lives, pending).**

**The rule repeats (owner, 2026-10-15): "Let the rule repeat on another line".**
- **"+ another rule"** sits beside "Reset breaks". Each tap adds the rule's two rows again: "and [− N +] chime(s)/rest(s) [− length +]" over a thin line, then "evenly / at [− time +]". It starts at 1 chime, evenly.
- **"Reset breaks"** removes the added rules and sets the first back to 0.
- **The sheet grows upward,** as the When pattern does. The bottom row stays still, so "+ another rule" does not move when tapped (checked: 676 → 676 px).
- **Checked** with a new task: 4 h, 3 rests of 10 min evenly, and one chime at a time. It is correct on Start, and nothing overflows.

**Owed in the data layer, amended:** a Paced run holds a list of rules, each a count spread evenly or one break at a time.

Status (then): **T3b.1d, T3b.4e and T3b.4f approved (the rule repeats); T3b.4b scored (where it lives, pending).**

### T3b.4g Where the Paced timer lives while running (owner, 2026-10-15)

> "Score where the Paced timer lives while running. Ask all questions upfront. Optimize this workflow."

**The owner's answers** (asked together, before any work):
- **places:** the full running view on the activity's page, reached by tapping the card with the running strip, or on its own screen; the Measuring strip (approved) always; a Today strip scored;
- **controls:** Pause / Resume, Stop, Skip to the next part, +5 min, Edit while running;
- **axes:** T3b.4b's three, the owner's four for running timers, break noticed, recovery from a mistap;
- **after a rest:** work resumes on its own, or waits for a tap (both scored);
- **Stop:** at once with Undo, by a long press, or asking first (all scored);
- **two timers at once;**
- **no phone captures;**
- **a trial page with a simulated clock.**

**The space** (part `pacerun`, 24 options): view (page / screen) × Today strip (none / strip) × rest end (auto / tap) × Stop (undo / long / confirm). The control is Break Down Timer: its own screen, no strips, Stop at once without Undo, and no skip, +5 or edit.

**Not an axis:** App free while running, since every place now leaves the app free (the sheet that stayed up is gone). Android's notification is always there.

**The walk, from Today,** with Reading (paced) and Cleaning (plain) running:
1. see Reading's time left and next break;
2. pause and resume;
3. skip a rest;
4. add 5 min;
5. change the end;
6. stop Cleaning, keeping Reading;
7. undo an accidental stop;
8. a rest ends while on Today.

**Result** (the control lost at 247):

| # | Option | Rank sum | Walk taps | Taps to stop | Forgotten risk | Rows on Today |
|---|---|---|---|---|---|---|
| 1 | page · Today strip · auto · hold to stop | 94.5 | 17 | 1 | 0 | 2 |
| 2 | screen · Today strip · auto · hold | 103.5 | 17 | 1 | 0 | 2 |
| 4 | page · Today strip · auto · Undo | 109.5 | 18 | 1 | 0 | 2 |
| 7 | page · Today strip · auto · confirm | 119.5 | 19 | 2 | 0 | 2 |
| 13 | page · no Today strip · auto · hold | 161.5 | 31 | 3 | 1 | 0 |

**Reading the result:**
- **The Today strip decides most of it.** It halves the walk, shows the run on Today, puts Stop one tap away and lowers the forgotten-timer risk, at the cost of two rows on Today.
- **The page beats its own screen on consistency:** an item opens its page.
- **Work resuming on its own beats a wait,** since a run waiting silently is easier to forget.
- **The long press wins Recovery** because a mistap does nothing. That a hold is less discoverable is not measured here; the trial is where it shows.

**The trial page** `docs/screens/t3/run-try.html`, built by `tools/screens/pace_run.py` from `pace_run.tmpl.html`:
- **The app:** Today, Hub, Measuring, Reading's page or running screen, and Cleaning, with the clock running at one minute per second.
- **Sheets:** the best option, its variant on each dimension, and the control.
- **Tasks:** seven, each checked on Done.
- **Checked:** 13 scripted trials pass.
- **Found and fixed:** the simulated clock first ran on animation frames, which stop in a hidden tab, so it now follows real elapsed time.

**T3b.4b is superseded by T3b.4g.**

Status (then): **T3b.1d, T3b.4e and T3b.4f approved; T3b.4g scored, trial page built: awaiting the owner's trial and pick.**

**The trial page, walked through as a user** (owner: "There's only a stop button and it does nothing when pressed. Try going through the HTML page yourself as a user."), at phone size with real clicks. Found and fixed:
1. **The clock ran a minute a second,** so a 45-min run ended while a task was being read. It now runs at real speed, and the rest task starts 15 s before its rest ends.
2. **On Today the only visible control was ■,** and on hold-to-stop sheets a tap did nothing, with no word why. The cards now show "›" (they open the running view), and a quick tap on a hold-to-stop shows "hold ■" on the button itself (a toast at the phone's foot sat below a phone's screen).
3. **The task text disappeared once Begin was pressed.** It now stays in the line above the phone.
4. **Done said nothing.** It now says "✓ Passed: N taps, X s" and moves to the next task not yet done on that sheet.
5. **A run that ended showed 0:00.** It now says "done".
6. **A long press could be taken by the phone's own menu.** The hold buttons now refuse it (touch-action none, no context menu, pointercancel handled).
7. **The control said "a 5-min rest",** but Break Down Timer has breaks, not rests. It now says "a break".

Status (then): **T3b.1d, T3b.4e and T3b.4f approved; T3b.4g scored, trial page fixed after a user walk-through: awaiting the owner's trial and pick.**

**The owner's second report** (2026-10-15):
> "You ask to pause and resume in one test but there is still no pause button, see Today's page. Clicking the stop button does nothing, holding it stops the timer with no chance to resume it."

**Two rules for every option:**
- **Pause and Resume sit on the strip itself** (Today's and Measuring's), ‖ / ▶ beside ■, so pausing from Today is one tap. The scorer now counts pause and resume as 2 taps from a strip. The order of the ranking holds, and the best walk is 15 taps.
- **Every stop can be undone, held and confirmed stops too.** The stopped run keeps its card for 10 s as "stopped · Undo" (the running view shows Undo where Stop was). A toast at the phone's top covered the strip, so the Undo is in place. 6 s proved too short.

**Checked:**
- pause and resume from Today's strip, with real clicks, passed in 2 taps;
- a stop, then Undo, on the hold, at-once and confirm sheets: Reading runs again each time;
- the strip's pause on the own-screen sheet.

Status (then): **T3b.1d, T3b.4e and T3b.4f approved; T3b.4g scored, trial page fixed twice: awaiting the owner's trial and pick.**

The page checked again (owner, 2026-10-16: "Check again if there's any issues in the HTML file"). The serious one: **taps were lost.**
The phone was rebuilt every 100 ms, so a press that outlived one redraw lost its button and the click never fired.
Measured with real mouse input (CDP), ten presses each on the card's pause, opening a card, and a tap-to-stop:
2-5 of 10 landed at 60 ms, 0 of 10 at 180 and 300 ms. This is the likely cause of "Stop does nothing" (2026-10-15);
the earlier checks used instant clicks, which slip between redraws. Now the phone redraws only when something changed,
and a control acts when the finger lifts on the same control it went down on: 90 of 90 at every length.
Also fixed: a stopped run's clock stood counting; times of day ignored the pause in progress; the view's Pause did nothing
while a rest waited for a tap (it starts work now, as ▶ on the card does); Cleaning's own view had no Pause and no Undo;
holding ■ on a card showed no progress; an end could be moved before now; the other tabs showed their keys as titles;
the phone (360 px) overflowed a 375 px screen (now at most the page's width, no sideways scroll).
Every task then walked on every sheet with real presses: all pass, no page errors.

Status (then): **T3b.1d, T3b.4e and T3b.4f approved; T3b.4g scored, trial page fixed (lost taps): awaiting the owner's trial and pick.**

The owner's trial (2026-10-16), taps per sheet over the seven tasks, against the walk's estimate: page · strip · auto · long 13 (15);
· confirm 15 (17); · tap · long 17 (16), 3 early Dones (2 while a finished rest waited for its tap); own screen 18 (15);
· undo 18 (16), 2 early Dones (the mistap stopped Reading; Undo had to be noticed); no strip 31 (31). Break Down Timer not tried.

"A new end" took open, Edit and + three times: "Because I can't type the number in" (owner, 2026-10-16). The page drifted from
the scored design: the walk counted Edit, the end box, the dial's hour and minute, as on the approved Paced sheet (T3b.4e/f);
the page had only − / +. Now the end box is the approved one: a tap opens the dial (the hour, then the minute), ⌨ types
instead, − / + move 5 min. While the keyboard types, the phone is not redrawn under it. Tested with real input: by the dial
5 taps, typed 4 taps and the digits; every task on every sheet still passes. The scores are unchanged (they assumed the box).

Status (then): **T3b.1d, T3b.4e and T3b.4f approved; T3b.4g trialled; the end box made the approved one: awaiting the owner's pick.**

### T3b.4g approved: the activity's page, a Today strip, work resumes, Stop by holding (owner, 2026-10-16)

"Record the top-ranked sheet as the T3b.4g pick." The running Paced timer lives on **the activity's page**, reached by
tapping its card. **Today carries a strip**: one card per running timer, with ‖ / ▶ and ■ on the card itself. When a rest
ends, **work resumes on its own**. **■ stops on a held press** (half a second, with a progress line); a quick tap says
"hold ■", and any stop can be undone for 10 s in the card. While running, the page offers Pause, Skip, +5 min, Edit
(the end box as on the Paced sheet: the dial, ⌨, − / +) and Stop. Rank #1 of the scored space (94.5; the control 247);
in the owner's trial the fewest taps (13 over seven tasks) and no early Dones. PICKED pacerun
`{"view":"page","today":"strip","rest_end":"auto","stop":"long"}`.

Owed to the data layer: a running timer's pause (and its total) and an end that can move while it runs; skipped rests;
a stop that can be undone for a few seconds before it is written.

Status (then): **T3b.1d, T3b.4e, T3b.4f and T3b.4g approved.** Next in T3b: several running timers at once (partly covered by
the Today strip), goals, editing a session, time totals and charts.

### T3b.3 Several running timers, a forgotten timer, editing a session (owner, 2026-10-16)

The owner's answers: score all of each. Axes: T3b.4g's, plus data honesty, scale (1, 2, 3 and 5 timers running, the worse
counting) and notification load. Part `run3`, 96 options:
- **many** (Today's strip with several running): a card each / fold beyond 2 / fold beyond 3 into "+N running ›" / one combined card;
- **forgot** (a timer past the limit): a notification asks / the app asks when next opened (a card on Today) / the card marks it
  and asks when tapped / it ends on its own at the limit;
- **cap** (the limit): 12 h / 3x the activity's usual length;
- **edit** (a session already recorded): from the activity's page / right after a stop (Edit beside Undo, older ones from the
  page) / from Review's day timeline.

**Two options reverse earlier decisions**, scored because the owner asked for all, and marked in the table: ending at the limit
reverses decision 07 ("nothing is ended without the person"); 3x the usual length reverses decision 09 (the limit is one
PERSONAL setting, 12 h by default).

**The control:** Chronicle, read from its code (TrackListScreen's RunningStrip, ActivityDetailScreen, ManualSessionSheet): a row
each with ■ only, never folded; no limit; a session edited from the activity's page in a sheet of date and time pickers. Its own
place for the strip (the Track list only) lost in T3b.4g, so it is drawn inside the approved frame (the Today strip). The first
run drew it with no Today strip: it then sat on the front by Today's calm alone, re-deciding T3b.4g's question.

**The walk** from Today, the target the timer started last: see every timer's time; pause and resume it; stop it; open its page
and return; a forgotten timer that really ended two hours in; correct the session just stopped; correct yesterday's. A time is
set as on the approved sheets (the box, the dial's hour and minute, Done).

**Placeholders** (no data yet): Reading's usual length 45 min; the app next opened 3 h after a limit passes, a mark noticed after
twice that; a 3x-usual limit asks once a week about a run that was only long. The order of "open" and "notify" rests on the 3 h.

**Result:** the control lost (654; taps 36 against 23-31). 37 options on the front.

| Option | Taps (worst n) | Forgotten h | Notifications | Edit taps | Rank sum |
|---|---|---|---|---|---|
| each · asks when opened · 3x usual · after a stop (reverses 09) | 23 | 5.25 | 0 | 14 | 332 |
| each · asks when opened · **12 h** · after a stop | 23 | 15 | 0 | 14 | 380 |
| each · notification · **12 h** · after a stop | 24 | 12 | 1 | 14 | 430.5 |
| each · asks when opened · 12 h · Review | 26 | 15 | 0 | 17 | 443.5 |
| fold beyond 3 · asks when opened · 3x usual · after a stop | 31 at 5 running | 5.25 | 0 | 14 | 558 |
| one combined card · asks when opened · 3x usual · after a stop | 31 at 2+ running | 5.25 | 0 | 14 | 600 |

- **A card each wins.** Folding saves rows on Today (3-4 against 5) but costs 8 taps once the target is folded and hides 40-100%
  of the times; every fold option sits lower.
- **Edit right after a stop wins** the common correction (5 taps against 8); Review's timeline is next and wins yesterday's.
- **The limit decides most of the front:** 36 of 37 front options use 3x usual, which reverses decision 09. Keeping 07 and 09,
  the best is a card each · the app asks when opened · 12 h · Edit after a stop (380), then the notification instead (430.5).

Status (then): **T3b.3 scored: awaiting the owner's pick (and whether decision 09's limit stands).**

### T3b.3 approved: a card each, asked when opened, 3x the usual length, Edit after a stop (owner, 2026-10-16)

The owner picked the top-ranked option (332): **every running timer has its own card** on Today's strip, never folded; a timer
past its limit is **asked about on Today the next time the app opens** ("Still going?" Keep / End at… / At the limit), no
notification; **the limit is 3x the activity's usual length**; a session is corrected from **Edit beside Undo** on the stopped
card, older ones from the activity's page. PICKED run3 `{"many":"each","forgot":"open","cap":"usual3","edit":"after"}`.

**Decision 09 reversed** (the limit was one PERSONAL setting, 12 h): marked in decision 09 and the SPEC; decision 07 amended (the
ask and "nothing ended without the person" stand).

Owed to the data layer: how an activity's usual length is computed, and the limit before an activity has sessions; the ask
card's state (one ask per span until answered; Keep restarts the count); Edit offered beside Undo while the stopped card shows.

Status (then): **T3b.1d, T3b.3, T3b.4e, T3b.4f and T3b.4g approved.** Next in T3b: goals; time totals and charts.

### T3b.5 Goals, against six apps (owner, 2026-10-16)

The owner's answers: goals first, apart from time totals and charts; axes Taps, Calm (the register), Glance, Consistency; the
control Tendril's goals, then (Tendril has none) "look for apps with a similar purpose, you can download any needed ones" and
"Goals need to be scored against more than one option". Where goals live and how progress shows were answered on 2026-10-13
(score all; a plain number among the forms; nothing guilt-laden).

**The survey** (geometry and labels only, notes in the gitignored `_screens-sources/t3/goals/notes.md`): Timety and Streak installed
through Droid-ify (Shizuku started over adb for it), aTimeLogger through Aurora; Loop on the phone; Chronicle and Tendril read from
their code; Track & Graph has no goals. A placeholder Streak habit "Reading" stays on the phone with the other samples.
- **Chronicle:** a Goals section on the item's page; a sheet (Recurring / Milestone, target typed, Per chips, Add); a bar under a headline.
- **Timety:** one daily focus goal for all time (a Home card, set in Settings by typed hours and minutes); milestones on their own screen,
  updated by hand; a habit's days a week by a slider. No goal for one activity or tracker.
- **Streak:** the goal inside a habit's form (Amount, Time, "Daily goal − 30m +", 41 dp steppers); "Any amount counts"; Today's card
  "0m/30m", a bar, a percent and a flame streak.
- **aTimeLogger:** a Goals tab; a form with three wheels (hours, minutes, period), Don't exceed / Reach, notified when reached.
- **Loop:** a measurable habit's typed target and frequency (day, week, month), at least / at most.
- **Tendril:** no goals; amounts read plain.

**Part `goals`, 144 options:** place page / screen / both · shows plain / bar / ring / percent · glance none / the Measuring row / Today /
both · set by the sentence ("[30 min] a [day]", the approved box, dial and − / +) / a form (Chronicle's) / steppers (Streak's).
**Six controls**, each placed in the options' frame (every walk from Factotum's Today), each with its own controls and impossible
steps. The scorer now takes several controls per part, and every one must lose.

The walk: set Reading 30 min a day; see its progress; see every goal; change it to 45 min; a milestone of 20 h; Water 8 a day.
Rule constants (flagged): Calm counts a bar or ring 1, a percent 2, a streak counter 2, progress on Today 1, on a row 0.5.

**Result: all six controls lost** (Loop 567, Streak 637, Chronicle 684, Tendril 814, aTimeLogger 840, Timety 916). 10 options on the
front, **all plain and all set by the sentence**; they differ in the place and the glance (Calm against Glance).

| Option | Taps (+ keyboards) | Calm | Glance | Consistency | Rank sum |
|---|---|---|---|---|---|
| the page · plain · Today and the row · sentence | 39 (+2) | 1.5 | 2 | 3.0 | 330 |
| page and a Goals screen · plain · Today and the row · sentence | 39 (+2) | 1.5 | 2 | 3.0 | 330 |
| a Goals screen · plain · Today and the row · sentence | 38 (+2) | 1.5 | 2 | 2.5 | 332 |
| page and a Goals screen · plain · Today only · sentence | 39 (+2) | 1 | 1 | 3.0 | 358 |
| the page · plain · the row only · sentence | 41 (+2) | 0.5 | 1 | 3.0 | 412 |

- **Plain wins Calm and Consistency** (Tendril's rule, an amount reads plain); bars, rings and percents never reach the front.
- **The sentence wins** over steppers on big targets (20 h is 19 steps) and over the form on consistency; the form is fewest taps
  but types every target.
- **Loop is the strongest control:** a typed target on the item's form is cheap; it loses on milestones (none) and consistency.

Status (then): **T3b.5 scored: awaiting the owner's pick.**

### T3b.5 approved: progress on the Measuring row, no Goals screen (owner, 2026-10-16)

“In Measuring, Goals is not its own page but adds, for example, ‘20 of 30 min/day’ or ‘8 of 10 km/month’ written under
the tracker or activity's name, before ‘last [time]’.” The front option **the page · plain · the row only · sentence** (412,
the calmest of the front), with the owner's wording:
- **No Goals screen.** A goal shows on its item's row in Measuring, under the name: the amount, “of”, the target and its period
  (`/day`, `/week`, `/month`; a milestone `in all`), then “last [time]” as approved (T3b.1d), e.g. “20 of 30 min/day · last 14:20”.
- **Nothing on Today.** Plain numbers, no bar, ring or percent.
- **Set on the item's page** with the sentence “[30 min] a [day]” (the approved box, dial and − / +; the period word cycles day,
  week, month, in all). Taken as the default because the owner ruled out a screen of its own; to confirm with the next screen.
PICKED goals `{"place":"page","shows":"plain","glance":"row","set":"sentence"}`.

Owed: the row's second line with a goal (the Measuring drawings, T3b.1d, carry “last” only); the period's short form.

Status (then): **T3b.1d, T3b.3, T3b.4e/f/g and T3b.5 approved.** Next in T3b: time totals and charts.

**The owner's follow-up (2026-10-16):** “The goal shows inside the tracker or activity's page itself as well, together with other
options and statistics. I saw no examples of bars, rings or percents in the mockup.” The page now draws one option of each form
that missed the front (bar, ring, percent; the form and steppers) beside the pick.

### T3b.5b Goals on Today, measured with 5 and 20 goals (owner, 2026-10-16)

“The presence of Goals in Today needs to be thought through correctly: since measurements could go up to 40, even if only 20 of
them have goals, this would still cause a problem in the Today screen, no matter whether it's at the top or at the bottom.” T3b.5
had drawn Today with 2 goals and counted it as a fixed 1 on Calm. Answers: measured with 5 and 20 goals (of 40 items), the worse
counting; the Measuring row and the item's page stay as picked; the forms: nothing, a summary line, pinned goals, today's unmet day
goals (three, then “+N more”), and the owner's collapsed row listing goals by priority (day, week, month); “these are not just
goals, these are activities and trackers that can be started from there”: every row carries the item's one-tap control (▶ or +1).

Part `gtoday`: form × top / bottom of Today (9 options). Measured on the drawings: the rows added, how far the Agenda is pushed
(from the Today with no goals), and whether the goals sit below the fold. Four controls in the same frame: Streak (every goal's
card on Today, with a bar, a percent and a flame), Timety (one card for one daily focus goal), Chronicle (nothing on Today; each goal
on its page), Loop (every item on its home list with its value).

**Result: all four controls lost.**

| Option | Taps at 5 / 20 goals | Rows added | Agenda pushed | Rank sum |
|---|---|---|---|---|
| collapsed row · bottom | 7 / 7 | 1 | 0 | 34.5 ★ |
| pinned goals (3) · top | 8 / 10 | 3 | 213 px | 34.5 ★ |
| collapsed row · top | 7 / 7 | 1 | 68 px | 36.5 |
| unmet day goals · top | 8 / 12 | 4 | 261 px | 40.5 |
| pinned goals · bottom | 11 / 13 | 3 | 0, but below the fold | 45 |
| nothing on Today | 17 / 22 | 0 | 0 | 49.5 ★ |
| summary line · bottom | 12 / 12 | 1 | 0 | 49 |

- **The collapsed row does not grow** with the number of goals (one row at 5 and at 20), and it is the fewest taps.
- **Pinned goals** stay at the number the person pins (3 here) and show them without a tap; at the top they push the Agenda
  down 213 px, at the bottom they run below the fold (a scroll), so they lead only at the top.
- A first run measured only where the first goal row starts: the pinned block at the bottom looked above the fold while its
  last two rows sat under the bar (seen in the drawing). The fold now takes the last goal row.
- Caveat: the drawing's Today holds 4 agenda items and 4 routines; a longer day pushes any bottom block further down.
- The Measuring row in the T3b.5 drawing now reads as picked: “20 of 30 min/day · last 14:20” under the name.

Status (then): **T3b.5b scored: awaiting the owner's pick.**

### T3b.5b approved: a collapsed row at the bottom of Today, pinned first, then All (owner, 2026-10-16)

“Collapsed row, bottom, on first tap it shows pinned goals and ‘All’ under them, clicking ‘All’ unwraps the full list of
goals.” The front option collapsed · bottom (34.5), refined:
- **One row at the bottom of Today**, below the Routines: “Goals (20) ›”, the same at any number of goals; nothing pushed.
- **First tap:** the pinned goals, then “All” under them. **“All”:** every goal, day first, then week, then month.
- **Every row is the item itself:** its name, the goal line as on Measuring (“20 of 30 min/day · last 14:20”) and its one-tap
  control (▶ starts the activity, +1 logs the tracker).
- Taps from Today: a pinned goal's row 1, its control 2; any other goal 2 (All), its control 3. Pinning is done on the goal
  (on the item's page).
PICKED gtoday `{"form":"collapsed","pos":"bottom"}` (with the pinned step).

Owed: whether the row remembers being open; where a goal is pinned (the item's page, by default); the Measuring row and the
item's page as picked in T3b.5.

Status (then): **T3b.1d, T3b.3, T3b.4e/f/g, T3b.5 and T3b.5b approved.** Next in T3b: time totals and charts.

### T3b.5 and T3b.5b checked against the other screens (owner, 2026-10-16)

“Check T3b.5 and T3b.5b for consistency with other screens before anything is settled.” Checked against decisions 17-19 and
the approved drawings. **Fixed, as the approved rules already say** (no new choice):
- **The Goals row on Today is a label** like Recent and every Measuring label (T3b.1d): its name, its count and the fold glyph
  (“Goals 20 ▸”), not “Goals (20) ›” (› opens a screen elsewhere). Its open state is remembered, as the labels' is
  (device state): this settles T3b.5b's “whether the row remembers being open”.
- **A goal row carries its item's Measuring control** by kind (T3b.1d): “+ usual” (“+ 1 glass”), Yes, rating chips, recent
  choices, Log, and ▶ (with its ↻ chip) for an activity; the drawing had “+1” for every tracker.
- **The goal sentence closes with Done**, as the When sheet does (T1.5 + T1.6); the drawing had “Add”.
- **Consistent already:** “last 14:20” is the Measuring row's wording; the sentence's period word cycles in place as For /
  Until / From and evenly / at do; plain numbers (T3.1); a running goal's item shows “running” and ■ as on Measuring.

**Re-scored with the fixes:** the scores and both picks are unchanged (T3b.5 412 on the front; T3b.5b 34.5 on the front).

**For the owner (choices, not fixes):**
1. **T3b.1's rule** “No goal shows on this list … an amount reads plain, never as a fraction” (2026-10-13) is reversed by T3b.5's
   “20 of 30 min/day” on the Measuring row (the owner's words). Recorded as superseded there; the row says it in words (“of”),
   never “20/30” or a percent.
2. **Two kinds of pin:** the Hub's “Pinned and recent” (T1.4) pins screens and items; T3b.5b pins goals. One pin, or two?
3. **A reached day goal:** Today folds done items into “Done today · n” (decision 15). Does a goal reached today fold the same way
   in the Goals list, or stay with “30 of 30 min/day”?

### Discarded screens deleted (owner, 2026-10-16)

“Delete past discarded screens.” Answers: every tier; their drawings on the pages, the unpicked trial sheets and the images; the
results files, the scorer code and the decision records stay.
- **T3:** the 12 superseded parts are listed on `t3-options.html` with one line each (why, and a link to their scores), no drawings
  (`toast_opt.options_page` skips SUPERSEDED parts). The trial pages keep the approved sheet only: `pace-try.html` (the approved
  sentence and dial; the unpicked sheets and the mode × place images gone) and `run-try.html` (the picked place; the unpicked
  sheets and the control gone). The six pace6 comparison images are deleted.
- **T1:** `capture-v2.html`, `capture-v3.html`, `form-options.html`, `form-options-ten.html`, `sheet-candidates.html`,
  `picker-options.html`, `repeat-options.html`, `repeat3-options.html`, `repeat4-options.html` and `superseded.html` deleted;
  `tier_t1.py` no longer writes `superseded.html`. Kept: the approved `screens.html`, `capture-approved.html`, the When prototype,
  and the option pages of approved parts (capture v4, labels, legend, empty states, toasts).
- **T2:** nothing superseded. Every mention of a deleted file in decisions 17 and 19 is marked “removed 2026-10-16, in git history”.

Status (then): three consistency questions open.

**The owner's answers to the three (2026-10-16):**
1. **One pin.** Pinning an item pins it everywhere: the Hub's Pinned and recent (T1.4), and first in Today's Goals row.
2. **A reached day goal:** “If the only goal is daily, it folds like done items, if instead it has a daily goal and a weekly or
   monthly, etc. goal, it moves to the end.”
3. **The wording:** “Score readability of different options at a small text size and at the Measurements screen density and each
   row's density, considering the string of text shouldn't be too long.” Scored as T3b.5c below.

### T3b.5c The goal line's wording on the Measuring row (owner, 2026-10-16)

Part `gword`, 30 options: the form “[N]% today” / “20 of 30 min” / “20/30 min” / “20 min · goal 30” / “10 min to go” × the
period said as “today, this week, this month” or “/day, /week, /month” × the goal and “last” on one line, “last” dropped
where a goal shows, or two lines. Drawn in the approved Measuring row (13 px under the name, the item's control on the right),
19 goals among the 40 items (the two running activities left out), at 360×740. Axes (the owner's): readability at small text
(symbols to parse, one-letter units, a line without its period), fit (cut lines; rows above the bar), length (the characters
past what the narrowest goal row holds beside its control, measured), calm (“to go”, a percent), consistency (with the rest
of the app). Four controls, the reference apps' own readouts in the row: Streak “20m/30m”, Timety “20 / 30 m”, aTimeLogger's
time left “00:10:00”, Chronicle “20 / 30 min · today”.

**Measures fixed on the way** (each found because a control reached the front): readability first counted symbols only, so
Streak's “5c/8c” won on length while saying neither its unit nor its period (one-letter units and a missing period now count);
length first rewarded any shorter line, but the owner asked for a line that is not too long (a limit, now measured from the
row's free width); that width was first read off the line's own box, which spans the row (now the text's own width).

**Result: all four controls lost** (Chronicle 145, Timety 164, aTimeLogger 173, Streak 178).

| Line (Coffee, a day goal) | Layout | Rank sum |
|---|---|---|
| “5 of 8 cups today” | “last” dropped | 106.5 ★ |
| “5 cups today · goal 8” | “last” dropped | 107.5 ★ |
| “62% today · last 11:40” | one line | 108 ★ |
| “5 of 8 cups today · last 11:40” | one line | 117 ★ |
| “5 of 8 cups/day” | “last” dropped | 125.5 |

- **The period words win** over “/day” in every form: they parse at 13 px without a symbol and match Measuring's own “3 glasses
  today” and Today's “Done today”.
- **Two lines never reach the front:** 7 goal rows above the bar instead of 10.
- **“to go” and the percent** pay on calm; the percent stays on the front by being the shortest with “last” kept.

**Consistency, applied elsewhere (the owner asked whether a better solution applies elsewhere too):**
- Whatever line is picked is the goal's one wording: the Measuring row, the Goals row on Today and the item's page say it alike
  (the T3b.5b drawings use “/day” and are redrawn with the pick).
- The period words match Measuring's “today” already; the goal sentence that sets a goal keeps “[30 min] a [day]” (setting, not
  reading).
- One-letter units cost readability (“2 of 3 h this week”): writing “hours” in full applies to the Paced sheet's lengths
  too (“1 h 30”) — for the owner.

Status (then): **T3b.5c scored: awaiting the owner's pick.**

### T3b.5c re-scored: the owner's units and mental load (owner, 2026-10-16)

“cups is specific to water, which other measurement words could change this scoring?” The run had used 19 goals (h, min,
cups, glasses, rows, pages, sketches, pieces, one without a unit); a check with harder words (big numbers with separators,
decimals, long and two-word units) moved the leader: “5 of 8 cups today” ran 7 characters over the row.

Then: “I'm trying to add mental load into consideration. Seeing big numbers like 8.000 of 10.000 can be anxiety inducing even
when they pose no threat, but seeing 20% says little of what the person should expect to have to do (5 more cups of water or 30
more miles to run?). ‘10 to go’ proposes a solution that instead can create performance anxiety or inhibit task initiation.”
Answers: two new forms, **done only** (“5 glasses today”; the goal on the item's page, and on the row once reached) and
**compact big numbers** (“8k of 10k steps”, a choice for every form); mental load counts numbers to hold, big numbers, the
arithmetic to know what's left, demand framing; the percent stays, load decides; the units: steps, km, kcal, time (min; past
60 “[X] h [Y] min”), €, words, pages, chapters, reps, g, kg, and a counter with no unit (Laundry).
**Added without a question:** *Informs*, whether the line says how much is left to do (the owner's point against the percent),
so that a line saying nothing never reads as the least load.

Part `gword` now: 6 forms × 2 period styles × 3 layouts × plain or compact numbers (66 valid; a percent has nothing to
compact), 19 goals in the owner's units, the same four controls. **All four lost** (Timety 486, Streak 517, aTimeLogger 522,
Chronicle 538). 9 on the front; **compact numbers win in every form**.

| Line (Walking, steps a day) | Layout | Load (numbers, big, arithmetic, demand) | Says what's left | Rank sum |
|---|---|---|---|---|
| “8k steps today” (done only) | “last” dropped | 2 · 0 · 0 · 0 | no (on the page) | 332.5 ★ |
| “2k steps to go today” | “last” dropped | 2 · 0 · 0 · 1 | yes | 363.5 ★ |
| “80% today · last 11:40” | one line | 1 · 0 · 2 · 0 | half (no amounts) | 381 ★ |
| “8k of 10k steps today” | “last” dropped | 3 · 0 · 1 · 0 | yes | 389 ★ |
| “8k steps today · goal 10k” | “last” dropped | 3 · 0 · 1 · 0 | yes | 412.5 ★ |

- **The trade is load against knowing what's left:** done only carries the least load and says nothing of the goal on the row;
  “of” and “goal” say it at one subtraction; “to go” says it outright at the cost of the demand; the percent is shortest but
  needs a product and hides the amounts.
- **Time** (“45 min of 1 h 30 min today”) holds 3 numbers and is the longest line in the “of” form; compact numbers do not help it.

**The owner's requests, recorded (not scored yet):**
1. **The goal line visible by default, switchable to hidden** in a tracker's or activity's own settings, or for all in the
   Measuring page's settings.
2. **Counter goals:** a goal with no deadline that, once met, fires a reminder and resets. Example: Laundry, no unit (clothing or
   linens), a goal of 25, a When reminder tied to the goal from the tracker's page (“Remind me when the goal is met”); at the 25th
   log the reminder appears and the tracker resets to 0. **Owed to the data layer:** a goal kind with no window that resets at its
   target, and a reminder triggered by a goal (SPEC §3.7 goals, §3.4 reminders).

Status (then): **T3b.5c re-scored: awaiting the owner's pick; the two requests to place.**

**The owner's form (2026-10-16):** “I think ‘8k steps today · 75%’ could solve the confusion that the percentage alone created
and present both today's result and what it means for the big picture, at that point a low percentage does not diminish or hide
the work already done.” Added as `donepct`. Two measures changed with it:
- **Informs is three facts**, 0 or 1 each: what is done, the goal or its share, what is left (said, or one subtraction away). “of”,
  “slash” and “goal” 3; the owner's form 2; the percent, “to go” and done only 1.
- **Calm:** a percent alone stays a score (1); beside the work done it counts 0.5, after the owner's point (a hand-set rule).

**Result (all four controls lost; 11 on the front):**

| Line | Load (numbers, big, arithmetic, demand) | Informs | Rank sum |
|---|---|---|---|
| “8k steps today” (done only, “last” dropped) | 2 · 0 · 0 · 0 | 1 | 372 ★ |
| “8k of 10k steps today” | 3 · 0 · 1 · 0 | 3 | 435.5 ★ |
| “80% today · last 11:40” | 1 · 0 · 2 · 0 | 1 | 441.5 ★ |
| “8k steps today · goal 10k” | 3 · 0 · 1 · 0 | 3 | 459 ★ |
| “2k steps to go today” | 2 · 0 · 0 · 1 | 1 | 463 ★ |
| “8k steps today · 80%” (the owner's) | 3 · 0 · 2 · 0 | 2 | 509 ★ |

- **The owner's form is on the front** and fits every row; it trails on mental load (a time line holds three numbers,
  “2 h 15 min this week · 45%”, and what's left needs a division) and on readability (“·” and “%” to parse), and says
  two of the three facts (not the amount left).
- “8k of 10k steps today” says all three facts at one subtraction, and leads among the lines that say what's left.

Status (then): **T3b.5c re-scored with the owner's form: awaiting the pick; the two requests to place.**

### T3b.5c approved: the goal line is a setting, done only by default (owner, 2026-10-16)

“A user choice in settings between ‘done, window, drop, compact’ (default), ‘of, window, drop, compact’ and ‘donepct,
window, drop, compact’.” Compact numbers from 1,000 (owner). So every style says the period in words (today, this week, this
month), drops “last” on a row that shows a goal, and writes 1,000 and up compact (“8k”, “1.8k kcal”); time stays “45 min”,
“1 h 30 min”.

| Style | Example (Walking, a day goal) | Rank sum |
|---|---|---|
| **Done** (default) | “8k steps today”; once reached “10k steps today · goal reached” | 372 ★ |
| Of | “8k of 10k steps today” | 435.5 ★ |
| Done and share | “8k steps today · 80%” | 509 ★ |

- With the default, the row says the work done; the goal itself is on the item's page (with its other options and statistics)
  and on the row once reached. T3b.5's “20 of 30 min/day” is now the “Of” style's “20 of 30 min today”.
- **The setting and the owner's earlier request belong together:** one place in Measuring's settings (for every item) and in an
  item's own settings (for that item): the goal line's style, and whether it shows at all (shown by default).
- The same line is the goal's wording on the Goals row on Today (T3b.5b) and on the item's page.
PICKED gword: the three styles above, “done” first.

Owed: the setting's class (decision 09: PERSONAL, the same on every device, or DEVICE_PREF) and the per-item override; counter
goals (a goal with no window that resets at its target, and a reminder fired by a goal), recorded above.

Status (then): **T3b.1d, T3b.3, T3b.4e/f/g, T3b.5, T3b.5b and T3b.5c approved.** Next in T3b: time totals and charts.

**The owner (2026-10-16):**
- **The goal line's setting is PERSONAL**, the same on every device (decision 09's class).
- **T3b.5 is reopened:** “These features will be added while reassessing the first ‘page, plain, row, sentence’ choice, which no
  longer fully applies and should be further investigated/workshopped.” The goal line's setting (style, shown or hidden, per item
  or for all) and counter goals (no window, a reminder at the target, a reset) are worked out with it.
- **A unit is typed by the person,** not picked from a list or chips. The data layer has Chronicle's list (HOURS, KM, TIMES, PAGES,
  REPS, STEPS, CALORIES, or CUSTOM with its typed word; `TrackerDao.kt`, `SchemaTriggers.kt`): every unit would become a
  typed word, so what the list gave for free (that HOURS is time) has to come from somewhere else. Asked: time and other
  bases than 10.

Status (then): **T3b.5 reopened (workshop); T3b.5b and T3b.5c approved; the typed unit asked.**

### T3b.5d Typed units, and time (owner, 2026-10-16)

A typed unit loses what Chronicle's list gave for free: that a value is time (base 60: 90 min is 1 h 30, “1.5” hours is 1 h 30,
and “1.5k min” is nonsense), that “m” is metres or minutes, that 1,200 g is 1.2 kg, that a body weight does not add up, that
“8.000” is eight thousand in Italian and eight in English, and that “1 glasses” is wrong. The owner's answers:
- **A known set of units is recognised** as it is typed: metric with prefixes (g / kg, ml / l, m / km), imperial (in / ft, oz / lb),
  € and $; anything else is counted as typed; an ambiguous word (“m”) is asked once. Compact numbers (“8k”) then apply to
  plain counts, and a recognised unit moves to its larger prefix instead (“1.2 kg”, not “1.2k g”).
- **A tracker whose readings do not add up** (weight, temperature) has a goal to reach a value (“70 kg”), read against the latest
  reading; whether readings add up is said when the tracker is created.
- **Singular and plural** are typed together when they differ (“glass / glasses”); one word when not (kg, km).
- **Time:** scored (part `tunit`), the owner's axes: taps and typing, errors, mental load, consistency; not the person's own words
  for time (“the tracker would be Sleep and the user would just log time”).

| Option | Taps (+ typing) | Errors | Load | Consistency | Rank sum |
|---|---|---|---|---|---|
| **A Duration kind** (chosen when the tracker is made; h and min; the approved dial) | 12 (+1) | 0 | 0 | 2 | 10.5 ★ |
| Recognised time words in the typed unit | 13 (+2) | 1.5 | 0.5 | 1.5 | 17.5 |
| Chronicle: hours from its list, decimals (control) | 10 (+4) | 1 | 2 | 0 | 19.5 |
| Loop: a typed word, decimals (control) | 10 (+5) | 2 | 2 | 0.5 | 21 |
| Track & Graph: a duration switch, h m s fields, no goals (control) | 19 (+6) | 0 | 0 | 0.5 | 21.5 |

**The Duration kind wins on every axis** against recognised words: nothing to recognise or mistype, no “m” to ask, time read
as activities read it, logged with the approved dial. The controls lost.

Owed to the data layer: the unit becomes typed text with a recognised dimension (time leaves the unit list as a kind of its own,
DURATION), singular and plural, an “adds up” flag per tracker and goals that reach a value; decimal and thousands separators
read by the device's language.

Status (then): **T3b.5d scored: awaiting the owner's pick (a Duration kind leads).**

**The owner (2026-10-16):** “Activities become duration trackers?” A Duration tracker would mostly duplicate an activity that is
never started with the timer: an activity already takes time logged afterwards (T3b.1d, “Studying 40 min”). Explained: an
activity's spans total by covering time once where they overlap (a duplicate log counts once) and count for the day they
started; a tracker's readings simply add (a duplicate doubles) and count for the day logged. Then: “Score them against each
other but consider both being true at the same time as well: Sleep, first log is from 23:00 to 06:30, second log is +1h (nap).
Work, first log is 09:00-18:00, second log is +1h45min (overtime).”

### T3b.5e How time is held: only spans, kept apart, or both on one item (owner, 2026-10-16)

Part `tkind`, five ways: only spans, an amount becoming a span ending now; only spans, an amount asking when (prefilled after the
item's last span); kept apart (Sleep a Duration tracker of amounts, Work an activity of spans); spans and amounts on one item, an
amount counting on the day logged, or on a day it defaults to (today; one tap for yesterday). Totals: spans once where they
overlap, amounts added. The walk: the owner's four logs, plus yesterday's overtime logged this morning. Axes: taps and typing,
errors (wrong totals in the walk; duplicates that cannot be caught), mental load, consistency. Controls: Chronicle (sessions only,
start and end pickers), Track & Graph (durations only, no timer), Loop (minutes in a day's cell). Counted by hand from the walk
(flagged).

Fixed on the way: Chronicle reached the front on zero wrong totals, which it gets by making the person set every start and end;
“asks when” had been charged an error for the nap left at its prefilled 06:30, though its person would change the hour as
Chronicle's does. Charged the three taps that do it instead; Chronicle then lost.

| Way | Taps (+ typing) | Wrong totals | Load | Consistency | Rank sum |
|---|---|---|---|---|---|
| Only spans, “+1 h 45” ends now | 6 (+4) | 2 (overtime 16:45-18:30 overlaps Work: 1 h 15 lost; yesterday's hour today) | 0 | 2 | 19 ★ |
| Only spans, an amount asks when | 13 (+4) | 0 | 1 | 2 | 20.5 ★ |
| Both on one item, the day logged | 6 (+4) | 1.5 (yesterday's hour today; a repeated amount never caught) | 0.5 | 1 | 21.5 ★ |
| Both on one item, a day picked (today by default) | 7 (+4) | 0.5 (a repeated amount never caught) | 0.5 | 1 | 21.5 ★ |
| Chronicle (control) | 27 (+0) | 0 | 2 | 1 | 25.5 |
| Kept apart: Sleep a Duration tracker | 6 (+4) | 3.5 (the night counts Tuesday; overtime as above; duplicates) | 1 | 0 | 29.5 |
| Loop / Track & Graph (controls) | 17-22 | 0.5-1.5, no timer | 1-2 | 0 | 38.5 / 40 |

- **Kept apart loses outright:** a Duration tracker beside activities answers the owner's question with no; T3b.5d's “Duration
  kind” is superseded by it (time is held by activities; typed units are never time).
- **The trade:** “ends now” is fewest taps but swallows overtime logged right after a span; “asks when” gets every total right at
  a when to check each time; “both on one item” gets them right with one tap for another day, but an amount sits on no hour
  of Review's day timeline and a repeated amount is never caught.

Status (then): **T3b.5e scored: awaiting the owner's pick.**

### T3b.5e approved: spans and amounts on one activity, an amount's day picked (owner, 2026-10-16)

The owner picked **both on one item, day picked** (21.5, on the front):
- **An activity holds spans and amounts.** A span has a start and an end (the timer, “Sleep 23:00–06:30”); an amount has none
  (“Sleep +1 h”, “Work +1 h 45”) and counts on a day: today by default, one tap for yesterday (or another day).
- **A day's total** is the time its spans cover, counted once where they overlap (decision 07), **plus** its amounts.
- **There is no Duration tracker:** time is always an activity's; a typed unit is never time (T3b.5d's Duration kind superseded).
- **Known costs, accepted:** an amount has no hour, so Review's day timeline shows it apart (an untimed line under the day,
  e.g. “+1 h 45 Work”); an amount logged twice by mistake is not caught.

Owed to the data layer: an activity's untimed time (an amount and its day, beside `time_span`), the day totals as the union of
spans plus the sum of amounts (decision 07 extended; the week and goal periods still the sum of their days), the capture line's
“+1 h 45” as an amount (today) and “09:00–18:00” as a span; sync rows for amounts (ADR 01).

Status (then): T3b.5 reopened; T3b.5b, T3b.5c and T3b.5e approved.

### T3b.6 Redundancy: one home per thing, the repeats scored together (owner, 2026-10-16)

“There is one discussion to have now, and it's the fact that all these screens are redundant if all added singularly. Let's go
back to the purpose map to assess this problem clearly.” Laid out by what a person reads or does with an item and every place it
shows: starting or logging appeared in 3 places, a running timer in 3, goal progress in 3, totals and charts in 5, shortcut lists
in 3. Answers: score it, all together, redundancy an axis; **shortcuts on Today are not redundancy** (“The whole point of Today
is to create something like a master board to keep all relevant elements easy to reach”); some screens will change as the app is
defined; the purpose map marks resolved overlaps **wrapped** (O1, O2, O6), gains a **what-where table** checked by its script (one
home per thing, every repeat outside Today listed until scored), and **merges duplicates** (Trackers and Activities are one
Measuring entry; a tracker's detail is the item's page). A repeat may be kept, a doorway (one line that opens the home), removed,
or the person's choice, scored per element (“a visible/hidden timer while it's running vs a visible/hidden static goal”). Axes:
redundancy, the extent of possible customization, taps to reach, glance, mental load, consistency.

Part `where`: one dimension per thing (start, running, amount, goal, sessions, charts, shortcut), 7,680 combinations, against
the map as it stood (every repeat kept). Each variant's measures are counted by hand from a seven-task walk (flagged; see the
part's docstring). **The control lost** (25,555 against 14,318). 188 combinations on the front; what the front leans to:

| Thing | On the front (of 188) |
|---|---|
| Start or log | the page without its own control 121 · kept 67 |
| A running timer, Measuring's strip | removed 92 · the person's choice 91 · a doorway 5 |
| Today's amount | only on Measuring's row 121 · also on the page 67 |
| Goal progress | only the row 113 · the page, the row by the setting 69 · only the page 6 |
| Sessions | the page and Review's day 108 · only the page 48 · Review's day as doorways 32 |
| Totals and charts | Saved charts the home 81 · the page + This week + Saved charts 62 · This week the home 30 |
| Shortcut lists | the Hub's list dropped 74 · pins only 58 · Recent the person's choice 56 |

Best rank sum (14,318): the page without its own start control; Measuring's strip the person's choice; today's amount on the row
only; goal progress at home on the page, on the row by the setting (T3b.5c); sessions only on the page; charts on the page, This
week a summary with doorways, Saved charts for comparing; the Hub's Pinned and recent dropped (Today is the board).

**Read with care:** two leaning results contradict approved screens: a page without its start control, and a page without
today's amount (T3b.4g drew both on the page). They come from the hand-counted walk (one task each), not from a measured
drawing; for the owner.

Status (then): **T3b.6 scored: awaiting the owner's settling, thing by thing.**

**Held (owner, 2026-10-16):** "Before answering these questions, redundancy cannot be fully assessed for Measuring until the single
tracker screen is defined. T3b.4g, T3b.5, T3b.6 all partially overlap and contradict, claiming to be the tracker's screen, and all
are incomplete: for example, no graphs, which have been mentioned multiple times, have been scored/included yet." T3b.4g drew a
running view above a history list, T3b.5 put goals on the page beside "other statistics" never drawn, T3b.6 assumed charts and
sessions there; none drew the whole page. T3b.6's settling waits for the item's page, defined as one screen (T3b.7).

Status (then): **T3b.6 held; next T3b.7, the tracker's or activity's page as one screen.**

### T3b.7 The tracker's or activity's page, as one screen (owner, 2026-10-16)

The owner's answers: on the page, the now (the running view, still to be workshopped, or today's amount, its control and goal
line), graphs, history and sessions; the item's settings behind a glyph (⚙) that opens a bottom sheet; graphs: “Find and score a
few different graphs for discrete variables and a few for continuous variables. (No heatmap)”, bars per period and a line among
them; scored as one screen against reference apps; axes: screen density, ease, taps to each section, glance, calm, consistency,
mental load. The charts follow the dataviz rules (single series, no legend, thin marks, a recessive grid, a goal as a dashed
line; and first, whether it needs a chart at all).

Part `ipage`, 360 options: the order (now, graph, history / now, history, graph) × a discrete item's graph (Water: bars, a dot
per glass, lollipops, the days with each count, or tiles with no chart) × a continuous item's graph (Weight, which does not add
up, and Reading's time, which does: a line, faint days under a 7-day mean, an area, each week's lowest to highest with its mean,
bars, or today's value with a sparkline) × the period (7 d · 30 d · 1 y chips / ‹ October › as the calendar / a fixed 30
days) × history (a list / rows under day headers). Each option drawn whole for Water, Weight and Reading at 360×740 and
measured. Controls drawn the same way: Chronicle's activity page (from its code), Loop's habit page, Track & Graph (the page is
its data list; graphs on their own tab).

**Fixed on the way** (each time a control reached the front, or a drawing was wrong):
- **Two colours were never defined** (`--fg`, `--line`; the kit has `--ink` and `--dim`): line graphs drew no line, and **T3b.5's
  bar and ring forms drew blank**, likely why the owner “saw no examples of bars, rings or percents”. Every drawing redrawn.
- The controls were first hand-scored and all reached the front; they are now drawn and measured as the options.
- Density first measured how full the first screen is (the most crowded won); it is now what decisions 17 and 18 measured:
  rows read without scrolling, and text cut.
- “Graph seen” now needs a drawn graph (Track & Graph's line naming its tab had counted).
- Mental load now counts the arithmetic a page leaves (T3b.5c's rule: Loop's percentages, a trend read off a list, the tiles'
  “last week”), and no longer counts a graph's axis labels as numbers to hold. One edit dropped the options' calm score
  for a run (a comment swallowed it); caught and rerun.

**Result: all three controls lost** (Chronicle 1,667.5, Track & Graph 1,908.5, Loop 2,084). 4 options on the front, all:
**now, then history, then the graph; history under day headers; a line for continuous values; bars or lollipops for counts.**

| Option | Rows seen (of 12) | Taps | Mental load | Consistency | Rank sum |
|---|---|---|---|---|---|
| bars · line · ‹ October › | 12 | 12 | 5.2 | 3 | 1,039.5 ★ |
| lollipops · line · ‹ October › | 12 | 12 | 5.2 | 3 | 1,039.5 ★ |
| bars · line · 7 d / 30 d / 1 y chips | 12 | 9 | 6.1 | 2.5 | 1,058.5 ★ |
| lollipops · line · chips | 12 | 9 | 6.1 | 2.5 | 1,058.5 ★ |
| bars · faint days under a 7-day mean · ‹ October › | 12 | 12 | 5.7 | 3 | 1,088.5 |

- ‹ October › reads as T2's calendar and carries fewer numbers; chips reach a year in one tap (‹ › needs the month's
  picker).
- Tiles, the distribution, the band and the area never reach the front; the sparkline did only before the axis labels stopped
  counting.

Status (then): **T3b.7 scored: awaiting the owner's pick; then T3b.6 settled against it.**

### T3b.7a The graphs, per kind of value, from real apps (owner, 2026-10-16)

The owner asked whether T3b.7's graphs came from real-world examples (they did not: they were drawn from the dataviz rules),
and to survey the apps on the phone and more if relevant, score the graphs per kind of value first, then re-score the page.
Axes (owner): fit to the data, readability at phone size, calm, mental load; “Consistency has the lowest weight, other
screens currently display no graphs and accuracy/readability of data representation is much more important in this scoring
pass”. Placeholder data only, deleted at the end.

**The survey** (geometry and labels only, in the gitignored `_screens-sources/t3/goals/graphs/notes.md`): openScale (a
smoothed line with a dot per entry; its Graph tab puts four series on two y-axes, the weight drawn flat on a kcal scale),
Loop (a percent score, its line, history bars with values, streak bars), Track & Graph (graphs as separate components; a
line's range “Dynamic”, fit to the data), Chronicle (bars with no axis, a stub for a day with no entry), Streak (completion
and streak tiles, days as squares), aTimeLogger (a pie with a legend; bars behind a paywall), Timety (two units on one
axis), drip (from F-Droid: one column per day, weekends shaded, a recessive 0.5° grid, the y-range fixed to the plausible
band so one value does not stretch it). OpenTracks/FitoTrack skipped (owner).

**Six parts, one per kind** (`tools/screens/t3_graphs.py`, registered into `t3_opt.py`), 30 placeholder days each: Water
(counts, goal 8), Mood (1–5), Walk (yes/no), Lunch (a choice of four), Reading (minutes that add up, goal 30), Weight (kg,
not every day, goal 70). Each option: a form × the y-axis (grid / the two ends / none) × the values printed (none / the
last / every one); for counts and minutes a range from zero or fit to the data (a line only); for the weight a range fit,
plausible (drip's) or from zero. 392 options and 12 controls, the surveyed apps' own charts.

- Fit, computed from the drawing and the data: a day with no entry drawn as zero; a line across empty days (a weight's
  entries joined with a dot each excepted); bars not from zero; a sum implied of a weight; a rating drawn as a quantity, or
  its scale cut short; a line through whole values; smoothing; the goal outside the range; two units or two axes.
- Readability, measured at 360×740: the smallest text, text overlapping or cut, the smallest mark and the pixels for one
  step (both capped where plainly seen: 6 px and 12 px, hand-set), and the encoding by Cleveland and McGill's ranking
  (position, length, angle, shade).
- Calm: the marks' ink, day-to-day jitter in pixels (floored at 3 px, hand-set), percent scores and streaks.
- Mental load: each kind's three questions answered from the graph (0 read off … 3 not answerable; **hand-set per form**),
  the numbers printed / 10, a second series, a legend.
- Consistency: forms shared with the other kinds, weight 0.25 in the total and not deciding the front (toast_opt's new
  `WEIGHTS`).

**Fixed on the way:** Chronicle's control was charged less than the options for reading today against a goal it does not
draw; Track & Graph's line reached the counts' front on its fitted range, which the options lacked (added, for lines only);
bare weekly bars ranked first for a total nothing on them states (an amount with neither axis nor value now costs 2);
Streak's and the pies' controls reached the front on 11 px date labels and on pixels past the point of seeing (labels now
12 px, readability capped, encoding counted, the choices' bars thin); a weight's range from zero was “calmest” by hiding
the trend (the jitter floor); a crashed run left stale weight scores that the rerun resumed (cleared and rescored).

**Result: all twelve controls lost.** The fronts:
- Counts: a dot per glass; a line or lollipops with today's number printed; the days at each count.
- Ratings: a dot per day at its level, today's printed; the dots under a 7-day mean.
- Yes/no: a mark per day with “18 of 30 days”; the running count, today's printed.
- Choices: a letter per day; days per choice as thin bars, most first; a row per choice.
- Minutes: the month's running total against the goal's pace; lollipops; a line; weekly totals; bars under a 7-day mean.
- Weight: dots or a line in the plausible range with today's value printed; smoothed lines; a sparkline; the weekly band;
  one line from zero survives on a near-tie in ink (flagged: its 0.8 px step reads nothing).

Status (then): **T3b.7a scored: awaiting the owner's pick per kind; then T3b.7 re-scored with the picks (the order question, the
additive and non-additive split), then T3b.6.**

### T3b.7b The graphs scored inside the item's page (owner, 2026-10-16)

The owner: “To assess density and legibility, I think graphs should be scored inside their context/page”. Answers: both of
T3b.7's orders (now, graph, history / now, history, graph) with the period control (chips / ‹ October ›); the plot's height
80, 130 or 180 px; one page per kind; axes T3b.7a's four and consistency (0.25), plus T3b.7's density (history rows seen, text
cut), glance (now, a drawn graph and a history row above the fold) and taps (the graph, a year, editing an entry, settings).
Parts `gp_*` (T3b.7a's `gk_*` superseded, kept on record): 4,700 pages, 12 controls (each app's chart in the same page).

**Fixed on the way:** the first run gave each page 4 history rows, so every page fitted, both orders tied and density could
not tell heights apart; each item now has 12 rows over six days (a header per run of one day).

**Result: all twelve controls lost.** On every front the period is chips (a year in one tap). The order: now, graph,
history leads every kind (glance 3: now, graph and a row in view); now, history, graph shows 6 rows but drops the graph
below the fold, and stays on the fronts only on that trade. The height depends on the kind:
- Counts (Water): a dot per glass, 130 or 80 px, no axis; also a line or lollipops with today's number, the days at each count.
- Ratings (Mood): 80 px only: a dot per day at its level with today's number; the dots under a 7-day mean.
- Yes/no (Walk): a mark per day with “18 of 30 days” at 80 px, or the running count at 180.
- Choices (Lunch): a letter per day at 80 px; a row per choice or thin bars per choice at 130–180.
- Minutes (Reading): the running total against the goal's pace or a line at 80 px; lollipops, bars under a 7-day mean.
- Weight: dots in the plausible range with today's value at 180 px (a 0.5 kg step 15 px tall), or at 80 px (6.7 px).

Status (then): **T3b.7b scored: awaiting the owner's pick per kind (and so the order and height); then T3b.6.**

**The owner's picks (2026-10-17):** every page now, graph, history (`ngh`), the period as 7 d / 30 d / 1 y chips, no y-axis:

| Kind | Graph | Values printed | Range | Height | Its rank |
|---|---|---|---|---|---|
| Counts (Water) | a dot per glass | none | from zero | 80 px | 5th of 782, front |
| Ratings (Mood) | a dot per day at its level | today's | the scale | 80 px | 1st of 566 |
| Yes/no (Walk) | a mark per day | “18 of 30 days” | - | 80 px | 1st of 290 |
| Choices (Lunch) | a letter per day | none | - | 80 px | 1st of 122 |
| Minutes (Reading) | the month's running total against the goal's pace | none | from zero | 80 px | 1st of 866 |
| Weight | dots | today's | plausible | **open: 180 or 80** | 180 1st, 80 5th of 2,306 |

- **Every past log, everywhere, hidden under a collapsed line** (owner). The history no longer competes with the graph
  for the fold, so the heights above were measured against a page that no longer exists: they hold until the page is
  re-scored with its new contents.
- **On the item's page** (owner): the log control; the Paced timer's controls; optionally a goal and a reminder tied to
  it; a button opening the item's settings as a bottom sheet; “something else?” asked.
- The weight's height, asked: the dots are 6.4 px at every height; what shrinks at 80 px is the room between values (a
  0.5 kg step 6.7 px, about one dot, against 15 px at 180), the month's 1.9 kg trend about 25 px against 57.

Status (then): **T3b.7b picked (the weight's height open); next the item's page re-scored with its new contents and the history
folded; then T3b.6.**

### T3b.7c The item's page with its new contents (owner, 2026-10-17)

The owner's answers: heights re-scored in the new page, 100 dp added, everything measured in dp (the mock is 360 dp wide;
its CSS px are dp); on the page a note the user adds, labels, Undo of the last log, adding a past entry, Pin to Today, and a
statistics line scored against the graph conveying the same; in the settings sheet the habits built on it, labels, Delete
(to the Trash) and a counter goal's reset; editing an entry scored later. Placements scored (owner: “score all”): a past
entry beside the log control, on the folded history line, or by a long press; the pin in the header or on the goal line;
the note and labels under the name or at the bottom. The statistics per kind as proposed (counts usual a day and the month's
total; ratings usual; yes/no days this month and the longest gap; choices the most often; minutes the month's total and
usual a day; weight the month's change and the lowest). Axes T3b.7b's, taps now to every element (a missing one costs 3),
plus discoverability (a long press is hidden) and clutter (tap targets and text pieces on the first screen, in Calm).
Parts `ip2_*`, 144 pages a kind; the control a Chronicle-like page (Log session, range chips, the kind's app chart, tiles,
Goals, recent entries unfolded).

**Fixed on the way:** ink was measured over the chart's own area, so a taller chart with the same marks read calmer (yes/no
and choices first came out best at 180; **T3b.7b's height ranks carried the same bias**, now superseded here); ink is over a
fixed 130 dp plot. Clutter counted text in the page's body only, so the header's pin went uncounted; density counted
sections, so statistics carried by the graph counted one fewer; the statistics line was one text piece against two in the
graph. All three corrected.

**Result: every control lost; with the history folded, every option fits on the first screen**, so taps, glance and
density cannot tell the placements apart:
- the note and labels at the top or the bottom, the pin in the header or on the goal line, and the past entry's three
  places all reach the fronts in equal numbers; a long press trades a hidden control for one item less on screen;
- the statistics: a line or the graph carrying them tie (the same facts, the same pieces); none trades a lower mental load
  (the facts read, not worked out) for fewer pieces on screen.
- **Heights, measured:** counts 80, 100 or 130 dp; ratings 80; yes/no and choices any (their marks do not grow); minutes 130
  or 180 (at 80 a 30-minute step is 2.4 dp); weight 180 only (a 0.5 kg step 15 dp, against 6.7 at 80).

Status (then): **T3b.7c scored: the placements are the owner's choice (the measures tie); then T3b.6.**

**Pages cleaned (owner, 2026-10-17: “clean up the HTML files by removing scores and screens of past discarded options”):**
`toast_opt`'s options and scores pages now show a superseded part as one line, and a decided part as its picks only (the
options not picked and the controls leave the drawings; the score table keeps the picks and the controls' verdict). Every
score stays in the part's `t3-<part>.json`. T3b.7 (`ipage`) marked superseded by T3b.7b and T3b.7c. T3 and T2 rebuilt
(T3 options 3.3 MB to about 1.5, scores 13.9 MB to about 4); T1's pages predate the picks in the machinery and were left.

### T3b.7d The item's page from real apps' structures, with Harmony (owner, 2026-10-17)

The owner: every height drawn for every kind (consistency); chips are not used on other screens; “all large asymmetric
empty spaces need to be reconsidered as something to avoid, as they break the ‘glance’ flow of the page” (the space
beside the chips); the page's organisation needs real-world examples for its structure; is Harmony an axis anywhere?

**Harmony found:** not as an axis here (only palette harmony), but the cross-project axis harvest
(`Sci-Fin/design/axis-catalogue-2026-10-14.md`) holds its parts: unjustified empty space (Factotum `capture_v3.py`),
visual balance (craftkit imgstat), focal point (`sheet_weight.py`), spacing rhythm (typography-spacing-core).

**Owner's answers:** Harmony = asymmetric empty space, left/right and top/bottom balance “without sacrificing density”,
spacing rhythm, edge alignment; period controls a full-width segmented control and ‹ October › as T2's calendar (a
chart swipe dropped: decision 17 has no swipes); the survey from the phone's apps, more FOSS (Droid-ify) and proprietary
(Aurora); axes T3b.7c's plus Harmony (leads), Likeness to the survey, Consistency raised; weights on a 1–4 scale: Taps 2,
Consistency 2, the rest 1. Templates (owner): cards, grid, form, flat.

**The structure survey** (`_screens-sources/t3/goals/structure/notes.md`, geometry only, placeholder data deleted, the
ten survey apps uninstalled; Daylio, Bearable and the budget app kept with our data removed): Daylio (one ‹ month ›
header for the whole statistics page, full-width cards, a card's foot filled at both ends), Habitify (← name ✦ ⋮, tabs,
one full-width ‹ ott, 2026 ⌄ › header, a streak card, statistics as tiles in pairs, a calendar card, chart cards),
Waistline (full-width dropdowns stacked before the chart, a folded timeline), FitoTrack (a two-column label/value grid
before and after each chart), a budget app (a card row two-thirds full: the lopsided gap), Bearable (account wall,
skipped), Gadgetbridge (needs a device; from its listing).

**Part `ip3_*`**, 384 pages a kind: template × period control × height 80 / 100 / 130 / 180 dp × past entry × pin ×
note and labels; two facts a kind in every template. Harmony measured: asymmetric empty area of every row of boxes, the
first screen's ink split both ways (screenshots through the kept-open browser), gaps between blocks, distinct edges.
Harmony leads within 5% of its rank-sum range (hand-set).

**Fixed on the way:** the labels row left 183 dp empty at its right (“+ label” now at the right edge), and the history
line 189 dp (its chevron now at the right edge): design fixes the measure found, applied to every option; the control
page's rows escaped the asymmetry measure (rows now found by kind); the tools' plugin paths pointed at the old
`gold-standard-local` marketplace (now any marketplace).

**Result: every control lost.** Once the rows are filled at both ends, Harmony turns on balance, mostly top/bottom:
- **Cards (Habitify, Daylio) leads four kinds** (ratings, choices, minutes, weight): the graph in a card and paired tiles
  spread the ink down the screen (top/bottom imbalance 0.06–0.08 against 0.22–0.28 for flat).
- **Flat leads counts and yes/no**, whose graphs are light; grid follows close; form (folded statistics) is last everywhere.
- **‹ October › leads the totals** (consistency with T2, weight 2); the segmented control stays on every front.
- Heights: ratings 80 first; minutes and weight 130; choices 130; counts and yes/no any (their marks do not grow).
- The past entry on the history line or by a long press; beside the log control only for counts.

Status (then): **T3b.7d scored: the owner picks the template (one for every kind, or per kind), the period control and the
height; then T3b.6.**

### T3b.7e The item's page with its function hierarchy (owner, 2026-10-17)

The owner: “function hierarchy hasn't been taken into account at all. E.g. Labels are not as important as the
tracking/timer panel. Logging an entry shouldn't be hidden in the History line. Taller graphs score higher on readability
but hide information behind scrolling, which is a similar issue to number of taps.”

**Owner's answers:** the hierarchy, rank 1 first: the tracking panel (today's value, Log, the timer and Paced, adding a
past entry), the goal line, the graph, the statistics, History, Pin, the note, labels (settings in the ⚙ sheet); a past
entry is made in Log's sheet (today preset, a day field), no control of its own; an element below the first screen costs
a scroll in Taps, by importance; Hierarchy = order follows rank, prominence follows rank, above the fold by rank; single
actions may be glyph buttons; **Pin is a glyph just left of Settings** (owner, the same turn).

**Part `ip4_*`** (T3b.7d's `ip3_*` and T3b.7c's `ip2_*` superseded): template × period control × height × the note and
labels as rows, as glyphs in the header, or as a spread glyph strip × top or bottom; importance 9 − rank (hand-set).
Hierarchy measured on tagged elements: order inversions and area inversions weighted by the rank gap (the header's
actions outside the content's order), and the importance-weighted share on the first screen.

**Fixed on the way:** the control page's parts were untagged and escaped Hierarchy (tagged by function); with Harmony
leading alone, pages with the labels and note above the tracking panel (46 rank-gaps of inversions) still reached every
front, so **Hierarchy co-leads with Harmony** (my call, flagged; reversible); the machinery's lead on several measures
used the first measure's tolerance for all (each shortfall now in its own tolerance; parts with equal tolerances rank as
before: measure3 keeps its 82 on the front).

**Result: every control lost; every front keeps the hierarchy (at most 1 rank-gap), and nothing on a front scrolls.**
- The note and labels as a spread glyph strip at the bottom win almost everywhere (glyphs in the header for yes/no):
  as rows they took the room a taller graph needed and sat above higher-ranked parts.
- With the extras compacted, taller graphs cost no scroll: weight, choices and counts reach 180 dp, minutes 130–180,
  yes/no 130; ratings fit at every height.
- Cards lead ratings, minutes and weight; grid and cards counts; flat yes/no; choices spread over all four.
- The period: the segmented control and ‹ October › share the fronts.

Status (then): **T3b.7e scored: the owner picks the template, period control and height (one for every kind, or per kind); then
T3b.6.** Phone cleanup paused: the Sci-Fin session took the phone mid-confirmation in Loop (Walk and Water perhaps
deleted); Tendril, Chronicle and Track & Graph samples still owed.

### T3b.7f Every graph at every height; the note and labels redrawn (owner, 2026-10-17)

The owner: the two circles under the graph were unreadable (the note and labels as faint emoji in 48 dp rings); “Note:” a
tappable underlined word at the left with a thin gap above and below, opening a text box, the saved note slightly greyer
in a borderless static card, edited only through the word; labels as small flat oval chips or as underlined words
“garden, home, hobby, +”; **the period: the segmented control** (owner's pick); why 100 dp scores low, and graphs
that suit it (searched online, not from memory); Lunch's letters (options may share initials); the pages newest first
with rules per pass.

**Owner's answers:** re-open every form at every height, with compact forms added; Lunch tries lanes, a share bar with
the last 7 days as words, and a shape per option; the note and labels scored as one row or two, below or above History;
the pages newest first, a replaced pass one line (the commit and its JSON), nothing replaced drawn.

**Why 100 dp lost in T3b.7e:** no page scrolled at any height, so height cost nothing; it moved only readability (to
130 dp) and vertical balance, and the balance counted the graph's own ink and treated a blank plot as filled (Lunch's
one-line strip in a 180 dp card reached the front).

**Parts** (factored: the note and labels barely touch the graph): `ip5_*` form x height x template (the note and labels
one row of words below History); `ip5n_*` labels (chips, words) x arrangement (one row, note first, labels first) x
position (below, above History) x template, with the T3b.7b graph at 130 dp. Each form keeps its best T3b.7b settings.
New forms: a sparkline with today's value large (counts, ratings, minutes, weight), a goal-met strip (counts, minutes),
Lunch's lanes, share bar and shapes. New measures: void (Harmony; the tallest blank band inside the graph's box beyond
24 dp, HAND-SET) and codes (Readability; options named by an initial).

**Fixed on the way (each found by a wrong front):**
- Hierarchy's lead as a rank-sum: hundreds of options tied, so a one-gap edge (a folded statistics line) put every front
  on one template; it now leads in its own unit, within one rank-gap of the best (machinery: a lead key may sum raw
  measures).
- The balance counted the graph's ink: filled bars and areas led every front (bars for a weight among them); the graph's
  box is masked out of the balance, its emptiness left to void.
- The note's element: its word in one arrangement, word and card in the others; as a card it outranked History and the
  goal line and the control led Hierarchy; the note is its word everywhere (the card is static grey content).
- “Today against the goal” / “now” is answered by the tracking panel and goal line on every page: no graph
  earns it (the sparkline's large value repeated the panel's and was credited).
- Drawing: a space before each label comma; the sparkline's goal label sat on its bars (now under today's value).
- The design critique (creative-design-suite): “Note:” is 32 dp tall and the label words about 20 dp; the thin gap
  the owner asked for needs an invisible 48 dp hit area in the app (spec note, not drawn).

**Result: every control lost.**
- Height: once the blank plot and the graph's ink stopped counting, the shortest pages lead: 80 dp best for ratings,
  yes/no, choices and minutes; counts 130 (80 and 100 within 30 of it); weight flat (180, 130, 100, 80 within 14).
  100 dp sits second or third everywhere, no longer last.
- Forms (lowest sum): counts the sparkline (columns), then line, dots; ratings sparkline, then strip; yes/no the running
  total; Lunch the share bar, then strip and lanes (lanes fill most of its front); minutes and weight the sparkline.
  The sparkline repeats today's value from the panel: an owner's judgement whether that is a cost.
- Template: cards lead every kind (form shares several fronts).
- The note and labels: below History in every kind; the note first, then the labels (labels first for yes/no and
  minutes, within 2-13); **words beat chips in every kind** (consistency with the note's word, and calmer).

**Pages:** `t3-options.html` and `t3-scores.html` are built newest pass first (the first commit of each part's record),
with the rules at the top; a replaced or discarded part is one line naming the commit that last scored it and its JSON.

Status (then): **T3b.7f scored: the owner picks the form and height per kind (or one height for all), the template, and the
note and labels' form and order; then T3b.6.**

**Owner's picks (2026-10-18): cards for every kind; 80 dp, the weight 100 dp.** All on their fronts:
- Reading: the sparkline (columns), 1st of 144.
- Lunch: the share bar with the last 7 days as words, 1st of 112.
- Water: dots, a dot per glass, 11th of 144.
- Weight: the sparkline, 100 dp, 3rd of 128.
- Mood: dots with the 7-day mean (avg), 10th of 112.
- Walk: the running total, 1st of 80.

Status (then): **T3b.7f graphs picked; open: the note and labels (words or chips, the note or the labels first; every kind
puts them below History); then T3b.6.**

**Owner's picks (2026-10-18): the labels as words; the note first, then the labels, below History, on every screen.**
On the picked cards template this is the lowest sum for Water, Mood, Lunch and Weight, 2nd for Reading and 3rd for Walk
(of 48). It sits off the fronts only because Hierarchy's lead favours the form template, whose folded statistics line
is smaller (one rank-gap); the cards were picked with the graphs.

Status (then): **T3b.7f picked; next T3b.6, one home per thing, settled against the item's page.**

### T3b.6b One home per thing, settled against the item's page (owner, 2026-10-18)

**Owner's answers:** the item's page is the fixed home of what T3b.7f gave it; only the repeats elsewhere are scored;
drawn and measured, not hand-counted; This week, Saved charts and Review's day (T3c, undesigned) drawn as minimal frames
from their sources with only the repeat varying, Harmony and Hierarchy measured on the designed screens only (Measuring
T3b.1d, the Hub sheet T1.4 A0); axes: redundancy, customization, taps, glance, mental load, consistency, Harmony,
Hierarchy, settings burden; **Redundancy leads**; Taps 2, Consistency 2.

**Part `where2`** (`tools/screens/t3_where2.py`; T3b.6's `where` replaced): Measuring's running strip (kept, a doorway,
removed, the person's choice) x the row's today amount (no, yes) x the row's goal line (shown, the person's choice,
removed) x Review's day sessions (kept, doorways, removed) x This week's item charts (kept, totals with doorways,
removed) x Saved charts (kept, removed) x the Hub's Pinned and recent (kept, pins only, the person's choice, dropped):
1,728 options. The walk's seven tasks measured on the drawings (a scroll for a target below the fold, a tap for a folded
label). The control: the source apps merged as they come (Chronicle's dashboard over Measuring, its Frequent list on
the Hub, every repeat kept).

**Flagged (my operationalisation, reversible):** Hierarchy on the other screens is “a screen's own function outranks a
repeat of another screen's thing” (a repeat drawn above the screen's own rows is an inversion; the share of its own rows
on the first screen); the lead is within one kept repeat of the least redundant (HAND-SET).

**Result: the control lost** (rank 1,019 of 1,729). With Redundancy leading, the front (8) removes nearly everything:
the strip removed (the running row's own ■ pauses it, one scroll down), the row says “last” only, the goal line
removed on 6 of 8, This week's charts and Saved charts removed on 7, the Hub's Pinned and recent dropped on all 8;
Review's day keeps its sessions on one. The lowest sums overall keep three repeats instead (Review's sessions, This
week's charts, Saved charts: taps 15 against 19-23 on the front), so the lead is what removes them.

**Read with care, for the owner:** three front results contradict approved screens: the strip (T3b.1d), the goal line
on the row (T3b.5, glance on the row) and the Hub's Pinned and recent (T1.4 A0). On the Hub, dropping the list wins on
Harmony and Hierarchy while costing 3 taps to reach a recent item.

Status (then): **T3b.6b scored: the owner settles each repeat.**

### T3c.1 Review, defined before it is drawn (owner, 2026-10-18)

The owner: “Review Thursday, This week and Saved charts are not supposed to be different screens. Instead, there should be
one screen reachable from the Measuring page that handles this information via overlapping graphs. Review with a default
today's data graph, and selectable weekly, monthly, 6-month and yearly spans. […] 6-month gets a weekly average to
represent data, yearly gets a monthly average. When no log is made, the input is empty, not 0, it does not count towards
the average. The daily review list could also belong under a collapsed line at the bottom in Journal (tbd).”

**The definition (owner's answers, 2026-10-18):**
- **One screen, Review,** replaces This week, Saved charts and Review's day. Reached from a glyph in Measuring's header
  and from the Hub's Review card, which keeps one entry, Review (This week, Time totals and Charts leave as entries;
  History to Journal, tbd). The day's list of entries: a collapsed line at the foot of Journal (tbd, not designed now).
- **Spans, a segmented control, rolling and ending today:** Today (the default) · Week (7 days) · Month (30 days) ·
  6 M (26 weeks) · Year (12 months). **The item's page takes the same five** (its 7 d · 30 d · 1 y replaced), with
  the same rules; its graph forms and heights stay as picked (T3b.7f).
- **One point per bucket:** a day in Week and Month, a week in 6 M, a month in Year. **Empty is not zero:** a day with
  no log is left out of every average. A bucket resting on few logs is drawn like any other (owner: “show as is”).
- **Aggregation, workshopped per kind and scored:** counts and minutes (the mean of logged days / the bucket's total /
  days the goal was met); yes/no and choices (the share of logged days / a count of days / Gantt-like runs in a lane);
  weight and ratings (the mean of entries, to confirm in the workshop).
- **Overlap, scored:** percent of goal; each item scaled to its own range; stacked lanes on one time axis; and more
  complex forms (Gantt, KPI rows, or a form of our own) found in the survey.
- **Today, scored:** a timeline of the day (entries and sessions where they happened) / today against goals (KPI rows)
  / both, stacked.
- **Which items, scored:** saved sets the person picks / every item with data in the span / the items pinned to Today.

**Axes:** T3b.7f's set (Harmony, Hierarchy, Fit, Readability, Calm, Mental load, Density, Glance, Taps, Likeness,
Consistency) with Comparability (two items compared at a glance), Honesty of averages and Customization burden.
**Comparability leads, measured with 2 and with 10 items.** Taps 2, Consistency 2 (as T3b.7), the rest 1. Consistency
does not weigh a chart's width: Review's chart may be wider or narrower than the item page's.

**Survey (geometry only, placeholder data, as before):** online examples (Gantt, KPI, small multiples, published
screenshots and docs); on the phone (Chronicle's Charts, Track & Graph's group graphs, Loop, openScale, Tendril's
Review); FOSS through Droid-ify (Gadgetbridge, FitoTrack, Waistline); Aurora (Bearable, Daylio and the like).
Installs and removals as T3b.7d's: each download confirmed with the owner first, the apps removed after, our samples
deleted.

**Effects on earlier passes:** T3b.6b's Review's day, This week and Saved charts dimensions are moot (one Review screen);
its other repeats (Measuring's strip, the row's amount and goal line, the Hub's lists) still await the owner's
settling. T3b.7f's period control changes from three segments to five on the item's page.

**The workflow, staged so each stage's pick narrows the next (fewer drawings, no re-runs):**
1. Survey: online first (no installs), then the phone's apps, then FOSS and Aurora (downloads confirmed one by one).
2. Aggregation per kind, scored on the graph alone (as T3b.7a): every rule x span for the six kinds; the owner picks.
3. Overlap and items: the forms (percent, own range, lanes, Gantt/KPI/new) x the item sets, drawn with 2 and 10 items;
   Comparability leads; the owner picks.
4. Today: the three forms, with the overlap picked; the owner picks.
5. The whole Review screen and the item page's five segments, scored in their pages (as T3b.7f); the owner picks.

Status (then): **T3c.1 Review defined; next its survey (online first).**

**Online survey (2026-10-18; notes in `_screens-sources/t3/review/notes.md`, gitignored):**
- **Long spans:** Apple Health's D · W · M · 6M · Y is the owner's idea almost exactly: each span reports an average
  per day, 6M as a bar per week (one author's reading). HealthKit skips intervals with no samples rather than counting
  zero; Garmin's weekly averages carry a count of days with data. Empty-is-not-zero is the platforms' own rule.
- **Several items:** indexing each series to a common base cut comparison errors in a controlled study (Aigner et al.,
  2011): the percent-of-goal and own-range candidates. Separate charts per series (small multiples, horizon graphs) did
  better over long spans, shared-space lines over short ones (Javed et al.): lanes for 6M, Year and 10 items, overlap
  for Today, Week and 2 items. Dual y-axes are criticised as arbitrary: a control, not an option.
- **Today:** the bullet graph (Few: a label, one scale, the measure, a target mark, muted grey ranges) for today against
  goals; Toggl's 15-minute day timeline for the day's entries and sessions.
- **Yes/no and choices over a year:** only year grids (heatmaps, ruled out for graphs, T3b.7a) were found; runs as bars
  in a lane per item would be a form of our own.

**Candidates carried to stage 2 and 3:** overlap = indexed lines (percent of goal; own range), stacked lanes (small
multiples), horizon rows, Gantt-like runs; Today = bullet rows, a day timeline, both; the control = dual y-axes on one
chart (Oracle-like, up to four series) with every item overlaid.

Status (then): **T3c.1 online survey done; next the survey on the phone (Chronicle's Charts, Track & Graph, Loop, openScale,
Tendril's Review), then FOSS and Aurora, each download confirmed with the owner.**

**Phone survey (2026-10-18; placeholders made and deleted; owner: survey apps stay installed from now on):**
- **Track & Graph** is the nearest model: spans all / day / week / month / 3 months / 6 months / year / custom; a line
  graph overlaps several items, each with a moving average (day to year) or totals per hour / day / week / month /
  year, and an offset and scale per line to put different units on one axis (by hand); a bar chart totals or counts one
  item per period.
- **Loop:** KPI rows (today / week / month / quarter / year against the goal scaled to each); score and history with a
  day / week / month / quarter / year bucket list; a weekday-by-week calendar grid and a weekday-by-month frequency
  grid over a year.
- **Chronicle:** a saved-chart builder (name, line / bar / pie, 7d / 30d / 90d, several sources as chips): the
  "saved sets" candidate.
- **Tendril's Review** is a triage queue, not a data review: no model for Review here.
- openScale is not on the phone.

**For the stages:** periods-as-buckets (Loop, T&G totals) and moving averages (T&G) are two distinct ways to build long
spans; the owner's rule (6 M by weeks, Year by months, means of logged days) is the bucket way. Per-line offset and
scale is how T&G overlaps units; it needs setup, which Customization burden weighs. Loop's KPI rows are the bullet
rows' nearest app form.

Status (then): **T3c.1 phone survey done; next FOSS (Gadgetbridge, FitoTrack, Waistline through Droid-ify) and Aurora
(Bearable, Daylio), each download confirmed with the owner.**

**FOSS survey (2026-10-18; FitoTrack, Waistline, Gadgetbridge installed through Droid-ify, approved, left installed; no
data entered, every permission and personal-data prompt declined; Daylio and Bearable were already installed):**
- **FitoTrack:** a period bar (day / week / month / year / all, with the period named) over one stacked card per
  measure: small multiples by measure, the lanes candidate's app form.
- **Waistline:** spans week / month / 3 months / 6 months / year / custom, one statistic at a time, bars or line; its
  chart settings show the average and the goal by default (a trend line and a 7-day moving average off).
- **Gadgetbridge:** a today dashboard of reorderable widgets (the customizable-board model, as Today) and a month
  calendar of goal status; "show averages in charts"; and **a sleep interval deciding which day a session crossing
  midnight belongs to** - Review's buckets need the same rule for sleep and any span over midnight (an open question
  for the aggregation stage).

Status (then): **T3c.1 FOSS survey done; next Aurora's two (Bearable, Daylio, already installed), then stage 2.**

**Aurora's two (2026-10-18; no entries made):** Daylio's statistics are a column of cards for the calendar month (a
streak row, the mood chart, the daily average mood, counts of moods and activities, often together, mood stability,
goals, milestones), each a separate chart, none overlapping items. Bearable still opens on an account wall: not
created; its comparison graph is known from its docs.

**The survey in one line:** spans like the owner's are common (Apple Health, Track & Graph, Waistline); overlapping
items on one graph is rare (Track & Graph with a hand-set offset and scale per line, Bearable's bar plus line);
stacked cards per measure are the norm (FitoTrack, Daylio, Gadgetbridge); KPI rows against a scaled goal appear in
Loop. Open for stage 2: which day a span over midnight belongs to (Gadgetbridge's sleep interval).

Status (then): **T3c.1 survey done; next stage 2, aggregation per kind scored on the graph alone.**

### T3c.2 Review's long spans: one point per bucket, per kind; and midnight (owner, 2026-10-18)

The owner: score every rule per kind, and the three midnight rules (“score all three”). **Parts `rv_*`**
(`tools/screens/t3_review.py`): a year of placeholder logs per kind with gaps (about 15% of days unlogged, weight on
45% of days, a three-week holiday with nothing logged); each rule drawn at 6 M (26 weeks) and Year (12 months) in a
312 x 130 plot; Week and Month draw the days themselves, so the rules differ only there. Each kind's control: empty
counted as zero (no for yes/no; the options' codes averaged for choices), the error the owner ruled out.
`rv_midnight`: a Sleep night (23:10-07:00) and late Reading (23:30-00:20) drawn per day at Week and Month.

**Axes (graph alone):** Fit, Honesty of averages (a total on a partial bucket drawn >10% under its logged days' rate;
a bucket or window on under half its days drawn as any other, half a count each: the owner's “show as is” kept and
its cost shown), Readability, Calm, Mental load (HAND-SET question costs, flagged), Consistency (2). No lead:
Comparability and Taps belong to the whole screen (stages 3 and 5).

**Fixed on the way:** the goal's dashed line counted as the smallest data mark; the moving mean escaped the
few-logs cost; ink and a 1 px jitter difference were value-driven (empty-as-zero drew shorter, “calmer” bars and
kept the control on two fronts): Calm is now the median jump in meaningful steps above the 3 px flat floor;
Water's placeholder data almost never reached its goal (made to, about a quarter of days).

**Result: every control lost.** Lowest sums and fronts (★):

| Kind | Best | Also on the front | Off the front |
|---|---|---|---|
| Water (count) | mean of logged days ★ | 7-day moving mean | goal days; total (reads low on partial weeks) |
| Reading (minutes) | 7-day moving mean ★ | mean of logged days; goal days | total |
| Mood (rating) | mean of entries ★ | moving mean | low-high band |
| Weight | mean of entries ★ | moving mean; last entry | band |
| Walk (yes/no) | share of logged days ★ | runs | count of days (reads low on partial weeks) |
| Lunch (choice) | split bar per bucket ★ | runs; most frequent | - |
| Midnight | **the day it starts** ★ | - | the day it ends (unlike History); split (66 fragments, short days) |

Totals and counts of days fail on honesty: a week with three logged days reads as a low week. The mean of logged
days (the owner's rule) and the moving mean tie at the top for amounts; the bucket rule is the owner's stated idea,
the moving mean Track & Graph's.

Status (then): **T3c.2 scored: the owner picks the rule per kind and the midnight rule; then stage 3 (overlap and items,
Comparability leading at 2 and 10 items).**

**Owner's picks (2026-10-18): the mean of logged days for every kind** (for yes/no the share of logged days; for a
choice, which has no mean, each option's share of logged days: the split bar); **a session over midnight counts on the
day it starts.**

**Owner's note on colour:** the drawings are greys, so scoring may count overlap against forms that colour and opacity
would resolve once palettes and themes are decided. For stage 3: series are drawn told apart by provisional means
(line styles, opacity), and a series' identity is not counted against an overlapping form; marks hidden behind other
marks still count (opacity reduces it; it does not remove it). Flagged as provisional until the palette pass.

Status (then): **T3c.2 picked; next stage 3, overlap and items, Comparability leading at 2 and 10 items.**

### Gaps fixed before stage 3 (2026-10-20/22)

- **Tooling (Edge 155, updated 2026-10-16):** one-shot `--dump-dom` and `--screenshot` return nothing, and `cdp.py` took
  the exiting launcher for a dead browser: every tap gate and page build would have failed. Measure and render now go
  through the kept-open browser; a browser is closed over DevTools and waited for; profiles are named per process.
- **The item page's goal line and History** were tapped on a 20 dp text span: the 48 dp rows carry the tap.
- **Lunch's split bar** (T3c.2) had no key for its shades.
- **The purpose map** listed This week, Saved charts and Time totals apart: Review is one screen there now.
- **The note and labels' targets (owner, 2026-10-22): invisible tap areas of at least 42 x 42 dp,** centred on the word
  “Note:” and on each label word and the +; the thin gaps stay and neighbouring areas may overlap. Measured: every area
  42 x 42 dp or wider and reachable (hit-tested) on all six kinds' picked pages. An exception to the 48 dp rule, the
  owner's.

### T3b.6c The repeats re-scored with Review one screen (owner, 2026-10-22)

T3b.6b scored Review's day, This week and Saved charts as separate screens; T3c.1 made them one (Review, from Measuring's
header and the Hub's one-entry Review card). **Part `where3`** (`t3_where2.py`; `where2` replaced): Measuring's running
strip x the row's today amount x the row's goal line x the Hub's Pinned and recent, 96 options, the drawings carrying
Review's glyph and card; axes, weights and the Redundancy lead as T3b.6b. **The control lost** (rank 66 of 97).

| Repeat | Front (4) | Lowest total |
|---|---|---|
| Measuring's running strip | removed 3, the person's choice 1 | removed (the running row's own ■, one scroll) |
| The row's today amount | “last” only, all 4 | “last” only (today's amount ties) |
| The row's goal line | removed 2, shown 1, a setting 1 | **shown** (T3b.5c's approved line; removed 27 behind) |
| The Hub's Pinned and recent | dropped, all 4 | dropped (reaching a recent item: 5 taps against 2) |

With Review fixed, the lowest total now keeps the goal line (T3b.5's glance), unlike T3b.6b. The strip and the Hub's
list still contradict approved screens (T3b.1d, T1.4 A0); the Hub's list loses on Harmony and Hierarchy, not on taps.

Status (then): **T3b.6c scored: the owner settles the four repeats; then stage 3 of Review.**

### Outputs cleaned (owner, 2026-10-26)

The 39 replaced parts' records (`t3-<part>.json`, 7.3 MB) and the first scoring `t3-habits-v1.json` left
`docs/screens/t3/`; each page line now names the commit that holds the record (`git show <commit>:docs/screens/t3/t3-<part>.json`).
Picked parts keep their full records (fronts, ranks and the control verdicts are computed from every row). Kept, as inputs or
approved records: `habit-prototype.html` (T3a.2c's drawings render from it), `t3-references.json` (normalised into
`t3-refs.json` each run), `pace-try.html` and `run-try.html` (already the approved sheet and the picked place only).

### T3b.6c picked (owner, 2026-10-27)

Drawn first (the strip kept, as a doorway, removed; the Hub with its list), then picked:

| Repeat | Pick |
|---|---|
| Measuring's running strip | **the person's choice, off by default**: a switch in Measuring's ✎ edit mode; off, the running row's own ■ is the one place |
| The row's today amount | **“last” only** (“last 09:15”); today's amount is read on the goal line and the item's page |
| The row's goal line | **the person's choice, on by default** (T3b.5c's line), switched off in Measuring's ✎ edit mode |
| The Hub's Pinned and recent | **the person's choice, off by default**: a switch in the Hub's ⋯; off, the Hub is modules and their screens |

The switches sit on the screens they change (T1.8 N: ✎ holds a screen's own edits). This amends T3b.1d (the strip) and
T1.4 A0 (Pinned and recent): both stay available, off. Scored with every choice on by default, as the scorer counts a
choice, the combination ranks 44 of 97 (total 786, off the front; the control 67th, the lowest total 555.5 removing the
strip and the list). The defaults off remove two repeats the score charged; the three switches stay in its settings burden.
The options page draws the pick with its switches on.

Status (then): **T3b.6c picked; next stage 3 of Review (overlap forms × item sets at 2 and 10 items, Comparability leading).**

### Stage 3 groundwork: the 10-item set and Comparability (2026-10-28)

Two prerequisites for stage 3, in `tools/screens/t3_overlap.py` (not a part yet; `table`, `sheet OUT.html` and
`selftest` run it alone). The stage-3 forms are not scored or drawn here beyond throwaway sketches for the control.

**The 10 items** (placeholders on t3_review's year, seeded per item, the holiday logging nothing; logged = share of the
year's days):

| Item | Kind | Unit | Goal | Logged |
|---|---|---|---|---|
| Water | count | glasses | 8 | 0.83 dense |
| Push-ups | count | reps | none | 0.25 sparse |
| Reading | minutes | min | 30 | 0.74 dense |
| Practice | minutes | min | none | 0.26 sparse |
| Walk | yes/no | share of days | none | 0.86 dense |
| Stretch | yes/no | share of days | 5 days a week | 0.34 sparse |
| Lunch | choices | share of days on “home” | none | 0.82 dense |
| Weight | weight | kg | 70 | 0.46 |
| Mood | ratings | 1-5 | none | 0.78 dense |
| Focus | ratings | 1-10 | none | 0.28 sparse |

**The 2-item set: Reading and Mood** (minutes with a goal, a rating without one): two units, one goal missing.
Each bucket is the picked rule (T3c.2). **Provisional, flagged:** a choice enters an overlaid form as the share of
logged days on its named option; the picked split bar is four stacked shares and cannot be overlaid, so stage 3 must
say how a choice is drawn among other items.

**Comparability** (lower is better): for a pair of shown items, over the buckets where both have a point, the sum of
five parts, each 0 to 1. At 2 items the one pair; at 10 the mean over all 45 pairs. Each size is the mean of Month
(30 days) and 6 M (26 weekly means). Every form is drawn in the same 312 x 260 box.
- **Scale**, read from the drawing: same frame, mapping and unit of the plotted quantity 1; equal separate frames, same
  unit, unfolded 2; same unit but unequal or folded frames 3; different units 4. Cost (rank − 1) / 3. Cleveland and
  McGill (1984): position on a common scale is judged best, then on identical nonaligned scales; Heer, Kong and
  Agrawala (2009) for the horizon's layers.
- **Travel**: the vertical distance between the two compared marks over the box's height. Javed, McDonnel and
  Elmqvist (2010): shared space suits a small visual span, split space a large one.
- **Hidden**: the share of each compared series' ink under series drawn after it, times the provisional opacity (the
  owner's note: opacity reduces it, does not remove it; identity not counted).
- **Resolution**: pixels for a tenth of the plotted scale against 12 px (Heer et al. 2009: estimates degrade as charts
  shrink).
- **Flips**: the share of compared buckets whose drawn order (which sits higher in its frame) reverses under an
  equally legitimate choice the form leaves free: dual axes from zero or fitted to the data (Isenberg, Bezerianos,
  Dragicevic and Fekete 2011 on superimposed dual-scale charts); an own range over the span or over the year. Percent
  of goal and runs leave none.

Aigner, Kainz, Ma and Miksch (2011) found indexing cut comparison errors: the reason for the percent and own-range
candidates, not a part. The survey's “Javed et al.” paper is Javed, McDonnel and Elmqvist.

**HAND-SET (flagged):** the scale ranks' spacing (equal thirds); the five parts' equal weights; the box (260 px);
the gap between lanes (4 px); the opacity (0.6, provisional until the palette pass); a plainly seen step (12 px,
t3_graphs' constant); two horizon layers; the control's axes given to units in item order (the cap of four is
T3c.1's); the line styles telling series apart (provisional); the items' names, scales and densities.

**The control** (dual y-axes, every item overlaid on its unit's axis, up to four) against throwaway drawings of the
five candidates:

| Form | 2 items | 10 items |
|---|---|---|
| own range, overlaid | 0.49 | 0.68 |
| stacked lanes | 0.93 | 1.69 |
| horizon rows | 1.25 | 1.84 |
| percent of goal (own range where no goal) | 1.44 | 1.11 |
| Gantt-like runs | 1.50 | 1.22 |
| **control: dual y-axes** | **1.65** (last) | **1.39** (4th of 6) |

**At 2 items the control is last; at 10 it is not.** It loses to own range, percent of goal and runs at both sizes,
but at 10 lanes and horizon rows fall behind it: ten lanes in 260 px leave 22 px each, 2.2 px for a tenth of a
range (resolution 0.82 and 0.63). Constants were not tuned to change this; the box's height (HAND-SET) decides it,
and stage 5 settles the box. Percent of goal is penalised wherever an item without a goal falls back to its own range
(the 2-item set's scale part is 1.0, as dual axes'); runs compare occurrence only, which belongs to Fit. The self-check
holds the control last at 2, behind at least two candidates at both sizes, and lanes and horizon behind it at 10, so
a change to the data or the measure shows.

Status (then): **Stage 3 groundwork done (the 10-item set, Comparability measured; the control last at 2 items, not at 10);
next scoring stage 3's forms × item sets at 2 and 10 items, Comparability leading.**

### Long spans: averaged buckets, rows for yes/no and choices (owner, 2026-10-28)

The drawings showed the overlaid forms at 10 items as a tangle. The owner asked whether spans past a week should show
averages, with a tap opening a detailed landscape view. It was discussed in a separate session; the outcome, its notes
and mockups are in `_screens-sources/t3/review/` (`averages-discussion.md`, `-draft.md`, `averages-mockups/`;
gitignored).

**Review's purpose (owner):** seeing what moves together, not levels against goals.

**Spans, six segments on Review and on the item's page:** Today (stage 4) · Week 7 × 1 day · Month 10 × 3 days ·
**3 M 15 × 6 days (new)** · 6 M 20 × 9 days (density to be scored) · Year 26 × 14 days (owner's pick over 20 × 18).
Each point is the mean of logged days in its bucket (T3c.2's rule; empty is not zero).

**Every tracker keeps its nature:**
- minutes, counts, weight and ratings are marks in the plot, each on its own range;
- yes/no is a row on the x axis, a dot when at least 4/9 of the bucket's logged days are yes (2 of 3, 3 of 6, 4 of 9,
  7 of 14 on full buckets); no, undecided and empty look alike;
- choices are a row on the x axis showing the glyph of the bucket's most frequent option, a glyph the person gives
  each option (new); the tie is open.

**The goal is not drawn on Review** (owner: it does not matter for the correlation with another tracker); it sets
the range:
- no goal: own range with a floor (a minimum spread), asked at setup once the item has no goal; after 14 logged days
  the app offers a floor from the item's own data, switchable either way;
- "at least" goal: the top is the higher of the goal and the data, nothing clipped; the bottom is to be scored;
- "down to" goal: the goal is the bottom, the top the higher of the data and goal + floor;
- columns start at 0.

**A new stage 3 form: always overlaid, mixed marks by kind past N trackers.** Mark pools (accepted): minutes and
weight six line styles; ratings six markers; counts column, hollow column, then step lines; yes/no and choices one row
each. Scored against the all-lines overlay, lanes and the earlier forms. Inside it, scored: a fixed grid against
rolling buckets; 6 M at 20 × 9, 26 × 7 or 13 × 14; the bottom of an "at least" range (zero, the lowest point, the goal
minus the floor); counts as columns or step lines first; N.

**Axes:** a new **Co-movement** (can the eye see two items rise and fall together; parts to be made concrete: points
at the same x, vertical room for slopes, peaks not hidden, unconnected marks counting against a trend) leads equally
with **Comparability** (owner). Taps (2) and Consistency (2) apply at stage 5; Honesty of averages to the yes/no
threshold and a fixed grid's open bucket; Customization burden to the floor, its switch and the option glyphs.
The 2-item set adds a line-and-row pair (Mood + Walk) beside Reading + Mood.

**Mockup readings (greys, placeholder data):** points that changed value overnight, fixed grid against rolling: Month
2 items 0/18 against 19/20, 6 M 10 items 4/132 against 95/129 (a fixed grid steps one slot on the day a bucket opens,
and its newest bucket is open, drawn hollow). An all-lines overlay at 10 items stays a tangle at 20 points; mixed
marks tell items apart without reducing crowding; columns hide what is behind them and shrink to about 3 px at 26.
The x-axis rows never cross. Clipping at an "at least" goal flattened Reading in about half its buckets, and a goal
below the values flattened Weight: fixed by the range rules.

**The landscape view moves to stage 5** (the whole Review screen). How it is reached (tap, rotation or both), what it
shows and what Windows does stay open; the survey leans to tap or rotate (Garmin opens a tapped chart in landscape;
Bearable rotates).

**Amends:** T3c.1 (five segments become six, on the item page too); T3c.2 (6 M by weeks and Year by months become
fixed-size buckets; yes/no's share becomes a dot at ≥ 4/9; the choice's split bar becomes a glyph row on Review); the
groundwork's flagged choice-as-share is answered by the glyph row.

**Below the bottom (owner, 2026-10-28):** nothing falls below absent or 0, and no range stretches downwards. Reaching
a goal is the person's to settle: they keep the tracker as is, turn it off, or change its goal (a prompt on reaching
a goal, owed to the goal flow, not to Review). **Ranges belong to each tracker, not to its kind or unit:** "kg" may be
the person's weight or a dumbbell's, which cannot share parameters, least of all in one graph. Consequences: the
floor and range rules above are a tracker's settings with defaults, not rules per kind; Comparability's scale part
(rank 1 for the same unit, `t3_overlap.py`) wrongly rewards two same-unit trackers on one axis and must rank by
tracker instead; the item set gains a second kg tracker (a dumbbell) to expose it.

**Open:** how a point past a "down to" goal is drawn until the person settles it (not blocking: the placeholder
Weight stays above its goal); the tie
glyph (side by side at 8 px fails; merged reads as "mixed"); whether the item page keeps T3b.7f's Lunch share bar; what
the floor's own-data rule computes; the data owed (a glyph per option, a floor and its source per item, a goal's
direction where T3b.5e does not store it); an optional phone check (Bearable, Garmin, xDrip-style markers), each
install confirmed with the owner.

Status: **Long spans settled in discussion; next make Co-movement and N concrete and measured, rank Comparability's
scale by tracker, add the dumbbell tracker and the line-and-row pair, then score stage 3 (the new mixed-marks form against the overlay, lanes and the earlier forms, with its inner
choices), Co-movement and Comparability leading equally.**
