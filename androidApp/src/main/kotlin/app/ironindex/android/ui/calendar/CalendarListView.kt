package app.ironindex.android.ui.calendar

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ironindex.android.R
import app.ironindex.android.ui.exercises.CategoryDot
import app.ironindex.android.ui.format.dotText
import app.ironindex.android.ui.format.longDate
import app.ironindex.android.ui.format.setValues
import app.ironindex.android.ui.format.valueWithUnit
import app.ironindex.android.ui.format.weightIn
import app.ironindex.android.ui.format.wholeNumber
import app.ironindex.android.ui.format.workoutTimeText
import app.ironindex.android.ui.theme.IronTheme
import app.ironindex.core.model.ExerciseType
import app.ironindex.core.model.LoggedSet
import app.ironindex.core.platform.NumberFormatter
import kotlinx.datetime.LocalDate
import app.ironindex.android.ui.theme.CardTitleStyle
import app.ironindex.android.ui.theme.CompactLabelStyle
import app.ironindex.android.ui.theme.SummaryLabelStyle

/**
 * The calendar's list view (Detail §7): every date the calendar would mark, newest first, each with its time, workout
 * comment and exercises. The overflow's Category dots, Category names and Show sets switches apply at once.
 */
@Composable
fun CalendarListView(
    viewModel: CalendarViewModel,
    data: CalendarData,
    settings: CalendarSettings,
    onOpenDay: (LocalDate) -> Unit,
) {
    val dates = remember(data.eventDates) { data.eventDates.asReversed() }
    if (data.loaded && dates.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
            Text(
                stringResource(
                    if (data.hasHistory) R.string.calendar_list_no_matches else R.string.calendar_empty_title,
                ),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        return
    }
    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        items(dates, key = { it.toString() }) { date ->
            DayCard(viewModel, date, settings, onClick = { onOpenDay(date) })
        }
    }
}

@Composable
private fun DayCard(viewModel: CalendarViewModel, date: LocalDate, settings: CalendarSettings, onClick: () -> Unit) {
    val day by remember(date) { viewModel.days.observe(date) }.collectAsStateWithLifecycle(initialValue = null)
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Surface(
        color = IronTheme.colors.ironCard,
        shape = IronTheme.shapes.ironCard,
        modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp).clickable(onClick = onClick),
    ) {
        // List view design: the date and time range on one baseline, then 8 dp to the exercises, 6 dp apart.
        Column(
            Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 2.dp)) {
                Text(
                    longDate(date, includeYear = date.year != viewModel.today.year),
                    style = CardTitleStyle,
                    modifier = Modifier.weight(1f).alignByBaseline().semantics { heading() },
                )
                workoutTimeText(day?.time, includeDuration = false)?.let {
                    Text(it, style = SummaryLabelStyle, color = muted, modifier = Modifier.alignByBaseline())
                }
            }
            day?.comment?.let { comment ->
                Row(verticalAlignment = Alignment.Top) {
                    Icon(
                        painterResource(R.drawable.ic_chat_bubble),
                        contentDescription = null,
                        tint = muted,
                        modifier = Modifier.padding(top = 2.dp).size(16.dp),
                    )
                    Spacer(Modifier.size(8.dp))
                    Text(comment, style = MaterialTheme.typography.bodyMedium, color = muted)
                }
            }
            day?.exercises.orEmpty().filter { it.countedSets.isNotEmpty() }.forEach { exercise ->
                ExerciseLine(exercise, settings, viewModel.numbers)
            }
        }
    }
}

/** An exercise: an 8 dp dot, 8 dp, its name; its sets on the line below, under the name (List view design). */
@Composable
private fun ExerciseLine(exercise: DayExercise, settings: CalendarSettings, numbers: NumberFormatter) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(verticalAlignment = Alignment.Top) {
        if (settings.listCategoryDots && exercise.category != null) {
            Box(Modifier.padding(top = 6.dp, end = 8.dp)) { CategoryDot(exercise.category.colour, size = 8) }
        }
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(exercise.name, style = CompactLabelStyle)
                if (settings.listCategoryNames && exercise.category != null) {
                    Text(
                        stringResource(R.string.list_category_suffix, exercise.category.displayName),
                        style = MaterialTheme.typography.bodyMedium,
                        color = muted,
                    )
                }
            }
            if (settings.listSets) {
                Text(
                    dotText(exercise.countedSets.map { compactSet(it, exercise, numbers) }),
                    style = MaterialTheme.typography.bodySmall,
                    color = muted,
                )
            }
        }
    }
}

/** "100×5" for weight and reps (List view design); other types show their values with units. */
@Composable
private fun compactSet(set: LoggedSet, exercise: DayExercise, numbers: NumberFormatter): String =
    if (exercise.type == ExerciseType.WEIGHT_AND_REPS) {
        stringResource(
            R.string.weight_by_reps,
            numbers.format(weightIn(set.values.metricWeight, exercise.weightUnit), 2),
            wholeNumber(set.values.reps),
        )
    } else {
        setValues(set.values, exercise.type, exercise.weightUnit, numbers)
            .map { valueWithUnit(it.number, it.unit) }
            .joinToString(" ")
    }
