package app.liftmatrix.android.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import app.liftmatrix.android.R
import app.liftmatrix.android.ui.format.wholeNumber
import app.liftmatrix.android.ui.theme.IronTheme

// The cells of a set row (SetRow.kt): the logging row's, and Home's grid and wrapping rows.

internal data class RowColours(val number: Color, val value: Color, val unit: Color)

internal data class RowMarks(val isPersonalRecord: Boolean, val isPlanned: Boolean, val hasComment: Boolean)

/**
 * The logging row: the set number, then the values, "PLANNED" and the trophy on one line, 10 dp apart (wrapping at
 * large text), as the Logging and History designs draw them.
 */
@Composable
internal fun RowScope.LoggingCells(number: Int, values: List<SetValue>, colours: RowColours, marks: RowMarks) {
    Text(
        text = wholeNumber(number),
        style = IronTheme.numerals.setNumber,
        color = colours.number,
        modifier = Modifier.widthIn(min = NUMBER_MIN_WIDTH).padding(end = VALUE_GAP),
    )
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(VALUE_GAP),
        verticalArrangement = Arrangement.Center,
        itemVerticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.weight(1f),
    ) {
        values.forEach { SetValueText(it, IronTheme.numerals.setRow, colours) }
        if (marks.isPlanned) PlannedLabel()
        if (marks.isPersonalRecord) Trophy()
    }
}

/**
 * Home's grid (Home design): the set number in 22 dp, the weight right-aligned in the flexible column, the reps
 * right-aligned in 78 dp, and 52 dp for the comment and trophy. Rows of one card share a type, so the last value always
 * takes the 78 dp column and the numbers line up. Columns grow rather than clip a long value.
 */
@Composable
internal fun RowScope.HomeGridCells(number: Int, values: List<SetValue>, colours: RowColours, marks: RowMarks) {
    Text(
        text = wholeNumber(number),
        style = IronTheme.numerals.setNumber,
        color = colours.number,
        modifier = Modifier.widthIn(min = HOME_NUMBER_COLUMN),
    )
    Row(
        horizontalArrangement = Arrangement.spacedBy(HOME_VALUE_GAP, Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.weight(1f),
    ) {
        values.dropLast(1).forEach { SetValueText(it, IronTheme.numerals.setRowHome, colours) }
    }
    Box(contentAlignment = Alignment.CenterEnd, modifier = Modifier.widthIn(min = HOME_LAST_VALUE_COLUMN)) {
        values.lastOrNull()?.let { SetValueText(it, IronTheme.numerals.setRowHome, colours) }
    }
    HomeMarks(marks, Modifier.widthIn(min = HOME_MARKS_COLUMN))
}

/** Home's row at 150 % text and above: the values wrap instead of holding columns, so nothing clips (FR-097). */
@Composable
internal fun RowScope.HomeWrappingCells(number: Int, values: List<SetValue>, colours: RowColours, marks: RowMarks) {
    Text(
        text = wholeNumber(number),
        style = IronTheme.numerals.setNumber,
        color = colours.number,
        modifier = Modifier.widthIn(min = HOME_NUMBER_COLUMN),
    )
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(HOME_VALUE_GAP),
        verticalArrangement = Arrangement.Center,
        itemVerticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.weight(1f),
    ) {
        values.forEach { SetValueText(it, IronTheme.numerals.setRowHome, colours) }
    }
    HomeMarks(marks)
}

/** The end of a Home row: "PLANNED", the comment bubble in violet (comment.filled, PR rows too), then the trophy. */
@Composable
private fun HomeMarks(marks: RowMarks, modifier: Modifier = Modifier) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(HOME_MARK_GAP, Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier,
    ) {
        if (marks.isPlanned) PlannedLabel()
        if (marks.hasComment) {
            Icon(
                painter = painterResource(R.drawable.ic_chat_bubble_filled),
                contentDescription = null,
                tint = IronTheme.colors.commentFilled,
                modifier = Modifier.size(HOME_COMMENT_SIZE),
            )
        }
        if (marks.isPersonalRecord) Trophy()
    }
}

@Composable
private fun SetValueText(value: SetValue, style: TextStyle, colours: RowColours) {
    Row(verticalAlignment = Alignment.Bottom) {
        Text(text = value.number, style = style, color = colours.value)
        if (value.unit != null) {
            Text(text = " ${value.unit}", style = IronTheme.numerals.unit, color = colours.unit)
        }
    }
}

@Composable
private fun PlannedLabel() {
    Text(
        text = stringResource(R.string.set_row_planned),
        style = MaterialTheme.typography.labelSmall,
        color = IronTheme.colors.plannedLabel,
    )
}

/** The PR mark: the trophy alone, with "personal record" in the row's description (spec.md Session 2026-12-16). */
@Composable
private fun Trophy(modifier: Modifier = Modifier) {
    Icon(
        painter = painterResource(R.drawable.ic_emoji_events),
        contentDescription = null,
        tint = IronTheme.colors.prText,
        modifier = modifier.size(TROPHY_SIZE),
    )
}

// Logging row (logging design): the set number at least 1.2 em wide, 10 dp between values.
private val NUMBER_MIN_WIDTH = 16.dp
private val VALUE_GAP = 10.dp

// Home row (Home design): 22 dp | flexible | 78 dp | 52 dp, 12 dp between values, 6 dp between marks.
private val HOME_NUMBER_COLUMN = 22.dp
private val HOME_LAST_VALUE_COLUMN = 78.dp
private val HOME_MARKS_COLUMN = 52.dp
private val HOME_VALUE_GAP = 12.dp
private val HOME_MARK_GAP = 6.dp
private val HOME_COMMENT_SIZE = 16.dp
private val TROPHY_SIZE = 18.dp
