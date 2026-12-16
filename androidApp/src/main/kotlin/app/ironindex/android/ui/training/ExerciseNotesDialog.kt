package app.ironindex.android.ui.training

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.ironindex.android.R
import app.ironindex.android.ui.components.DialogConfirmButton
import app.ironindex.android.ui.components.DialogDismissButton
import app.ironindex.android.ui.format.clockText
import app.ironindex.android.ui.format.currentLocale
import app.ironindex.android.ui.format.valueWithUnit
import app.ironindex.android.ui.theme.IronComponentColors
import app.ironindex.core.prefs.PrefKeys
import app.ironindex.android.ui.components.dialogContainerColor

private const val MAX_REST_SECONDS = 3600

/**
 * The exercise notes dialog (Detail §4.7): opens read-only (Edit, Close); edit mode covers notes, weight increment (a
 * list or a custom value, in the exercise's unit) and default rest time (1–3600 s, blank for none), saved in one
 * update. Saving pins the shown increment to the exercise. The default graph joins with the Progress update.
 */
@Composable
fun ExerciseNotesDialog(
    exercise: TrainingExercise,
    viewModel: TrainingViewModel,
    onDismiss: () -> Unit,
) {
    var editing by rememberSaveable { mutableStateOf(false) }
    if (editing) {
        EditNotes(exercise, viewModel, onDone = onDismiss, onCancel = { editing = false })
    } else {
        ReadNotes(exercise, viewModel, onEdit = { editing = true }, onDismiss = onDismiss)
    }
}

@Composable
private fun ReadNotes(
    exercise: TrainingExercise,
    viewModel: TrainingViewModel,
    onEdit: () -> Unit,
    onDismiss: () -> Unit,
) {
    val increment = valueWithUnit(viewModel.numbers.format(exercise.weightIncrement, 2), exercise.weightUnit.symbol)
    AlertDialog(
        containerColor = dialogContainerColor(),
        onDismissRequest = onDismiss,
        title = { Text(exercise.name) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Label(stringResource(R.string.notes_notes))
                Text(exercise.notes ?: stringResource(R.string.notes_none), style = MaterialTheme.typography.bodyLarge)
                Label(stringResource(R.string.notes_weight_increment))
                Text(
                    if (exercise.ownIncrement) {
                        increment
                    } else {
                        stringResource(R.string.notes_increment_default, increment)
                    },
                    style = MaterialTheme.typography.bodyLarge,
                )
                Label(stringResource(R.string.notes_rest_time))
                Text(
                    exercise.defaultRestTime?.let { clockText(it.toLong(), currentLocale()) }
                        ?: stringResource(R.string.notes_rest_none),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        },
        confirmButton = {
            DialogConfirmButton(stringResource(R.string.action_edit), onEdit)
        },
        dismissButton = {
            DialogDismissButton(onClick = onDismiss, label = stringResource(R.string.action_close))
        },
    )
}

@Composable
private fun Label(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 12.dp, bottom = 2.dp).semantics { heading() },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
@Suppress("LongMethod")
private fun EditNotes(
    exercise: TrainingExercise,
    viewModel: TrainingViewModel,
    onDone: () -> Unit,
    onCancel: () -> Unit,
) {
    val numbers = viewModel.numbers
    val notes = rememberTextFieldState(exercise.notes.orEmpty())
    val listed = exercise.weightIncrement in PrefKeys.WEIGHT_INCREMENTS
    var choice by rememberSaveable { mutableStateOf(if (listed) exercise.weightIncrement else null) }
    val custom = rememberTextFieldState(if (listed) "" else numbers.format(exercise.weightIncrement, 2))
    val rest = rememberTextFieldState(exercise.defaultRestTime?.toString().orEmpty())
    var expanded by remember { mutableStateOf(false) }

    val customValue = numbers.parse(custom.text.toString())?.takeIf { it > 0 }
    val increment = choice ?: customValue
    val restText = rest.text.toString().trim()
    val restValue = restText.toIntOrNull()
    val restValid = restText.isEmpty() || (restValue != null && restValue in 1..MAX_REST_SECONDS)
    val customLabel = stringResource(R.string.notes_increment_custom)

    AlertDialog(
        containerColor = dialogContainerColor(),
        onDismissRequest = onCancel,
        title = { Text(exercise.name) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    state = notes,
                    label = { Text(stringResource(R.string.notes_notes)) },
                    lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 3),
                    colors = IronComponentColors.outlinedTextField(),
                    modifier = Modifier.fillMaxWidth(),
                )
                ExposedDropdownMenuBox(
                    expanded = expanded,
                    onExpandedChange = { expanded = it },
                    modifier = Modifier.padding(top = 12.dp),
                ) {
                    OutlinedTextField(
                        value = choice?.let { valueWithUnit(numbers.format(it, 2), exercise.weightUnit.symbol) }
                            ?: customLabel,
                        onValueChange = {},
                        readOnly = true,
                        singleLine = true,
                        label = { Text(stringResource(R.string.notes_weight_increment)) },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                        colors = IronComponentColors.outlinedTextField(),
                        modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
                    )
                    ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        PrefKeys.WEIGHT_INCREMENTS.forEach { value ->
                            DropdownMenuItem(
                                text = { Text(valueWithUnit(numbers.format(value, 2), exercise.weightUnit.symbol)) },
                                onClick = {
                                    choice = value
                                    expanded = false
                                },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(customLabel) },
                            onClick = {
                                choice = null
                                expanded = false
                            },
                        )
                    }
                }
                if (choice == null) {
                    OutlinedTextField(
                        state = custom,
                        label = {
                            Text(stringResource(R.string.notes_increment_custom_value, exercise.weightUnit.symbol))
                        },
                        lineLimits = TextFieldLineLimits.SingleLine,
                        isError = customValue == null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        colors = IronComponentColors.outlinedTextField(),
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    )
                }
                OutlinedTextField(
                    state = rest,
                    label = { Text(stringResource(R.string.notes_rest_seconds)) },
                    supportingText = { Text(stringResource(R.string.notes_rest_hint)) },
                    lineLimits = TextFieldLineLimits.SingleLine,
                    isError = !restValid,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = IronComponentColors.outlinedTextField(),
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                )
            }
        },
        confirmButton = {
            DialogConfirmButton(
                label = stringResource(R.string.action_save),
                onClick = {
                    if (increment != null && restValid) {
                        viewModel.saveNotes(notes.text.toString(), increment, restValue)
                        onDone()
                    }
                },
                enabled = increment != null && restValid,
            )
        },
        dismissButton = {
            DialogDismissButton(onClick = onCancel)
        },
    )
}
