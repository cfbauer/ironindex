package app.ironindex.android.ui.exercises

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.ironindex.android.R
import app.ironindex.android.ui.components.DestructiveIcon
import app.ironindex.android.ui.components.DialogConfirmButton
import app.ironindex.android.ui.components.DialogDismissButton
import app.ironindex.android.ui.format.setValues
import app.ironindex.android.ui.format.valueWithUnit
import app.ironindex.android.ui.home.setLabel
import app.ironindex.android.ui.theme.IronComponentColors
import app.ironindex.android.ui.theme.IronTheme
import app.ironindex.core.domain.exercises.WeightUnitChangeMode
import app.ironindex.core.domain.exercises.WeightUnitChangePreview
import app.ironindex.core.model.ExerciseType
import app.ironindex.core.model.SetValues
import app.ironindex.core.platform.NumberFormatter
import org.koin.compose.koinInject
import app.ironindex.android.ui.components.dialogContainerColor

/**
 * *Edit Exercise Type* (Detail §5): what the change does to logged sets, with the latest one as an example ("100.0 kg
 * × 5 reps will become 5 reps").
 */
@Composable
fun TypeChangeDialog(prompt: EditPrompt.Type, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val numbers = koinInject<NumberFormatter>()
    val example = prompt.example?.let { before ->
        val after = keepOnly(before, prompt.to)
        stringResource(
            R.string.type_change_example,
            setLabel(setValues(before, prompt.from, prompt.unit, numbers)),
            setLabel(setValues(after, prompt.to, prompt.unit, numbers)),
        )
    }
    AlertDialog(
        containerColor = dialogContainerColor(),
        onDismissRequest = onDismiss,
        icon = { DestructiveIcon(R.drawable.ic_warning) },
        title = { Text(stringResource(R.string.type_change_title), textAlign = TextAlign.Center) },
        text = {
            Column {
                Text(
                    stringResource(
                        R.string.type_change_message,
                        exerciseTypeLabel(prompt.from),
                        exerciseTypeLabel(prompt.to),
                    ),
                )
                if (example != null) Text(example, modifier = Modifier.padding(top = 8.dp))
            }
        },
        confirmButton = {
            DialogConfirmButton(stringResource(R.string.type_change_confirm), onConfirm, destructive = true)
        },
        dismissButton = {
            DialogDismissButton(onClick = onDismiss)
        },
    )
}

/** The fields [type] has, with the rest zeroed, as a type change leaves a set. */
private fun keepOnly(values: SetValues, type: ExerciseType) = SetValues(
    metricWeight = if (type.hasWeight) values.metricWeight else 0.0,
    reps = if (type.hasReps) values.reps else 0,
    distance = if (type.hasDistance) values.distance else 0.0,
    distanceUnit = values.distanceUnit,
    durationSeconds = if (type.hasTime) values.durationSeconds else 0,
)

/**
 * *Change Weight Unit* (Detail §5): *Convert Existing Values* or *Just Change Unit*, each with what the latest logged
 * weight becomes. One must be picked before OK.
 */
@Composable
fun UnitChangeDialog(
    preview: WeightUnitChangePreview,
    onConfirm: (WeightUnitChangeMode) -> Unit,
    onDismiss: () -> Unit,
) {
    val numbers = koinInject<NumberFormatter>()
    var chosen by rememberSaveable { mutableStateOf<WeightUnitChangeMode?>(null) }
    @Composable
    fun example(e: WeightUnitChangePreview.Example) = listOf(
        valueWithUnit(numbers.format(e.before, 2), preview.from.symbol),
        valueWithUnit(numbers.format(e.after, 2), preview.to.symbol),
    )
    val options = listOf(
        Triple(
            WeightUnitChangeMode.CONVERT_EXISTING_VALUES,
            R.string.unit_change_convert,
            example(preview.convertExample()),
        ),
        Triple(WeightUnitChangeMode.JUST_CHANGE_UNIT, R.string.unit_change_keep, example(preview.justChangeExample())),
    )
    AlertDialog(
        containerColor = dialogContainerColor(),
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.unit_change_title)) },
        text = {
            Column(Modifier.selectableGroup()) {
                Text(stringResource(R.string.unit_change_message))
                options.forEach { (mode, label, values) ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = IronTheme.spacing.listRowTwoLines)
                            .selectable(
                                selected = chosen == mode,
                                role = Role.RadioButton,
                                onClick = { chosen = mode },
                            ),
                    ) {
                        RadioButton(
                            selected = chosen == mode,
                            onClick = null,
                            colors = IronComponentColors.radioButton(),
                        )
                        Column(Modifier.padding(start = 12.dp)) {
                            Text(stringResource(label), style = MaterialTheme.typography.bodyLarge)
                            Text(
                                stringResource(R.string.unit_change_example, values[0], values[1]),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            DialogConfirmButton(
                label = stringResource(R.string.action_ok),
                onClick = { chosen?.let(onConfirm) },
                enabled = chosen != null,
            )
        },
        dismissButton = {
            DialogDismissButton(onClick = onDismiss)
        },
    )
}
