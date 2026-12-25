package app.liftmatrix.android.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import app.liftmatrix.android.R
import app.liftmatrix.android.ui.components.IronAlertDialog
import app.liftmatrix.android.ui.components.ConfirmDialog
import app.liftmatrix.android.ui.components.DialogConfirmButton
import app.liftmatrix.android.ui.components.DialogDismissButton
import app.liftmatrix.android.ui.components.DialogSecondaryButton
import app.liftmatrix.android.ui.components.cursorAtEnd
import app.liftmatrix.android.ui.components.focusWhenShown
import app.liftmatrix.android.ui.theme.ActionStyle
import app.liftmatrix.android.ui.theme.IronComponentColors
import app.liftmatrix.android.ui.theme.IronTheme
import kotlinx.datetime.LocalDate

/**
 * The workout comment for one date (Detail §4.4). An existing comment opens read-only (Edit, Done); a new one opens in
 * edit mode (Cancel, Save), and editing an existing one adds Delete, which confirms. Empty text can't be saved. In
 * edit mode the cursor is in the text box, after the last character, and the keyboard is open (T296).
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
    var text by rememberSaveable(date, stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue()) }
    var confirmDelete by rememberSaveable(date) { mutableStateOf(false) }

    LaunchedEffect(date) {
        if (!loaded) {
            existing = load()
            text = cursorAtEnd(existing.orEmpty())
            editing = existing == null
            loaded = true
        }
    }
    if (!loaded) return

    IronAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.workout_comment_title)) },
        text = {
            if (editing) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text(stringResource(R.string.workout_comment_hint)) },
                    colors = IronComponentColors.outlinedTextField(),
                    // The box shows only to be typed in: a new comment, or after Edit (T296).
                    modifier = Modifier.fillMaxWidth().focusWhenShown(),
                )
            } else {
                // The person's own words, in onSurface as the routine notes comp draws them.
                Text(existing.orEmpty(), color = MaterialTheme.colorScheme.onSurface)
            }
        },
        confirmButton = {
            if (editing) {
                DialogConfirmButton(
                    label = stringResource(R.string.action_save),
                    onClick = {
                        onSave(text.text)
                        onDismiss()
                    },
                    enabled = text.text.isNotBlank(),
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
                    ) { Text(stringResource(R.string.action_delete), style = ActionStyle) }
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
