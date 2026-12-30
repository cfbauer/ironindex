package app.liftmatrix.android.ui.backup

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.liftmatrix.android.R
import app.liftmatrix.android.ui.components.ConfirmDialog
import app.liftmatrix.android.ui.components.DialogConfirmButton
import app.liftmatrix.android.ui.components.DialogDismissButton
import app.liftmatrix.android.ui.components.IronAlertDialog
import app.liftmatrix.android.ui.components.OptionCard
import app.liftmatrix.android.ui.components.ProgressDialog
import app.liftmatrix.android.ui.components.dialogContainerColor
import app.liftmatrix.android.ui.theme.DialogDetailStyle
import app.liftmatrix.android.ui.theme.weightSpan
import app.liftmatrix.core.backup.BackupKind
import app.liftmatrix.core.backup.Identification
import app.liftmatrix.core.backup.MergeSummary
import app.liftmatrix.core.backup.RestoreResult
import app.liftmatrix.core.backup.RestoreService
import app.liftmatrix.core.platform.FileGateway
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.viewmodel.koinViewModel

/** Where Restore / Import is (data-model.md "Restore and import"); each state but [Idle] and [Busy] shows a dialog. */
sealed interface RestoreState {
    data object Idle : RestoreState

    /** Reading and identifying the picked file, or deleting the staging copy after *Cancel*. Nothing is shown. */
    data object Busy : RestoreState

    /** The choice between *Add workouts* and *Replace all data* for the identified file [name]. */
    data class Choosing(val kind: BackupKind, val name: String) : RestoreState

    /** *Replace all data*'s confirmation. */
    data class Confirming(val kind: BackupKind, val name: String) : RestoreState

    /** The work is running: *Add workouts* when [adding], else *Replace all data*, which ends in a restart. */
    data class Working(val kind: BackupKind, val adding: Boolean) : RestoreState

    /** *Add workouts* finished with [summary]. */
    data class Added(val summary: MergeSummary) : RestoreState

    /** Nothing was changed; [result] says why (contracts/backup-file.md, Restore). */
    data class Refused(val result: RestoreResult) : RestoreState

    /** The picked file couldn't be read. Nothing was changed. */
    data object Unreadable : RestoreState
}

/**
 * Settings › Restore / Import (Detail §13.2, FR-081): the picked file is identified, then the user chooses *Add
 * workouts* (runs at once, ends in its summary) or *Replace all data* (confirmed first, ends in a restart from
 * [RestoreService]). A refusal at any step changes nothing.
 */
class RestoreViewModel(
    private val restore: RestoreService,
    private val files: FileGateway,
) : ViewModel() {
    private val current = MutableStateFlow<RestoreState>(RestoreState.Idle)
    val state: StateFlow<RestoreState> = current.asStateFlow()

    /** How far the running work is, from 0 to 1, for the progress dialog. */
    val progress: StateFlow<Float> = restore.progress

    /** The picker's answer: the document to restore from, or null when the user backed out. */
    fun chosen(uri: String?) {
        if (uri == null || current.value != RestoreState.Idle) return
        current.value = RestoreState.Busy
        viewModelScope.launch {
            current.value = withContext(Dispatchers.IO) { identify(uri) }
        }
    }

    /** *Add workouts*: starts at once (Detail §13.2). */
    fun add() {
        val choosing = current.value as? RestoreState.Choosing ?: return
        current.value = RestoreState.Working(choosing.kind, adding = true)
        viewModelScope.launch {
            current.value = when (val result = withContext(Dispatchers.IO) { restore.add() }) {
                is RestoreResult.Added -> RestoreState.Added(result.summary)
                else -> RestoreState.Refused(result)
            }
        }
    }

    /** *Replace all data*: asks to confirm first. */
    fun replace() {
        val choosing = current.value as? RestoreState.Choosing ?: return
        current.value = RestoreState.Confirming(choosing.kind, choosing.name)
    }

    /** The confirmation's *Restore* or *Import*. On success the app restarts, so the progress stays until it does. */
    fun confirmReplace() {
        val confirming = current.value as? RestoreState.Confirming ?: return
        current.value = RestoreState.Working(confirming.kind, adding = false)
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { restore.replace() }
            if (result != RestoreResult.Restored) current.value = RestoreState.Refused(result)
        }
    }

    /** *Cancel* in the choice or the confirmation: the staging copy is deleted and nothing changes. */
    fun cancel() {
        if (current.value !is RestoreState.Choosing && current.value !is RestoreState.Confirming) return
        current.value = RestoreState.Busy
        viewModelScope.launch {
            withContext(Dispatchers.IO) { restore.cancel() }
            current.value = RestoreState.Idle
        }
    }

    /** *OK* on the summary or a refusal. */
    fun dismiss() {
        when (current.value) {
            is RestoreState.Added, is RestoreState.Refused, RestoreState.Unreadable -> current.value = RestoreState.Idle
            else -> Unit
        }
    }

    private suspend fun identify(uri: String): RestoreState {
        val name = try {
            files.documentName(uri)
        } catch (_: SecurityException) {
            null
        } ?: uri.substringAfterLast('/')
        return try {
            when (val identified = restore.identify(files.readDocument(uri), name)) {
                is Identification.Identified -> RestoreState.Choosing(identified.kind, identified.fileName)
                is Identification.Refused -> RestoreState.Refused(identified.result)
            }
        } catch (_: IOException) {
            RestoreState.Unreadable
        } catch (_: SecurityException) {
            RestoreState.Unreadable
        }
    }
}

/**
 * Settings › Restore / Import's steps after its row is tapped: the system file picker (any file type, since backups
 * have no registered type), then the dialogs of design "Restore / Import — states 1 and 2": the choice, *Replace all
 * data*'s confirmation, progress, the *Add workouts* summary, and a clear reason when the file is refused. Returns
 * what the row does. *Select Automatic Backup* joins it with Drive backup (US11).
 */
@Composable
fun rememberRestoreFlow(viewModel: RestoreViewModel = koinViewModel()): () -> Unit {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        viewModel.chosen(uri?.toString())
    }
    when (val shown = state) {
        RestoreState.Idle, RestoreState.Busy -> Unit
        is RestoreState.Choosing -> RestoreChoiceDialog(
            kind = shown.kind,
            name = shown.name,
            onAdd = viewModel::add,
            onReplace = viewModel::replace,
            onCancel = viewModel::cancel,
        )
        is RestoreState.Confirming -> ReplaceConfirmation(
            kind = shown.kind,
            name = shown.name,
            onConfirm = viewModel::confirmReplace,
            onCancel = viewModel::cancel,
        )
        is RestoreState.Working -> WorkingDialog(shown, viewModel.progress)
        is RestoreState.Added -> ImportSummaryDialog(shown.summary, viewModel::dismiss)
        is RestoreState.Refused -> RefusedDialog(refusalMessage(shown.result), viewModel::dismiss)
        RestoreState.Unreadable -> RefusedDialog(stringResource(R.string.restore_unreadable), viewModel::dismiss)
    }
    return { pick.launch(arrayOf("*/*")) }
}

/**
 * *Restore backup* or *Import FitNotes backup* (Detail §13.2 *Choose*): the file name wrapped under the title, the
 * *Add workouts* and *Replace all data* option cards, then "Neither choice can be undone." and *Cancel*. It scrolls as
 * a whole when taller than the screen.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun RestoreChoiceDialog(
    kind: BackupKind,
    name: String,
    onAdd: () -> Unit,
    onReplace: () -> Unit,
    onCancel: () -> Unit,
) {
    val title = if (kind == BackupKind.FITNOTES) R.string.import_choice_title else R.string.restore_choice_title
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    // The option cards need the width: the design leaves 20 dp at each side rather than the platform's dialog width.
    BasicAlertDialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.padding(horizontal = 20.dp).widthIn(max = CHOICE_MAX_WIDTH),
    ) {
        Surface(
            shape = AlertDialogDefaults.shape,
            color = dialogContainerColor(),
            tonalElevation = AlertDialogDefaults.TonalElevation,
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 16.dp),
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(horizontal = 4.dp),
                ) {
                    Text(
                        stringResource(title),
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.semantics { heading() },
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(
                            painterResource(R.drawable.ic_description),
                            contentDescription = null,
                            tint = muted,
                            modifier = Modifier.padding(top = 1.dp).size(16.dp),
                        )
                        Text(
                            breakable(name),
                            style = DialogDetailStyle,
                            color = muted,
                            modifier = Modifier.clearAndSetSemantics { text = AnnotatedString(name) },
                        )
                    }
                }
                OptionCard(
                    title = stringResource(R.string.restore_add),
                    text = stringResource(R.string.restore_add_text),
                    icon = R.drawable.ic_add,
                    onClick = onAdd,
                )
                OptionCard(
                    title = stringResource(R.string.restore_replace),
                    text = stringResource(R.string.restore_replace_text),
                    icon = R.drawable.ic_swap_horiz,
                    onClick = onReplace,
                    destructive = true,
                    leadsToConfirmation = true,
                )
                FlowRow(verticalArrangement = Arrangement.Center, modifier = Modifier.padding(start = 4.dp)) {
                    Text(
                        stringResource(R.string.restore_choice_note),
                        style = DialogDetailStyle,
                        color = muted,
                        modifier = Modifier.align(Alignment.CenterVertically),
                    )
                    // Takes the rest of its line, so Cancel stays at the right even when the note wraps above it.
                    Box(contentAlignment = Alignment.CenterEnd, modifier = Modifier.weight(1f)) {
                        DialogDismissButton(onCancel)
                    }
                }
            }
        }
    }
}

/** *Replace all data*'s confirmation: warning icon, the file name in bold, and an Ember *Restore* or *Import*. */
@Composable
private fun ReplaceConfirmation(kind: BackupKind, name: String, onConfirm: () -> Unit, onCancel: () -> Unit) {
    val fitNotes = kind == BackupKind.FITNOTES
    ConfirmDialog(
        title = stringResource(if (fitNotes) R.string.import_confirm_title else R.string.restore_confirm_title),
        message = withBoldArgument(stringResource(R.string.restore_confirm_message), breakable(name)),
        spokenMessage = stringResource(R.string.restore_confirm_message, name),
        confirmLabel = stringResource(if (fitNotes) R.string.import_confirm else R.string.restore_confirm),
        onConfirm = onConfirm,
        onDismiss = onCancel,
        destructive = true,
        icon = R.drawable.ic_warning,
    )
}

/** [template] with its `%1$s` replaced by [argument] in bold on-surface text (design: the confirmation's file name). */
@Composable
private fun withBoldArgument(template: String, argument: String): AnnotatedString {
    val at = template.indexOf(ARGUMENT)
    if (at < 0) return AnnotatedString(template)
    val bold = weightSpan(FontWeight.SemiBold).copy(color = MaterialTheme.colorScheme.onSurface)
    return buildAnnotatedString {
        append(template.substring(0, at))
        withStyle(bold) { append(argument) }
        append(template.substring(at + ARGUMENT.length))
    }
}

private const val ARGUMENT = "%1\$s"

/**
 * [name] with a zero-width space after each `_` and `.`, so a long file name wraps at its separators before it splits
 * a word (round 6 Restore / import boards). Only for drawing: TalkBack reads [name] as it is.
 */
private fun breakable(name: String): String = name.replace("_", "_$ZERO_WIDTH_SPACE").replace(".", ".$ZERO_WIDTH_SPACE")

private const val ZERO_WIDTH_SPACE = '\u200B'

/** Material's widest dialog. */
private val CHOICE_MAX_WIDTH = 560.dp

/** The progress dialog with the titles and lines of Detail §13.2: *Adding workouts…*, *Restoring…* or *Importing…*. */
@Composable
private fun WorkingDialog(working: RestoreState.Working, progress: StateFlow<Float>) {
    val value by progress.collectAsStateWithLifecycle()
    val title = when {
        working.adding -> R.string.restore_adding
        working.kind == BackupKind.FITNOTES -> R.string.import_working
        else -> R.string.restore_working
    }
    val status = if (working.adding) R.string.restore_adding_message else R.string.restore_working_message
    ProgressDialog(stringResource(title), stringResource(status), value)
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

/** *Couldn't restore*: why, and that nothing was changed. */
@Composable
private fun RefusedDialog(message: String, onDismiss: () -> Unit) {
    IronAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.restore_failed_title)) },
        text = { Text(message) },
        confirmButton = { DialogConfirmButton(stringResource(R.string.action_ok), onDismiss) },
    )
}
