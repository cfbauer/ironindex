package app.liftmatrix.android.ui.welcome

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.liftmatrix.core.domain.settings.WelcomeSetup
import app.liftmatrix.core.prefs.AppTheme
import app.liftmatrix.core.prefs.PrefKeys
import app.liftmatrix.core.prefs.PreferenceStore
import app.liftmatrix.core.prefs.UnitSystem
import app.liftmatrix.db.LiftMatrixDb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Saves the welcome dialog's choices (Detail §14, FR-101). */
class WelcomeViewModel(
    private val preferences: PreferenceStore,
    private val database: LiftMatrixDb,
) : ViewModel() {
    /** The theme applies at once, while the dialog is still open. */
    fun chooseTheme(theme: AppTheme) {
        viewModelScope.launch { preferences.set(PrefKeys.APP_THEME, theme.name) }
    }

    /** OK: the unit system, the built-in measurement units it implies, then the dialog is not shown again. */
    fun confirm(unitSystem: UnitSystem) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { WelcomeSetup.applyMeasurementUnits(database, unitSystem) }
            preferences.set(PrefKeys.UNIT_SYSTEM, unitSystem.name)
            preferences.set(PrefKeys.TRAINING_LOG_INITIAL_LOAD, false)
        }
    }
}
