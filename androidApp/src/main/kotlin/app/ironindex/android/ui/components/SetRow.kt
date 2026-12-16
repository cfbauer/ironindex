package app.ironindex.android.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.ironindex.android.R
import app.ironindex.android.ui.format.listText
import app.ironindex.android.ui.format.valueWithUnit
import app.ironindex.android.ui.format.wholeNumber
import app.ironindex.android.ui.theme.IronTheme

/** One value in a set row, already formatted for the locale: "100" + "kg", "5" + "reps", "1:05:09" + null. */
data class SetValue(val number: String, val unit: String?)

/** The optional completion checkbox (shown when `mark_sets_complete` is on, Detail §4.2). */
data class SetCompletion(val complete: Boolean, val onCompleteChange: (Boolean) -> Unit)

/**
 * One logged or planned set: number, values, PR trophy plus "PR" label, comment button, optional complete checkbox
 * (Detail §4.2, tokens.md). Colour is never the only signal (FR-099): a PR shows the trophy and "PR", a planned set
 * shows "PLANNED" and a dashed edge, and the whole row reads as one sentence to TalkBack.
 *
 * [compact] is the Home summary row (34 dp, visual only, no controls); otherwise it is the 52 dp logging row whose
 * whole surface selects the set for editing.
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
    val numberColour = if (isPlanned) iron.plannedLabel else if (isPersonalRecord) iron.prText else scheme.onSurface
    val description = rowDescription(number, values, isPersonalRecord, isPlanned, completion?.complete == true)
    val plannedOutline = iron.plannedOutline

    Row(
        verticalAlignment = Alignment.CenterVertically,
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
            .then(
                if (isPlanned) {
                    Modifier.drawBehind {
                        val stroke = 1.5.dp.toPx()
                        drawRoundRect(
                            color = plannedOutline,
                            cornerRadius = CornerRadius(12.dp.toPx()),
                            style = Stroke(
                                width = stroke,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())),
                            ),
                        )
                    }
                } else {
                    Modifier
                },
            )
            .then(if (onClick != null && !compact) Modifier.clickable(onClick = onClick) else Modifier)
            .semantics(mergeDescendants = true) { contentDescription = description }
            // The logging row starts 12 dp in and ends on its 48 dp comment button (logging design).
            .then(
                if (compact) {
                    Modifier.padding(horizontal = IronTheme.spacing.setRowInset)
                } else {
                    Modifier.padding(start = LOGGING_ROW_START)
                },
            ),
    ) {
        Text(
            text = wholeNumber(number),
            style = if (compact) IronTheme.numerals.setRow else IronTheme.numerals.setNumber,
            color = if (isPersonalRecord) iron.prText else iron.uvText,
            modifier = if (compact) {
                Modifier.width(32.dp)
            } else {
                Modifier.widthIn(min = NUMBER_MIN_WIDTH).padding(end = VALUE_GAP)
            },
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(if (compact) 12.dp else VALUE_GAP),
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.weight(1f),
        ) {
            values.forEach { value ->
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = value.number,
                        style = if (compact) IronTheme.numerals.setRowHome else IronTheme.numerals.setRow,
                        color = numberColour,
                    )
                    if (value.unit != null) {
                        Text(
                            text = " ${value.unit}",
                            style = IronTheme.numerals.unit,
                            color = if (isPersonalRecord) iron.prText else scheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        if (isPlanned) {
            Text(
                text = stringResource(R.string.set_row_planned),
                style = MaterialTheme.typography.labelSmall,
                color = iron.plannedLabel,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
        if (isPersonalRecord) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp)) {
                Icon(
                    painter = painterResource(R.drawable.ic_emoji_events),
                    contentDescription = null,
                    tint = iron.prText,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = stringResource(R.string.set_row_pr),
                    style = MaterialTheme.typography.labelSmall,
                    color = iron.prText,
                )
            }
        }
        if (!compact && onCommentClick != null) {
            IconButton(onClick = onCommentClick, modifier = Modifier.size(IronTheme.spacing.touchTarget)) {
                Icon(
                    painter = painterResource(
                        if (hasComment) R.drawable.ic_chat_bubble_filled else R.drawable.ic_chat_bubble,
                    ),
                    contentDescription = stringResource(
                        if (hasComment) R.string.set_comment_edit else R.string.set_comment_add,
                    ),
                    tint = if (hasComment) iron.commentFilled else iron.commentEmpty,
                    modifier = Modifier.size(20.dp),
                )
            }
        } else if (compact && hasComment) {
            Icon(
                painter = painterResource(R.drawable.ic_chat_bubble_filled),
                contentDescription = null,
                tint = iron.commentFilled,
                modifier = Modifier.size(18.dp),
            )
        }
        if (!compact && completion != null) {
            val label = stringResource(R.string.set_complete)
            Checkbox(
                checked = completion.complete,
                onCheckedChange = completion.onCompleteChange,
                colors = app.ironindex.android.ui.theme.IronComponentColors.checkbox(),
                modifier = Modifier
                    .size(IronTheme.spacing.touchTarget)
                    .semantics { contentDescription = label },
            )
        }
    }
}

// Logging row (logging design): 12 dp start inset, the set number at least 1.2 em wide, 10 dp between values.
private val LOGGING_ROW_START = 12.dp
private val NUMBER_MIN_WIDTH = 16.dp
private val VALUE_GAP = 10.dp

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
