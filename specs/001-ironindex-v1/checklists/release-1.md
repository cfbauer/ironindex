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

Not run yet. Scenarios 1–19 of [quickstart.md](../quickstart.md), on a fresh install on `ci_29` and `ci_37`.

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
