# Running the tests locally

How to run Lift Matrix's tests on a Mac, from the terminal or Android Studio. CI
([.github/workflows/ci.yml](../../.github/workflows/ci.yml)) runs the same commands. If something passes here, it
should pass there. For what a release must pass, including benchmarks and manual scenarios, see
[quickstart.md](../../specs/001-liftmatrix-v1/quickstart.md).

There are two kinds of test, plus the benchmarks:

| Kind | Where it runs | Needs a device? | Time |
|---|---|---|---|
| **Shared tests** (`shared/src/commonTest`) | On your Mac's JVM | No | About 1 minute |
| **Instrumented tests** (`androidApp/src/androidTest`) | On an emulator | Yes | 2–5 minutes |
| **[Benchmarks](#benchmarks)** (`benchmark/`) | On an emulator, or the reference phone before a release | Yes | About 5 minutes on an emulator |

> [!CAUTION]
> **Instrumented tests erase the debug app's data on the device they run on.** Every test resets the app to a fresh
> install. Run them on an emulator, never on your own phone. See [Pin the run to an
> emulator](#2-pin-the-run-to-an-emulator).

## One-time setup

1. Install Android Studio. Its SDK goes to `~/Library/Android/sdk`.
2. Point the terminal at Android Studio's Java and the SDK. Add this to `~/.zshrc`, then open a new terminal:

   ```bash
   export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
   export ANDROID_HOME="$HOME/Library/Android/sdk"
   export PATH="$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$ANDROID_HOME/cmdline-tools/latest/bin:$PATH"
   ```

   Check it with `java -version` and `adb version`. The `PATH` line adds `adb`, `emulator`, `sdkmanager` and
   `avdmanager`. *"Unable to locate a Java Runtime"* means `JAVA_HOME` isn't set
   in this terminal.
3. Run every command from the repository root, where `gradlew` is.

## Shared tests and checks (no device)

These are the checks CI's first job runs:

```bash
./gradlew :shared:jvmTest                         # domain and database tests on the JVM
./gradlew :shared:testAndroidHostTest             # the same tests again, on the Android host target
./gradlew :shared:verifySqlDelightMigration       # migrations still produce the current schema
./gradlew :androidApp:lint detekt                 # Android lint and the Kotlin style rules
./gradlew :androidApp:checkForbiddenDependencies  # no network or analytics libraries crept in
./gradlew :androidApp:checkNoInternetPermission   # the release build asks for no internet (privacy policy)
./gradlew :androidApp:assembleDebug               # the app builds
```

To run all of them in one go:

```bash
./gradlew :shared:jvmTest :shared:testAndroidHostTest :shared:verifySqlDelightMigration \
  :androidApp:lint detekt :androidApp:checkForbiddenDependencies :androidApp:checkNoInternetPermission \
  :androidApp:assembleDebug
```

**Run part of the suite:**

```bash
./gradlew :shared:jvmTest --tests '*PersonalRecordsTest'                              # one class
./gradlew :shared:jvmTest --tests '*PersonalRecordsTest.aTieGoesToTheEarlierSet'      # one test
./gradlew :shared:jvmTest --tests 'app.liftmatrix.core.domain.records.*'              # one package
```

**Where the results go:**

- Test reports: `shared/build/reports/tests/jvmTest/index.html`. Open it in a browser to see each failure.
- Lint: `androidApp/build/reports/lint-results-debug.html`.
- detekt: the findings print in the terminal as `file:line: message [RuleName]`.

Gradle skips tests whose inputs haven't changed. To force them to run again, add `--rerun` after the task, for example
`./gradlew :shared:jvmTest --rerun`.

## Instrumented tests (emulator)

These drive the real app through its screens, with the accessibility checks on.

### 1. Start an emulator

Use the emulators you already have. Run `emulator -list-avds` to see them.

| Emulator | What it's for |
|---|---|
| `Medium_Phone_API_37.0` | The latest Android, at a normal phone size |
| `ci_29` | Matches CI's oldest job: Android 10 (API 29), a small 360×640 screen at 160 dpi (360 dp wide). Use it when CI fails and you can't reproduce it on the normal phone size |
| `ci_37` | Matches CI's latest job: API 37 on the same 360×640 screen |

Start one from Android Studio's **Device Manager** (▶ next to the emulator), or from the terminal:

```bash
emulator -avd Medium_Phone_API_37.0 -port 5584 &
```

Wait until it reaches the home screen. Then list the connected devices:

```bash
adb devices
```

```text
List of devices attached
emulator-5584                                   device
adb-45301FDAS003Y8-sq5yhs._adb-tls-connect._tcp device   ← your phone (wireless debugging)
```

If your phone is listed, it is connected and Gradle could use it. The next step stops that.

### 2. Pin the run to an emulator

Set `ANDROID_SERIAL` to the emulator's name from `adb devices`. Gradle then uses only that device:

```bash
ANDROID_SERIAL=emulator-5584 ./gradlew :androidApp:connectedDebugAndroidTest
```

Without `ANDROID_SERIAL`, Gradle runs on **every** connected device, including your phone, and erases its debug app
data. To be safe, you can also turn off wireless debugging on the phone first.

Run one class:

```bash
ANDROID_SERIAL=emulator-5584 ./gradlew :androidApp:connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=app.liftmatrix.android.exercises.ManageExercisesTest
```

The report is at `androidApp/build/reports/androidTests/connected/debug/index.html`.

### 3. Match CI exactly (when CI fails)

CI turns off animations. To do the same on the emulator before the run:

```bash
export ANDROID_SERIAL=emulator-5580   # whichever port ci_29 or ci_37 started on
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0
```

To recreate `ci_29` or `ci_37` from scratch (shown for `ci_29`; for `ci_37` use `android-37.0`):

```bash
sdkmanager "system-images;android-29;google_apis_playstore;arm64-v8a"
avdmanager create avd -n ci_29 -k "system-images;android-29;google_apis_playstore;arm64-v8a"
# then in ~/.android/avd/ci_29.avd/config.ini set:
#   hw.lcd.width=360
#   hw.lcd.height=640
#   hw.lcd.density=160
```

CI gets the same screen by starting its emulators with `-skin 360x640`. It's 360 dp wide, not the emulator's default
320 dp, because seven 48 dp calendar day columns don't fit in 320 dp.

When CI fails, download the run's `instrumented-reports-api-<level>` artifact from the GitHub Actions page. It holds the
same HTML report and the device logs. Put it in `artifacts/` at the repository root. Git ignores that folder.

### 4. Stop the emulator

```bash
adb -s emulator-5584 emu kill
```

## Benchmarks

The Macrobenchmarks in `benchmark/` time what the spec sets targets for. They run on the **benchmark build**,
`app.liftmatrix.benchmark`, shown as *Lift Matrix Benchmark*. It has an id of its own, so it installs beside the tester
build (`app.liftmatrix`) and the debug build. A run replaces only the benchmark build's data, so it is safe on your
phone. The build carries the 10-year, 100,000-set reference histories, which `tools/refdata` generates as part of the
build.

On an emulator, to check that the benchmarks work (emulator timings are not the release gate):

```bash
ANDROID_SERIAL=emulator-5584 ./gradlew :benchmark:connectedBenchmarkReleaseAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.androidx.benchmark.suppressErrors=EMULATOR
```

On the reference phone, for the release gate: charge it, close other apps, and keep it unlocked with the screen on.
Use the phone's name from `adb devices`, and leave out `suppressErrors`:

```bash
ANDROID_SERIAL=<phone name> ./gradlew :benchmark:connectedBenchmarkReleaseAndroidTest
```

An emulator run takes about 4 minutes. A phone run can take much longer: on a Pixel 9 Pro XL it took 44 minutes. Each
run waits for Perfetto, the trace recorder, to start, and apps with a built-in browser (there, Reddit, Wyze and the
Google app) can hold it up for about 30 s. Closing those apps first may help. The timings aren't affected, because they
start after the trace does.

To run one benchmark, add
`-Pandroid.testInstrumentationRunnerArguments.class=app.liftmatrix.benchmark.Release1Benchmarks#coldStart`.

The results are in
`benchmark/build/outputs/connected_android_test_additional_output/benchmarkRelease/connected/<device>/app.liftmatrix.benchmark.test-benchmarkData.json`:
each metric has a `median`, a `minimum`, a `maximum` and every run's value, in milliseconds. A Perfetto trace of each
run is next to it. The benchmarks don't fail when a timing is over its target: compare each median with the table. A
failure means a benchmark couldn't run.

| Benchmark | What is timed | Metric | Target |
|---|---|---|---|
| `coldStart` | Launch until Home shows today's workout | `timeToFullDisplayMs` | Under 2 s (SC-002) |
| `daySwitch` | Tap the previous-day arrow until that day is drawn | `LiftMatrix.daySwitchAverageMs` | Under 300 ms (SC-003a) |
| `exerciseOpen` | Tap an exercise until its sets and the filled-in form are drawn | `LiftMatrix.exerciseOpenFirstMs` | Under 300 ms (SC-003a) |
| `setSave` | Tap *Save* until the new set is drawn | `LiftMatrix.setSaveFirstMs` | Under 300 ms (SC-003a) |
| `backup` | Write a backup of the reference history | `LiftMatrix.backupFirstMs` | Under 15 s (SC-003b) |
| `restore` | *Replace all data* with the reference backup, up to the restart | `LiftMatrix.replaceAllDataFirstMs` | Under 15 s (SC-003b) |
| `importFitNotes` | *Replace all data* with the reference history as a FitNotes backup | `LiftMatrix.replaceAllDataFirstMs` | Under 15 s (SC-003b) |
| `addWorkouts` | *Add workouts* from a second reference history onto the reference history | `LiftMatrix.addWorkoutsFirstMs` | Under 15 s (SC-003b) |

`daySwitch` also reports `LiftMatrix.daySwitchMaxMs`, the slowest of the three switches in each run. The backup,
restore and import benchmarks skip the system file picker and share sheet: a screen that exists only in the benchmark
build runs them on the bundled files.

### Baseline profile

The baseline profile lists the code that starting the app, Home and the training screen run, so Android compiles it
when the app is installed instead of interpreting it the first few times. The release and benchmark builds include it
from `androidApp/src/release/generated/baselineProfiles/baseline-prof.txt`.

Regenerate it after big changes to Home or the training screen, and before a release. It needs an emulator or phone
with Android 13 or later, so use `ci_37`, not `ci_29`:

```bash
ANDROID_SERIAL=emulator-5584 ./gradlew :androidApp:generateBaselineProfile
```

It takes about 5 minutes. It runs `BaselineProfileGenerator` on a non-minified build with the same id as the benchmark
build (the benchmarks are skipped in that build), then copies the profile into `androidApp/src`. Commit the changed
file.

## Design review (screens against the comps)

A design review checks that each screen looks like its design comp. A capture test puts the app into the states the
comps show, using the comps' own data, and saves a screenshot of each. You then compare those screenshots with the
comps and record each difference as a task. Phase 15c in
[tasks.md](../../specs/001-liftmatrix-v1/tasks.md) holds the method, the list of screens and their states, and the
tasks found so far.

The comps:

- The **Lift Matrix** design canvas (<https://claude.ai/artifact/GAM6zgdahUvRgHm6tD7GuP>), page **Lift Matrix screens**.
  This is the source to follow. Each board's HTML gives exact sizes, colours and spacing, and wins over the PNGs.
- PNG exports in [docs/design/LiftMatrix-png/](../design/LiftMatrix-png/), for a quick look.
- [docs/design/tokens.md](../design/tokens.md) maps the comps' colours and sizes to the app's theme tokens.

### 1. Capture the screens

Start `ci_29` and pin the run to it, as in [steps 1 and 2](#1-start-an-emulator) above. Like every instrumented
test, the capture erases the debug app's data. Then run:

```bash
ANDROID_SERIAL=emulator-5580 ./gradlew :androidApp:connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=app.liftmatrix.android.design.DesignReviewCapture \
  -Pandroid.testInstrumentationRunnerArguments.designReview=true
```

The `designReview=true` argument is required. Without it every capture is skipped, which is how CI's full run leaves
it out. To capture one state group only, add its method after the class name, for example
`…DesignReviewCapture#loggingAtDoubleText`.

The screenshots are saved to:

```text
androidApp/build/outputs/connected_android_test_additional_output/debugAndroidTest/connected/ci_29(AVD) - 10/design-review/
```

Each file is named `<screen>-<theme>-<state>.png`, for example `log-light-track.png` or
`log-dark-rest-timer-dialog.png`. They show the whole screen, including the status bar, dialogs, sheets and the dimmed
background. The folder is replaced on the next run, so copy the files elsewhere if you want to keep them.

Use `ci_29` for captures. Its screen is 360 × 640 at 160 dpi, so one pixel in a screenshot is exactly one dp. A size
or colour you measure in an image viewer can be compared directly with the comp's numbers. The comps are drawn
390 dp wide, so expect long titles and button labels to wrap a little sooner on the emulator.

### 2. Compare with the comps

Open each screenshot next to its comp frame: the PNG for a first look, then the board on the canvas for exact values.
Check, in this order:

1. **Layout:** what's on the screen, in what order, grouped into which cards, and aligned to which edge.
2. **Wording:** labels, capitalisation, and units (for example `WEIGHT (KG)` against `Weight`).
3. **Size and spacing:** heights, gaps, padding and corner radii, in dp.
4. **Type:** size, weight and width, against the type scale in tokens.md.
5. **Colour:** pick a pixel in the screenshot and compare it with the comp's hex value and the token in tokens.md. Do
   this in both themes.
6. **200 % text:** where a comp has a 200 % frame, compare it too (what restacks, wraps or moves to its own line).

The comps decide how a screen looks; the detail spec,
[docs/liftmatrix-spec.md](../liftmatrix-spec.md), decides how it behaves. If they disagree (for example the comp leaves
out something the spec requires), don't pick one. Note the conflict in the task for the owner to decide, and record
the decision in [spec.md](../../specs/001-liftmatrix-v1/spec.md) under Clarifications.

### 3. Record what you find

Add a task to Phase 15c for each group of differences, under the screen's heading. Give the comp's values, what the
app does now, the token to use, and the files to change. The logging tasks (T211–T219) show the level of detail.
Then fill in the screen's row in the inventory table.

A screen that isn't in the capture test yet (T220–T226) needs its states added first. Add a test method to
[DesignReviewCapture.kt](../../androidApp/src/androidTest/kotlin/app/liftmatrix/android/design/DesignReviewCapture.kt)
that seeds the comp's data, opens each state and calls `capture("<screen>-<theme>-<state>")`.

### 4. Check the fixes

After a screen's tasks are done, capture it again and compare it with the comp a second time. Then tick the screen's
row in the inventory table, and re-run `LargeTextTest` if anything changed at 200 %.

## Google Play screenshots

The phone screenshots in [docs/store/](../store/listing.md) are the app's own screens, with nothing added, so take them
again when a screen they show changes. [StoreScreenshots.kt](../../androidApp/src/androidTest/kotlin/app/liftmatrix/android/design/StoreScreenshots.kt)
fills the debug app with six weeks of made-up training and saves each screen without its status bar, ready to upload:
1080 × 1920, with no transparency.

Start a temporary copy of `ci_37` whose screen is 1080 × 1920 plus the status bar. `wm size` can't do this: it stops at
three times the emulator's own 360 × 640. `-read-only` keeps the copy from changing `ci_37` itself.

```bash
emulator -avd ci_37 -port 5586 -read-only -no-snapshot -skin 1080x1983 &
```

Once it reaches the home screen, capture, and copy the pictures over the old ones:

```bash
export ANDROID_SERIAL=emulator-5586
adb shell wm density 420
./gradlew :androidApp:installDebug :androidApp:installDebugAndroidTest
adb shell am instrument -w -e storeScreenshots true \
  -e class app.liftmatrix.android.design.StoreScreenshots \
  app.liftmatrix.debug.test/androidx.test.runner.AndroidJUnitRunner
adb pull /sdcard/Android/data/app.liftmatrix.debug/files/store/. docs/store/
adb emu kill
```

If the status bar has another height, the capture stops and gives the size to use. Without `storeScreenshots=true` it is
skipped. Look at every picture before uploading it: the pictures show the day they were made, so a day early in the
month leaves the calendar almost empty.

## From Android Studio

1. Open the **repository root** folder as the project.
2. Open a test file, then click the green ▶ in the gutter next to a class or test and choose **Run**.
3. For instrumented tests, **pick the emulator in the device dropdown on the toolbar first**. Android Studio runs on
   whichever device is selected, and it may be your phone.

## Trying the app by hand

```bash
ANDROID_SERIAL=emulator-5584 ./gradlew :androidApp:installDebug
```

Then open **Lift Matrix** on the emulator. To put it on your phone instead, use your phone's name from `adb devices`.
Installing doesn't erase data; only the instrumented tests do.

## Common problems

| Symptom | Fix |
|---|---|
| *Unable to locate a Java Runtime* | `JAVA_HOME` isn't set in this terminal. See [One-time setup](#one-time-setup) |
| Tests ran on your phone | `ANDROID_SERIAL` wasn't set. Reinstall the app on the phone, and set it next time |
| *System UI isn't responding* on the emulator | Tap **Wait**. It's common just after a cold boot. Wait a minute before running tests |
| *No connected devices* | The emulator hasn't finished booting, or `ANDROID_SERIAL` names one that isn't running. Check `adb devices` |
| CI shows `Failed to find ColorBuffer` | Harmless noise from CI's software graphics. Look for `FAILED` lines instead |
| A test passes locally but fails in CI | Rerun it on `ci_29` or `ci_37` (the API level that failed) with animations off ([step 3](#3-match-ci-exactly-when-ci-fails)). The small screen pushes things off screen |
| A benchmark or the profile generator fails with *Home didn't show a workout* or *Home didn't come back* | The run crossed midnight. The reference histories end on the day they were built, so today has no workout. Run it again: the build makes new ones |
