package app.liftmatrix.benchmark

import androidx.benchmark.macro.ExperimentalMetricApi
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.TraceSectionMetric
import androidx.benchmark.macro.TraceSectionMetric.Mode
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The first release's performance gates (spec SC-002, SC-003a, SC-003b; plan.md, Performance Goals), measured on the
 * reference history: 10 years, 100,000 sets, ending today (tools/refdata). Each test first replaces the app's data
 * with it. The targets:
 * - [coldStart]: today's log in under 2 s, read as `timeToFullDisplayMs` (Home reports itself drawn once the day
 *   shows).
 * - [daySwitch], [exerciseOpen], [setSave]: each under 300 ms, from the tap until its result is first drawn.
 * - [backup], [restore], [importFitNotes], [addWorkouts]: each under 15 s, from reading the file to the result, on
 *   files of the reference size.
 *
 * The app writes each timed span as an async trace section (androidApp's `Interactions`), which [TraceSectionMetric]
 * reads; the backup and restore work runs through the benchmark build's BenchmarkActivity, without the system file
 * picker. The tests report timings and fail only when a step can't be done. The release gate is the median on the
 * reference phone (quickstart.md); emulator timings (CI) only show regressions.
 *
 * ```
 * ANDROID_SERIAL=<device> ./gradlew :benchmark:connectedBenchmarkReleaseAndroidTest
 * ```
 */
@OptIn(ExperimentalMetricApi::class)
@RunWith(AndroidJUnit4::class)
class Release1Benchmarks {
    @get:Rule
    val rule = MacrobenchmarkRule()

    private val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())

    @Before
    fun loadReferenceHistory() = device.replaceAllData(ReferenceFiles.REFERENCE)

    /** SC-002: a cold start reaches today's log in under 2 s. */
    @Test
    fun coldStart() = rule.measureRepeated(
        packageName = TARGET_PACKAGE,
        metrics = listOf(StartupTimingMetric()),
        iterations = QUICK_ITERATIONS,
        startupMode = StartupMode.COLD,
        setupBlock = { pressHome() },
    ) {
        startActivityAndWait()
        device.waitForWorkout()
    }

    /** SC-003a: Previous day on Home shows that day in under 300 ms, a few days back each iteration. */
    @Test
    fun daySwitch() = rule.measureRepeated(
        packageName = TARGET_PACKAGE,
        metrics = listOf(
            TraceSectionMetric(Sections.DAY_SWITCH, Mode.Average),
            TraceSectionMetric(Sections.DAY_SWITCH, Mode.Max),
            FrameTimingMetric(),
        ),
        iterations = QUICK_ITERATIONS,
        setupBlock = { openHome() },
    ) {
        repeat(DAY_SWITCHES) {
            device.tap(Tags.PREVIOUS_DAY)
            device.settle()
        }
    }

    /** SC-003a: a Home exercise card opens the training screen, with its sets and filled fields, in under 300 ms. */
    @Test
    fun exerciseOpen() = rule.measureRepeated(
        packageName = TARGET_PACKAGE,
        metrics = listOf(TraceSectionMetric(Sections.EXERCISE_OPEN, Mode.First)),
        iterations = QUICK_ITERATIONS,
        setupBlock = { openHome() },
    ) {
        device.tap(Tags.EXERCISE_CARD)
        device.waitFor(Tags.TRACK_SAVE)
        device.settle()
        // Back to Home for the next iteration; the section ended when the training screen was drawn.
        device.backToHome()
    }

    /**
     * SC-003a: Save on the Track tab shows the new set in under 300 ms. Each iteration adds one to today, then goes
     * back to Home: the list scrolls to the new set, which can take Save off the screen.
     */
    @Test
    fun setSave() = rule.measureRepeated(
        packageName = TARGET_PACKAGE,
        metrics = listOf(TraceSectionMetric(Sections.SET_SAVE, Mode.First)),
        iterations = QUICK_ITERATIONS,
        setupBlock = { openTraining() },
    ) {
        device.tap(Tags.TRACK_SAVE)
        device.settle()
        device.backToHome()
    }

    /** SC-003b: a full backup of the reference history in under 15 s. */
    @Test
    fun backup() = rule.measureRepeated(
        packageName = TARGET_PACKAGE,
        metrics = listOf(TraceSectionMetric(Sections.BACKUP, Mode.First)),
        iterations = SLOW_ITERATIONS,
    ) {
        device.runBenchmarkWork("backup")
    }

    /** SC-003b: *Replace all data* with a reference-size Lift Matrix backup in under 15 s. */
    @Test
    fun restore() = rule.measureRepeated(
        packageName = TARGET_PACKAGE,
        metrics = listOf(TraceSectionMetric(Sections.REPLACE_ALL_DATA, Mode.First)),
        iterations = SLOW_ITERATIONS,
    ) {
        device.replaceAllData(ReferenceFiles.REFERENCE)
    }

    /** SC-003b: *Replace all data* with a reference-size FitNotes backup in under 15 s. */
    @Test
    fun importFitNotes() = rule.measureRepeated(
        packageName = TARGET_PACKAGE,
        metrics = listOf(TraceSectionMetric(Sections.REPLACE_ALL_DATA, Mode.First)),
        iterations = SLOW_ITERATIONS,
    ) {
        device.replaceAllData(ReferenceFiles.REFERENCE_FITNOTES)
    }

    /** SC-003b: *Add workouts* from a second reference-size history onto the reference history in under 15 s. */
    @Test
    fun addWorkouts() = rule.measureRepeated(
        packageName = TARGET_PACKAGE,
        metrics = listOf(TraceSectionMetric(Sections.ADD_WORKOUTS, Mode.First)),
        iterations = SLOW_ITERATIONS,
        // Every iteration adds onto the reference history, not onto the last iteration's result.
        setupBlock = { device.replaceAllData(ReferenceFiles.REFERENCE) },
    ) {
        device.runBenchmarkWork("add", ReferenceFiles.SECOND)
    }

    private companion object {
        const val QUICK_ITERATIONS = 10
        const val SLOW_ITERATIONS = 5
        const val DAY_SWITCHES = 3
    }
}
