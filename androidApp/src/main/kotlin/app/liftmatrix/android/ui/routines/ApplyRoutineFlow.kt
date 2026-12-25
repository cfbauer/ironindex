package app.liftmatrix.android.ui.routines

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import app.liftmatrix.android.R
import app.liftmatrix.android.ui.components.SelectableExercise
import app.liftmatrix.android.ui.components.SelectableSet
import app.liftmatrix.android.ui.components.selectableSet
import app.liftmatrix.android.ui.components.SetSelection
import app.liftmatrix.android.ui.components.SetSelectionDialog
import app.liftmatrix.android.ui.format.dayTitle
import app.liftmatrix.core.domain.routines.PlannedExercise
import app.liftmatrix.core.model.ExerciseType
import app.liftmatrix.core.model.WeightUnit
import app.liftmatrix.core.platform.NumberFormatter
import kotlinx.datetime.LocalDate

/** What the set selection dialog is titled after: a whole day (*Log all*) or one exercise. */
sealed interface ApplyTitle {
    data class Day(val name: String) : ApplyTitle

    data class Exercise(val exerciseId: Long) : ApplyTitle
}

/** A routine plan waiting for the user to pick its sets, for the date being logged ([date]). */
data class ApplyRequest(val title: ApplyTitle, val date: LocalDate, val exercises: List<PlannedExercise>)

/**
 * The set selection dialog's rows for a routine plan (Detail §6, §7). Planned sets have no ids yet, so each gets one
 * here (1, 2, 3… in plan order); each exercise is keyed by its routine entry. A *Don't populate* exercise is a heading
 * with no sets, ticked through the heading.
 */
class ApplySelection(private val exercises: List<PlannedExercise>) {
    private val setIds: List<List<Long>> = run {
        var next = 0L
        exercises.map { exercise -> exercise.sets.map { ++next } }
    }

    /**
     * The dialog's exercises, each named by [names] and each set shown as in [sets], both in plan order. The ids in
     * [sets] are replaced by this plan's.
     */
    fun rows(names: List<String>, sets: List<List<SelectableSet>>): List<SelectableExercise> =
        exercises.mapIndexed { i, exercise ->
            SelectableExercise(
                id = exercise.entryId,
                name = names[i],
                sets = exercise.sets.indices.map { j -> sets[i][j].copy(id = setIds[i][j]) },
            )
        }

    /**
     * The plan cut down to what is ticked in [selection]: each exercise keeps only its ticked sets and is left out when
     * none are ticked; an exercise with no sets stays when its heading is ticked. Order is unchanged.
     */
    fun chosen(selection: SetSelection): List<PlannedExercise> = exercises.mapIndexedNotNull { i, exercise ->
        val row = selection.exercises.firstOrNull { it.id == exercise.entryId } ?: return@mapIndexedNotNull null
        if (exercise.sets.isEmpty()) {
            exercise.takeIf { selection.isTicked(row) }
        } else {
            val kept = exercise.sets.filterIndexed { j, _ -> setIds[i][j] in selection.selected }
            exercise.copy(sets = kept).takeIf { kept.isNotEmpty() }
        }
    }
}

/**
 * Applying a routine day or exercise (Detail §6, §7, design "Log all: set selection"): the set selection dialog, every
 * set ticked, titled "Log Day 1 · Squat" (or the exercise's name) with "Adds planned sets to Today" (the date being
 * logged). Exercise headings show only the name. *Log* hands back the ticked part of the plan. There is no Edit button
 * until what Edit does is defined (tasks.md T194).
 */
@Suppress("LongParameterList") // The request, how to name and show it, and the two answers.
@Composable
fun ApplyRoutineDialog(
    request: ApplyRequest,
    labels: Map<Long, ExerciseLabel>,
    formats: Map<Long, ExerciseFormat>,
    numbers: NumberFormatter,
    today: LocalDate,
    onLog: (List<PlannedExercise>) -> Unit,
    onDismiss: () -> Unit,
) {
    val plan = remember(request) { ApplySelection(request.exercises) }
    val fallback = ExerciseFormat(ExerciseType.WEIGHT_AND_REPS, WeightUnit.KG, 1.0)
    val sets = request.exercises.map { exercise ->
        val format = formats[exercise.exerciseId] ?: fallback
        exercise.sets.mapIndexed { index, set ->
            selectableSet(id = 0, index, set.values, format.type, format.weightUnit, numbers)
        }
    }
    val rows = plan.rows(request.exercises.map { labels[it.exerciseId]?.name.orEmpty() }, sets)
    var ticked by remember(request) { mutableStateOf<Set<Long>?>(null) }
    val selection = ticked?.let { SetSelection(rows, it) } ?: SetSelection.allSelected(rows)
    val heading = when (val title = request.title) {
        is ApplyTitle.Day -> title.name
        is ApplyTitle.Exercise -> labels[title.exerciseId]?.name.orEmpty()
    }
    val exerciseCount = rows.size
    SetSelectionDialog(
        title = stringResource(R.string.routine_log_title, heading),
        subtitle = stringResource(R.string.routine_log_subtitle, dayTitle(request.date, today).inSentence),
        selection = selection,
        onSelectionChange = { ticked = it.selected },
        actionLabel = stringResource(R.string.routine_log),
        onAction = { onLog(plan.chosen(selection)) },
        onDismiss = onDismiss,
        selectAllLabel = stringResource(
            R.string.routine_select_all,
            pluralStringResource(R.plurals.exercises_count, exerciseCount, exerciseCount),
            pluralStringResource(R.plurals.sets_count, selection.setCount, selection.setCount),
        ),
    )
}
