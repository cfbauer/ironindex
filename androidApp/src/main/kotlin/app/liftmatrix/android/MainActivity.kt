package app.liftmatrix.android

import android.app.UiModeManager
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.RequiresApi
import androidx.compose.runtime.LaunchedEffect
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import app.liftmatrix.android.ui.AppNavHost
import app.liftmatrix.android.ui.LaunchRequests
import app.liftmatrix.android.ui.theme.LiftMatrixTheme
import app.liftmatrix.core.prefs.AppTheme
import app.liftmatrix.core.prefs.PrefKeys
import app.liftmatrix.core.prefs.PreferenceStore
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject

/**
 * The single activity. The theme follows the `app_theme` preference (Light by default), not the system setting.
 * Notification taps arrive here (`singleTop`) and go on to the navigation host through [LaunchRequests].
 *
 * It starts in the splash screen's theme (T300) and keeps the splash up until `app_theme` is read, so nothing is drawn
 * in the wrong theme first.
 */
class MainActivity : ComponentActivity() {
    private val preferences: PreferenceStore by inject()
    private val launches: LaunchRequests by inject()

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        val theme: StateFlow<String?> = preferences.observe(PrefKeys.APP_THEME)
            .stateIn(lifecycleScope, SharingStarted.Eagerly, null)
        splash.setKeepOnScreenCondition { theme.value == null }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            lifecycleScope.launch { theme.filterNotNull().collect(::applyNightMode) }
        }
        // Only a fresh launch carries a new tap; a recreated activity or one reopened from Recents has handled it.
        val fromRecents = intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        if (savedInstanceState == null && !fromRecents) launches.handle(intent)
        enableEdgeToEdge()
        setContent {
            val current = theme.collectAsStateWithLifecycle().value ?: return@setContent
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

    /**
     * Android 12 and later draw the next launch's splash screen in the app's night mode, so it is kept in step with
     * `app_theme` (T300). Android remembers it between launches. The manifest's `configChanges="uiMode"` keeps the
     * change from restarting this activity, which already draws the new theme in Compose. Set here, not in the
     * Application, because only this activity handles the change itself.
     */
    @RequiresApi(Build.VERSION_CODES.S)
    private fun applyNightMode(theme: String) {
        val mode = if (theme == AppTheme.DARK.name) UiModeManager.MODE_NIGHT_YES else UiModeManager.MODE_NIGHT_NO
        getSystemService(UiModeManager::class.java)?.setApplicationNightMode(mode)
    }
}
