package app.liftmatrix.android.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.liftmatrix.android.R
import app.liftmatrix.android.ui.format.listText
import app.liftmatrix.android.ui.format.valueWithUnit
import app.liftmatrix.android.ui.theme.IronTheme
import app.liftmatrix.android.ui.theme.STEPPER_RESTACK_FONT_SCALE

/** One value in a set row, already formatted for the locale: "100" + "kg", "5" + "reps", "1:05:09" + null. */
data class SetValue(val number: String, val unit: String?)

/** The optional completion checkbox (shown when `mark_sets_complete` is on, Detail §4.2). */
data class SetCompletion(val complete: Boolean, val onCompleteChange: (Boolean) -> Unit)

/**
 * One logged or planned set (Detail §4.2, tokens.md). Colour is never the only signal (FR-099): a PR shows the trophy,
 * a planned set shows "PLANNED" and a dashed edge, and the whole row reads as one sentence to TalkBack, "personal
 * record" and "planned" included.
 *
 * [compact] is the Home summary row (34 dp, visual only, no controls), laid out on the Home design's grid so the
 * numbers line up from row to row. Otherwise it is the 52 dp logging row whose whole surface selects the set for
 * editing: the completion checkbox (when [completion] is given), the set number, the values, then the comment button.
 */
@Composable
fun SetRow(
    number: Int,
    values: List<SetValue>,
    modifier: Modifier = Modifier,
    isPersonalRecord: Boolean = false,
    isPlanned: Boolean = false,
    isSelected: Boolean = false,
    hasComment: Boolean = false,
    onCommentClick: (() -> Unit)? = null,
    completion: SetCompletion? = null,
    onClick: (() -> Unit)? = null,
    compact: Boolean = false,
) {
    val iron = IronTheme.colors
    val scheme = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.medium
    val description = rowDescription(number, values, isPersonalRecord, isPlanned, completion?.complete == true)
    val plannedOutline = iron.plannedOutline
    val colours = RowColours(
        number = if (isPersonalRecord) iron.prText else iron.uvText,
        value = if (isPlanned) iron.plannedLabel else if (isPersonalRecord) iron.prText else scheme.onSurface,
        unit = if (isPersonalRecord) iron.prText else scheme.onSurfaceVariant,
    )
    val marks = RowMarks(isPersonalRecord = isPersonalRecord, isPlanned = isPlanned, hasComment = hasComment)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (compact) Arrangement.spacedBy(HOME_COLUMN_GAP) else Arrangement.Start,
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = if (compact) IronTheme.spacing.setRowHome else IronTheme.spacing.setRowLogging)
            .clip(shape)
            .then(
                when {
                    // The set being edited: surfaceContainerHigh under its outline, even on a PR row (tokens.md).
                    isSelected -> Modifier.background(scheme.surfaceContainerHigh)
                    isPersonalRecord -> Modifier.background(iron.prContainer)
                    else -> Modifier
                },
            )
            .then(if (isSelected) Modifier.border(2.dp, iron.rowSelectedOutline, shape) else Modifier)
            .then(if (isPlanned) Modifier.drawBehind { drawPlannedEdge(plannedOutline) } else Modifier)
            .then(if (onClick != null && !compact) Modifier.clickable(onClick = onClick) else Modifier)
            .semantics(mergeDescendants = true) { contentDescription = description }
            .then(
                when {
                    compact -> Modifier.padding(horizontal = HOME_ROW_SIDE)
                    // The checkbox's 48 dp target takes the row's start; without it the row starts 12 dp in.
                    completion != null -> Modifier
                    else -> Modifier.padding(start = LOGGING_ROW_START)
                },
            ),
    ) {
        if (compact) {
            if (LocalDensity.current.fontScale >= STEPPER_RESTACK_FONT_SCALE) {
                HomeWrappingCells(number, values, colours, marks)
            } else {
                HomeGridCells(number, values, colours, marks)
            }
        } else {
            completion?.let {
                TickBox(
                    checked = it.complete,
                    onCheckedChange = it.onCompleteChange,
                    description = stringResource(R.string.set_complete),
                )
            }
            LoggingCells(number, values, colours, marks)
            if (onCommentClick != null) CommentButton(hasComment, onCommentClick)
        }
    }
}

@Composable
private fun CommentButton(hasComment: Boolean, onClick: () -> Unit) {
    val iron = IronTheme.colors
    IconButton(onClick = onClick, modifier = Modifier.size(IronTheme.spacing.touchTarget)) {
        Icon(
            painter = painterResource(if (hasComment) R.drawable.ic_chat_bubble_filled else R.drawable.ic_chat_bubble),
            contentDescription = stringResource(
                if (hasComment) R.string.set_comment_edit else R.string.set_comment_add,
            ),
            tint = if (hasComment) iron.commentFilled else iron.commentEmpty,
            modifier = Modifier.size(20.dp),
        )
    }
}

/**
 * The planned row's 1.5 dp dashed edge, inset by half its width: drawn on the row's edge, half of it was clipped and
 * the rest blended to under 3 : 1 (tokens.md planned.outline).
 */
private fun DrawScope.drawPlannedEdge(colour: Color) {
    val stroke = PLANNED_EDGE.toPx()
    val inset = stroke / 2
    drawRoundRect(
        color = colour,
        topLeft = Offset(inset, inset),
        size = Size(size.width - stroke, size.height - stroke),
        cornerRadius = CornerRadius(ROW_CORNER.toPx() - inset),
        style = Stroke(
            width = stroke,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(PLANNED_DASH.toPx(), PLANNED_GAP.toPx())),
        ),
    )
}

// Logging row (logging design): 12 dp start inset.
private val LOGGING_ROW_START = 12.dp

// Home row (Home design): 10 dp sides, 4 dp between columns (the columns are in SetRowCells.kt).
private val HOME_ROW_SIDE = 10.dp
private val HOME_COLUMN_GAP = 4.dp

private val ROW_CORNER = 12.dp
private val PLANNED_EDGE = 1.5.dp
private val PLANNED_DASH = 6.dp
private val PLANNED_GAP = 4.dp

@Composable
private fun rowDescription(
    number: Int,
    values: List<SetValue>,
    isPersonalRecord: Boolean,
    isPlanned: Boolean,
    isComplete: Boolean,
): String {
    val parts = buildList {
        add(stringResource(R.string.set_row_number, number))
        values.forEach { add(valueWithUnit(it.number, it.unit)) }
        if (isPersonalRecord) add(stringResource(R.string.set_row_pr_description))
        if (isPlanned) add(stringResource(R.string.set_row_planned_description))
        if (isComplete) add(stringResource(R.string.set_row_complete_description))
    }
    return listText(parts)
}
