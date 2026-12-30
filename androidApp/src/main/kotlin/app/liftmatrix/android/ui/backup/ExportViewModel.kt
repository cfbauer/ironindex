package app.liftmatrix.android.ui.backup

import androidx.lifecycle.viewModelScope
import app.liftmatrix.core.export.CsvExporter
import app.liftmatrix.core.export.CsvFile
import app.liftmatrix.core.export.CsvOptions
import app.liftmatrix.core.platform.FileGateway
import app.liftmatrix.core.prefs.PrefKeys
import app.liftmatrix.core.prefs.PreferenceStore
import app.liftmatrix.core.prefs.UnitSystem
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Settings › Spreadsheet Export: workout data as CSV, with comments (`export_include_comments`) and a timestamped
 * file name (`export_include_timestamp`) when those are ticked. Weights use each exercise's display unit under the
 * current unit system.
 */
class ExportViewModel(
    private val exporter: CsvExporter,
    private val preferences: PreferenceStore,
    files: FileGateway,
) : SaveOrShareViewModel(files) {
    val options: StateFlow<CsvOptions> = combine(
        preferences.observe(PrefKeys.EXPORT_INCLUDE_COMMENTS),
        preferences.observe(PrefKeys.EXPORT_INCLUDE_TIMESTAMP),
    ) { comments, timestamp -> CsvOptions(includeComments = comments, includeTimestamp = timestamp) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, CsvOptions())

    fun setIncludeComments(include: Boolean) {
        viewModelScope.launch { preferences.set(PrefKeys.EXPORT_INCLUDE_COMMENTS, include) }
    }

    fun setIncludeTimestamp(include: Boolean) {
        viewModelScope.launch { preferences.set(PrefKeys.EXPORT_INCLUDE_TIMESTAMP, include) }
    }

    override suspend fun make(): OutgoingFile {
        val options = CsvOptions(
            includeComments = preferences.get(PrefKeys.EXPORT_INCLUDE_COMMENTS),
            includeTimestamp = preferences.get(PrefKeys.EXPORT_INCLUDE_TIMESTAMP),
        )
        val unitSystem = UnitSystem.valueOf(preferences.get(PrefKeys.UNIT_SYSTEM))
        val csv = exporter.workoutData(options, unitSystem)
        return OutgoingFile(csv.name, CsvFile.MIME_TYPE, csv.bytes)
    }
}
