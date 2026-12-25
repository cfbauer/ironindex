package app.liftmatrix.android.ui.calendar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.liftmatrix.android.ui.CurrentDay
import app.liftmatrix.core.data.CommentRepository
import app.liftmatrix.core.domain.history.CalendarQueries
import app.liftmatrix.core.platform.NumberFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate

/** Where workout detail's buttons lead. */
data class WorkoutDetailActions(
    val onClose: () -> Unit,
    val onGoTo: (LocalDate) -> Unit,
    val onSelect: (LocalDate) -> Unit,
)

/**
 * Why workout detail is open, which decides its buttons (Detail §7.1): [VIEW] only to look, with no buttons (the back
 * arrow closes it); [GO_TO] with *Go to this day*; [SELECT] with *Cancel* and *Select*.
 */
enum class WorkoutDetailMode { VIEW, GO_TO, SELECT }

/**
 * Workout detail (Detail §7.1): a read-only page per date, swiping between the dates with events plus the date it
 * opened on. The workout comment and set comments can be edited in place.
 */
@Suppress("LongParameterList") // The date and mode, then what dependency injection provides.
class WorkoutDetailViewModel(
    val initialDate: LocalDate,
    val mode: WorkoutDetailMode,
    queries: CalendarQueries,
    private val comments: CommentRepository,
    private val currentDay: CurrentDay,
    val days: WorkoutDays,
    val numbers: NumberFormatter,
) : ViewModel() {
    private val loadedPages = MutableStateFlow<List<LocalDate>?>(null)

    /** The dates the pager offers, in order; null while loading. */
    val pages: StateFlow<List<LocalDate>?> = loadedPages.asStateFlow()

    val today: LocalDate get() = currentDay.today()

    init {
        viewModelScope.launch {
            loadedPages.value = withContext(Dispatchers.IO) { (queries.eventDates() + initialDate).distinct().sorted() }
        }
    }

    /** *Go to*: Home opens on [date]. */
    fun showOnHome(date: LocalDate) = currentDay.set(date)

    suspend fun workoutComment(date: LocalDate): String? = withContext(Dispatchers.IO) { comments.workoutComment(date) }

    fun saveWorkoutComment(date: LocalDate, text: String) = write { comments.saveWorkoutComment(date, text) }

    fun deleteWorkoutComment(date: LocalDate) = write { comments.deleteWorkoutComment(date) }

    fun saveSetComment(setId: Long, text: String) = write { comments.saveSetComment(setId, text) }

    fun deleteSetComment(setId: Long) = write { comments.deleteSetComment(setId) }

    private fun write(block: () -> Unit) {
        viewModelScope.launch(Dispatchers.IO) { block() }
    }
}
