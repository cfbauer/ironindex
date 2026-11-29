package app.ironindex.android.ui.training

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.ironindex.android.R
import app.ironindex.android.ui.components.ConfirmDialog
import app.ironindex.android.ui.theme.IronComponentColors

/**
 * One set's comment (Detail §4.4): an existing comment opens read-only (Edit, Done); a new one opens in edit mode
 * (Cancel, Save); editing an existing one adds Delete, which confirms. Empty text can't be saved.
 */
@Composable
fun SetCommentDialog(
    setNumber: Int,
    existing: String?,
    onSave: (String) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    var editing by rememberSaveable { mutableStateOf(existing == null) }
    var text by rememberSaveable { mutableStateOf(existing.orEmpty()) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.set_comment_title, setNumber)) },
        text = {
            if (editing) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text(stringResource(R.string.workout_comment_hint)) },
                    colors = IronComponentColors.outlinedTextField(),
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                Text(existing.orEmpty(), style = MaterialTheme.typography.bodyLarge)
            }
        },
        confirmButton = {
            if (editing) {
                TextButton(
                    onClick = {
                        onSave(text)
                        onDismiss()
                    },
                    enabled = text.isNotBlank(),
                    colors = IronComponentColors.textButton(),
                ) { Text(stringResource(R.string.action_save)) }
            } else {
                TextButton(onClick = onDismiss, colors = IronComponentColors.textButton()) {
                    Text(stringResource(R.string.action_done))
                }
            }
        },
        dismissButton = {
            Row {
                if (editing && existing != null) {
                    TextButton(
                        onClick = { confirmDelete = true },
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    ) { Text(stringResource(R.string.action_delete)) }
                }
                TextButton(
                    onClick = { if (editing) onDismiss() else editing = true },
                    colors = IronComponentColors.textButton(),
                ) { Text(stringResource(if (editing) R.string.action_cancel else R.string.action_edit)) }
            }
        },
    )

    if (confirmDelete) {
        ConfirmDialog(
            title = stringResource(R.string.set_comment_delete_title),
            message = null,
            confirmLabel = stringResource(R.string.action_delete),
            destructive = true,
            onConfirm = {
                onDelete()
                confirmDelete = false
                onDismiss()
            },
            onDismiss = { confirmDelete = false },
        )
    }
}
