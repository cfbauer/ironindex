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
 * The timers' notification channels (Detail §4.5, §4.6). Neither has a sound or vibration: the rest timer's finish
 * sound and vibration are played by the app, as the rest timer settings ask, never by the channel.
 *
 * - The rest timer's channel is at the default level, so Android shows its icon in the status bar (T304): Android 17
 *   shows none for a silent notification. With no sound or vibration, and its notification alerting only once, the
 *   countdown still makes no sound, vibration or pop-up.
 * - The workout timer's channel is silent (low).
 */
internal object TimerNotifications {
    const val REST_CHANNEL = "rest_timer_countdown"
    const val WORKOUT_CHANNEL = "workout_timer"

    /**
     * The rest timer's channel before T304, silent. An app can't raise the level of a channel that exists, so the new
     * one has a new id and this one is deleted. Never reuse the id: creating a deleted channel again brings back its
     * old settings.
     */
    private const val OLD_REST_CHANNEL = "rest_timer"

    const val REST_NOTIFICATION_ID = 1001
    const val WORKOUT_NOTIFICATION_ID = 1002

    /** The notification colour while the app's theme is Dark: Volt (T300, [NotificationAccent]). */
    const val ACCENT_DARK = 0xFFC5F23A.toInt()

    /** The notification colour while the app's theme is Light: Ultraviolet (T300, [NotificationAccent]). */
    const val ACCENT_LIGHT = 0xFF5B3FD6.toInt()

    /** Both timers' small icon: N1 · Stack, the Lift Matrix mark as a silhouette (T300). */
    val SMALL_ICON = R.drawable.ic_notification

    /**
     * Creates the channels and deletes the old rest channel; creating one that exists changes nothing. Called at
     * launch, so no rest can be running on the old channel: a new version starts a new process.
     */
    fun createChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannels(
            listOf(
                quietChannel(
                    context,
                    REST_CHANNEL,
                    NotificationManager.IMPORTANCE_DEFAULT,
                    R.string.notification_channel_rest_timer,
                    R.string.notification_channel_rest_timer_description,
                ),
                quietChannel(
                    context,
                    WORKOUT_CHANNEL,
                    NotificationManager.IMPORTANCE_LOW,
                    R.string.notification_channel_workout_timer,
                    R.string.notification_channel_workout_timer_description,
                ),
            ),
        )
        manager.deleteNotificationChannel(OLD_REST_CHANNEL)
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

    /** A channel with no sound, vibration or badge, at [importance]. */
    private fun quietChannel(context: Context, id: String, importance: Int, name: Int, description: Int) =
        NotificationChannel(id, context.getString(name), importance).apply {
            this.description = context.getString(description)
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
        }
}
