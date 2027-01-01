# 21. The owner's answers to 42 rule questions

Status: **answered (owner, 2026-12-26).** The questions came out of the fresh-eyes pass of 2026-12-25, which tested every rule of `Factotum SPEC.md` against the code, the other rules and everyday cases. Each had two or three answers and a recommended one.

The owner's reply: "all recommended, except 1b, 18b, 22b, 34c, 37b", with six notes, which stand below in the owner's words. The same reply agreed to 46 corrections that left nothing to choose, such as a test or a line number named wrongly; each has its row in `Factotum SPEC-history.md`. Two of them were overtaken: R192 was settled the same day (`decisions/20-look.md`), and R231 was already being rewritten to the owner's ruling of 2026-12-25.

| | Question | Answer | Rules |
|---|---|---|---|
| 1 | The phone restarts by itself in the night, for example after an update. Should your morning alarm ring before you have unlocked the phone? | Ring, with the name (not the recommended one) | R60 |
| 2 | The phone was off for days. When it starts, should every alarm you missed ring? | Ring up to 6 hours late. Note: "only 6 hours" | R60 |
| 3 | You are away and your phone rings at home. Should an alarm nobody answers ever stop by itself? | As long as a setting says. Note: "It depends on the user's chosen setting. Alarms can last from a 5 min length up to until answered." | R60, R262 |
| 4 | A notice comes on Monday for an alarm about Tuesday's bins. What should its skip button say? | Name the day | R225 |
| 5 | You take the time off an item that has a reminder. When should the reminder ring? | From 09:00 that day | R56, R250 |
| 6 | A reminder with no task behind it is a day old, and you never marked it Done. Where should it show? | In “Still open from earlier” | R257, R248 |
| 7 | In Mnemo each reminder was Ease, Schedule or Alert: three looks, each with two colour schemes. Do you still want to choose a look for a reminder? | No look of its own | R53, R06, R120 |
| 8 | You change the time of something that repeats every day, after you have already done it today. Does today stay done? | What was done stays done | R50, R72 |
| 9 | A task has only a deadline and no day of its own. Should it appear on Today when the deadline comes? | Show it on its deadline | R248 |
| 10 | You type a plain number right after a day. When is it a time? | 7 to 23, at the end of the line | R247 |
| 11 | Once the app has an Inbox, where should a line without a day go: to the Inbox, or to today as it does without one? | To the Inbox | R227 |
| 12 | May a subtask have subtasks of its own? | One level only. Note: "One level only for v1" | R51, R30 |
| 13 | On the phone you skip one day of something that repeats; on the PC, before they sync, you move that same day to Thursday. Which one holds? | Ask | R73, R260 |
| 14 | A date in the When sentence can be years away. When should it show its year? | Only when it is over a year away | R249 |
| 15 | The weekly walk-through was to end on next week's habit planner, which you dropped on 2026-10-13. What should its last step show? | Next week in the Calendar | R228 |
| 16 | Can you tell the app how long a task will take, or does it only learn that by timing it? | You can give a length | R229, R85 |
| 17 | You check in with low energy in the morning and note only your mood in the afternoon. Does the morning's energy still size your day? | The morning still counts | R229 |
| 18 | On a day with room for three tasks, does Today say "full" when the third task is there, or only at a fourth? | At the fourth (not the recommended one) | R229 |
| 19 | Twelve five-minute errands: should they fill your day like twelve tasks, even when the app knows they are short? | Each counts as one. Note: "The user can also bundle them to count as one: e.g. "Shopping trip" (one errand), which the user creates to gather "grocery shopping", "look for new jeans", "buy the same shoes as last year" together, because they will probably do all these actions within a single outing." | R229, R263 |
| 20 | Can a habit be something you count or rate, such as glasses of water, or only something you did or did not do? | Yes/no only | R82, R83, R84, R232, R251 |
| 21 | A habit at 06:00 is earlier than your first time block, which starts at 06:30. Where should it be on the Habits screen? | At its time, above Morning | R251 |
| 22 | You take the only habit out of a routine. Should the routine stay on the list of ifs, or go? | It stays on the list, empty (not the recommended one). Note: "Either archive it automatically or let the user delete it." | R221, R243 |
| 23 | You pause a 10-minute stretch after 6 minutes and come back to it. Does the app say time is up after the 4 minutes left, or after 10 more? | The 4 minutes left | R232 |
| 24 | When you make a new label, which colour should it start with? | The next free colour of the eight. Note: "Could a colorwheel with presets be used?" | R109, R252 |
| 25 | Can a tracker or an activity carry several labels, or one? | One label | R111 |
| 26 | You restore a month-old backup on a phone you are using. Should this phone's own settings, such as how new reminders ring, go back to last month's too? | Keep what is set on this phone | R123, R119 |
| 27 | Is the pure black background a fourth theme beside System, Light and Dark, or a switch that makes dark mode black? | A switch | R188, R120 |
| 28 | Should Search also find what you write on a canvas card, in a database's text cell and in an item's notes? | Yes, all three | R125, R259 |
| 29 | A page is in your page tree and you can write in it, but the page it used to sit under is in the Trash. Should Search find it? | Yes, Search finds what the tree shows | R127 |
| 30 | Should Search find a day of your journal by its date? | Yes, by its date | R125 |
| 31 | On the Road Map, a page is linked to one you have put in the Trash. What should you see? | The page, marked as in the Trash | R178 |
| 32 | "Paint the wall" waits for "Buy paint". When you tick "Buy paint", should "Paint the wall" stop being blocked? | Yes, once it is done or skipped | R180 |
| 33 | You delete a database. A page that lives elsewhere was listed in it only because it carries the database's label. Should that page be deleted too? | It stays | R156 |
| 34 | The burnout notice can take short nights into account. Should it read them from the Sleep you time, or from a separate number you type? | From either (not the recommended one) | R139 |
| 35 | How sure should the app be before it says something like "on days with over 30 minutes walking, energy was higher"? | Sure over everything it compared | R237 |
| 36 | When the app can save a calendar file: may it hold a single appointment, or only things that repeat? | Single ones too | R240 |
| 37 | Later, when Factotum shows your other calendars (from Google, for example): may it change them, or only show them? | Show and change them (not the recommended one) | R264, R06, R19 |
| 38 | Once the first screens have their October look, what should the app get next? | In the order they were designed | R193 |
| 39 | May small words and placements be built first and shown to you after, or must every visible detail wait for your answer? | Big things first, small ones provisional | R07 |
| 40 | Each rule has a field called Evidence. May it be kept to one or two lines? | Yes, short | the header of `Factotum SPEC.md` |
| 41 | May I add a short “Start here” section to CLAUDE.md? | Yes | `CLAUDE.md` |
| 42 | Should GitHub ask for a pull request to be up to date with main before it can be merged? | Yes | `.github/rulesets/main.json`, and on GitHub on 2026-12-26 |

## How the notes were read

- 2: an alarm missed by up to 6 hours rings; the recommended answer said 12.
- 3: neither option as drawn. A setting, `alarm_length`, with 5, 10, 15 and 30 minutes, 1 hour, and until answered, which is the default as it was the recommended answer. The steps in between are the builder's.
- 19: each errand still counts as one, and a bundle the person makes counts as one task (R263).
- 22: an empty if stays, folded under "Empty · n" at the end of the list, which is the archive, and can be deleted by hand, so both of the note's ways are there.
- 24: yes. The eight colours are the presets, a new label still starts with the next free one, and a custom colour is picked on a wheel with the eight marked on it (R252). A wheel alone cannot be used with a screen reader, so the same three values are sliders to it.
- 37: against the recommendation, so the safeguards of R264 are the builder's and wait for the owner's yes before anything is built.
