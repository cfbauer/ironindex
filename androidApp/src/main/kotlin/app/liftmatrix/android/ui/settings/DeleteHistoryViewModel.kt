package app.liftmatrix.android.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.liftmatrix.android.ui.CurrentDay
import app.liftmatrix.core.data.ExerciseInfo
import app.liftmatrix.core.data.ExerciseRepository
import app.liftmatrix.core.domain.history.CalendarQueries
import app.liftmatrix.core.domain.history.DateRange
import app.liftmatrix.core.domain.history.DeleteHistory
import app.liftmatrix.core.domain.history.DeleteHistoryResult
import app.liftmatrix.core.domain.history.DeletePreview
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate

/** What to delete: every date or [start]–[end], and every exercise or the chosen ones. */
data class DeleteHistoryForm(
    val allDates: Boolean = true,
    val start: LocalDate,
    val end: LocalDate,
    val allExercises: Boolean = true,
    val exerciseIds: Set<Long> = emptySet(),
) {
    /** A range must not end before it starts. */
    val isValid: Boolean get() = allDates || start <= end

    val range: DateRange get() = if (allDates) DateRange.ALL else DateRange(start, end)

    /** What [DeleteHistory] takes: null for every exercise. */
    val exercises: Set<Long>? get() = if (allExercises) null else exerciseIds
}

/** The delete screen's progress: choosing, deleting, then done with what was removed. */
sealed interface DeleteHistoryState {
    data object Editing : DeleteHistoryState
    data object Deleting : DeleteHistoryState

    /** [offerRecalculation]: a date-range delete removed a personal record (Detail §14.1). */
    data class Deleted(val result: DeleteHistoryResult, val offerRecalculation: Boolean) : DeleteHistoryState
}

/**
 * Settings › Delete Workout History (Detail §7, §14.1, FR-052): the form, a live preview of what it would remove, and
 * the delete itself. Only exercises with logged sets are offered to choose from.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class DeleteHistoryViewModel(
    private val deleteHistory: DeleteHistory,
    queries: CalendarQueries,
    exercises: ExerciseRepository,
    private val currentDay: CurrentDay,
) : ViewModel() {
    private val currentForm = MutableStateFlow(DeleteHistoryForm(start = currentDay.today(), end = currentDay.today()))

    /** Today, so the dates show their year only when it isn't this year. */
    val today: LocalDate get() = currentDay.today()
    val form: StateFlow<DeleteHistoryForm> = currentForm.asStateFlow()

    private val currentState = MutableStateFlow<DeleteHistoryState>(DeleteHistoryState.Editing)
    val state: StateFlow<DeleteHistoryState> = currentState.asStateFlow()

    /** Exercises with logged sets, by name. */
    val loggedExercises: StateFlow<List<ExerciseInfo>> = exercises.observeAll()
        .map { all -> all.filter { it.lastUsed != null }.sortedBy { it.displayName.lowercase() } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** What the form would delete; null while loading or when the form is invalid. */
    val preview: StateFlow<DeletePreview?> = combine(queries.changes(), currentForm) { _, form -> form }
        .mapLatest { form ->
            if (!form.isValid) return@mapLatest null
            withContext(Dispatchers.IO) { deleteHistory.preview(form.range, form.exercises) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    fun update(change: (DeleteHistoryForm) -> DeleteHistoryForm) {
        currentForm.value = change(currentForm.value)
    }

    fun delete() {
        val form = currentForm.value
        if (!form.isValid || currentState.value != DeleteHistoryState.Editing) return
        currentState.value = DeleteHistoryState.Deleting
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { deleteHistory.delete(form.range, form.exercises) }
            currentState.value = DeleteHistoryState.Deleted(result, !form.allDates && result.removedRecords)
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
