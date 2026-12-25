package app.liftmatrix.android.ui.calendar

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.liftmatrix.android.ui.format.currentLocale
import app.liftmatrix.android.ui.format.formatSkeleton
import app.liftmatrix.android.ui.theme.MonthTitleStyle
import app.liftmatrix.android.ui.theme.WeekdayStyle
import app.liftmatrix.core.data.CategoryInfo
import app.liftmatrix.core.domain.history.CalendarDay
import app.liftmatrix.core.prefs.PrefKeys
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
internal const val MONTH_COUNT = (LAST_YEAR - FIRST_YEAR + 1) * MONTHS_PER_YEAR

// The grid's measures (Calendar design). At 360 dp the 12 dp insets leave seven 48 dp columns.
private val GRID_INSET = 12.dp
private val WEEK_GAP = 2.dp

/** The month list's item for [date]. */
internal fun monthIndex(date: LocalDate): Int =
    ((date.year - FIRST_YEAR) * MONTHS_PER_YEAR + date.month.number - 1).coerceIn(0, MONTH_COUNT - 1)

private fun firstOfMonth(index: Int): LocalDate =
    LocalDate(FIRST_YEAR + index / MONTHS_PER_YEAR, index % MONTHS_PER_YEAR + 1, 1)

/** What a day cell needs besides its date. */
internal data class MonthGridStyle(
    val today: LocalDate,
    val selected: LocalDate,
    val firstDayOfWeek: DayOfWeek,
    /** What TalkBack says a tap does: *Select* while browsing, *Open* where a tap opens something. */
    @StringRes val clickLabel: Int,
    /** Categories in the chosen order, so dots line up the same way every day. */
    val categories: List<CategoryInfo>,
    /**
     * Raised to scroll the selected day into view, such as when the workout panel appears under it. A day cell acts
     * on a change it sees, never on the value it starts with, so scrolling a month in never yanks the list.
     */
    val revealRequest: Int = 0,
)

/** The seven weekday initials, starting on [firstDayOfWeek] (Detail §7.1). Decorative: each day says its weekday. */
@Composable
internal fun WeekdayHeader(firstDayOfWeek: DayOfWeek) {
    val locale = currentLocale()
    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = GRID_INSET, end = GRID_INSET, bottom = 6.dp)
                .clearAndSetSemantics { },
        ) {
            weekDays(firstDayOfWeek).forEach { day ->
                Text(
                    day.toJavaDayOfWeek().getDisplayName(TextStyle.NARROW_STANDALONE, locale),
                    style = WeekdayStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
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
                    Box(Modifier.padding(start = GRID_INSET, end = GRID_INSET, top = 16.dp)) { belowToday() }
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
    Column(Modifier.padding(horizontal = GRID_INSET), verticalArrangement = Arrangement.spacedBy(WEEK_GAP)) {
        Text(
            formatSkeleton(first, "MMMMy", locale).uppercase(locale),
            style = MonthTitleStyle,
            modifier = Modifier
                .padding(start = 6.dp, end = 6.dp, top = 12.dp, bottom = 6.dp - WEEK_GAP)
                .semantics { heading() },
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

/** The week's first day: the stored choice (ISO day number), or the locale's when there is none (Detail §14.1). */
@Composable
internal fun firstDayOfWeek(stored: Int?): DayOfWeek {
    val localeFirstDay = WeekFields.of(currentLocale()).firstDayOfWeek.value
    return DayOfWeek(stored ?: PrefKeys.firstDayOfWeekFor(localeFirstDay))
}

internal fun weekDays(first: DayOfWeek): List<DayOfWeek> =
    (0 until DAYS_PER_WEEK).map { DayOfWeek((first.isoDayNumber - 1 + it) % DAYS_PER_WEEK + 1) }
