package app.ironindex.android.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.ironindex.android.R
import app.ironindex.android.ui.theme.IronComponentColors
import app.ironindex.android.ui.theme.IronTheme

/**
 * A yes/no confirmation. [destructive] draws the confirm button in the error colour (delete and errors only,
 * tokens.md).
 */
@Composable
fun ConfirmDialog(
    title: String,
    message: String?,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean = false,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = message?.let { { Text(it) } },
        confirmButton = { ConfirmButton(confirmLabel, destructive, enabled = true, onClick = onConfirm) },
        dismissButton = { CancelButton(onDismiss) },
    )
}

/**
 * A confirmation that can't be accepted until [checkboxLabel] is ticked, for actions that can't be undone: deleting
 * an exercise or category with logged workouts, Delete Workout History (Detail §5, §14.1).
 */
@Composable
fun ConfirmWithCheckboxDialog(
    title: String,
    message: String?,
    checkboxLabel: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean = true,
) {
    var ticked by rememberSaveable { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                if (message != null) Text(message)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .heightIn(min = IronTheme.spacing.touchTarget)
                        .toggleable(value = ticked, role = Role.Checkbox, onValueChange = { ticked = it }),
                ) {
                    Checkbox(checked = ticked, onCheckedChange = null, colors = IronComponentColors.checkbox())
                    Text(checkboxLabel, modifier = Modifier.padding(start = 8.dp))
                }
            }
        },
        confirmButton = { ConfirmButton(confirmLabel, destructive, enabled = ticked, onClick = onConfirm) },
        dismissButton = { CancelButton(onDismiss) },
    )
}

/** Leaving a screen with unsaved changes: keep editing or discard (Detail §5, §7). */
@Composable
fun DiscardChangesDialog(onKeepEditing: () -> Unit, onDiscard: () -> Unit) {
    AlertDialog(
        onDismissRequest = onKeepEditing,
        title = { Text(stringResource(R.string.discard_changes_title)) },
        confirmButton = {
            ConfirmButton(
                label = stringResource(R.string.discard_changes_discard),
                destructive = true,
                enabled = true,
                onClick = onDiscard,
            )
        },
        dismissButton = {
            TextButton(onClick = onKeepEditing, colors = IronComponentColors.textButton()) {
                Text(stringResource(R.string.discard_changes_keep_editing))
            }
        },
    )
}

@Composable
private fun ConfirmButton(label: String, destructive: Boolean, enabled: Boolean, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        enabled = enabled,
        colors = if (destructive) {
            ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
        } else {
            IronComponentColors.textButton()
        },
    ) { Text(label) }
}

@Composable
private fun CancelButton(onClick: () -> Unit) {
    TextButton(onClick = onClick, colors = IronComponentColors.textButton()) {
        Text(stringResource(R.string.action_cancel))
    }
}
