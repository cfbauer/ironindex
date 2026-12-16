package app.ironindex.android.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.ironindex.android.R
import app.ironindex.android.ui.components.ConfirmDialog
import app.ironindex.android.ui.components.DialogConfirmButton
import app.ironindex.android.ui.components.DialogDismissButton
import app.ironindex.android.ui.components.DialogSecondaryButton
import app.ironindex.android.ui.theme.IronComponentColors
import app.ironindex.android.ui.theme.IronTheme
import kotlinx.datetime.LocalDate
import app.ironindex.android.ui.components.dialogContainerColor

/**
 * The workout comment for one date (Detail §4.4). An existing comment opens read-only (Edit, Done); a new one opens in
 * edit mode (Cancel, Save), and editing an existing one adds Delete, which confirms. Empty text can't be saved.
 */
@Composable
fun WorkoutCommentDialog(
    date: LocalDate,
    load: suspend () -> String?,
    onSave: (String) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    var loaded by rememberSaveable(date) { mutableStateOf(false) }
    var existing by rememberSaveable(date) { mutableStateOf<String?>(null) }
    var editing by rememberSaveable(date) { mutableStateOf(false) }
    var text by rememberSaveable(date) { mutableStateOf("") }
    var confirmDelete by rememberSaveable(date) { mutableStateOf(false) }

    LaunchedEffect(date) {
        if (!loaded) {
            existing = load()
            text = existing.orEmpty()
            editing = existing == null
            loaded = true
        }
    }
    if (!loaded) return

    AlertDialog(
        containerColor = dialogContainerColor(),
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.workout_comment_title)) },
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
                DialogConfirmButton(
                    label = stringResource(R.string.action_save),
                    onClick = {
                        onSave(text)
                        onDismiss()
                    },
                    enabled = text.isNotBlank(),
                )
            } else {
                DialogConfirmButton(stringResource(R.string.action_done), onDismiss)
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (editing && existing != null) {
                    TextButton(
                        onClick = { confirmDelete = true },
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.heightIn(min = IronTheme.spacing.touchTarget),
                    ) { Text(stringResource(R.string.action_delete), fontWeight = FontWeight.Bold) }
                }
                if (editing) {
                    DialogDismissButton(onClick = onDismiss)
                } else {
                    DialogSecondaryButton(stringResource(R.string.action_edit), onClick = { editing = true })
                }
            }
        },
    )

    if (confirmDelete) {
        ConfirmDialog(
            title = stringResource(R.string.workout_comment_delete_title),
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
