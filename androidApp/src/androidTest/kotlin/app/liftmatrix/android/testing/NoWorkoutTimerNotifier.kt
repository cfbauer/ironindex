package app.liftmatrix.android.testing

import app.liftmatrix.core.platform.WorkoutTimerNotifier

/** A workout timer notifier that shows nothing, for tests that build a `RestoreService` of their own. */
object NoWorkoutTimerNotifier : WorkoutTimerNotifier {
    override fun show(startEpochMillis: Long) = Unit

    override fun clear() = Unit
}
