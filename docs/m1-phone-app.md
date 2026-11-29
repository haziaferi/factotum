# M1: a usable phone app first

Decided by the owner on 2026-11-30. Factotum's data layer is built and tested, but neither app has a usable screen yet. M1 ships a phone app the owner uses every day. Details such as the final look (R192), the Hub (R209) and Review are refined afterwards, in the order real use shows they matter.

The rules in `Factotum SPEC.md` stay authoritative. This file records M1's scope and order; each decision below goes into the spec through Changing a rule when it is built.

## Owner's answers (2026-11-30)

| Question | Answer |
|---|---|
| Jobs in M1 | Today and ticking (habits, tasks, the item editor); quick capture; reminders (alarms and notifications); sync and backup folders |
| Look | Material 3 with dynamic colour (the wallpaper's), with the colour relations tightened: text always at least 7:1 against its background |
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
| Habits as Daily basics, the New habit sheet | T3a.1c, T3a.2 |
| Today, with its goals row and timer strip | the T0 answers in the spec, T3b.4g, T3b.5b |
| Settings: sync folder, backup folder, passphrase | none yet: new |

Then the screens are built on track A's scaffold, one approved screen at a time.

## Process for M1

- Full rigour, a spec rule plus tests with planted faults (`tools/mutants.py`), for whatever can lose or corrupt data: sync, merging, purging, backup and restore. Screens and minor behaviour get plain tests.
- The owner's questions are batched, once per screen or per milestone. A provisional answer meanwhile is marked as such.
- One session builds each track. Changes land by PR against `main` (`CLAUDE.md`).

## Done

M1 is done when the owner has used the app on the 9 Pro for a day: items appear on Today, ticking works, an alarm rings on time, and a change made on the phone reaches the PC through the sync folder.
