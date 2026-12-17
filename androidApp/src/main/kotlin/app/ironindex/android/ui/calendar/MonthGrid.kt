package app.ironindex.android.ui.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.ironindex.android.R
import app.ironindex.android.ui.format.currentLocale
import app.ironindex.android.ui.format.formatLongDate
import app.ironindex.android.ui.format.formatSkeleton
import app.ironindex.android.ui.format.listText
import app.ironindex.android.ui.format.wholeNumber
import app.ironindex.android.ui.theme.IronTheme
import app.ironindex.android.ui.theme.withWeight
import app.ironindex.core.data.CategoryInfo
import app.ironindex.core.domain.colour.DisplayColour
import app.ironindex.core.domain.history.CalendarDay
import app.ironindex.core.prefs.PrefKeys
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.number
import kotlinx.datetime.plus
import kotlinx.datetime.toJavaDayOfWeek

/** The month list's span: far enough either way to feel endless (Detail §7). */
private const val FIRST_YEAR = 1970
private const val LAST_YEAR = 2100
private const val MONTHS_PER_YEAR = 12
private const val DAYS_PER_WEEK = 7
private const val MAX_DOTS = 6
internal const val MONTH_COUNT = (LAST_YEAR - FIRST_YEAR + 1) * MONTHS_PER_YEAR

/** The month list's item for [date]. */
internal fun monthIndex(date: LocalDate): Int =
    ((date.year - FIRST_YEAR) * MONTHS_PER_YEAR + date.month.number - 1).coerceIn(0, MONTH_COUNT - 1)

private fun firstOfMonth(index: Int): LocalDate =
    LocalDate(FIRST_YEAR + index / MONTHS_PER_YEAR, index % MONTHS_PER_YEAR + 1, 1)

/** What a day cell needs besides its date. */
internal class MonthGridStyle(
    val today: LocalDate,
    val selected: LocalDate,
    val firstDayOfWeek: DayOfWeek,
    val categoryDots: Boolean,
    /** Categories in the chosen order, so dots line up the same way every day. */
    val categories: List<CategoryInfo>,
)

/** The seven weekday initials, starting on [firstDayOfWeek] (Detail §7.1). Decorative: each day says its weekday. */
@Composable
internal fun WeekdayHeader(firstDayOfWeek: DayOfWeek) {
    val locale = currentLocale()
    Column {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp).clearAndSetSemantics { }) {
            weekDays(firstDayOfWeek).forEach { day ->
                Text(
                    day.toJavaDayOfWeek().getDisplayName(TextStyle.NARROW_STANDALONE, locale),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).padding(vertical = 8.dp),
                )
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

/** Endless months, one under the other (Detail §7.1), with [belowToday] 16 dp under today's month. */
@Composable
internal fun MonthGrid(
    state: LazyListState,
    days: Map<LocalDate, CalendarDay>,
    style: MonthGridStyle,
    onDayClick: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(bottom = 16.dp),
    belowToday: (@Composable () -> Unit)? = null,
) {
    val todayIndex = monthIndex(style.today)
    LazyColumn(state = state, contentPadding = contentPadding, modifier = modifier) {
        items(MONTH_COUNT, key = { it }) { index ->
            Column {
                Month(firstOfMonth(index), days, style, onDayClick)
                // Part of today's month, so the months keep their indexes.
                if (belowToday != null && index == todayIndex) {
                    Box(Modifier.padding(start = 12.dp, end = 12.dp, top = 16.dp)) { belowToday() }
                }
            }
        }
    }
}

@Composable
private fun Month(
    first: LocalDate,
    days: Map<LocalDate, CalendarDay>,
    style: MonthGridStyle,
    onDayClick: (LocalDate) -> Unit,
) {
    val locale = currentLocale()
    val lead = (first.dayOfWeek.isoDayNumber - style.firstDayOfWeek.isoDayNumber + DAYS_PER_WEEK) % DAYS_PER_WEEK
    val length = first.plus(DatePeriod(months = 1)).minus(DatePeriod(days = 1)).day
    val cells: List<LocalDate?> = List(lead) { null } + (1..length).map { LocalDate(first.year, first.month, it) }
    Column(Modifier.padding(horizontal = 8.dp)) {
        Text(
            formatSkeleton(first, "MMMMy", locale).uppercase(locale),
            style = MaterialTheme.typography.titleSmall.withWeight(FontWeight.ExtraBold),
            modifier = Modifier.padding(start = 8.dp, top = 20.dp, bottom = 8.dp).semantics { heading() },
        )
        cells.chunked(DAYS_PER_WEEK).forEach { week ->
            Row(Modifier.fillMaxWidth()) {
                week.forEach { date ->
                    if (date == null) {
                        Spacer(Modifier.weight(1f))
                    } else {
                        DayCell(date, days[date], style, onDayClick, Modifier.weight(1f))
                    }
                }
                repeat(DAYS_PER_WEEK - week.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun DayCell(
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
    val ring = !style.categoryDots && trained.isNotEmpty() && !isSelected
    val description = dayDescription(date, day, trained, isToday)
    val numberColour = when {
        isSelected -> iron.onVolt
        isToday -> iron.calToday
        else -> MaterialTheme.colorScheme.onSurface
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .heightIn(min = 56.dp)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClickLabel = stringResource(R.string.calendar_open_day)) { onClick(date) }
            .semantics(mergeDescendants = true) {
                contentDescription = description
                selected = isSelected
                role = Role.Button
            }
            .padding(vertical = 4.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(38.dp)
                .then(
                    when {
                        isSelected -> Modifier
                            .background(iron.calSelectedFill, CircleShape)
                            .border(1.dp, iron.calSelectedEdge, CircleShape)
                        ring -> Modifier.border(1.5.dp, iron.calWorkoutRing, CircleShape)
                        else -> Modifier
                    },
                ),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    wholeNumber(date.day),
                    style = MaterialTheme.typography.bodyLarge.withWeight(
                        if (isToday) FontWeight.ExtraBold else FontWeight.Normal,
                    ),
                    color = numberColour,
                )
                // Today is bold with a bar under it, not only a colour (tokens.md cal.today).
                if (isToday) Box(Modifier.width(18.dp).height(2.dp).background(numberColour))
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.height(8.dp).padding(top = 3.dp),
        ) {
            if (style.categoryDots) {
                trained.take(MAX_DOTS).forEach { Dot(it.colour) }
            }
        }
    }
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

/** The week's first day: the stored choice (ISO day number), or the locale's when there is none (Detail §14.1). */
@Composable
internal fun firstDayOfWeek(stored: Int?): DayOfWeek {
    val localeFirstDay = WeekFields.of(currentLocale()).firstDayOfWeek.value
    return DayOfWeek(stored ?: PrefKeys.firstDayOfWeekFor(localeFirstDay))
}

internal fun weekDays(first: DayOfWeek): List<DayOfWeek> =
    (0 until DAYS_PER_WEEK).map { DayOfWeek((first.isoDayNumber - 1 + it) % DAYS_PER_WEEK + 1) }
