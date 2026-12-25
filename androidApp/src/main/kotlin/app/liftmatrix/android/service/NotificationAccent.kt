package app.liftmatrix.android.service

import app.liftmatrix.core.prefs.AppTheme
import app.liftmatrix.core.prefs.PrefKeys
import app.liftmatrix.core.prefs.PreferenceStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.runBlocking

/**
 * The timer notifications' colour, the circle behind the small icon (T300): Volt while `app_theme` is Dark and
 * Ultraviolet while it is Light, so the circle matches the app, on every Android version (the owner's choice,
 * 2026-12-24). The system's theme can't be read instead: on Android 12 and later the app sets its own night mode
 * (MainActivity), which every configuration in the process then reports.
 *
 * Kept up to date from the preference, so a notification posted from any thread reads it without waiting.
 */
class NotificationAccent(private val preferences: PreferenceStore, scope: CoroutineScope) {
    private val theme = preferences.observe(PrefKeys.APP_THEME).stateIn(scope, SharingStarted.Eagerly, null)

    fun color(): Int {
        // Null only until the first read finishes, which a notification shown again at launch can come before.
        val current = theme.value ?: runBlocking { preferences.get(PrefKeys.APP_THEME) }
        return if (current == AppTheme.DARK.name) TimerNotifications.ACCENT_DARK else TimerNotifications.ACCENT_LIGHT
    }
}
