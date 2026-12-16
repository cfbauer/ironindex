package app.ironindex.android.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.ironindex.android.R
import app.ironindex.android.ui.theme.IronTheme
import app.ironindex.android.ui.theme.STEPPER_RESTACK_FONT_SCALE
import app.ironindex.core.domain.units.Units
import app.ironindex.core.platform.NumberFormatter

/**
 * A number with − and + buttons in its own card: weight, reps or distance on the training screen (Detail §4.2, logging
 * design).
 *
 * - The card's label names the field with its unit (`WEIGHT (KG)`); the number sits alone in a filled box between the
 *   buttons, and the buttons stretch to the box's height.
 * - The field accepts the locale's decimal separator (FR-092); [state] holds what the user typed, unparsed.
 * - − and + step by [increment] from the parsed value (or 0), never below 0, rounded to two decimals, and show at least
 *   [minDecimals] decimals (`100.0` for weight, `5.00` for distance).
 * - At ≥ 150 % font scale the number takes the card's full width and − / + sit side by side beneath it, half the
 *   width each, so nothing clips (FR-097, "Logging at 200% text").
 *
 * [label] names the field for TalkBack ("Weight (kg)"); [labelTrailing] goes at the end of the card's label row.
 */
@Suppress("LongParameterList")
@Composable
fun NumberStepper(
    state: TextFieldState,
    label: String,
    unit: String?,
    increment: Double,
    formatter: NumberFormatter,
    modifier: Modifier = Modifier,
    decimal: Boolean = true,
    minDecimals: Int = 0,
    labelTrailing: (@Composable () -> Unit)? = null,
) {
    fun step(direction: Int) {
        val current = formatter.parse(state.text.toString()) ?: 0.0
        val next = Units.roundForStorage((current + direction * increment).coerceAtLeast(0.0))
        state.setTextAndPlaceCursorAtEnd(
            formatter.format(next, maxDecimals = if (decimal) 2 else 0, minDecimals = minDecimals),
        )
    }

    val decrease = stringResource(R.string.stepper_decrease, label)
    val increase = stringResource(R.string.stepper_increase, label)
    val spoken = if (unit == null) label else stringResource(R.string.label_with_unit, label, unit)
    val restack = LocalDensity.current.fontScale >= STEPPER_RESTACK_FONT_SCALE
    val height = valueBoxHeight(IronTheme.numerals.stepper)
    val gap = IronTheme.spacing.stepperGap

    FieldCard(label = spoken, modifier = modifier, trailing = labelTrailing) {
        if (restack) {
            StepperField(state, spoken, decimal, height, Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(gap), modifier = Modifier.padding(top = gap)) {
                StepButton(R.drawable.ic_remove, decrease, Modifier.weight(1f).height(height)) { step(-1) }
                StepButton(R.drawable.ic_add, increase, Modifier.weight(1f).height(height)) { step(1) }
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(gap)) {
                val button = Modifier.width(IronTheme.spacing.stepperButtonWidth).height(height)
                StepButton(R.drawable.ic_remove, decrease, button) { step(-1) }
                StepperField(state, spoken, decimal, height, Modifier.weight(1f))
                StepButton(R.drawable.ic_add, increase, button) { step(1) }
            }
        }
    }
}

@Composable
private fun StepperField(state: TextFieldState, spoken: String, decimal: Boolean, height: Dp, modifier: Modifier) {
    val numberStyle = IronTheme.numerals.stepper.copy(
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center,
    )
    FieldValueBox(height = height, modifier = modifier) {
        BasicTextField(
            state = state,
            lineLimits = TextFieldLineLimits.SingleLine,
            textStyle = numberStyle,
            cursorBrush = SolidColor(MaterialTheme.colorScheme.onSurface),
            keyboardOptions = KeyboardOptions(
                keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .semantics { contentDescription = spoken },
        )
    }
}

@Composable
private fun StepButton(icon: Int, description: String, modifier: Modifier, onClick: () -> Unit) {
    FilledTonalIconButton(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        colors = IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        modifier = modifier,
    ) {
        Icon(painter = painterResource(icon), contentDescription = description, modifier = Modifier.size(STEP_ICON))
    }
}

private val STEP_ICON = 26.dp
