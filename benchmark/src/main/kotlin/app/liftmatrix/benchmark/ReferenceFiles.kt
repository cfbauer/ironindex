package app.liftmatrix.benchmark

import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until

/**
 * The reference histories the benchmark build carries as assets (tools/refdata `benchmarkFiles`): 10 years and
 * 100,000 sets each, ending today.
 */
internal object ReferenceFiles {
    /** The reference history (seed 1) as a Lift Matrix backup. */
    const val REFERENCE = "refdata/reference/LiftMatrix_Reference.liftmatrix"

    /** The same rows as a FitNotes backup. */
    const val REFERENCE_FITNOTES = "refdata/reference/FitNotes_Reference.fitnotes"

    /** A second history (seed 2) to add onto the reference one with *Add workouts*. */
    const val SECOND = "refdata/second/LiftMatrix_Reference.liftmatrix"
}

private const val BENCHMARK_ACTIVITY = "$TARGET_PACKAGE/app.liftmatrix.android.benchmark.BenchmarkActivity"
private const val REPLACE_TIMEOUT_MS = 120_000L
private const val WORK_TIMEOUT_MS = 120_000L

/**
 * *Replace all data* with [file] through the benchmark build's BenchmarkActivity, then waits for the restarted app's
 * Home to show a workout (the reference histories end with one today).
 */
internal fun UiDevice.replaceAllData(file: String) {
    startBenchmarkActivity("replace", file)
    checkNotNull(wait(Until.findObject(By.res(Tags.EXERCISE_CARD)), REPLACE_TIMEOUT_MS)) {
        "Home didn't come back after Replace all data with $file: ${benchmarkStatus()}"
    }
}

/** Runs BenchmarkActivity's [action] (`add` or `backup`) on [file], waits for "Done", then closes it. */
internal fun UiDevice.runBenchmarkWork(action: String, file: String? = null) {
    startBenchmarkActivity(action, file)
    checkNotNull(wait(Until.findObject(By.pkg(TARGET_PACKAGE).textStartsWith("Done")), WORK_TIMEOUT_MS)) {
        "BenchmarkActivity $action didn't finish: ${benchmarkStatus()}"
    }
    pressBack()
}

/**
 * Starts BenchmarkActivity in a cleared task and waits until it shows, so the Home left by an earlier step can't be
 * mistaken for the result. Without the clear, a start after *Replace all data* only brings the app's task to the
 * front (that task began with BenchmarkActivity, and the restarted Home sits on top of it), and the action never runs.
 */
private fun UiDevice.startBenchmarkActivity(action: String, file: String?) {
    val extras = "--es action $action" + if (file != null) " --es file $file" else ""
    val output = executeShellCommand("am start -W --activity-clear-task -n $BENCHMARK_ACTIVITY $extras")
    check("Activity not started" !in output) { "BenchmarkActivity $action didn't start: $output" }
}

/** What BenchmarkActivity shows: "Working…", or why it stopped. */
private fun UiDevice.benchmarkStatus(): String =
    findObject(By.pkg(TARGET_PACKAGE).clazz("android.widget.TextView"))?.text ?: "no BenchmarkActivity on screen"
