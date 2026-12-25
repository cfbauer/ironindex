package app.liftmatrix.android.ui.backup

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.liftmatrix.android.R
import app.liftmatrix.core.export.CsvFile
import org.koin.compose.viewmodel.koinViewModel

/**
 * Settings › Spreadsheet Export (Detail §13.4, FR-084): *Save Export* asks where to save the CSV file, *Share Export*
 * opens the share sheet. Body tracker data joins workout data as a second choice with the body tracker (T161).
 */
@Composable
fun ExportDialog(onDismiss: () -> Unit, viewModel: ExportViewModel = koinViewModel()) {
    val working by viewModel.working.collectAsStateWithLifecycle()
    val options by viewModel.options.collectAsStateWithLifecycle()
    HandOffEffects(
        viewModel = viewModel,
        mimeType = CsvFile.MIME_TYPE,
        chooserTitle = R.string.export_share_chooser,
        savedMessage = R.string.export_saved,
        failedMessage = R.string.export_failed,
        onHandedOut = onDismiss,
    )
    SaveOrShareDialog(
        title = stringResource(R.string.export_title),
        saveLabel = stringResource(R.string.export_save),
        shareLabel = stringResource(R.string.export_share),
        workingLabel = stringResource(R.string.export_working),
        working = working,
        onSave = viewModel::save,
        onShare = viewModel::share,
        onDismiss = onDismiss,
    ) {
        Text(
            stringResource(R.string.export_workout_data),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(bottom = 4.dp),
        )
        CheckboxRow(
            label = stringResource(R.string.export_include_comments),
            checked = options.includeComments,
            onChange = viewModel::setIncludeComments,
            enabled = !working,
        )
        CheckboxRow(
            label = stringResource(R.string.export_include_timestamp),
            checked = options.includeTimestamp,
            onChange = viewModel::setIncludeTimestamp,
            enabled = !working,
        )
    }
}
