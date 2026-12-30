# Release 1 Checklist: Lift Matrix v1

**Purpose**: Record the release 1 gates: the benchmarks on the reference phone, the quickstart scenarios on both emulators
(T193) and the CSV export in spreadsheet apps (T192)
**Created**: 2026-12-28
**Feature**: [spec.md](../spec.md), [quickstart.md](../quickstart.md)

## Benchmarks (SC-002, SC-003a, SC-003b)

**Result: pass.** Every median is under its limit, the closest being exercise open at 109 ms against 300 ms.

- **Run**: 2026-12-28, 20:52 to 21:36, built from 71940f8 (T182, with the baseline profile). Command:
  `ANDROID_SERIAL=<phone> ./gradlew :benchmark:connectedBenchmarkReleaseAndroidTest`, with no `suppressErrors`.
  8 tests, 0 failures. The baseline profile generator was skipped, as it is in every benchmark run.
- **Phone**: the owner's Pixel 9 Pro XL, Android 17 (build CP4A.261205.008.B2), 16 GB RAM, CPU clocks not locked. The
  phone reported no thermal throttling.
- **Reference phone**: the spec, plan and constitution set the gates on "a mid-range Android phone about 4 years old".
  The Pixel 9 Pro XL is a 2024 flagship, so these timings are faster than that phone would give. **Decided by the
  owner (2026-12-28):** the Pixel results are accepted as the release 1 gate, given the margins below, and the
  reference phone's definition stays as it is.
- **Results**: `benchmark/build/outputs/connected_android_test_additional_output/benchmarkRelease/connected/Pixel 9 Pro XL - 17/app.liftmatrix.benchmark.test-benchmarkData.json`
  (not kept in the repo), with a Perfetto trace of each run beside it.

| Criterion | Benchmark | Metric | Runs | Median | Min – max | Limit | Under by |
|---|---|---|---|---|---|---|---|
| SC-002 cold start | `coldStart` | `timeToFullDisplayMs` | 10 | 283 ms | 267 – 327 ms | 2 s | 7.1× |
| SC-003a day switch | `daySwitch` | `LiftMatrix.daySwitchAverageMs` | 10 | 29.5 ms | 16.8 – 44.2 ms | 300 ms | 10× |
| SC-003a exercise open | `exerciseOpen` | `LiftMatrix.exerciseOpenFirstMs` | 10 | 109 ms | 92 – 122 ms | 300 ms | 2.8× |
| SC-003a set save | `setSave` | `LiftMatrix.setSaveFirstMs` | 10 | 76.5 ms | 32.5 – 120 ms | 300 ms | 3.9× |
| SC-003b backup | `backup` | `LiftMatrix.backupFirstMs` | 5 | 144 ms | 100 – 184 ms | 15 s | 100× |
| SC-003b restore | `restore` | `LiftMatrix.replaceAllDataFirstMs` | 5 | 581 ms | 552 – 812 ms | 15 s | 26× |
| SC-003b FitNotes import | `importFitNotes` | `LiftMatrix.replaceAllDataFirstMs` | 5 | 778 ms | 773 – 869 ms | 15 s | 19× |
| SC-003b *Add workouts* | `addWorkouts` | `LiftMatrix.addWorkoutsFirstMs` | 5 | 2.58 s | 2.34 – 2.78 s | 15 s | 5.8× |

Also measured: cold start to first frame (`timeToInitialDisplayMs`) 243 ms; the slowest of each run's three day
switches (`LiftMatrix.daySwitchMaxMs`) 37.4 ms median, 79.2 ms at worst.

No hot spot to fix, so T183 needs no change.

**Run time**: 44 minutes, against 4 on an emulator. Each run waited about 30 s for Perfetto, the trace recorder, to
start. Three other apps on the phone with a built-in browser (Reddit, Wyze and the Google app) never answered its start
request, so it gave up on them after 20 s. The timing starts after the trace starts, so the results are not affected.

## Quickstart scenarios on both emulators (T193)

**Result: all 19 pass on both emulators** once T302 and T303 were in (rerun below). The first run passed 18 of 19,
with scenario 15 failing, and had two findings:

1. The app runs out of memory on Home when animations are off. It was found during scenario 8, which itself passed.
2. Scenario 15: Home's day title breaks mid-word at 200% text.

**Decided by the owner (2026-12-29):**

- Both findings are fixed before release: T302 fixes the first and T303 the second. Then scenarios 8, 15 and 16 are
  run again on both emulators, and T193 is ticked.
- Scenario 6 passes as checked: through the menu, plus ScreenReaderJourneyTest for the TalkBack action.

- **First run**: 2026-12-28 to 2026-12-29. The table below is this run. The rerun after the fixes follows it.
  - **Build**: the release build from b9fb5ce: `app.liftmatrix`, versionCode 2, tester-signed. It was installed on the emulators only, fresh for each scenario that asks for it.
  - **Debug build** (`app.liftmatrix.debug`): used only for scenario 17 and the memory dump.
  - **How it was driven**: through adb and UI Automator, with animations off at the start. The data was checked by saving a backup and reading it with `sqlite3`, or by comparing two backups table by table (all 19 tables).
- **Emulators**: `ci_29` (Android 10) and `ci_37` (Android 17), both 360 × 640 at 160 dpi, Google Play images.
  - They are user builds, so there is no root.
  - Only `ci_37` has TalkBack installed, and `ci_29` has no vibrator.
- **FitNotes file** (scenarios 18 and 19): the reference file from `./gradlew :tools:refdata:benchmarkFiles` (seed 1, `FitNotes_Reference.fitnotes`). It is synthetic, not anyone's real log, and holds:
  - 100,000 sets, 1,684 set comments, 357 workout comments and 1,932 workout times;
  - 102 exercises, 11 categories and 642 body measurements;
  - metric units.

| # | Scenario | `ci_37` (Android 17) | `ci_29` (Android 10) | How it was checked |
|---|---|---|---|---|
| 1 | Welcome dialog, Imperial | Pass | Pass | OK does nothing until a unit system is picked. The backup has Bodyweight in `lbs` and every girth in `in` |
| 2 | Exercise list | Pass | Pass | 11 categories and 102 exercises, every name as in seed-data.md, and the same counts in the backup |
| 3 | Bench 100 × 5, then 105 × 5 | Pass | Pass | The PR mark moved to the second set |
| 4 | Reopen tomorrow | Pass | Pass | The fields were filled with 100.0 × 5 |
| 5 | Comment, then delete the set | Pass | Pass | The delete dialog says "Its comment is deleted too." The backup has no comment left without its set |
| 6 | *Move up*, then restart | Pass, through the menu | Pass, through the menu | *More selection actions › Move up*, then a force-stop and relaunch: the order was kept. **TalkBack itself was not used**: adb's taps go around TalkBack's touch exploration. The same *Move up* action through the accessibility tree is covered by ScreenReaderJourneyTest (T185), which passes on both emulators |
| 7 | Routine with planned sets, apply, Save | Pass | Pass | The Push day has planned sets 110 × 3 (heavier than any logged set) and 90 × 8. *Log all* added them as planned with no PR, and Home's totals stayed at 3 sets and 1,325 kg. Save logged the first planned set in place, and the fields moved to 90 × 8 |
| 8 | Copy, partial move, full move | Pass | Pass | **Copy** of Dec 27 to Dec 28 with *Set comments* ticked: planned sets with the comment, and no workout comment copied. **Partial move**: one set of Dec 26 to Dec 20 kept its id, and the comment and time stayed on Dec 26. **Full move**: Dec 25 to Dec 21 kept the set id, and the comment and time moved |
| 9 | Rest timer in the background | Pass | Pass (no vibration to check) | The notification counted down, "0:17 left". At zero, with *Vibrate* and *Sound* turned on (both are off by default), it vibrated (`ci_37` only) and beeped. While the rest runs, the dialog offers Pause, not a second Start. With *Auto start* on, saving a set mid-rest left that rest running (13 s, then 6 s and 9 s left) |
| 10 | Backup and `sqlite3` | Pass | Pass | `user_version` 1, one settings row. The save dialog showed the unencrypted-backup notice |
| 11 | Reinstall and restore | Pass | Pass | Restored a copy of the backup with every PR flag cleared. The app restarted (new process). All 19 tables match the backup, apart from the first-run tutorial flags, which a restore turns off (contracts/backup-file.md). 4 PRs were recalculated |
| 12 | `user_version` one higher | Pass | Pass | "This backup was made by a newer version… Nothing was changed." The data was identical afterwards |
| 13 | CSV with `Press, "heavy"` | Pass | Pass | The file has `"Press, ""heavy"""`, which Python's CSV reader reads as one cell. It has 9 columns (no comments), a BOM, and leaves out planned sets |
| 14 | German, `62,5` | Pass | Pass | `ci_37`: the app's own language set to German. `ci_29`: the phone's language set to German, since Android 10 has no per-app language. `62,5` was saved as 62.5 kg, and the CSV has `;` between cells and `62,5` and `72,5` |
| 15 | Text at 200% | **Fail (minor)** | Pass at 130%, **fail at 200%** | Home, the training screen and Settings show no clipping or overlap, apart from the day title. *Yesterday* and *Tomorrow* break mid-word ("Yesterd / ay", "Tomorro / w"). The full date under them breaks before the comma ("Wednesday / , December / 30"). *Today* fits. Android 10's own slider stops at 130% (*Largest*), where nothing breaks. The 200% run on `ci_29` was set with `adb shell settings put system font_scale 2.0` |
| 16 | Airplane mode, 3–9 again | Pass | Pass | Repeated 3–9 on new days (Dec 29 to Jan 3), with a different exercise for the PR, the deletion and the move up. All passed as above |
| 17 | Android backup and reinstall | Pass | Pass | Debug build, so `run-as` could list the app's files. A set was logged, *Week starts on* set to Monday, and a CSV shared, which writes `cache/LiftMatrix/LiftMatrix_Export.csv`. Then the local transport and `bmgr backupnow`: Success. After the uninstall and reinstall, the database and preferences came back (the set and Monday, no welcome dialog), and `cache/` had no `LiftMatrix/`. `ci_29` uses the older backup rules (`fullBackupContent`) and `ci_37` the newer ones (`dataExtractionRules`) |
| 18 | FitNotes, *Replace all data* | Pass | Pass | The dialog is titled *Import FitNotes backup* and names the file. The red *Import FitNotes backup?* confirmation, then *Importing…* with a progress bar, then the app restarted. The counts query gives `100000\|1684\|357\|1932\|102\|11` on both files. Units follow the file (metric, although Imperial was picked at the welcome). 67 PRs were recalculated |
| 19 | *Add workouts*, twice | Pass | Pass | Before the import: Barbell Squat 160 × 3 on 2026-12-28 (also in the file) and a set not in the file were logged, and a routine was saved. **First import**: *Adding workouts…* with a progress bar, no restart, then *Workouts added*: 99,999 sets added, 1 duplicate set skipped and 642 body measurement records. **Second import**: *Nothing to add*, 100,000 duplicate sets skipped, and all 19 tables were the same as after the first. Both times, settings and routines were unchanged |

Scenario 19's summary lists no exercises or categories created: every exercise and category in the file matches a built-in one. The summary hides rows with a count of 0 (ImportSummaryDialog), so that is expected.

### Rerun after the fixes (2026-12-29)

**Result: scenarios 8, 15 and 16 pass on both emulators.** T303's recheck reran scenario 15 (Finding 2 ›
Checked). This run covers 8 and 16.

- **Build**: the release build from b797539 (T303), which has both fixes: `app.liftmatrix`, versionCode 2,
  tester-signed. It was installed fresh on each emulator once, for both scenarios, with Metric picked at the welcome.
- **How it was driven**: as in the first run, with all three animation scales off throughout, the setting that ran the
  app out of memory. Scenario 16 ran on the same install as scenario 8, on new days.

| # | Scenario | `ci_37` (Android 17) | `ci_29` (Android 10) | How it was checked |
|---|---|---|---|---|
| 8 | Copy, partial move, full move | Pass | Pass | **Data**: Dec 28, squat 80 × 5 with the set comment "copy me" and a workout comment. Dec 27, squat 70 × 5 and 75 × 5 with a workout comment and time. Dec 26, squat 50 × 5 with a workout comment and time. **Copy** of Dec 28 to Dec 29 with *Set comments* ticked and *Workout comment* not: one planned set with "copy me", and no workout comment on Dec 29. **Partial move**: Dec 27's first set (id 2) to Dec 20 kept its id, and the comment and time stayed on Dec 27. **Full move**: Dec 26's set (id 4) to Dec 21 kept its id. *Workout comment* and *Workout time* were ticked by default, and both moved. The before and after backups were read with `sqlite3`, and no comment was left without its set. On `ci_29` the Java heap stayed at 8–10 MB, and the app was never killed |
| 16 | Airplane mode, 3–9 again | Pass | Pass | Airplane mode on through `cmd connectivity airplane-mode enable`: no default network, and `ping` failed. **3**: bench 100 × 5, then 105 × 5 on Dec 30: the PR mark moved to the second set. **4**: on Dec 31 the fields were filled with 100.0 × 5. **5**: that set saved, commented and deleted: "Its comment is deleted too", and the backup has no comment left without its set. **6**: Barbell Curl moved above the bench with *Move up*, then a force-stop and relaunch: the order was kept. **7**: routine *Push* with planned bench sets 110 × 3 (heavier than any logged set) and 90 × 8, *Log all* on Jan 1: both planned with no PR, and Home's totals 0 sets and 0 kg. Save logged 110 × 3 in place (still two rows), and the fields moved to 90 × 8. **8**: Dec 30 copied to Jan 2 (ids 15–17, planned). The bench sets moved to Jan 4 with the curl left behind, then the curl moved to Jan 3: ids 15–17 kept. **9**: a 0:20 rest, then the home screen: the notification read "0:15 left", then "0:10 left" (`ci_29`: 0:16, then 0:11). At zero, with *Vibrate* and *Sound* turned on, `ci_37` vibrated for 4 s, both took audio focus for the beep, and the notification went. During a rest the dialog offered only *Pause rest timer, 14 seconds left*. On `ci_37` notifications had to be allowed first: the dialog's *Turn on* opened the system page |

- **Afterwards**: logcat had no crash, `OutOfMemoryError` or ANR on either emulator. The app's process stayed the same
  from scenario 6's restart to the end.
- **Left as found**: airplane mode off, all three animation scales back to 1, font scale 1.0, and the app uninstalled.

**Noticed, not part of any scenario**: at 100% text on a 360 dp screen, the long date under *Today*, *Yesterday* or
*Tomorrow* wraps when it is wider than the 136 dp column. "Wednesday, December 30", under *Tomorrow* on the day of the
run, showed as "Wednesday, December / 30". Around New Year the year makes it longer ("Friday, January 1, 2027").

- It breaks at a space, so T303's check allows it, and it looked the same before T303.
- The comp is drawn 390 dp wide, where "Tuesday, November 24" fits on one line.
- Other days don't wrap: their title is the weekday, and the line under it is only `MMMM d` (tokens.md › Dates).
- On a 412 dp screen the column is 188 dp.
- **Decided by the owner (2026-12-29):** show the short date ("Wed, Dec 30") only when the long one won't fit on one
  line. T305 does it.
- **Done (T305, 2026-12-29)**: rechecked with a release build on both emulators, at 100 %, 130 % and 200 % text, on
  today (Tuesday, December 29), yesterday and tomorrow.
  - At 100 % *Today* and *Yesterday* keep "Tuesday, December 29" and "Monday, December 28", and *Tomorrow* shows
    "Wed, Dec 30".
  - At 130 % all three show the short date between the arrows.
  - At 200 % the title is under the arrows, and all three long dates fit on one line.
  - Nothing is split, clipped or overlapping. "Friday, January 1, 2027" turned out to fit in 136 dp, just, so it stays
    long. "Thursday, December 31, 2026" doesn't, and shows as "Thu, Dec 31, 2026".

### Finding 1: out of memory on Home with animations off

**Severity**: blocker on low-memory phones.

**Found**: on `ci_29` in scenario 8. The release app was killed with `OutOfMemoryError` at its 48 MB heap limit, after a few taps on Home's previous and next day arrows.

**Repro**:

1. Set animations off: `animator_duration_scale` 0. This is Android's *Accessibility › Remove animations* setting, or *Developer options › Animator duration scale › Off*.
2. Tap Home's next or previous day arrow 4 or 5 times on `ci_29`.

**What the memory dump shows**:

- **The dump**: debug build, after 3 day switches with no data. The app held 498 day-page states (`HomeDay`), 500 composed pager pages, about 7,500 layout nodes and about 6,000 database query listeners.
- **What that means**: about 166 day pages composed per tap, which is about 10–12 MB. T302 found that one tap goes
  on composing pages, about one a frame, to the end of the pager. 166 was how far it got before the next tap.
- **On `ci_37`** (192 MB heap limit): the heap rose to about 56 MB and then stopped growing, so it did not crash.
- **Not affected**: swiping between days, and the arrows with animations on. Neither grew the heap.

**Cause** (found by T302): the arrows called `animateScrollToPage`.

- At scale 0 that slide moves the whole page in one step.
- Compose's pager (foundation 1.13.0) keeps its last scroll step and reuses it on every later layout pass to
  prefetch one more page.
- Home's pager has 1,000 pages, and each composed page keeps listening to the database.
- Workout detail's arrows did the same: on the 100,000-set history, one tap composed 360 dates in 6 seconds.

**Fixed** (T302, 2026-12-29): the arrows jump with `scrollToPage` when animations are off, and slide as before
otherwise (ui/components/PagerSteps.kt).

**Checked on `ci_29`**:

- The release build with animations off: 40 Home taps, with the heap at 5–6 MB throughout and the app never
  restarted.
- The debug build on the 100,000-set history: workout detail composed and disposed one date per tap, and the heap
  stayed at 15–20 MB.
- DayArrowsTest: about 60 days composed before the fix, 3 at most after. It also checks that the arrows still slide
  with animations on.

**Not checked**: a real low-memory phone.

### Finding 2: day title breaks mid-word at 200% text

**Severity**: minor.

**Where**: Home's day title, at 200% text on a 360 dp wide screen (scenario 15).

**What it looks like**: *Yesterday* and *Tomorrow* break inside the word. The full date under them, the subtitle,
breaks before the comma when the weekday and comma don't fit on one line.

**Why**: the title column is the middle of five slots, about 136 dp wide on a 360 dp screen. At 200% the title is
40 sp bold and the subtitle 24 sp. A word wider than the column can only break inside itself.

**Why the tests missed it**: LargeTextTest (T184) checks Home at 200%, but only on today, which fits.

**Not affected**: the training screen and Settings.

**Fixed** (T303, 2026-12-29): when a word of the date would no longer fit between the arrows, the date drops onto
its own full-width line under them (ui/home/DateBar.kt). The arrows and ⋮ stay where they are.

- **Why this layout**: the Home comp has no large-text state, so it follows the only large-text rule on the canvas,
  "Logging at 200% text": the title drops under the app bar actions and wraps. Shrinking the text to fit was not
  used: tokens.md says nothing shrinks below its size, and it would undo the user's text size. **Confirmed by the
  owner (2026-12-29).**
- **When it drops**: the check covers every title the bar can show (*Today*, *Yesterday*, *Tomorrow* and the seven
  weekdays) and the day's subtitle, so the date doesn't move while paging. In English on a 360 dp screen it stays
  between the arrows at 115% and 130% (*Wednesday* is 127 dp of 136) and drops from 150%. The 100% look is
  unchanged.

**Also found by the new tests, and fixed in T303**:

- **Workout detail**: its date broke the same way at 200% ("Wedn / esday,"), between the back arrow and the two date
  arrows. It now drops under them from 150%, as the training screen's title does. The workout sheet's header needed
  nothing: it has the sheet's whole width, 312 dp, and *Wednesday,* is about 193 dp at 200%.
- **Empty day**: at 200%, *Copy previous workout* was pushed off the bottom of the page and couldn't be reached.
  The empty day now scrolls when it doesn't fit, and stays centred when it does.
- **Why the tests missed workout detail**: LargeTextTest couldn't see any title in the app bars that wrap
  (workout detail, the training screen, the routine screens). The title now reports its text layout as other text
  does.

**Checked**:

- LargeTextTest now checks every text for a word split across lines, and checks Home on yesterday, tomorrow and a
  Wednesday, Home in German on a Thursday (*Donnerstag*), and workout detail on a Wednesday. It passes on both
  emulators.
- Scenario 15 again with the release build: `ci_29` at 130% from Android 10's *Font size* slider (*Largest*), and
  both emulators at 200% through adb. Home on today, yesterday (scrolled to *Copy previous workout*), tomorrow and a
  Wednesday, the training screen, Settings, and workout detail on a Wednesday: nothing clipped, overlapping or split
  inside a word.

## CSV export in spreadsheet apps (T192, SC-009)

- **Fixture**: `tools/refdata/fixtures/csv-edge-cases.liftmatrix`, written by `./gradlew :tools:refdata:csvEdgeCases`
  (tools/refdata CsvEdgeCases.kt; the same bytes every run). It has a custom category and custom exercises whose names
  and comments hold `,`, `"`, line breaks, `é`, `ß`, `ü` and emoji, decimal weights and distances, and exercise types
  that leave different cells empty. *Include comments* is on in its settings.
- **Export** (2026-12-28, debug build from 71940f8 on `ci_37`): restored with *Replace all data*, then *Spreadsheet
  export › Save export* with *Include comments* ticked. The file, `LiftMatrix_Export.csv`, starts with one BOM, has LF
  line endings and no trailing newline, and Python's CSV reader finds 10 columns on every row, with the text as below.
- **Apps**: **Decided by the owner (2026-12-28):** only Google Sheets and Apple Numbers are checked for now; the owner
  has no Excel.
- **Fix**: Google Sheets set to German misread the decimals (below). **Decided by the owner (2026-12-28):** the export
  follows the phone's number format, `;` between cells and `62,5` on a comma-decimal phone, otherwise `,` and `62.5`
  as before (contracts/csv-export.md). A second export, from the debug build with the app set to `de-DE` on `ci_37`,
  has `;` between cells and `62,5`, `27,5`, `3,1`, `5,25`, `32,5`, `40,5` and `102,25`, and otherwise the same rows.

Expected rows (empty cells left blank; line breaks in the stored text are shown as a space; from a German phone, the
decimals have `,`):

| Date | Exercise | Category | Weight | Weight Unit | Reps | Distance | Distance Unit | Time | Comment |
|---|---|---|---|---|---|---|---|---|---|
| 2026-12-01 | Press, "heavy" | Oberkörper, "schwer" Übungen 💪 | 62.5 | kg | 5 | | | | Grip "wide", then narrow |
| 2026-12-01 | Press, "heavy" | Oberkörper, "schwer" Übungen 💪 | 60 | kg | 8 | | | | |
| 2026-12-01 | Crème brûlée curl | Oberkörper, "schwer" Übungen 💪 | 27.5 | lbs | 10 | | | | Ellbogen ruhig halten nächstes Mal 30 lbs |
| 2026-12-01 | Kniebeuge (Pause, 2 s) | Oberkörper, "schwer" Übungen 💪 | 102.25 | kg | 3 | | | | Komma, "Zitat" Zeile 2: é ß ü 👍 |
| 2026-12-02 | Fußweg zur Straße 🏃 | Oberkörper, "schwer" Übungen 💪 | | | | 5.25 | km | 0:27:30 | Regen 🌧️, trotzdem gut |
| 2026-12-02 | Fußweg zur Straße 🏃 | Oberkörper, "schwer" Übungen 💪 | | | | 3.1 | mi | 0:30:00 | |
| 2026-12-02 | Farmer’s Walk | Oberkörper, "schwer" Übungen 💪 | 32.5 | kg | | 40.5 | m | | |
| 2026-12-03 | Barbell Flat Bench Press | Chest | 100 | kg | 5 | | | | |
| 2026-12-03 | Liegestütz | Oberkörper, "schwer" Übungen 💪 | | | 20 | | | | Ohne Pause |

| App | Locale | Result |
|---|---|---|
| Google Sheets, German phone's export | German (Germany) | Pass (owner, 2026-12-28): the decimals are numbers, shown with a comma and right-aligned, and none became a date |
| Google Sheets, first export | German (Germany) | **Numbers fail**, everything else passes (owner, 2026-12-28). Every row has 10 columns, the header reads `Date`, and the text is right and in the right column. But decimals written with `.` are not read as numbers: `27.5` and `3.1` became dates (27 May, 3 January), and `62.5` and `32.5` stayed text, left-aligned and shown with `.`, not `62,5` |
| Apple Numbers, first export | The Mac's own | Pass (owner, 2026-12-28) |
| Excel (Windows) | | Not checked: the owner has no Excel |
| Excel (macOS) | | Not checked: the owner has no Excel |
