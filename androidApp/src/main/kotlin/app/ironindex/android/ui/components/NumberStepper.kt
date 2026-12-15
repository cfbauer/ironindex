package app.ironindex.android.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.style.TextOverflow
import app.ironindex.android.R
import app.ironindex.android.ui.theme.IronTheme
import app.ironindex.android.ui.theme.STEPPER_RESTACK_FONT_SCALE
import app.ironindex.core.domain.units.Units
import app.ironindex.core.platform.NumberFormatter

/**
 * A number with − and + buttons: weight, reps or distance on the training screen (Detail §4.2).
 *
 * - The field accepts the locale's decimal separator (FR-092); [state] holds what the user typed, unparsed.
 * - − and + step by [increment] from the parsed value (or 0), never below 0, rounded to two decimals.
 * - At ≥ 150 % font scale the buttons restack below the number so nothing clips (FR-097, tokens.md).
 *
 * [label] names the field for TalkBack and above the number ("Weight"); [unit] follows the number ("kg").
 */
@Composable
fun NumberStepper(
    state: TextFieldState,
    label: String,
    unit: String?,
    increment: Double,
    formatter: NumberFormatter,
    modifier: Modifier = Modifier,
    decimal: Boolean = true,
) {
    fun step(direction: Int) {
        val current = formatter.parse(state.text.toString()) ?: 0.0
        val next = Units.roundForStorage((current + direction * increment).coerceAtLeast(0.0))
        state.setTextAndPlaceCursorAtEnd(formatter.format(next, maxDecimals = if (decimal) 2 else 0))
    }

    val decrease = stringResource(R.string.stepper_decrease, label)
    val increase = stringResource(R.string.stepper_increase, label)
    val restack = LocalDensity.current.fontScale >= STEPPER_RESTACK_FONT_SCALE

    val minus: @Composable () -> Unit = { StepButton(R.drawable.ic_remove, decrease) { step(-1) } }
    val plus: @Composable () -> Unit = { StepButton(R.drawable.ic_add, increase) { step(1) } }
    val field: @Composable (Modifier) -> Unit = { fieldModifier ->
        StepperField(state, label, unit, decimal, fieldModifier)
    }

    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (restack) {
            field(Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(IronTheme.spacing.inCardBlockGap)) {
                minus()
                plus()
            }
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(IronTheme.spacing.inCardBlockGap),
            ) {
                minus()
                field(Modifier.weight(1f))
                plus()
            }
        }
    }
}

@Composable
private fun StepperField(
    state: TextFieldState,
    label: String,
    unit: String?,
    decimal: Boolean,
    modifier: Modifier,
) {
    val numberStyle = IronTheme.numerals.stepper.copy(
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center,
    )
    val spoken = if (unit == null) label else stringResource(R.string.label_with_unit, label, unit)
    Row(modifier, verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.Center) {
        BasicTextField(
            state = state,
            lineLimits = TextFieldLineLimits.SingleLine,
            textStyle = numberStyle,
            cursorBrush = SolidColor(MaterialTheme.colorScheme.onSurface),
            keyboardOptions = KeyboardOptions(
                keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number,
            ),
            modifier = Modifier
                .weight(1f, fill = false)
                .semantics { contentDescription = spoken },
        )
        if (unit != null) {
            Text(
                text = unit,
                style = IronTheme.numerals.unit,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Visible,
            )
        }
    }
}

@Composable
private fun StepButton(icon: Int, description: String, onClick: () -> Unit) {
    FilledTonalIconButton(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        colors = IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        modifier = Modifier.size(IronTheme.spacing.stepperButtonWidth, IronTheme.spacing.stepperButtonHeight),
    ) {
        Icon(painter = painterResource(icon), contentDescription = description)
    }
}
