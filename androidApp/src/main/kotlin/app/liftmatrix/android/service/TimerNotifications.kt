package app.liftmatrix.android.service

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import app.liftmatrix.android.R

/**
 * The timers' notification channels (Detail §4.5, §4.6). Both are silent: the rest timer's finish sound and vibration
 * are played by the app, as the rest timer settings ask, never by the channel.
 */
internal object TimerNotifications {
    const val REST_CHANNEL = "rest_timer"
    const val WORKOUT_CHANNEL = "workout_timer"
    const val REST_NOTIFICATION_ID = 1001
    const val WORKOUT_NOTIFICATION_ID = 1002

    /** The notification colour while the app's theme is Dark: Volt (T300, [NotificationAccent]). */
    const val ACCENT_DARK = 0xFFC5F23A.toInt()

    /** The notification colour while the app's theme is Light: Ultraviolet (T300, [NotificationAccent]). */
    const val ACCENT_LIGHT = 0xFF5B3FD6.toInt()

    /** Both timers' small icon: N1 · Stack, the Lift Matrix mark as a silhouette (T300). */
    val SMALL_ICON = R.drawable.ic_notification

    /** Creates the channels; creating one that exists changes nothing. Called at launch. */
    fun createChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannels(
            listOf(
                silentChannel(
                    context,
                    REST_CHANNEL,
                    R.string.notification_channel_rest_timer,
                    R.string.notification_channel_rest_timer_description,
                ),
                silentChannel(
                    context,
                    WORKOUT_CHANNEL,
                    R.string.notification_channel_workout_timer,
                    R.string.notification_channel_workout_timer_description,
                ),
            ),
        )
    }

    /**
     * Whether a notification can be posted now: notifications are on for the app and, on Android 13 and later, the
     * `POST_NOTIFICATIONS` permission is granted. When they can't, timers still run; only the notification is missing.
     */
    fun canPost(context: Context): Boolean {
        val granted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        val enabled = context.getSystemService(NotificationManager::class.java)?.areNotificationsEnabled() == true
        return granted && enabled
    }

    /** Tapping a notification: brings the app forward with [intent], one made by `LaunchRequests`. */
    fun activityIntent(context: Context, requestCode: Int, intent: Intent): PendingIntent =
        PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun silentChannel(context: Context, id: String, name: Int, description: Int) =
        NotificationChannel(id, context.getString(name), NotificationManager.IMPORTANCE_LOW).apply {
            this.description = context.getString(description)
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
        }
}
