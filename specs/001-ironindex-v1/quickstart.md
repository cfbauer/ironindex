# Quickstart: build and validate Lift Matrix v1

A run guide that proves the first release (User Stories 1–7 and 12) works end to end. The design is in
[plan.md](plan.md), [data-model.md](data-model.md) and [contracts/](contracts/). The module layout is in the plan's
Project Structure.

## Prerequisites

- JDK 17 or later (CI uses 17; Android Studio's bundled JDK works locally). Builds target JVM 17 bytecode
- Android Studio (latest stable) with the Android SDK at the compile/target level in `gradle/libs.versions.toml`
- Two emulators: **API 29** (oldest supported) and the **latest API** (FR-004)
- For the performance gates, the reference phone: a mid-range Android phone about 4 years old, with USB debugging on
- Optionally, the `sqlite3` CLI, to inspect backup files (scenarios 10 and 18 use it)
- For scenarios 18 and 19, a FitNotes backup (`.fitnotes`, made in FitNotes with *Settings › Backup*). Use your own
  or a test file, copy it to the emulator's Downloads folder (`adb push FitNotes_Backup.fitnotes /sdcard/Download/`),
  and never commit a real user's backup

## Build and fast checks

How to set up a machine, run a single test and keep device runs off a personal phone:
[docs/guides/running-tests.md](../../docs/guides/running-tests.md).

The same checks CI runs ([.github/workflows/ci.yml](../../.github/workflows/ci.yml)):

```bash
./gradlew :shared:jvmTest                         # domain, repository, backup and CSV tests (test-first)
./gradlew :shared:testAndroidHostTest             # the same shared tests on the Android host target
./gradlew :shared:verifySqlDelightMigration       # migrations reproduce the schema
./gradlew :androidApp:lint detekt                 # lint gate
./gradlew :androidApp:checkForbiddenDependencies  # no network or analytics libraries (offline-first)
./gradlew :androidApp:checkNoInternetPermission   # no internet permission in the release build (privacy policy)
./gradlew :androidApp:assembleDebug
```

Expected: everything passes. The `jvmTest` run includes the orphan audit after every destructive-operation test, the
PR reference data set (SC-005), and the backup round trip (SC-004).

## Device checks

Instrumented tests reset the debug app's data on the device they run on. Pin each run to an emulator with
`ANDROID_SERIAL` (see the guide).

```bash
ANDROID_SERIAL=emulator-5554 ./gradlew :androidApp:connectedDebugAndroidTest  # Compose UI + accessibility, each emulator
./gradlew :tools:refdata:run                        # writes the 10-year / ~100,000-set reference backup
./gradlew :benchmark:connectedBenchmarkAndroidTest  # on the reference phone
```

Expected:
- The accessibility checks report no errors on any screen (SC-010).
- Benchmarks meet the targets: cold start under 2 s (SC-002); day switch, exercise open and set save under 300 ms
  (SC-003a); backup and restore under 15 s (SC-003b).

## Manual validation scenarios (first release)

Run each on a fresh install, on both emulators. The full acceptance scenarios are in [spec.md](spec.md).

| # | Scenario | Expected outcome |
|---|---|---|
| 1 | First launch: pick Imperial in the welcome dialog | OK is refused until a unit system is chosen. Bodyweight shows `lbs` and the girths show `in` |
| 2 | Open the exercise list | 11 categories and 102 exercises, matching [seed-data.md](../../docs/seed-data.md) |
| 3 | Log Barbell Flat Bench Press 100 kg × 5, then 105 kg × 5 | The second set is marked PR and the first loses its flag |
| 4 | Reopen the exercise tomorrow | Fields are prefilled with 100 kg × 5 (the first set of the last real day) |
| 5 | Add a set comment, then delete the set | The comment is gone too (no orphan) |
| 6 | Reorder exercises with *Move up* in TalkBack, then restart | The order is kept |
| 7 | Create a routine day with predefined sets (one heavier than any logged set) and apply it, then open the exercise and tap Save | Pending sets are created, none marked PR, and set totals don't count them. Save logs the first pending set without adding a row, and the fields move to the second |
| 8 | Copy yesterday's workout to today. Then move only some of another day's sets to a new date, and move all of a third day's sets | Copy: pending sets, options respected. Partial move: sets keep their ids, and the comment and time stay on the source date. Full move: sets keep their ids, and the comment and time move with them |
| 9 | Start the rest timer and leave the app | The notification counts down and alerts at zero. A second start while running is ignored |
| 10 | Save a backup and inspect it with `sqlite3 file.liftmatrix 'PRAGMA user_version; SELECT * FROM settings;'` | Version 1, one settings row. The save dialog showed the personal-data notice |
| 11 | Uninstall, reinstall, restore the backup | All data and settings are back, PRs are recalculated, and the app restarts |
| 12 | Restore a file with `user_version` set one higher | Refused with the newer-version message, and the data is unchanged |
| 13 | Export workouts to CSV with an exercise renamed to `Press, "heavy"` | Opens in a spreadsheet with the name in one cell |
| 14 | Switch the device to German and type `62,5` kg | Saved as 62.5 kg. CSV still writes `62.5` |
| 15 | Set system font size to the maximum (200%) | No clipped or overlapping text on Home, the training screen or Settings |
| 16 | Turn on airplane mode and repeat scenarios 3–9 | Everything works (SC-006) |
| 17 | Log sets, change a setting and export a CSV. Select the local transport (`adb shell bmgr transport com.android.localtransport/.LocalTransport`; wait a minute after boot if it is not listed yet), run `adb shell bmgr backupnow <package>`, then uninstall and reinstall | Restore happens during the reinstall. Sets and the changed setting are back, and the `LiftMatrix/` export folder is empty (research R14). The app must have been opened once since install, or Android skips it as stopped and the backup is silently empty |
| 18 | On a fresh install, *Settings › Restore / Import*, pick the FitNotes backup and choose *Replace all data*, then *Import*. After the restart, save a backup and compare counts: `sqlite3 <file> 'SELECT (SELECT count(*) FROM training_log), (SELECT count(DISTINCT owner_id) FROM Comment WHERE owner_type_id = 1), (SELECT count(DISTINCT date) FROM WorkoutComment), (SELECT count(DISTINCT workout_date) FROM WorkoutTime), (SELECT count(*) FROM exercise), (SELECT count(*) FROM Category);'` on the `.fitnotes` file and on the `.liftmatrix` file | The choice dialog is titled *Import FitNotes backup* and names the file. The red *Import FitNotes backup?* confirmation comes before anything changes, then *Importing…* with a progress bar, then the app restarts. The counts match, except for rows Lift Matrix can't hold (Detail §13.5): sets of deleted exercises, malformed dates or negative values, and comments on deleted sets. Units and other settings follow the FitNotes file, and PRs are recalculated |
| 19 | Log a set that is also in the FitNotes file (same exercise name, date, weight and reps). Pick the file, choose *Add workouts*, then do it again | *Adding workouts…* with a progress bar, then no restart. The first summary, *Workouts added*, lists the sets added and 1 duplicate set skipped, plus the exercises and categories created. The second summary is *Nothing to add* and counts every set as a duplicate skipped. The data is the same after the second import, and settings and routines are unchanged both times |

## Done for the first release

All of the following:
- The automated checks above pass.
- Scenarios 1–19 pass on both emulators.
- The benchmarks pass on the reference phone.
- Unreleased features (analysis, goals, body tracker screens, plate calculator, Drive backup) are not reachable from
  any menu.
