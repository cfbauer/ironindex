package app.liftmatrix.android

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.liftmatrix.android.ui.AppNavHost
import app.liftmatrix.android.ui.LaunchRequests
import app.liftmatrix.android.ui.theme.LiftMatrixTheme
import app.liftmatrix.core.prefs.AppTheme
import app.liftmatrix.core.prefs.PrefKeys
import app.liftmatrix.core.prefs.PreferenceStore
import org.koin.android.ext.android.inject

/**
 * The single activity. The theme follows the `app_theme` preference (Light by default), not the system setting.
 * Notification taps arrive here (`singleTop`) and go on to the navigation host through [LaunchRequests].
 */
class MainActivity : ComponentActivity() {
    private val preferences: PreferenceStore by inject()
    private val launches: LaunchRequests by inject()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Only a fresh launch carries a new tap; a recreated activity or one reopened from Recents has handled it.
        val fromRecents = intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        if (savedInstanceState == null && !fromRecents) launches.handle(intent)
        enableEdgeToEdge()
        setContent {
            val theme by preferences.observe(PrefKeys.APP_THEME).collectAsStateWithLifecycle(initialValue = null)
            // Draw nothing for the few milliseconds until the preference is read, so a dark-theme user never sees a
            // light frame first.
            val current = theme ?: return@setContent
            val dark = current == AppTheme.DARK.name
            LaunchedEffect(dark) {
                val bars = if (dark) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
            }
            LiftMatrixTheme(darkTheme = dark) {
                AppNavHost()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        launches.handle(intent)
    }
}
