package app.liftmatrix.android.ui.backup

import androidx.lifecycle.viewModelScope
import app.liftmatrix.core.backup.BackupCreator
import app.liftmatrix.core.backup.BackupFile
import app.liftmatrix.core.platform.FileGateway
import app.liftmatrix.core.prefs.PrefKeys
import app.liftmatrix.core.prefs.PreferenceStore
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Settings › Backup: a backup file, named with or without a timestamp (`backup_include_timestamp`). */
class BackupViewModel(
    private val creator: BackupCreator,
    private val preferences: PreferenceStore,
    files: FileGateway,
) : SaveOrShareViewModel(files) {
    val includeTimestamp: StateFlow<Boolean> = preferences.observe(PrefKeys.BACKUP_INCLUDE_TIMESTAMP)
        .stateIn(viewModelScope, SharingStarted.Eagerly, PrefKeys.BACKUP_INCLUDE_TIMESTAMP.default)

    fun setIncludeTimestamp(include: Boolean) {
        viewModelScope.launch { preferences.set(PrefKeys.BACKUP_INCLUDE_TIMESTAMP, include) }
    }

    override suspend fun make(): OutgoingFile {
        val backup = creator.create(includeTimestamp = preferences.get(PrefKeys.BACKUP_INCLUDE_TIMESTAMP))
        return OutgoingFile(backup.name, BackupFile.MIME_TYPE, backup.bytes)
    }
}
