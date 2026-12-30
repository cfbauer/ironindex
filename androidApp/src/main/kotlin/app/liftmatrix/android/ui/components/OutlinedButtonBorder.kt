package app.liftmatrix.android.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.unit.dp

/**
 * The 1 dp edge of every outlined button: `outline` (#6E7581 dark, #737A86 light), as tokens.md gives for chip and
 * button borders. Material's default is outlineVariant, which tokens.md keeps for decorative dividers and which misses
 * the 3 : 1 a control's edge needs. Disabled, it fades to onSurface at 12 % like Material's own.
 */
@Composable
@ReadOnlyComposable
fun outlinedButtonBorder(enabled: Boolean = true): BorderStroke = with(MaterialTheme.colorScheme) {
    BorderStroke(1.dp, if (enabled) outline else onSurface.copy(alpha = DISABLED_BORDER_ALPHA))
}

private const val DISABLED_BORDER_ALPHA = 0.12f
