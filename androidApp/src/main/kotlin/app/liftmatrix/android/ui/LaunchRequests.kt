package app.liftmatrix.android.ui

import android.content.Context
import android.content.Intent
import app.liftmatrix.android.MainActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Something a notification asked the app to show when it was tapped. */
sealed interface LaunchRequest {
    /** The rest timer notification: open the training screen for [exerciseId] (Detail §4.5). */
    data class OpenExercise(val exerciseId: Long) : LaunchRequest

    /** The workout timer notification: open the workout time dialog (Detail §4.6). */
    data object OpenWorkoutTime : LaunchRequest
}

/**
 * Notification taps, from [MainActivity] to the navigation host. The intents carry an action and extras, not a
 * deep-link URI, so Navigation never restarts the task for them: the screen the user was on stays underneath.
 */
class LaunchRequests {
    private val pending = MutableStateFlow<LaunchRequest?>(null)

    /** The request not handled yet, or null. */
    val request: StateFlow<LaunchRequest?> = pending.asStateFlow()

    /** Reads [intent]; one that isn't a notification tap changes nothing. */
    fun handle(intent: Intent?) {
        pending.value = when (intent?.action) {
            ACTION_OPEN_EXERCISE -> intent.getLongExtra(EXTRA_EXERCISE_ID, NO_EXERCISE)
                .takeIf { it != NO_EXERCISE }
                ?.let(LaunchRequest::OpenExercise)
            ACTION_OPEN_WORKOUT_TIME -> LaunchRequest.OpenWorkoutTime
            else -> return
        }
    }

    /** The navigation host acted on [request]. */
    fun handled() {
        pending.value = null
    }

    companion object {
        private const val ACTION_OPEN_EXERCISE = "app.liftmatrix.action.OPEN_EXERCISE"
        private const val ACTION_OPEN_WORKOUT_TIME = "app.liftmatrix.action.OPEN_WORKOUT_TIME"
        private const val EXTRA_EXERCISE_ID = "exerciseId"
        private const val NO_EXERCISE = -1L

        fun openExercise(context: Context, exerciseId: Long): Intent =
            launch(context, ACTION_OPEN_EXERCISE).putExtra(EXTRA_EXERCISE_ID, exerciseId)

        fun openWorkoutTime(context: Context): Intent = launch(context, ACTION_OPEN_WORKOUT_TIME)

        // SINGLE_TOP: an open app gets the tap in onNewIntent instead of a second activity.
        private fun launch(context: Context, action: String): Intent =
            Intent(context, MainActivity::class.java)
                .setAction(action)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    }
}
