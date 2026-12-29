package app.liftmatrix.benchmark

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Generates the baseline profile for starting the app, Home and the training screen (T182, research R4): the classes
 * and methods they run, which Android then compiles ahead of time on install instead of interpreting them the first
 * times they run. It helps cold start (SC-002) and the first day switch, exercise open and set save (SC-003a).
 *
 * ```
 * ANDROID_SERIAL=<device> ./gradlew :androidApp:generateBaselineProfile
 * ```
 *
 * The plugin runs this on androidApp's nonMinifiedRelease build and saves the profile as
 * androidApp/src/release/generated/baselineProfiles/baseline-prof.txt, which the release and benchmark builds pick
 * up: commit it. Regenerate it when Home or the training screen changes much, and before a release. Capture needs
 * Android 13 (API 33) or later.
 */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {
    @get:Rule
    val rule = BaselineProfileRule()

    private val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())

    /** A full history, as on a phone in use, so Home's cards and the training screen's lists have rows to draw. */
    @Before
    fun loadReferenceHistory() = device.replaceAllData(ReferenceFiles.REFERENCE)

    @Test
    fun homeAndTrainingScreen() = rule.collect(packageName = TARGET_PACKAGE) {
        // A cold start into Home, showing today's workout.
        pressHome()
        startActivityAndWait()
        device.waitForWorkout()

        // Back a day and forward again, to today.
        device.tap(Tags.PREVIOUS_DAY)
        device.settle()
        device.tap(Tags.NEXT_DAY)
        device.settle()

        // The training screen: open an exercise, log a set, look at its history, then back to Home.
        device.tap(Tags.EXERCISE_CARD)
        device.waitFor(Tags.TRACK_SAVE)
        device.tap(Tags.TRACK_SAVE)
        device.settle()
        device.tap(Tags.HISTORY_TAB)
        device.settle()
        device.backToHome()
    }
}
