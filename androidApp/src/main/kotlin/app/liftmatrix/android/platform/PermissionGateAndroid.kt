// The file name is the one tasks.md gives T139; the class follows the Android<Interface> naming of this package.
@file:Suppress("MatchingDeclarationName")

package app.liftmatrix.android.platform

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.liftmatrix.android.service.TimerNotifications
import app.liftmatrix.core.platform.PermissionGate

/**
 * [PermissionGate] on Android (Detail §4.5, research R8): notifications count as allowed when they are on for the app
 * and, on Android 13 and later, `POST_NOTIFICATIONS` is granted. Fixing it opens the app's notification settings.
 */
class AndroidPermissionGate(private val context: Context) : PermissionGate {
    override fun notificationsAllowed(): Boolean = TimerNotifications.canPost(context)

    override fun openNotificationSettings() {
        val settings = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(settings)
        } catch (_: ActivityNotFoundException) {
            // Some devices have no notification settings page of their own; the app details page has the switch.
            val details = Uri.fromParts("package", context.packageName, null)
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, details).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }
}

/** [PermissionGate.notificationsAllowed], read again each time the screen resumes (back from system settings). */
@Composable
fun rememberNotificationsAllowed(gate: PermissionGate): State<Boolean> {
    val allowed = remember(gate) { mutableStateOf(gate.notificationsAllowed()) }
    LifecycleResumeEffect(gate) {
        allowed.value = gate.notificationsAllowed()
        onPauseOrDispose { }
    }
    return allowed
}

/**
 * Asks for `POST_NOTIFICATIONS` the first time a timer is used (research R8). Below Android 13, or when notifications
 * are already allowed, the returned function does nothing. [onGranted] runs when the user grants it now.
 */
@Composable
fun rememberNotificationPermissionRequest(gate: PermissionGate, onGranted: () -> Unit = {}): () -> Unit {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return {}
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) onGranted()
    }
    return { if (!gate.notificationsAllowed()) launcher.launch(Manifest.permission.POST_NOTIFICATIONS) }
}
