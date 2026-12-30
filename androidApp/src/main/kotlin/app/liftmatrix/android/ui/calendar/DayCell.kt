package app.liftmatrix.android.ui.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.liftmatrix.android.R
import app.liftmatrix.android.ui.format.currentLocale
import app.liftmatrix.android.ui.format.formatLongDate
import app.liftmatrix.android.ui.format.listText
import app.liftmatrix.android.ui.format.wholeNumber
import app.liftmatrix.android.ui.theme.CalendarDayStyle
import app.liftmatrix.android.ui.theme.IronTheme
import app.liftmatrix.android.ui.theme.withWeight
import app.liftmatrix.core.data.CategoryInfo
import app.liftmatrix.core.domain.colour.DisplayColour
import app.liftmatrix.core.domain.history.CalendarDay
import kotlinx.datetime.LocalDate

private const val MAX_DOTS = 6
private val CELL_MIN_HEIGHT = 52.dp
private val DAY_CIRCLE = 34.dp
private val UNDERLINE = 2.dp
private val UNDERLINE_GAP = 3.dp

/** A day in the month grid: its number in a 34 dp circle, then its category dots. */
@Composable
internal fun DayCell(
    date: LocalDate,
    day: CalendarDay?,
    style: MonthGridStyle,
    onClick: (LocalDate) -> Unit,
    modifier: Modifier,
) {
    val iron = IronTheme.colors
    val isToday = date == style.today
    val isSelected = date == style.selected
    val trained = style.categories.filter { day?.categoryIds?.contains(it.id) == true }
    val description = dayDescription(date, day, trained, isToday)
    val reveal = remember { BringIntoViewRequester() }
    // Only a change counts: a cell that comes into composition, as a month scrolls in, starts out handled.
    var handled by remember { mutableIntStateOf(style.revealRequest) }
    LaunchedEffect(style.revealRequest, isSelected) {
        if (isSelected && style.revealRequest != handled) {
            withFrameNanos { } // Let the panel's layout land first, so the list measures its new height.
            reveal.bringIntoView()
        }
        handled = style.revealRequest
    }
    val numberColour = when {
        isSelected -> iron.onVolt
        isToday -> iron.calToday
        else -> MaterialTheme.colorScheme.onSurface
    }

    // The comp's cell: at least 52 dp, a 34 dp circle, 3 dp, then the dots, centred (Calendar design).
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .bringIntoViewRequester(reveal)
            .heightIn(min = CELL_MIN_HEIGHT)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClickLabel = stringResource(style.clickLabel)) { onClick(date) }
            .semantics(mergeDescendants = true) {
                contentDescription = description
                selected = isSelected
                role = Role.Button
            }
            .padding(vertical = 2.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(DAY_CIRCLE)
                .then(
                    if (isSelected) {
                        Modifier
                            .background(iron.calSelectedFill, CircleShape)
                            .border(1.5.dp, iron.calSelectedEdge, CircleShape)
                    } else {
                        Modifier
                    },
                ),
        ) {
            DayNumber(date, isToday, numberColour)
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.height(8.dp).padding(top = 3.dp),
        ) {
            trained.take(MAX_DOTS).forEach { Dot(it.colour) }
        }
    }
}

/**
 * The day's number. Today's is 800 and underlined, 2 dp thick and 3 dp below the baseline, so it isn't marked by
 * colour alone (tokens.md cal.today).
 */
@Composable
private fun DayNumber(date: LocalDate, isToday: Boolean, colour: Color) {
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    Text(
        wholeNumber(date.day),
        style = if (isToday) CalendarDayStyle.withWeight(FontWeight.ExtraBold) else CalendarDayStyle,
        color = colour,
        onTextLayout = { layout = it },
        modifier = if (isToday) {
            Modifier.drawBehind {
                val text = layout ?: return@drawBehind
                val top = text.firstBaseline + UNDERLINE_GAP.toPx()
                drawRect(colour, Offset(0f, top), Size(size.width, UNDERLINE.toPx()))
            }
        } else {
            Modifier
        },
    )
}

@Composable
private fun Dot(storedColour: Int) {
    val colour = Color(DisplayColour.forTheme(storedColour, IronTheme.colors.isDark))
    Box(Modifier.size(5.dp).background(colour, CircleShape))
}

/** "Thursday, November 19, Back, Biceps, today": the date, every category trained, and what else the day has. */
@Composable
private fun dayDescription(date: LocalDate, day: CalendarDay?, trained: List<CategoryInfo>, isToday: Boolean): String {
    val parts = buildList {
        add(formatLongDate(date, includeYear = true, currentLocale()))
        trained.forEach { add(it.displayName) }
        if (day?.hasComment == true) add(stringResource(R.string.calendar_day_workout_comment))
        if (day?.hasTime == true) add(stringResource(R.string.calendar_day_workout_time))
        if (isToday) add(stringResource(R.string.calendar_day_today))
    }
    return listText(parts)
}
