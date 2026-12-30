package app.liftmatrix.android.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.liftmatrix.android.R
import app.liftmatrix.android.ui.format.weightIn
import app.liftmatrix.android.ui.theme.IronTheme
import app.liftmatrix.core.domain.units.Units
import app.liftmatrix.core.model.DistanceUnit
import app.liftmatrix.core.model.ExerciseType
import app.liftmatrix.core.model.SetValues
import app.liftmatrix.core.model.WeightUnit
import app.liftmatrix.core.platform.NumberFormatter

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

/**
 * Shows [values] in the fields as the logging design does: weight with at least one decimal (`100.0`), distance with
 * two (`5.00`), and time as H : MM : SS (`0`, `27`, `30`). A 0 shows as an empty field.
 */
fun SetForm.fill(values: SetValues, weightUnit: WeightUnit, numbers: NumberFormatter) {
    val typed = Units.roundForStorage(weightIn(values.metricWeight, weightUnit))
    weight.setTextAndPlaceCursorAtEnd(
        if (values.metricWeight > 0.0) numbers.format(typed, minDecimals = WEIGHT_MIN_DECIMALS) else "",
    )
    reps.setTextAndPlaceCursorAtEnd(if (values.reps > 0) values.reps.toString() else "")
    distance.setTextAndPlaceCursorAtEnd(
        if (values.distance > 0.0) numbers.format(values.distance, minDecimals = DISTANCE_MIN_DECIMALS) else "",
    )
    distanceUnit = values.distanceUnit
    val total = values.durationSeconds
    val hourPart = (total / SECONDS_PER_HOUR).toString()
    val minutePart = (total % SECONDS_PER_HOUR / SECONDS_PER_MINUTE).toString().padStart(2, '0')
    val secondPart = (total % SECONDS_PER_MINUTE).toString().padStart(2, '0')
    hours.setTextAndPlaceCursorAtEnd(if (total > 0) hourPart else "")
    minutes.setTextAndPlaceCursorAtEnd(if (total > 0) minutePart else "")
    seconds.setTextAndPlaceCursorAtEnd(if (total > 0) secondPart else "")
}

/** Weight shows at least one decimal (`100.0`) and distance two (`5.00`), as in the logging design. */
const val WEIGHT_MIN_DECIMALS = 1
const val DISTANCE_MIN_DECIMALS = 2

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
 * The fields an exercise type shows (Detail §4.2, logging design), each in its own card: weight and reps steppers
 * (weight by [weightIncrement]), distance with its unit, and time as H : MM : SS. [compact] draws Edit sets' smaller
 * cards (Routines design).
 */
@Suppress("LongParameterList") // The form, how the exercise is typed and shown, and the card size.
@Composable
fun SetFields(
    form: SetForm,
    type: ExerciseType,
    weightUnit: WeightUnit,
    weightIncrement: Double,
    numbers: NumberFormatter,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    Column(verticalArrangement = Arrangement.spacedBy(IronTheme.spacing.inCardBlockGap), modifier = modifier) {
        if (type.hasWeight) {
            NumberStepper(
                state = form.weight,
                label = stringResource(R.string.field_weight),
                unit = weightUnit.symbol,
                increment = weightIncrement,
                formatter = numbers,
                minDecimals = WEIGHT_MIN_DECIMALS,
                compact = compact,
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
                compact = compact,
            )
        }
        if (type.hasDistance) {
            val unit = form.distanceUnit
            NumberStepper(
                state = form.distance,
                label = stringResource(R.string.field_distance),
                unit = unit.symbol,
                increment = distanceStep(unit),
                formatter = numbers,
                minDecimals = DISTANCE_MIN_DECIMALS,
                labelTrailing = { DistanceUnitPicker(unit = unit, onPick = { form.distanceUnit = it }) },
                compact = compact,
            )
        }
        if (type.hasTime) TimeField(form, compact)
    }
}

/** A sensible − / + step per distance unit: 0.5 km or mi, 100 m or ft. */
private fun distanceStep(unit: DistanceUnit): Double = when (unit) {
    DistanceUnit.KILOMETRES, DistanceUnit.MILES -> LONG_UNIT_STEP
    DistanceUnit.METRES, DistanceUnit.FEET -> SHORT_UNIT_STEP
}

private const val LONG_UNIT_STEP = 0.5
private const val SHORT_UNIT_STEP = 100.0

/** The distance card's unit: an outlined pill with a chevron at the end of its label row, a 48 dp target. */
@Composable
private fun DistanceUnitPicker(unit: DistanceUnit, onPick: (DistanceUnit) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val description = stringResource(R.string.field_distance_unit, unit.symbol)
    Box {
        Surface(
            onClick = { open = true },
            shape = IronTheme.shapes.full,
            color = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.semantics { contentDescription = description },
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .heightIn(min = IronTheme.spacing.chipVisual)
                    .padding(start = 14.dp, end = 10.dp),
            ) {
                Text(
                    unit.symbol,
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp, letterSpacing = 0.sp),
                )
                Icon(
                    painterResource(R.drawable.ic_arrow_drop_down),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        IronDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DistanceUnit.entries.forEach { option ->
                IronMenuItem(
                    text = option.symbol,
                    onClick = {
                        onPick(option)
                        open = false
                    },
                )
            }
        }
    }
}

/** Time as H : MM : SS in its own card: three filled boxes, each with its unit under it (logging design). */
@Composable
private fun TimeField(form: SetForm, compact: Boolean) {
    val style = if (compact) IronTheme.numerals.stepperCompact else IronTheme.numerals.timePart
    val height = if (compact) valueBoxHeight(style, IronTheme.spacing.touchTarget) else valueBoxHeight(style)
    val part = TimePartLook(style, height, if (compact) RoundedCornerShape(COMPACT_BOX_CORNER) else null)
    FieldCard(
        label = stringResource(R.string.field_time),
        compact = compact,
        modifier = Modifier.testTag(TIME_FIELD_TAG),
    ) {
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TimePart(form.hours, R.string.field_hours, R.string.field_hours_unit, part, Modifier.weight(1f))
            TimeSeparator(height)
            TimePart(form.minutes, R.string.field_minutes, R.string.field_minutes_unit, part, Modifier.weight(1f))
            TimeSeparator(height)
            TimePart(form.seconds, R.string.field_seconds, R.string.field_seconds_unit, part, Modifier.weight(1f))
        }
    }
}

/** The time card's test tag: its label and units have no semantics, so a test can't find its edges otherwise. */
internal const val TIME_FIELD_TAG = "set-fields-time"

/** A time part's number style and box: the time card's 40 sp, or a compact card's 30 sp with 10 dp corners. */
private class TimePartLook(val style: TextStyle, val height: Dp, val shape: Shape?)

private val COMPACT_BOX_CORNER = 10.dp

@Composable
private fun TimePart(
    state: TextFieldState,
    @StringRes spoken: Int,
    @StringRes unit: Int,
    look: TimePartLook,
    modifier: Modifier,
) {
    val label = stringResource(spoken)
    val scope = rememberCoroutineScope()
    Column(
        modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        FieldValueBox(
            height = look.height,
            modifier = Modifier.fillMaxWidth(),
            shape = look.shape ?: MaterialTheme.shapes.medium,
        ) {
            BasicTextField(
                state = state,
                lineLimits = TextFieldLineLimits.SingleLine,
                textStyle = look.style.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.onSurface),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier
                    .fillMaxWidth()
                    .selectAllOnFocus(state, scope)
                    .semantics { contentDescription = label },
            )
        }
        Text(
            stringResource(unit),
            style = IronTheme.numerals.unit,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.clearAndSetSemantics {},
        )
    }
}

/** The `:` between time parts, centred on the boxes rather than on the boxes and their units. */
@Composable
private fun TimeSeparator(height: Dp) {
    Box(Modifier.height(height), contentAlignment = Alignment.Center) {
        Text(
            ":",
            style = IronTheme.numerals.stepper.copy(fontSize = 32.sp, lineHeight = 36.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.clearAndSetSemantics {},
        )
    }
}
