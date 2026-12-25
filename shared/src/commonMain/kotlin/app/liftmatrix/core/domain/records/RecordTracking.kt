package app.liftmatrix.core.domain.records

import app.liftmatrix.core.prefs.PrefKeys
import app.liftmatrix.core.prefs.PreferenceStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn

/**
 * The `track_personal_records` preference, readable without suspending from inside a database transaction. It follows
 * the preference from [scope]; until the first read lands it holds the default (on).
 */
class RecordTracking(preferences: PreferenceStore, scope: CoroutineScope) {
    private val state = preferences.observe(PrefKeys.TRACK_PERSONAL_RECORDS)
        .stateIn(scope, SharingStarted.Eagerly, PrefKeys.TRACK_PERSONAL_RECORDS.default)

    val isOn: Boolean get() = state.value
}
