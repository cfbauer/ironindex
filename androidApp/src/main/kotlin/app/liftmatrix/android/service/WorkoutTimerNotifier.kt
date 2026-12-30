// The file name is the one tasks.md gives T139; the class is named apart from the shared interface it implements.
@file:Suppress("MatchingDeclarationName")

package app.liftmatrix.android.service

import android.annotation.SuppressLint
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import app.liftmatrix.android.R
import app.liftmatrix.android.ui.LaunchRequests
import app.liftmatrix.core.platform.WorkoutTimerNotifier

/**
 * [WorkoutTimerNotifier] on Android (Detail §4.6, research R8): an ongoing notification on the silent workout-timer
 * channel whose chronometer counts up from the timer's start. Tapping it opens the workout time dialog. It needs no
 * service: the timer's state is in `WorkoutTimerStore`, and launch shows the notification again through
 * `WorkoutTimer.resume()` when the timer outlived the app's process.
 *
 * Without notification permission nothing is shown; the timer still runs and saves as usual.
 */
class AndroidWorkoutTimerNotifier(
    private val context: Context,
    private val accent: NotificationAccent,
) : WorkoutTimerNotifier {
    @SuppressLint("MissingPermission") // canPost checks POST_NOTIFICATIONS.
    override fun show(startEpochMillis: Long) {
        if (!TimerNotifications.canPost(context)) return
        val open = TimerNotifications.activityIntent(
            context,
            OPEN_WORKOUT_TIME_REQUEST,
            LaunchRequests.openWorkoutTime(context),
        )
        val notification = NotificationCompat.Builder(context, TimerNotifications.WORKOUT_CHANNEL)
            .setSmallIcon(TimerNotifications.SMALL_ICON)
            .setColor(accent.color())
            .setContentTitle(context.getString(R.string.workout_timer_notification_title))
            .setContentText(context.getString(R.string.workout_timer_notification_text))
            .setWhen(startEpochMillis)
            .setShowWhen(true)
            .setUsesChronometer(true)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(open)
            .build()
        NotificationManagerCompat.from(context).notify(TimerNotifications.WORKOUT_NOTIFICATION_ID, notification)
    }

    override fun clear() {
        NotificationManagerCompat.from(context).cancel(TimerNotifications.WORKOUT_NOTIFICATION_ID)
    }

    private companion object {
        const val OPEN_WORKOUT_TIME_REQUEST = 2
    }
}
