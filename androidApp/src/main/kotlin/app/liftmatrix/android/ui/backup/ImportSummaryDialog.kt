package app.liftmatrix.android.ui.backup

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.liftmatrix.android.R
import app.liftmatrix.android.ui.components.DialogConfirmButton
import app.liftmatrix.android.ui.components.dialogContainerColor
import app.liftmatrix.android.ui.format.currentLocale
import app.liftmatrix.android.ui.theme.CompactLabelStyle
import app.liftmatrix.android.ui.theme.CountLabelStyle
import app.liftmatrix.android.ui.theme.DialogBodyStyle
import app.liftmatrix.android.ui.theme.DialogDetailStyle
import app.liftmatrix.android.ui.theme.IronTheme
import app.liftmatrix.android.ui.theme.SmallBodyStyle
import app.liftmatrix.android.ui.theme.withWeight
import app.liftmatrix.core.backup.DroppedKind
import app.liftmatrix.core.backup.MergeSummary
import java.text.NumberFormat

/**
 * What *Add workouts* did (Detail §13.2 *Add*, design "Restore / Import — states 2"). *Workouts added* lists the
 * non-zero counts, the "Name (2)" note when an exercise was created under a numbered name, and, only when there is
 * any, a *Not imported* group. *Nothing to add* says every set is already in the log, with the skipped count. The list
 * scrolls between full-width dividers when it is taller than the dialog, and *OK* stays pinned.
 *
 * It draws its own frame, as its comp does: 24 dp above the title and 12 dp below *OK*, 12 dp gaps, the list inset
 * 24 dp and *OK* 16 dp from the side. Material's AlertDialog pads every side 24 dp.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportSummaryDialog(summary: MergeSummary, onDismiss: () -> Unit) {
    val nothing = summary.addedNothing
    val numbers = NumberFormat.getIntegerInstance(currentLocale())
    val scroll = rememberScrollState()
    // Before the first layout maxValue is Int.MAX_VALUE; draw the dividers only once the list is known to scroll.
    val scrolls = scroll.maxValue in 1 until Int.MAX_VALUE
    BasicAlertDialog(onDismissRequest = onDismiss) {
        Surface(
            shape = AlertDialogDefaults.shape,
            color = dialogContainerColor(),
            tonalElevation = AlertDialogDefaults.TonalElevation,
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(top = 24.dp, bottom = 12.dp),
            ) {
                // 24 sp, as its comp draws it; other dialog titles are 22 sp.
                Text(
                    stringResource(if (nothing) R.string.import_nothing_title else R.string.import_added_title),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.padding(horizontal = 24.dp).semantics { heading() },
                )
                Column(Modifier.weight(1f, fill = false)) {
                    if (scrolls) HorizontalDivider()
                    Column(
                        Modifier
                            .weight(1f, fill = false)
                            .verticalScroll(scroll)
                            .padding(horizontal = 24.dp, vertical = if (scrolls) 8.dp else 0.dp),
                    ) {
                        if (nothing) {
                            NothingToAdd(summary, numbers)
                        } else {
                            WorkoutsAdded(summary, numbers)
                        }
                    }
                    if (scrolls) HorizontalDivider()
                }
                Box(contentAlignment = Alignment.CenterEnd, modifier = Modifier.fillMaxWidth().padding(end = 16.dp)) {
                    DialogConfirmButton(stringResource(R.string.action_ok), onDismiss)
                }
            }
        }
    }
}

@Composable
private fun NothingToAdd(summary: MergeSummary, numbers: NumberFormat) {
    Text(
        stringResource(R.string.import_nothing_message),
        style = DialogBodyStyle,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(bottom = 6.dp),
    )
    if (summary.duplicateSetsSkipped > 0) {
        CountRow(stringResource(R.string.import_duplicates_skipped), numbers.format(summary.duplicateSetsSkipped))
    }
}

@Composable
private fun WorkoutsAdded(summary: MergeSummary, numbers: NumberFormat) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    addedCounts(summary).forEach { (label, count) -> CountRow(stringResource(label), numbers.format(count)) }
    if (summary.exercisesRenamed > 0) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
            Icon(
                painterResource(R.drawable.ic_info),
                contentDescription = null,
                tint = muted,
                modifier = Modifier.padding(top = 2.dp).size(16.dp),
            )
            Text(
                stringResource(R.string.import_renamed_note),
                style = DialogDetailStyle,
                color = muted,
            )
        }
    }
    val left = notImportedCounts(summary)
    if (left.isNotEmpty()) {
        Text(
            stringResource(R.string.import_not_imported),
            style = CompactLabelStyle.withWeight(FontWeight.Bold),
            color = muted,
            modifier = Modifier.padding(top = 14.dp).semantics { heading() },
        )
        Text(
            stringResource(R.string.import_not_imported_note),
            style = DialogDetailStyle,
            color = muted,
            modifier = Modifier.padding(top = 2.dp),
        )
        left.forEach { (label, count) ->
            CountRow(stringResource(label), numbers.format(count), minor = true)
        }
    }
}

/** The added counts, in the design's order, leaving out zeros. */
private fun addedCounts(summary: MergeSummary): List<Pair<Int, Int>> = listOf(
    R.string.import_sets_added to summary.setsAdded,
    R.string.import_duplicates_skipped to summary.duplicateSetsSkipped,
    R.string.import_exercises_created to summary.exercisesCreated,
    R.string.import_categories_created to summary.categoriesCreated,
    R.string.import_records_added to summary.measurementRecordsAdded,
).filter { it.second > 0 }

/**
 * *Not imported*: workout comments and times kept because the date already had one, then the FitNotes rows the
 * conversion left out of the kinds *Add workouts* takes. Routines, goals, plates, bars and favourites are never added,
 * so their dropped rows aren't listed. Zeros are left out.
 */
private fun notImportedCounts(summary: MergeSummary): List<Pair<Int, Int>> {
    val kept = listOf(
        R.string.import_workout_comments_kept to summary.workoutCommentsKept,
        R.string.import_workout_times_kept to summary.workoutTimesKept,
    )
    val dropped = DroppedKind.entries.mapNotNull { kind ->
        droppedLabel(kind)?.let { label -> label to (summary.notImported[kind] ?: 0) }
    }
    return (kept + dropped).filter { it.second > 0 }
}

@StringRes
private fun droppedLabel(kind: DroppedKind): Int? = when (kind) {
    DroppedKind.EXERCISES -> R.string.import_dropped_exercises
    DroppedKind.SETS -> R.string.import_dropped_sets
    DroppedKind.COMMENTS_ON_DELETED_SETS -> R.string.import_dropped_comments_on_deleted_sets
    DroppedKind.COMMENTS -> R.string.import_dropped_comments
    DroppedKind.WORKOUT_COMMENTS -> R.string.import_dropped_workout_comments
    DroppedKind.WORKOUT_TIMES -> R.string.import_dropped_workout_times
    DroppedKind.MEASUREMENTS -> R.string.import_dropped_measurements
    DroppedKind.MEASUREMENT_RECORDS -> R.string.import_dropped_measurement_records
    DroppedKind.WORKOUT_GROUPS -> R.string.import_dropped_workout_groups
    DroppedKind.ROUTINE_SECTIONS,
    DroppedKind.ROUTINE_EXERCISES,
    DroppedKind.ROUTINE_SETS,
    DroppedKind.GOALS,
    DroppedKind.PLATES,
    DroppedKind.BARS,
    DroppedKind.GRAPH_FAVOURITES,
    DroppedKind.REP_MAX_GRID_FAVOURITES,
    -> null
}

/**
 * One count: its label at the left, the number at the right in condensed tabular figures, on the label's first
 * baseline, read together by screen readers. A [minor] row (in *Not imported*) is smaller, muted and has no divider.
 */
@Composable
private fun CountRow(label: String, count: String, minor: Boolean = false) {
    // The list's text is onSurfaceVariant; the added counts stand out in onSurface.
    val color = if (minor) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
    val number: TextStyle = IronTheme.numerals.summary.let {
        if (minor) {
            it.copy(fontSize = 17.sp, lineHeight = 22.sp).withWeight(FontWeight(MINOR_COUNT_WEIGHT))
        } else {
            it.copy(fontSize = 20.sp, lineHeight = 24.sp)
        }
    }
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = if (minor) 32.dp else 36.dp)
            .semantics(mergeDescendants = true) {}
            .padding(vertical = if (minor) 5.dp else 6.dp),
    ) {
        Text(
            label,
            style = if (minor) SmallBodyStyle else CountLabelStyle,
            color = color,
            modifier = Modifier.weight(1f).alignByBaseline(),
        )
        Text(count, style = number, color = color, softWrap = false, modifier = Modifier.alignByBaseline())
    }
    if (!minor) HorizontalDivider()
}

private const val MINOR_COUNT_WEIGHT = 750
