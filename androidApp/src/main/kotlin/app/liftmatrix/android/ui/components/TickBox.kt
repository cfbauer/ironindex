package app.liftmatrix.android.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import app.liftmatrix.android.ui.theme.IronTheme

/**
 * The set row's completion checkbox (tokens.md tick.*, "Set list with Mark sets complete" design): a 22 dp box with
 * 6 dp corners in a 48 dp target. Ticked, it is `tick.fill` with a 1.5 dp `tick.outline` edge (dark in light, so the
 * box reaches 3 : 1 on the background) and a heavy 16 dp check; unticked, a 2 dp `tick.unticked` edge. TalkBack reads
 * it as a checkbox named [description].
 */
@Composable
fun TickBox(checked: Boolean, onCheckedChange: (Boolean) -> Unit, description: String, modifier: Modifier = Modifier) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(IronTheme.spacing.touchTarget)
            .toggleable(
                value = checked,
                interactionSource = null,
                indication = ripple(bounded = false, radius = RIPPLE_RADIUS),
                role = Role.Checkbox,
                onValueChange = onCheckedChange,
            )
            .semantics { contentDescription = description },
    ) {
        TickMark(if (checked) ToggleableState.On else ToggleableState.Off)
    }
}

/**
 * [TickBox]'s 22 dp box alone, with no target or semantics of its own, for a row that toggles as a whole (the set
 * selection dialog). [ToggleableState.Indeterminate], for a heading with some of its sets ticked, draws a dash in the
 * ticked box.
 */
@Composable
fun TickMark(state: ToggleableState, modifier: Modifier = Modifier) {
    val iron = IronTheme.colors
    val shape = RoundedCornerShape(BOX_CORNER)
    val check = iron.tickCheck
    val ticked = state != ToggleableState.Off
    val markPath = remember(state) {
        PathParser().parsePathString(if (state == ToggleableState.Indeterminate) DASH_PATH else CHECK_PATH).toPath()
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(BOX_SIZE)
            .clip(shape)
            .then(
                if (ticked) {
                    Modifier.background(iron.tickFill).border(TICKED_EDGE, iron.tickOutline, shape)
                } else {
                    Modifier.border(UNTICKED_EDGE, iron.tickUnticked, shape)
                },
            ),
    ) {
        if (ticked) {
            Canvas(Modifier.size(CHECK_SIZE)) {
                scale(scale = size.width / CHECK_GRID, pivot = Offset.Zero) {
                    drawPath(
                        path = markPath,
                        color = check,
                        style = Stroke(width = CHECK_STROKE, cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                }
            }
        }
    }
}

private val BOX_SIZE = 22.dp
private val BOX_CORNER = 6.dp
private val TICKED_EDGE = 1.5.dp
private val UNTICKED_EDGE = 2.dp
private val CHECK_SIZE = 16.dp
private val RIPPLE_RADIUS = 20.dp
// The design's check mark: an SVG path on a 24-unit grid, drawn with a 3.5-unit round stroke.
private const val CHECK_PATH = "M5 12l5 5 9-10"
private const val DASH_PATH = "M6 12h12"
private const val CHECK_GRID = 24f
private const val CHECK_STROKE = 3.5f
