package app.ironindex.android.ui.home

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.ironindex.android.R
import app.ironindex.android.ui.components.ConfirmDialog
import app.ironindex.android.ui.theme.IronComponentColors
import kotlinx.datetime.LocalDate

/**
 * The workout comment for one date (Detail §4.4). An existing comment opens read-only (Edit, Done); a new one opens in
 * edit mode (Cancel, Save), and editing an existing one adds Delete, which confirms. Empty text can't be saved.
 */
@Composable
fun WorkoutCommentDialog(date: LocalDate, viewModel: HomeViewModel, onDismiss: () -> Unit) {
    var loaded by rememberSaveable(date) { mutableStateOf(false) }
    var existing by rememberSaveable(date) { mutableStateOf<String?>(null) }
    var editing by rememberSaveable(date) { mutableStateOf(false) }
    var text by rememberSaveable(date) { mutableStateOf("") }
    var confirmDelete by rememberSaveable(date) { mutableStateOf(false) }

    LaunchedEffect(date) {
        if (!loaded) {
            existing = viewModel.workoutComment(date)
            text = existing.orEmpty()
            editing = existing == null
            loaded = true
        }
    }
    if (!loaded) return

    AlertDialog(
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
                TextButton(
                    onClick = {
                        viewModel.saveWorkoutComment(date, text)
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
                if (editing) {
                    TextButton(onClick = onDismiss, colors = IronComponentColors.textButton()) {
                        Text(stringResource(R.string.action_cancel))
                    }
                } else {
                    TextButton(onClick = { editing = true }, colors = IronComponentColors.textButton()) {
                        Text(stringResource(R.string.action_edit))
                    }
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
                viewModel.deleteWorkoutComment(date)
                confirmDelete = false
                onDismiss()
            },
            onDismiss = { confirmDelete = false },
        )
    }
}
