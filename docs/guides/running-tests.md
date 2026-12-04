# Running the tests locally

How to run IronIndex's tests on a Mac, from the terminal or Android Studio. CI
([.github/workflows/ci.yml](../../.github/workflows/ci.yml)) runs the same commands. If something passes here, it
should pass there. For what a release must pass, including benchmarks and manual scenarios, see
[quickstart.md](../../specs/001-ironindex-v1/quickstart.md).

There are two kinds of test:

| Kind | Where it runs | Needs a device? | Time |
|---|---|---|---|
| **Shared tests** (`shared/src/commonTest`) | On your Mac's JVM | No | About 1 minute |
| **Instrumented tests** (`androidApp/src/androidTest`) | On an emulator | Yes | 2–5 minutes |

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
./gradlew :androidApp:assembleDebug               # the app builds
```

To run all of them in one go:

```bash
./gradlew :shared:jvmTest :shared:testAndroidHostTest :shared:verifySqlDelightMigration \
  :androidApp:lint detekt :androidApp:checkForbiddenDependencies :androidApp:assembleDebug
```

**Run part of the suite:**

```bash
./gradlew :shared:jvmTest --tests '*PersonalRecordsTest'                              # one class
./gradlew :shared:jvmTest --tests '*PersonalRecordsTest.aTieGoesToTheEarlierSet'      # one test
./gradlew :shared:jvmTest --tests 'app.ironindex.core.domain.records.*'               # one package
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
  -Pandroid.testInstrumentationRunnerArguments.class=app.ironindex.android.exercises.ManageExercisesTest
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

## From Android Studio

1. Open the **repository root** folder as the project.
2. Open a test file, then click the green ▶ in the gutter next to a class or test and choose **Run**.
3. For instrumented tests, **pick the emulator in the device dropdown on the toolbar first**. Android Studio runs on
   whichever device is selected, and it may be your phone.

## Trying the app by hand

```bash
ANDROID_SERIAL=emulator-5584 ./gradlew :androidApp:installDebug
```

Then open **IronIndex** on the emulator. To put it on your phone instead, use your phone's name from `adb devices`.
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
