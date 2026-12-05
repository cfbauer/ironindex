package app.ironindex.android.ui.routines

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.ironindex.android.R
import app.ironindex.android.ui.CurrentDay
import app.ironindex.core.data.CategoryRepository
import app.ironindex.core.data.ExerciseRepository
import app.ironindex.core.data.RoutineDay
import app.ironindex.core.data.RoutineEntry
import app.ironindex.core.data.RoutineInfo
import app.ironindex.core.data.RoutineRepository
import app.ironindex.core.domain.routines.ApplyPlan
import app.ironindex.core.domain.routines.ApplyRoutine
import app.ironindex.core.domain.routines.PlannedExercise
import app.ironindex.core.model.PopulateSetsType
import app.ironindex.core.prefs.CategorySortOrder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate

/** A routine as view mode shows it; [routine] is null once it has been deleted. */
data class RoutineViewState(
    val loaded: Boolean = false,
    val routine: RoutineInfo? = null,
    val days: List<RoutineDay> = emptyList(),
    val labels: Map<Long, ExerciseLabel> = emptyMap(),
)

sealed interface RoutineEvent {
    /** Open the training screen on [exerciseId] for the date being logged. */
    data class OpenExercise(val exerciseId: Long) : RoutineEvent

    /** Applying was refused; [message] says why. */
    data class Refused(@StringRes val message: Int) : RoutineEvent
}

/**
 * View mode (Detail §6): logs from the routine onto the date being logged ([CurrentDay]). Tapping a *Don't populate*
 * exercise opens it; tapping any other exercise, or *Log all* on a day, plans its sets and applies them.
 */
class RoutineViewModel(
    private val routineId: Long,
    private val routines: RoutineRepository,
    exercises: ExerciseRepository,
    categories: CategoryRepository,
    private val apply: ApplyRoutine,
    private val currentDay: CurrentDay,
) : ViewModel() {
    val state: StateFlow<RoutineViewState> = combine(
        routines.observeAll(),
        routines.observeDays(routineId),
        exercises.observeAll(),
        categories.observeAll(CategorySortOrder.ALPHABETICAL),
    ) { all, days, exerciseList, categoryList ->
        RoutineViewState(
            loaded = true,
            routine = all.firstOrNull { it.id == routineId },
            days = days,
            labels = exerciseLabels(exerciseList, categoryList),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT), RoutineViewState())

    private val eventChannel = Channel<RoutineEvent>(Channel.BUFFERED)
    val events: Flow<RoutineEvent> = eventChannel.receiveAsFlow()

    fun tap(entry: RoutineEntry) {
        if (entry.populateSetsType == PopulateSetsType.NONE) {
            viewModelScope.launch { eventChannel.send(RoutineEvent.OpenExercise(entry.exerciseId)) }
        } else {
            plan { apply.planExercise(entry.id, it) }
        }
    }

    fun logAll(day: RoutineDay) = plan { apply.planDay(day.id, it) }

    /**
     * Creates [exercises]' planned sets on the date being logged and opens the first exercise that got sets. The set
     * selection dialog that lets the user untick sets first comes with the apply flow (tasks.md T132).
     */
    fun applyPlan(exercises: List<PlannedExercise>) {
        viewModelScope.launch {
            val applied = withContext(Dispatchers.IO) { apply.apply(currentDay.date.value, exercises) }
            applied.openExerciseId?.let { eventChannel.send(RoutineEvent.OpenExercise(it)) }
        }
    }

    private fun plan(make: (LocalDate) -> ApplyPlan) {
        viewModelScope.launch {
            when (val plan = withContext(Dispatchers.IO) { make(currentDay.date.value) }) {
                is ApplyPlan.Ready -> applyPlan(plan.exercises)
                ApplyPlan.EmptyDay -> eventChannel.send(RoutineEvent.Refused(R.string.routine_day_empty))
                ApplyPlan.NoPredefinedSets -> eventChannel.send(RoutineEvent.Refused(R.string.routine_no_planned_sets))
                ApplyPlan.NotFound -> Unit
            }
        }
    }

    private companion object {
        const val STOP_TIMEOUT = 5_000L
    }
}
