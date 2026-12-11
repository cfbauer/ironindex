package app.ironindex.android.ui.backup

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.ironindex.android.R
import app.ironindex.android.ui.components.ConfirmDialog
import app.ironindex.android.ui.components.DialogConfirmButton
import app.ironindex.core.backup.RestoreResult
import app.ironindex.core.backup.RestoreService
import app.ironindex.core.platform.FileGateway
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.viewmodel.koinViewModel

/** Where a restore is: nothing, waiting for the user to confirm the picked file, running, or refused. */
sealed interface RestoreState {
    data object Idle : RestoreState

    data class Confirming(val uri: String, val name: String) : RestoreState

    data object Restoring : RestoreState

    /** Nothing was changed; [result] says why (contracts/backup-file.md, Restore). */
    data class Refused(val result: RestoreResult) : RestoreState

    /** The picked file couldn't be read. Nothing was changed. */
    data object Unreadable : RestoreState
}

/**
 * Settings › Restore (Detail §13.1, §13.2, FR-081). A successful restore restarts the app from [RestoreService], so
 * this ends only in [RestoreState.Refused] or [RestoreState.Unreadable].
 */
class RestoreViewModel(
    private val restore: RestoreService,
    private val files: FileGateway,
) : ViewModel() {
    private val current = MutableStateFlow<RestoreState>(RestoreState.Idle)
    val state: StateFlow<RestoreState> = current.asStateFlow()

    /** The picker's answer: the document to restore from, or null when the user backed out. */
    fun chosen(uri: String?) {
        if (uri == null) return
        viewModelScope.launch {
            val name = try {
                files.documentName(uri)
            } catch (_: SecurityException) {
                null
            }
            current.value = RestoreState.Confirming(uri, name ?: uri.substringAfterLast('/'))
        }
    }

    fun confirm() {
        val picked = current.value as? RestoreState.Confirming ?: return
        current.value = RestoreState.Restoring
        viewModelScope.launch {
            current.value = withContext(Dispatchers.IO) {
                val bytes = try {
                    files.readDocument(picked.uri)
                } catch (_: IOException) {
                    null
                } catch (_: SecurityException) {
                    null
                }
                when (val result = bytes?.let { restore.restore(it) }) {
                    null -> RestoreState.Unreadable
                    RestoreResult.Restored -> RestoreState.Idle // The app is restarting.
                    else -> RestoreState.Refused(result)
                }
            }
        }
    }

    fun dismiss() {
        if (current.value != RestoreState.Restoring) current.value = RestoreState.Idle
    }
}

/**
 * Settings › Restore's steps after the Restore row is tapped: the system file picker (any file type, since backups
 * have no registered type), a confirmation naming the picked file, progress while it runs, and a clear reason when the
 * file is refused. Returns what the Restore row does. *Select Automatic Backup* joins it with Drive backup (US11).
 */
@Composable
fun rememberRestoreFlow(viewModel: RestoreViewModel = koinViewModel()): () -> Unit {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        viewModel.chosen(uri?.toString())
    }
    when (val shown = state) {
        RestoreState.Idle -> Unit
        is RestoreState.Confirming -> ConfirmDialog(
            title = stringResource(R.string.restore_confirm_title),
            message = stringResource(R.string.restore_confirm_message, shown.name),
            confirmLabel = stringResource(R.string.restore_confirm),
            onConfirm = viewModel::confirm,
            onDismiss = viewModel::dismiss,
            destructive = true,
            icon = R.drawable.ic_warning,
        )
        RestoreState.Restoring -> RestoringDialog()
        is RestoreState.Refused -> RefusedDialog(refusalMessage(shown.result), viewModel::dismiss)
        RestoreState.Unreadable -> RefusedDialog(stringResource(R.string.restore_unreadable), viewModel::dismiss)
    }
    return { pick.launch(arrayOf("*/*")) }
}

@Composable
private fun refusalMessage(result: RestoreResult): String = when (result) {
    is RestoreResult.NewerVersion -> stringResource(R.string.restore_newer_version)
    is RestoreResult.MigrationFailed -> stringResource(R.string.restore_migration_failed, result.message)
    is RestoreResult.FitNotesMissingColumn -> stringResource(R.string.restore_fitnotes_missing_column, result.column)
    is RestoreResult.ConversionFailed -> stringResource(R.string.restore_conversion_failed, result.message)
    is RestoreResult.MergeFailed -> stringResource(R.string.restore_merge_failed, result.message)
    // Restored and Added are never shown as a refusal.
    RestoreResult.NotABackup, RestoreResult.Restored, is RestoreResult.Added ->
        stringResource(R.string.restore_not_a_backup)
}

/** Can't be dismissed: the restore runs to the end, then the app restarts. */
@Composable
private fun RestoringDialog() {
    AlertDialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
        title = { Text(stringResource(R.string.restore_working)) },
        text = {
            Column {
                Text(
                    stringResource(R.string.restore_working_message),
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
                LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 16.dp))
            }
        },
        confirmButton = {},
    )
}

@Composable
private fun RefusedDialog(message: String, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.restore_failed_title)) },
        text = { Text(message) },
        confirmButton = { DialogConfirmButton(stringResource(R.string.action_ok), onDismiss) },
    )
}
