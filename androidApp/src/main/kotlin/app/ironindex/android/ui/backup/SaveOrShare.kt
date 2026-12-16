package app.ironindex.android.ui.backup

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Intent
import android.database.SQLException
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.ironindex.android.ui.components.DialogConfirmButton
import app.ironindex.android.ui.components.DialogDismissButton
import app.ironindex.android.ui.components.DialogSecondaryButton
import app.ironindex.android.ui.theme.IronComponentColors
import app.ironindex.android.ui.theme.IronTheme
import app.ironindex.core.platform.ExportFile
import app.ironindex.core.platform.FileGateway
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import app.ironindex.android.ui.components.dialogContainerColor

/** A file made in the app, ready to hand out. */
class OutgoingFile(val name: String, val mimeType: String, val bytes: ByteArray)

/** What the screen does next. */
sealed interface HandOff {
    /** Ask where to save the file: the system's create-document picker, suggesting [name]. */
    data class ChooseDocument(val name: String) : HandOff

    /** Offer the file at [uri] to other apps through the share sheet. */
    data class Share(val uri: String, val mimeType: String) : HandOff

    data object Saved : HandOff

    /** The file couldn't be made or written. */
    data object Failed : HandOff
}

/**
 * Makes a file when asked and hands it out (Detail §13.1, §13.4; research R9). Save asks where to put it with the
 * system file picker; Share offers it from the private export folder. One request runs at a time.
 */
abstract class SaveOrShareViewModel(private val files: FileGateway) : ViewModel() {
    private val busy = MutableStateFlow(false)
    val working: StateFlow<Boolean> = busy.asStateFlow()

    private val handOffs = Channel<HandOff>(Channel.BUFFERED)
    val events: Flow<HandOff> = handOffs.receiveAsFlow()

    /** The file waiting for the user to pick where to save it. */
    private var waitingToSave: ExportFile? = null

    /** Makes the file's contents. Runs on the IO dispatcher. */
    protected abstract suspend fun make(): OutgoingFile

    fun save() = prepare { file ->
        waitingToSave = file
        HandOff.ChooseDocument(file.name)
    }

    fun share() = prepare { file -> HandOff.Share(files.shareUri(file), file.mimeType) }

    /** The picker's answer: the document to write, or null when the user backed out. */
    fun saveTo(uri: String?) {
        val file = waitingToSave ?: return
        waitingToSave = null
        if (uri != null) {
            attempt {
                files.saveDocument(uri, file)
                HandOff.Saved
            }
        }
    }

    private fun prepare(next: (ExportFile) -> HandOff) = attempt {
        val made = make()
        next(files.writeExport(made.name, made.mimeType, made.bytes))
    }

    private fun attempt(step: suspend () -> HandOff) {
        if (busy.value) return
        busy.value = true
        viewModelScope.launch {
            val result = try {
                withContext(Dispatchers.IO) { step() }
            } catch (failure: IOException) {
                failed(failure)
            } catch (failure: SQLException) {
                failed(failure)
            } catch (failure: SecurityException) {
                failed(failure) // The picked document's provider withdrew access.
            } catch (failure: IllegalStateException) {
                failed(failure) // Includes a backup that found the database too busy to copy.
            }
            busy.value = false
            handOffs.send(result)
        }
    }

    private fun failed(failure: Exception): HandOff {
        Log.w(TAG, "Couldn't make or write the file", failure)
        return HandOff.Failed
    }

    private companion object {
        const val TAG = "SaveOrShare"
    }
}

/**
 * Carries out [viewModel]'s hand-offs: the create-document picker for Save (typed [mimeType]), the share sheet titled
 * [chooserTitle] for Share, and a toast when the file is saved ([savedMessage]) or couldn't be made ([failedMessage]).
 * [onHandedOut] runs once the file is saved or offered to the share sheet.
 */
@Suppress("LongParameterList") // Each argument is a separate message or step of the hand-off.
@Composable
fun HandOffEffects(
    viewModel: SaveOrShareViewModel,
    mimeType: String,
    @StringRes chooserTitle: Int,
    @StringRes savedMessage: Int,
    @StringRes failedMessage: Int,
    onHandedOut: () -> Unit,
) {
    val context = LocalContext.current
    val title = stringResource(chooserTitle)
    val done by rememberUpdatedState(onHandedOut)
    val pickDocument = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(mimeType)) { uri ->
        viewModel.saveTo(uri?.toString())
    }
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is HandOff.ChooseDocument -> try {
                    pickDocument.launch(event.name)
                } catch (_: ActivityNotFoundException) {
                    viewModel.saveTo(null)
                    Toast.makeText(context, failedMessage, Toast.LENGTH_LONG).show()
                }
                is HandOff.Share -> {
                    context.startActivity(shareIntent(event, title))
                    done()
                }
                HandOff.Saved -> {
                    Toast.makeText(context, savedMessage, Toast.LENGTH_SHORT).show()
                    done()
                }
                HandOff.Failed -> Toast.makeText(context, failedMessage, Toast.LENGTH_LONG).show()
            }
        }
    }
}

/** The share sheet for one file, with a read grant for whichever app the user picks. */
private fun shareIntent(share: HandOff.Share, title: String): Intent {
    val uri = share.uri.toUri()
    val send = Intent(Intent.ACTION_SEND).apply {
        type = share.mimeType
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newRawUri(null, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    return Intent.createChooser(send, title)
}

/**
 * The Backup and Spreadsheet Export dialogs: [content], then Cancel, Share and Save. While the file is being made
 * ([working], announced as [workingLabel]) the buttons are off and the dialog stays open, so its answer always lands.
 */
@Suppress("LongParameterList") // Each argument is a separate part of the dialog.
@Composable
fun SaveOrShareDialog(
    title: String,
    saveLabel: String,
    shareLabel: String,
    workingLabel: String,
    working: Boolean,
    onSave: () -> Unit,
    onShare: () -> Unit,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    AlertDialog(
        containerColor = dialogContainerColor(),
        onDismissRequest = { if (!working) onDismiss() },
        properties = DialogProperties(dismissOnBackPress = !working, dismissOnClickOutside = !working),
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                content()
                if (working) {
                    Text(
                        workingLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier
                            .padding(top = 12.dp)
                            .semantics { liveRegion = LiveRegionMode.Polite },
                    )
                    LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
                }
            }
        },
        confirmButton = { DialogConfirmButton(saveLabel, onSave, enabled = !working) },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                DialogDismissButton(onClick = onDismiss, enabled = !working)
                DialogSecondaryButton(shareLabel, onShare, enabled = !working)
            }
        },
    )
}

/** A full-width, 48 dp checkbox row for a dialog option. */
@Composable
fun CheckboxRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit, enabled: Boolean = true) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = IronTheme.spacing.touchTarget)
            .toggleable(value = checked, enabled = enabled, role = Role.Checkbox, onValueChange = onChange),
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
            colors = IronComponentColors.checkbox(),
        )
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 12.dp))
    }
}
