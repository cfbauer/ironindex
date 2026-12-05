package app.ironindex.android.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.ironindex.android.R
import app.ironindex.android.ui.format.weightIn
import app.ironindex.android.ui.theme.IronComponentColors
import app.ironindex.android.ui.theme.IronTheme
import app.ironindex.core.domain.units.Units
import app.ironindex.core.model.DistanceUnit
import app.ironindex.core.model.ExerciseType
import app.ironindex.core.model.SetValues
import app.ironindex.core.model.WeightUnit
import app.ironindex.core.platform.NumberFormatter

/**
 * The text of a set's fields as the user typed it (Detail §4.2): weight in the exercise's display unit and the
 * locale's number format, reps, distance with its unit, and time as hours, minutes and seconds. The Track tab and
 * Edit sets both use it.
 */
interface SetForm {
    val weight: TextFieldState
    val reps: TextFieldState
    val distance: TextFieldState
    val hours: TextFieldState
    val minutes: TextFieldState
    val seconds: TextFieldState
    var distanceUnit: DistanceUnit
}

/** A [SetForm] on its own, for screens that aren't the training screen. */
class SetFormState : SetForm {
    override val weight = TextFieldState()
    override val reps = TextFieldState()
    override val distance = TextFieldState()
    override val hours = TextFieldState()
    override val minutes = TextFieldState()
    override val seconds = TextFieldState()
    override var distanceUnit by mutableStateOf(DistanceUnit.DEFAULT)
}

/** Shows [values] in the fields; a 0 shows as an empty field. */
fun SetForm.fill(values: SetValues, weightUnit: WeightUnit, numbers: NumberFormatter) {
    val typed = Units.roundForStorage(weightIn(values.metricWeight, weightUnit))
    weight.setTextAndPlaceCursorAtEnd(if (values.metricWeight > 0.0) numbers.format(typed) else "")
    reps.setTextAndPlaceCursorAtEnd(if (values.reps > 0) values.reps.toString() else "")
    distance.setTextAndPlaceCursorAtEnd(if (values.distance > 0.0) numbers.format(values.distance) else "")
    distanceUnit = values.distanceUnit
    val total = values.durationSeconds
    hours.setTextAndPlaceCursorAtEnd(if (total >= SECONDS_PER_HOUR) (total / SECONDS_PER_HOUR).toString() else "")
    val minutePart = (total % SECONDS_PER_HOUR / SECONDS_PER_MINUTE).toString()
    val secondPart = (total % SECONDS_PER_MINUTE).toString().padStart(2, '0')
    minutes.setTextAndPlaceCursorAtEnd(if (total > 0) minutePart else "")
    seconds.setTextAndPlaceCursorAtEnd(if (total > 0) secondPart else "")
}

/** Empties every field; the distance unit stays. */
fun SetForm.clearFields() {
    listOf(weight, reps, distance, hours, minutes, seconds).forEach { it.setTextAndPlaceCursorAtEnd("") }
}

/**
 * The fields as stored values. A weight typed in pounds is converted exactly (it reads back as typed, US1 scenario
 * 3); one typed in kilograms is kept to 2 decimals.
 */
fun SetForm.values(weightUnit: WeightUnit, numbers: NumberFormatter): SetValues {
    fun number(state: TextFieldState) = numbers.parse(state.text.toString()) ?: 0.0
    val typedWeight = number(weight)
    val kg = if (weightUnit == WeightUnit.LBS) Units.lbsToKg(typedWeight) else Units.roundForStorage(typedWeight)
    val time = number(hours).toLong() * SECONDS_PER_HOUR +
        number(minutes).toLong() * SECONDS_PER_MINUTE +
        number(seconds).toLong()
    return SetValues(
        metricWeight = kg,
        reps = number(reps).toInt(),
        distance = Units.roundForStorage(number(distance)),
        distanceUnit = distanceUnit,
        durationSeconds = time,
    )
}

private const val SECONDS_PER_MINUTE = 60L
private const val SECONDS_PER_HOUR = 3_600L

/**
 * The fields an exercise type shows (Detail §4.2), stacked: weight and reps steppers (weight by [weightIncrement]),
 * distance with its unit, and time as H : MM : SS.
 */
@Composable
fun SetFields(
    form: SetForm,
    type: ExerciseType,
    weightUnit: WeightUnit,
    weightIncrement: Double,
    numbers: NumberFormatter,
    modifier: Modifier = Modifier,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = modifier) {
        if (type.hasWeight) {
            NumberStepper(
                state = form.weight,
                label = stringResource(R.string.field_weight),
                unit = weightUnit.symbol,
                increment = weightIncrement,
                formatter = numbers,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (type.hasReps) {
            NumberStepper(
                state = form.reps,
                label = stringResource(R.string.field_reps),
                unit = null,
                increment = 1.0,
                formatter = numbers,
                decimal = false,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (type.hasDistance) DistanceField(form, numbers)
        if (type.hasTime) TimeField(form)
    }
}

@Composable
private fun DistanceField(form: SetForm, numbers: NumberFormatter) {
    val unit = form.distanceUnit
    Column {
        NumberStepper(
            state = form.distance,
            label = stringResource(R.string.field_distance),
            unit = unit.symbol,
            increment = distanceStep(unit),
            formatter = numbers,
            modifier = Modifier.fillMaxWidth(),
        )
        DistanceUnitPicker(unit = unit, onPick = { form.distanceUnit = it })
    }
}

/** A sensible − / + step per distance unit: 0.5 km or mi, 100 m or ft. */
private fun distanceStep(unit: DistanceUnit): Double = when (unit) {
    DistanceUnit.KILOMETRES, DistanceUnit.MILES -> LONG_UNIT_STEP
    DistanceUnit.METRES, DistanceUnit.FEET -> SHORT_UNIT_STEP
}

private const val LONG_UNIT_STEP = 0.5
private const val SHORT_UNIT_STEP = 100.0

@Composable
private fun DistanceUnitPicker(unit: DistanceUnit, onPick: (DistanceUnit) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val description = stringResource(R.string.field_distance_unit, unit.symbol)
    Box {
        TextButton(
            onClick = { open = true },
            colors = IronComponentColors.textButton(),
            modifier = Modifier.semantics { contentDescription = description },
        ) {
            Text(unit.symbol)
            Icon(painterResource(R.drawable.ic_arrow_drop_down), contentDescription = null)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DistanceUnit.entries.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option.symbol) },
                    onClick = {
                        onPick(option)
                        open = false
                    },
                )
            }
        }
    }
}

/** Time as H : MM : SS (Detail §4.2, logging design). */
@Composable
private fun TimeField(form: SetForm) {
    Column {
        Text(
            stringResource(R.string.field_time),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TimePart(form.hours, stringResource(R.string.field_hours), Modifier.weight(1f))
            Text(":", style = IronTheme.numerals.stepper)
            TimePart(form.minutes, stringResource(R.string.field_minutes), Modifier.weight(1f))
            Text(":", style = IronTheme.numerals.stepper)
            TimePart(form.seconds, stringResource(R.string.field_seconds), Modifier.weight(1f))
        }
    }
}

@Composable
private fun TimePart(state: TextFieldState, label: String, modifier: Modifier) {
    OutlinedTextField(
        state = state,
        label = { Text(label) },
        lineLimits = TextFieldLineLimits.SingleLine,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        textStyle = IronTheme.numerals.setRow,
        colors = IronComponentColors.outlinedTextField(),
        modifier = modifier,
    )
}
