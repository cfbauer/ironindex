package app.liftmatrix.android.ui.routines

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.liftmatrix.android.R
import app.liftmatrix.android.ui.CurrentDay
import app.liftmatrix.core.data.CategoryRepository
import app.liftmatrix.core.data.ExerciseRepository
import app.liftmatrix.core.data.RoutineDay
import app.liftmatrix.core.data.RoutineEntry
import app.liftmatrix.core.data.RoutineInfo
import app.liftmatrix.core.data.RoutineRepository
import app.liftmatrix.core.domain.routines.ApplyPlan
import app.liftmatrix.core.domain.routines.ApplyRoutine
import app.liftmatrix.core.domain.routines.PlannedExercise
import app.liftmatrix.core.model.PopulateSetsType
import app.liftmatrix.core.prefs.CategorySortOrder
import app.liftmatrix.core.prefs.PreferenceStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
    val formats: Map<Long, ExerciseFormat> = emptyMap(),
)

sealed interface RoutineEvent {
    /** Open the training screen on [exerciseId] for the date being logged. */
    data class OpenExercise(val exerciseId: Long) : RoutineEvent

    /** Applying was refused; [message] says why. */
    data class Refused(@StringRes val message: Int) : RoutineEvent
}

/**
 * View mode (Detail §6): logs from the routine onto the date being logged ([CurrentDay]). Tapping a *Don't populate*
 * exercise opens it; tapping any other exercise, or *Log all* on a day, plans its sets and offers them in the set
 * selection dialog ([confirming]); *Log* applies the ticked ones.
 */
@Suppress("LongParameterList") // Koin-built: the routine and the repositories it reads.
class RoutineViewModel(
    private val routineId: Long,
    private val routines: RoutineRepository,
    exercises: ExerciseRepository,
    categories: CategoryRepository,
    preferences: PreferenceStore,
    private val apply: ApplyRoutine,
    private val currentDay: CurrentDay,
) : ViewModel() {
    val state: StateFlow<RoutineViewState> = combine(
        routines.observeAll(),
        routines.observeDays(routineId),
        exercises.observeAll(),
        categories.observeAll(CategorySortOrder.ALPHABETICAL),
        exerciseFormats(exercises, preferences),
    ) { all, days, exerciseList, categoryList, formats ->
        RoutineViewState(
            loaded = true,
            routine = all.firstOrNull { it.id == routineId },
            days = days,
            labels = exerciseLabels(exerciseList, categoryList),
            formats = formats,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT), RoutineViewState())

    private val pending = MutableStateFlow<ApplyRequest?>(null)

    /** The plan the set selection dialog is showing, or null when it is closed. */
    val confirming: StateFlow<ApplyRequest?> = pending.asStateFlow()

    fun today(): LocalDate = currentDay.today()

    private val eventChannel = Channel<RoutineEvent>(Channel.BUFFERED)
    val events: Flow<RoutineEvent> = eventChannel.receiveAsFlow()

    fun tap(entry: RoutineEntry) {
        if (entry.populateSetsType == PopulateSetsType.NONE) {
            viewModelScope.launch { eventChannel.send(RoutineEvent.OpenExercise(entry.exerciseId)) }
        } else {
            plan(ApplyTitle.Exercise(entry.exerciseId)) { apply.planExercise(entry.id, it) }
        }
    }

    fun logAll(day: RoutineDay) = plan(ApplyTitle.Day(day.name)) { apply.planDay(day.id, it) }

    /** The dialog's *Log*: creates [exercises]' planned sets on the date being logged and opens the first exercise. */
    fun applyPlan(exercises: List<PlannedExercise>) {
        val request = pending.value ?: return
        pending.value = null
        viewModelScope.launch {
            val applied = withContext(Dispatchers.IO) { apply.apply(request.date, exercises) }
            applied.openExerciseId?.let { eventChannel.send(RoutineEvent.OpenExercise(it)) }
        }
    }

    fun dismissPlan() {
        pending.value = null
    }

    private fun plan(title: ApplyTitle, make: (LocalDate) -> ApplyPlan) {
        val date = currentDay.date.value
        viewModelScope.launch {
            when (val plan = withContext(Dispatchers.IO) { make(date) }) {
                is ApplyPlan.Ready -> pending.value = ApplyRequest(title, date, plan.exercises)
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
