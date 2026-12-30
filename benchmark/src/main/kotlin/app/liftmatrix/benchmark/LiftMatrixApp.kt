package app.liftmatrix.benchmark

import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until

/**
 * The app under test: androidApp's benchmark and profile builds. They have an id of their own, so they install beside
 * the tester build and never touch its data (T181).
 */
internal const val TARGET_PACKAGE = "app.liftmatrix.benchmark"

/** androidApp's BenchmarkTags, repeated here because this module can't depend on the app: change both together. */
internal object Tags {
    const val PREVIOUS_DAY = "home_previous_day"
    const val NEXT_DAY = "home_next_day"
    const val EXERCISE_CARD = "home_exercise_card"
    const val TRACK_SAVE = "track_save"
    const val HISTORY_TAB = "training_history_tab"
}

/** androidApp's Interaction sections: the async trace sections the app writes around what is timed. */
internal object Sections {
    const val DAY_SWITCH = "LiftMatrix.daySwitch"
    const val EXERCISE_OPEN = "LiftMatrix.exerciseOpen"
    const val SET_SAVE = "LiftMatrix.setSave"
    const val BACKUP = "LiftMatrix.backup"
    const val REPLACE_ALL_DATA = "LiftMatrix.replaceAllData"
    const val ADD_WORKOUTS = "LiftMatrix.addWorkouts"
}

private const val SCREEN_TIMEOUT_MS = 10_000L
private const val SETTLE_MS = 500L

/** Home, launching the app unless Home is already on screen. A day without a workout counts. */
internal fun MacrobenchmarkScope.openHome() {
    if (!device.hasObject(By.res(Tags.PREVIOUS_DAY))) startActivityAndWait()
    device.waitFor(Tags.PREVIOUS_DAY)
    device.settle()
}

/** The training screen of the first exercise on Home, opened from Home. */
internal fun MacrobenchmarkScope.openTraining() {
    openHome()
    device.tap(Tags.EXERCISE_CARD)
    device.waitFor(Tags.TRACK_SAVE)
    device.settle()
}

/** Back from the training screen to Home. */
internal fun UiDevice.backToHome() {
    pressBack()
    waitFor(Tags.PREVIOUS_DAY)
}

/** Lets a tap's animation finish before the next step, so one interaction never overlaps the next. */
internal fun UiDevice.settle() {
    waitForIdle()
    Thread.sleep(SETTLE_MS)
}

/** Waits for Home with a workout on it, as after a launch on a day with one. */
internal fun UiDevice.waitForWorkout(): UiObject2 = checkNotNull(
    wait(Until.findObject(By.res(Tags.EXERCISE_CARD)), SCREEN_TIMEOUT_MS),
) { "Home didn't show a workout" }

/** Waits for the object with test tag [tag] and taps it. */
internal fun UiDevice.tap(tag: String) {
    checkNotNull(wait(Until.findObject(By.res(tag)), SCREEN_TIMEOUT_MS)) { "Nothing tagged $tag on screen" }.click()
}

/** Waits until an object with test tag [tag] is on screen. */
internal fun UiDevice.waitFor(tag: String) {
    checkNotNull(wait(Until.findObject(By.res(tag)), SCREEN_TIMEOUT_MS)) { "Nothing tagged $tag on screen" }
}
