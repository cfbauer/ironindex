package app.ironindex.android.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.ironindex.android.ui.CurrentDay
import app.ironindex.core.platform.NumberFormatter
import app.ironindex.core.prefs.AppTheme
import app.ironindex.core.prefs.PrefKey
import app.ironindex.core.prefs.PrefKeys
import app.ironindex.core.prefs.PreferenceStore
import app.ironindex.core.prefs.UnitSystem
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Settings > General as stored. [firstDayOfWeek] and [weightIncrement] are `null` while unset, meaning the locale's
 * week start and the unit system's default increment (Detail §14).
 */
data class GeneralSettings(
    val theme: AppTheme = AppTheme.LIGHT,
    val unitSystem: UnitSystem = UnitSystem.METRIC,
    val firstDayOfWeek: Int? = null,
    val weightIncrement: Double? = null,
    val skipEmptyDates: Boolean = false,
    val confirmExit: Boolean = false,
    val markSetsComplete: Boolean = false,
    val autoSelectNextSet: Boolean = false,
    val keepScreenOn: Boolean = false,
    val trackPersonalRecords: Boolean = true,
) {
    val effectiveIncrement: Double get() = weightIncrement ?: PrefKeys.defaultWeightIncrement(unitSystem)
}

/** Reads and writes the General settings (Detail §14.1). */
// One small setter per setting on the screen.
@Suppress("TooManyFunctions")
class SettingsViewModel(
    private val preferences: PreferenceStore,
    private val currentDay: CurrentDay,
    val numbers: NumberFormatter,
) : ViewModel() {
    private val choices = combine(
        preferences.observe(PrefKeys.APP_THEME),
        preferences.observe(PrefKeys.UNIT_SYSTEM),
        preferences.observe(PrefKeys.FIRST_DAY_OF_WEEK),
        preferences.observe(PrefKeys.WEIGHT_INCREMENT),
    ) { theme, unit, week, increment ->
        GeneralSettings(
            theme = AppTheme.valueOf(theme),
            unitSystem = UnitSystem.valueOf(unit),
            firstDayOfWeek = week,
            weightIncrement = increment,
        )
    }

    // In the order of the indexes below.
    private val toggles = combine(
        listOf(
            PrefKeys.HOME_SCREEN_SKIP_EMPTY_DATES,
            PrefKeys.HOME_SCREEN_CONFIRM_EXIT,
            PrefKeys.MARK_SETS_COMPLETE,
            PrefKeys.AUTO_SELECT_NEXT_SET,
            PrefKeys.KEEP_SCREEN_ON,
            PrefKeys.TRACK_PERSONAL_RECORDS,
        ).map(preferences::observe),
    ) { it.toList() }

    val settings: StateFlow<GeneralSettings> = combine(choices, toggles) { general, flags ->
        general.copy(
            skipEmptyDates = flags[SKIP],
            confirmExit = flags[EXIT],
            markSetsComplete = flags[MARK],
            autoSelectNextSet = flags[AUTO],
            keepScreenOn = flags[KEEP],
            trackPersonalRecords = flags[TRACK],
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, GeneralSettings())

    /** Changing the theme restarts Home on today (Detail §14.1). */
    fun setTheme(theme: AppTheme) = write(PrefKeys.APP_THEME, theme.name) { currentDay.goToToday() }

    /** Switching converts nothing: weights are stored in kilograms (Detail §14.1). */
    fun setUnitSystem(unitSystem: UnitSystem) = write(PrefKeys.UNIT_SYSTEM, unitSystem.name)

    fun setFirstDayOfWeek(isoDay: Int) = write(PrefKeys.FIRST_DAY_OF_WEEK, isoDay)

    fun setWeightIncrement(increment: Double) = write(PrefKeys.WEIGHT_INCREMENT, increment)

    /** Skip Empty Dates restarts Home on today once confirmed (Detail §14.1). */
    fun setSkipEmptyDates(skip: Boolean) = write(PrefKeys.HOME_SCREEN_SKIP_EMPTY_DATES, skip) { currentDay.goToToday() }

    fun setConfirmExit(confirm: Boolean) = write(PrefKeys.HOME_SCREEN_CONFIRM_EXIT, confirm)

    fun setMarkSetsComplete(mark: Boolean) = write(PrefKeys.MARK_SETS_COMPLETE, mark)

    fun setAutoSelectNextSet(auto: Boolean) = write(PrefKeys.AUTO_SELECT_NEXT_SET, auto)

    fun setKeepScreenOn(keep: Boolean) = write(PrefKeys.KEEP_SCREEN_ON, keep)

    /** While off, sets aren't checked for records; turning it on offers a full recalculation (Detail §12, §14.1). */
    fun setTrackPersonalRecords(track: Boolean) = write(PrefKeys.TRACK_PERSONAL_RECORDS, track)

    private fun <T> write(key: PrefKey<T>, value: T, then: () -> Unit = {}) {
        viewModelScope.launch {
            preferences.set(key, value)
            then()
        }
    }

    private companion object {
        const val SKIP = 0
        const val EXIT = 1
        const val MARK = 2
        const val AUTO = 3
        const val KEEP = 4
        const val TRACK = 5
    }
}
