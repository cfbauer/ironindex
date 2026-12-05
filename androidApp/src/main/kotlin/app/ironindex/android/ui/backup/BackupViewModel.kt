package app.ironindex.android.ui.backup

import androidx.lifecycle.viewModelScope
import app.ironindex.core.backup.BackupCreator
import app.ironindex.core.backup.BackupFile
import app.ironindex.core.platform.FileGateway
import app.ironindex.core.prefs.PrefKeys
import app.ironindex.core.prefs.PreferenceStore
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
