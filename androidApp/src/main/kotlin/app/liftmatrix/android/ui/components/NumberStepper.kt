package app.liftmatrix.android.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.liftmatrix.android.R
import app.liftmatrix.android.ui.theme.IronTheme
import app.liftmatrix.android.ui.theme.STEPPER_RESTACK_FONT_SCALE
import app.liftmatrix.core.domain.units.Units
import app.liftmatrix.core.platform.NumberFormatter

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
 * [compact] is Edit sets' smaller stepper (Routines design): 48 × 48 dp buttons with 14 dp corners in
 * surfaceContainerHighest, 4 dp apart, and a value box at least 48 dp tall with 10 dp corners and a 30 sp number.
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
    compact: Boolean = false,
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
    val look = if (compact) StepperLook.compact() else StepperLook.full()
    val height = valueBoxHeight(look.numeral, look.minHeight)
    val gap = look.gap

    FieldCard(label = spoken, modifier = modifier, trailing = labelTrailing, compact = compact) {
        if (restack) {
            StepperField(state, spoken, decimal, height, look, Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(gap), modifier = Modifier.padding(top = gap)) {
                StepButton(R.drawable.ic_remove, decrease, look, Modifier.weight(1f).height(height)) { step(-1) }
                StepButton(R.drawable.ic_add, increase, look, Modifier.weight(1f).height(height)) { step(1) }
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(gap)) {
                val button = Modifier.width(look.buttonWidth).height(height)
                StepButton(R.drawable.ic_remove, decrease, look, button) { step(-1) }
                StepperField(state, spoken, decimal, height, look, Modifier.weight(1f))
                StepButton(R.drawable.ic_add, increase, look, button) { step(1) }
            }
        }
    }
}

/** The stepper's sizes and colours: the training screen's full stepper, or Edit sets' compact one. */
private data class StepperLook(
    val numeral: TextStyle,
    val minHeight: Dp,
    val buttonWidth: Dp,
    val buttonShape: Shape,
    val buttonColour: Color,
    val iconSize: Dp,
    val gap: Dp,
    val boxShape: Shape,
) {
    companion object {
        @Composable
        fun full() = StepperLook(
            numeral = IronTheme.numerals.stepper,
            minHeight = IronTheme.spacing.stepperButtonHeight,
            buttonWidth = IronTheme.spacing.stepperButtonWidth,
            buttonShape = MaterialTheme.shapes.large,
            buttonColour = MaterialTheme.colorScheme.surfaceVariant,
            iconSize = STEP_ICON,
            gap = IronTheme.spacing.stepperGap,
            boxShape = MaterialTheme.shapes.medium,
        )

        @Composable
        fun compact() = StepperLook(
            numeral = IronTheme.numerals.stepperCompact,
            minHeight = IronTheme.spacing.touchTarget,
            buttonWidth = IronTheme.spacing.touchTarget,
            buttonShape = RoundedCornerShape(COMPACT_BUTTON_CORNER),
            buttonColour = MaterialTheme.colorScheme.surfaceContainerHighest,
            iconSize = COMPACT_STEP_ICON,
            gap = COMPACT_GAP,
            boxShape = RoundedCornerShape(COMPACT_BOX_CORNER),
        )
    }
}

@Composable
private fun StepperField(
    state: TextFieldState,
    spoken: String,
    decimal: Boolean,
    height: Dp,
    look: StepperLook,
    modifier: Modifier,
) {
    val numberStyle = look.numeral.copy(
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center,
    )
    val scope = rememberCoroutineScope()
    FieldValueBox(height = height, modifier = modifier, shape = look.boxShape) {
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
                .selectAllOnFocus(state, scope)
                .semantics { contentDescription = spoken },
        )
    }
}

@Composable
private fun StepButton(icon: Int, description: String, look: StepperLook, modifier: Modifier, onClick: () -> Unit) {
    FilledTonalIconButton(
        onClick = onClick,
        shape = look.buttonShape,
        colors = IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = look.buttonColour,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        modifier = modifier,
    ) {
        Icon(painter = painterResource(icon), contentDescription = description, modifier = Modifier.size(look.iconSize))
    }
}

private val STEP_ICON = 26.dp
private val COMPACT_STEP_ICON = 22.dp
private val COMPACT_BUTTON_CORNER = 14.dp
private val COMPACT_BOX_CORNER = 10.dp
private val COMPACT_GAP = 4.dp
