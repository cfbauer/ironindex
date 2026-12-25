package app.liftmatrix.android.ui.backup

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.liftmatrix.android.R
import app.liftmatrix.core.backup.BackupFile
import org.koin.compose.viewmodel.koinViewModel

/**
 * Settings › Backup (Detail §13.1, FR-080): *Save Backup* asks where to save the file with the system picker, *Share
 * Backup* opens the share sheet. Backups aren't encrypted, so the dialog says what the file holds and that anyone with
 * it can read it before either option is used.
 */
@Composable
fun BackupDialog(onDismiss: () -> Unit, viewModel: BackupViewModel = koinViewModel()) {
    val working by viewModel.working.collectAsStateWithLifecycle()
    val includeTimestamp by viewModel.includeTimestamp.collectAsStateWithLifecycle()
    HandOffEffects(
        viewModel = viewModel,
        mimeType = BackupFile.MIME_TYPE,
        chooserTitle = R.string.backup_share_chooser,
        savedMessage = R.string.backup_saved,
        failedMessage = R.string.backup_failed,
        onHandedOut = onDismiss,
    )
    SaveOrShareDialog(
        title = stringResource(R.string.backup_title),
        saveLabel = stringResource(R.string.backup_save),
        shareLabel = stringResource(R.string.backup_share),
        workingLabel = stringResource(R.string.backup_working),
        working = working,
        onSave = viewModel::save,
        onShare = viewModel::share,
        onDismiss = onDismiss,
    ) {
        Text(stringResource(R.string.backup_notice), style = MaterialTheme.typography.bodyMedium)
        CheckboxRow(
            label = stringResource(R.string.backup_include_timestamp),
            checked = includeTimestamp,
            onChange = viewModel::setIncludeTimestamp,
            enabled = !working,
        )
    }
}
