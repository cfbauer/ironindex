package app.liftmatrix.android.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.liftmatrix.android.ui.format.currentLocale
import app.liftmatrix.android.ui.theme.CompactFieldLabelStyle
import app.liftmatrix.android.ui.theme.IronShapes
import app.liftmatrix.android.ui.theme.IronTheme

/**
 * One field of the training screen's form in its own card (logging design): an uppercase label such as
 * `WEIGHT (KG)` at the top, with an optional control at its end (the distance unit), then [content]. The label is
 * visual only: each field carries its own spoken label, so TalkBack doesn't read it twice. While a field inside has
 * focus, the whole card is kept above the keyboard ([keepAboveKeyboard]).
 *
 * [compact] is Edit sets' smaller card (Routines design): 20 dp corners, 8 dp padding, an 11 sp label indented 4 dp
 * and 6 dp above the content.
 */
@Composable
fun FieldCard(
    label: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
    compact: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (compact) {
        CompactFieldCard(label, modifier, trailing, content)
        return
    }
    Column(
        modifier
            .fillMaxWidth()
            .keepAboveKeyboard()
            .clip(IronShapes.ironCard)
            .background(IronTheme.colors.ironCard)
            .padding(start = CARD_SIDE, end = CARD_SIDE, top = CARD_TOP, bottom = CARD_SIDE),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                // A trailing control is a 48 dp target; it supplies the row's height and spacing itself.
                .padding(
                    start = LABEL_INSET,
                    end = if (trailing == null) LABEL_INSET else 0.dp,
                    top = if (trailing == null) LABEL_INSET else 0.dp,
                    bottom = if (trailing == null) LABEL_BELOW else LABEL_INSET,
                ),
        ) {
            Text(
                text = label.uppercase(currentLocale()),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f).clearAndSetSemantics {},
            )
            trailing?.invoke()
        }
        content()
    }
}

@Composable
private fun CompactFieldCard(
    label: String,
    modifier: Modifier,
    trailing: (@Composable () -> Unit)?,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(COMPACT_GAP),
        modifier = modifier
            .fillMaxWidth()
            .keepAboveKeyboard()
            .clip(RoundedCornerShape(COMPACT_CORNER))
            .background(IronTheme.colors.ironCard)
            .padding(COMPACT_PADDING),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = COMPACT_INSET)) {
            Text(
                text = label.uppercase(currentLocale()),
                style = CompactFieldLabelStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f).clearAndSetSemantics {},
            )
            trailing?.invoke()
        }
        content()
    }
}

/**
 * The filled box a field's number sits in: the screen's background colour inside the card, 12 dp corners ([shape]
 * 10 dp in a compact card).
 */
@Composable
fun FieldValueBox(
    height: Dp,
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.medium,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .heightIn(min = height)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 4.dp, vertical = VALUE_BOX_PADDING),
        contentAlignment = Alignment.Center,
        content = content,
    )
}

/**
 * The height of a value box for numbers in [style]: one line plus its padding, about 1.4 × the font size as in the
 * design, and never under the 56 dp stepper button. It grows with the font scale.
 */
@Composable
fun valueBoxHeight(style: TextStyle, minimum: Dp = IronTheme.spacing.stepperButtonHeight): Dp {
    val line = with(LocalDensity.current) { style.lineHeight.toDp() }
    return maxOf(minimum, line + VALUE_BOX_PADDING * 2)
}

private val CARD_SIDE = 12.dp
private val CARD_TOP = 8.dp
private val LABEL_INSET = 6.dp
private val LABEL_BELOW = 8.dp
private val VALUE_BOX_PADDING = 5.dp
private val COMPACT_CORNER = 20.dp
private val COMPACT_PADDING = 8.dp
private val COMPACT_GAP = 6.dp
private val COMPACT_INSET = 4.dp
