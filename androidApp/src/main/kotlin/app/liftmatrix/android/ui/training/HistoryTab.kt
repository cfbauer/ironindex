package app.liftmatrix.android.ui.training

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import app.liftmatrix.android.ui.components.MoreButton
import app.liftmatrix.android.ui.components.IronMenuItem
import app.liftmatrix.android.ui.components.IronDropdownMenu
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.liftmatrix.android.R
import app.liftmatrix.android.ui.components.DialogConfirmButton
import app.liftmatrix.android.ui.components.DialogDismissButton
import app.liftmatrix.android.ui.components.DialogSecondaryButton
import app.liftmatrix.android.ui.components.EmptyState
import app.liftmatrix.android.ui.components.EmptyStateOutlinedButton
import app.liftmatrix.android.ui.components.SetRow
import app.liftmatrix.android.ui.format.clockText
import app.liftmatrix.android.ui.format.currentLocale
import app.liftmatrix.android.ui.format.dotText
import app.liftmatrix.android.ui.format.longDate
import app.liftmatrix.android.ui.format.setValues
import app.liftmatrix.android.ui.format.volumeText
import app.liftmatrix.android.ui.format.weightIn
import app.liftmatrix.android.ui.format.wholeNumber
import app.liftmatrix.android.ui.format.setLabel
import app.liftmatrix.android.ui.format.spokenSet
import app.liftmatrix.android.ui.theme.IronTheme
import app.liftmatrix.android.ui.theme.ListHeadingStyle
import app.liftmatrix.android.ui.theme.NoteStyle
import app.liftmatrix.android.ui.theme.StatUnitStyle
import app.liftmatrix.android.ui.theme.SummaryLabelStyle
import app.liftmatrix.core.domain.logging.DayStatistics
import app.liftmatrix.core.domain.records.EstimatedOneRepMax
import app.liftmatrix.core.domain.units.Speed
import app.liftmatrix.core.domain.units.Units
import app.liftmatrix.core.model.DistanceUnit
import app.liftmatrix.core.model.ExerciseType
import app.liftmatrix.core.model.LoggedSet
import kotlinx.datetime.LocalDate
import app.liftmatrix.android.ui.components.dialogContainerColor

/** What a History dialog is showing. */
private sealed interface HistoryDialog {
    data class Day(val date: LocalDate) : HistoryDialog
    data class Set(val setId: Long) : HistoryDialog
    data class Comment(val setId: Long) : HistoryDialog
}

/**
 * The History tab (Detail §5): every set of the exercise, newest date first, under sticky date headers. Tapping a date
 * shows its statistics; tapping a set shows its detail (volume, or speed and pace; estimated 1RM joins with T093).
 * Edit set(s) goes to that date's Track tab; Copy set(s) adds planned sets on the date being logged.
 */
@Suppress("LongMethod")
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HistoryTab(viewModel: TrainingViewModel, exercise: TrainingExercise, onGoToTrack: () -> Unit) {
    val history by viewModel.history.collectAsStateWithLifecycle()
    val comments by viewModel.historyComments.collectAsStateWithLifecycle()
    var dialog by remember { mutableStateOf<HistoryDialog?>(null) }
    val byDate = remember(history) { history.groupBy { it.date } }
    val today = viewModel.today()

    if (history.isEmpty()) {
        EmptyHistory(exercise.name, onGoToTrack)
        return
    }

    LazyColumn(contentPadding = PaddingValues(start = 8.dp, end = 8.dp, bottom = 16.dp)) {
        byDate.forEach { (date, sets) ->
            stickyHeader(key = "date-$date") {
                DateHeader(
                    date = date,
                    today = today,
                    count = sets.count { it.isCounted },
                    onOpen = { dialog = HistoryDialog.Day(date) },
                    onEdit = {
                        viewModel.editOn(date)
                        onGoToTrack()
                    },
                    onCopy = { viewModel.copyToCurrentDate(sets.filter { it.isCounted }) },
                )
            }
            item(key = "sets-$date") {
                Surface(color = IronTheme.colors.ironCard, shape = IronTheme.shapes.largeIncreased) {
                    Column(Modifier.padding(4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        sets.forEachIndexed { index, set ->
                            SetRow(
                                number = index + 1,
                                values = setValues(set.values, exercise.type, exercise.weightUnit, viewModel.numbers),
                                isPersonalRecord = set.isPersonalRecord,
                                isPlanned = set.isPending,
                                hasComment = set.id in comments,
                                onCommentClick = { dialog = HistoryDialog.Comment(set.id) },
                                onClick = { dialog = HistoryDialog.Set(set.id) },
                            )
                        }
                    }
                }
            }
        }
    }

    when (val shown = dialog) {
        is HistoryDialog.Day -> DayStatisticsDialog(
            viewModel = viewModel,
            exercise = exercise,
            date = shown.date,
            sets = byDate[shown.date].orEmpty(),
            onEdit = {
                viewModel.editOn(shown.date)
                dialog = null
                onGoToTrack()
            },
            onCopy = {
                viewModel.copyToCurrentDate(byDate[shown.date].orEmpty().filter { it.isCounted })
                dialog = null
            },
            onDismiss = { dialog = null },
        )
        is HistoryDialog.Set -> history.firstOrNull { it.id == shown.setId }?.let { set ->
            SetDetailDialog(
                viewModel = viewModel,
                exercise = exercise,
                set = set,
                number = byDate[set.date].orEmpty().indexOfFirst { it.id == set.id } + 1,
                onEdit = {
                    viewModel.editOn(set.date, set)
                    dialog = null
                    onGoToTrack()
                },
                onCopy = {
                    viewModel.copyToCurrentDate(listOf(set))
                    dialog = null
                },
                onDismiss = { dialog = null },
            )
        }
        is HistoryDialog.Comment -> history.firstOrNull { it.id == shown.setId }?.let { set ->
            SetCommentDialog(
                setNumber = byDate[set.date].orEmpty().indexOfFirst { it.id == set.id } + 1,
                existing = comments[set.id],
                onSave = { viewModel.saveComment(set.id, it) },
                onDelete = { viewModel.deleteComment(set.id) },
                onDismiss = { dialog = null },
            )
        }
        null -> Unit
    }
}

@Suppress("LongParameterList")
@Composable
private fun DateHeader(
    date: LocalDate,
    today: LocalDate,
    count: Int,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onCopy: () -> Unit,
) {
    val title = longDate(date, includeYear = date.year != today.year)
    val sets = pluralStringResource(R.plurals.sets_count, count, count)
    val description = stringResource(R.string.history_day_description, title, sets)
    var menuOpen by remember { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .padding(top = 8.dp, bottom = 4.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .weight(1f)
                .heightIn(min = IronTheme.spacing.touchTarget)
                .clip(MaterialTheme.shapes.medium)
                .clickable(onClick = onOpen)
                .semantics(mergeDescendants = true) {
                    contentDescription = description
                    heading()
                }
                .padding(horizontal = 12.dp),
        ) {
            Text(title, style = ListHeadingStyle)
            Spacer(Modifier.size(10.dp))
            Text(sets, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Box {
            MoreButton(
                description = stringResource(R.string.history_day_options, title),
                open = menuOpen,
                onClick = { menuOpen = true },
            )
            IronDropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                IronMenuItem(
                    text = stringResource(R.string.history_edit_sets),
                    icon = R.drawable.ic_edit,
                    onClick = {
                        menuOpen = false
                        onEdit()
                    },
                )
                IronMenuItem(
                    text = stringResource(R.string.history_copy_sets),
                    icon = R.drawable.ic_content_copy,
                    onClick = {
                        menuOpen = false
                        onCopy()
                    },
                )
            }
        }
    }
}

/** A statistic tile: value, optional unit, label. */
private data class Stat(val value: String, val unit: String?, val label: String)

@Suppress("LongParameterList")
@Composable
private fun DayStatisticsDialog(
    viewModel: TrainingViewModel,
    exercise: TrainingExercise,
    date: LocalDate,
    sets: List<LoggedSet>,
    onEdit: () -> Unit,
    onCopy: () -> Unit,
    onDismiss: () -> Unit,
) {
    val repsCap by viewModel.oneRepMaxRepsCap.collectAsStateWithLifecycle()
    val statistics = DayStatistics.of(sets, repsCap)
    val type = exercise.type
    val numbers = viewModel.numbers
    val unit = exercise.weightUnit
    val distanceUnit = sets.firstOrNull { it.values.distance > 0 }?.values?.distanceUnit
    val stats = buildList {
        add(Stat(wholeNumber(statistics.sets), null, stringResource(R.string.stat_sets)))
        if (type.hasReps) add(Stat(wholeNumber(statistics.reps), null, stringResource(R.string.stat_reps)))
        if (type.hasWeight && type.hasReps) {
            val volume = volumeText(weightIn(statistics.volumeKg, unit))
            add(Stat(volume, unit.symbol, stringResource(R.string.stat_volume)))
        }
        if (type.hasWeight) statistics.maxWeightKg?.let {
            add(Stat(numbers.format(weightIn(it, unit), 2, 1), unit.symbol, stringResource(R.string.stat_max_weight)))
        }
        // Estimated 1RM is for weight and reps exercises only (Detail §12).
        if (type == ExerciseType.WEIGHT_AND_REPS) statistics.bestEstimatedOneRepMaxKg?.let {
            val best = numbers.format(weightIn(it, unit), 1)
            add(Stat(best, unit.symbol, stringResource(R.string.stat_best_estimated_1rm)))
        }
        if (type.hasReps) {
            statistics.maxReps?.let { add(Stat(wholeNumber(it), null, stringResource(R.string.stat_max_reps))) }
        }
        if (type.hasDistance && distanceUnit != null) {
            val distance = statistics.distanceMetres / distanceUnit.metres
            add(Stat(numbers.format(distance, 2), distanceUnit.symbol, stringResource(R.string.stat_distance)))
        }
        if (type.hasTime) {
            add(Stat(clockText(statistics.durationSeconds, currentLocale()), null, stringResource(R.string.stat_time)))
        }
        if (type.hasDistance && type.hasTime && distanceUnit != null) {
            statistics.bestSpeedMetresPerSecond?.let { addAll(speedStats(it, distanceUnit, viewModel)) }
        }
    }
    val dateText = longDate(date, includeYear = date.year != viewModel.today().year)
    HistoryDialogFrame(
        title = dateText,
        subtitle = stringResource(R.string.history_day_totals, exercise.name),
        stats = stats,
        note = stringResource(R.string.history_copy_note),
        editLabel = stringResource(R.string.history_edit_sets),
        copyLabel = stringResource(R.string.history_copy_sets),
        onEdit = onEdit,
        onCopy = onCopy,
        onDismiss = onDismiss,
    )
}

@Suppress("LongParameterList")
@Composable
private fun SetDetailDialog(
    viewModel: TrainingViewModel,
    exercise: TrainingExercise,
    set: LoggedSet,
    number: Int,
    onEdit: () -> Unit,
    onCopy: () -> Unit,
    onDismiss: () -> Unit,
) {
    val values = set.values
    val type = exercise.type
    val unit = exercise.weightUnit
    val repsCap by viewModel.oneRepMaxRepsCap.collectAsStateWithLifecycle()
    val stats = buildList {
        if (type == ExerciseType.WEIGHT_AND_REPS) {
            val estimate = EstimatedOneRepMax.of(values.metricWeight, values.reps, repsCap)
            if (estimate > 0.0) {
                val shown = viewModel.numbers.format(weightIn(estimate, unit), 1)
                add(Stat(shown, unit.symbol, stringResource(R.string.stat_estimated_1rm)))
            }
        }
        if (type.hasWeight && type.hasReps) {
            val volume = weightIn(values.metricWeight * values.reps, unit)
            add(Stat(volumeText(volume), unit.symbol, stringResource(R.string.stat_volume)))
        }
        if (type.hasDistance && type.hasTime) {
            Speed.metresPerSecond(Units.toMetres(values.distance, values.distanceUnit), values.durationSeconds)?.let {
                addAll(speedStats(it, values.distanceUnit, viewModel))
            }
        }
    }
    // "Set 3 · 100.0 kg × 2" on screen, as designed; TalkBack still says reps.
    val label = setLabel(setValues(values, type, unit, viewModel.numbers, repsUnit = false))
    val dateText = longDate(set.date, includeYear = set.date.year != viewModel.today().year)
    HistoryDialogFrame(
        title = stringResource(R.string.history_set_title, number, label),
        titleDescription = spokenSet(number, setValues(values, type, unit, viewModel.numbers)),
        subtitle = if (set.isPersonalRecord) {
            dotText(listOf(dateText, stringResource(R.string.history_set_record)))
        } else {
            dateText
        },
        stats = stats,
        note = null,
        editLabel = stringResource(R.string.history_edit_set),
        copyLabel = stringResource(R.string.history_copy_set),
        onEdit = onEdit,
        onCopy = onCopy,
        onDismiss = onDismiss,
    )
}

@Composable
private fun speedStats(metresPerSecond: Double, unit: DistanceUnit, viewModel: TrainingViewModel): List<Stat> {
    val speed = Speed.forDisplay(metresPerSecond, unit)
    val imperial = speed.unit == Speed.Unit.MPH
    return listOf(
        Stat(
            viewModel.numbers.format(speed.value, 2),
            stringResource(if (imperial) R.string.unit_mph else R.string.unit_kmh),
            stringResource(R.string.stat_speed),
        ),
        Stat(
            speed.pace,
            stringResource(if (imperial) R.string.unit_min_per_mi else R.string.unit_min_per_km),
            stringResource(R.string.stat_pace),
        ),
    )
}

/**
 * The day-statistics and set-detail dialogs (History design): title and subtitle, statistics in two columns, an
 * optional note, then Close, Edit and Copy in one row that wraps only when the text is very large, 16 dp apart.
 * [titleDescription], when given, is what TalkBack reads for the title.
 */
@Suppress("LongParameterList")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HistoryDialogFrame(
    title: String,
    subtitle: String,
    stats: List<Stat>,
    note: String?,
    editLabel: String,
    copyLabel: String,
    onEdit: () -> Unit,
    onCopy: () -> Unit,
    onDismiss: () -> Unit,
    titleDescription: String? = null,
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    // Wider than the platform default, as designed, so the three actions fit on one row at 360 dp.
    BasicAlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.padding(horizontal = IronTheme.spacing.screenMargin),
    ) {
        Surface(shape = AlertDialogDefaults.shape, color = dialogContainerColor()) {
            Column(
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
            ) {
                Column(Modifier.semantics { heading() }) {
                    Text(
                        title,
                        style = MaterialTheme.typography.titleLarge,
                        modifier = if (titleDescription != null) {
                            Modifier.semantics { contentDescription = titleDescription }
                        } else {
                            Modifier
                        },
                    )
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = muted)
                }
                stats.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { StatTile(it, Modifier.weight(1f)) }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
                if (note != null) Text(note, style = NoteStyle, color = muted)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    DialogDismissButton(
                        onClick = onDismiss,
                        label = stringResource(R.string.action_close),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                    )
                    DialogSecondaryButton(editLabel, onEdit, contentPadding = PaddingValues(horizontal = 14.dp))
                    DialogConfirmButton(copyLabel, onCopy, contentPadding = PaddingValues(horizontal = 16.dp))
                }
            }
        }
    }
}

/** A statistic on surfaceContainerHigh in both themes: the value, its unit, and its label under it (History design). */
@Composable
private fun StatTile(stat: Stat, modifier: Modifier) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = MaterialTheme.shapes.large,
        modifier = modifier,
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp).semantics(mergeDescendants = true) {}) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(stat.value, style = IronTheme.numerals.summary)
                if (stat.unit != null) {
                    Text(" ${stat.unit}", style = StatUnitStyle, color = muted)
                }
            }
            Text(stat.label, style = SummaryLabelStyle, color = muted)
        }
    }
}

@Composable
private fun EmptyHistory(name: String, onGoToTrack: () -> Unit) {
    EmptyState(
        title = stringResource(R.string.history_empty_title),
        message = stringResource(R.string.history_empty_message, name),
        icon = R.drawable.ic_history,
        modifier = Modifier.fillMaxSize().padding(start = 32.dp, end = 32.dp, bottom = 40.dp),
    ) { EmptyStateOutlinedButton(stringResource(R.string.history_go_to_track), onGoToTrack) }
}
