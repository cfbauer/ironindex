package app.ironindex.android.ui.welcome

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.ironindex.core.domain.settings.WelcomeSetup
import app.ironindex.core.prefs.AppTheme
import app.ironindex.core.prefs.PrefKeys
import app.ironindex.core.prefs.PreferenceStore
import app.ironindex.core.prefs.UnitSystem
import app.ironindex.db.IronIndexDb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Saves the welcome dialog's choices (Detail §14, FR-101). */
class WelcomeViewModel(
    private val preferences: PreferenceStore,
    private val database: IronIndexDb,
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
