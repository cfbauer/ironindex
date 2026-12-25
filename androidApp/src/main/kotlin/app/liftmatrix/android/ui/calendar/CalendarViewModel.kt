package app.liftmatrix.android.ui.calendar

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.liftmatrix.android.ui.CurrentDay
import app.liftmatrix.core.data.CategoryInfo
import app.liftmatrix.core.data.ExerciseInfo
import app.liftmatrix.core.domain.history.CalendarDay
import app.liftmatrix.core.domain.history.CalendarFilter
import app.liftmatrix.core.domain.history.CalendarQueries
import app.liftmatrix.core.domain.history.DateRange
import app.liftmatrix.core.platform.NumberFormatter
import app.liftmatrix.core.prefs.PrefKey
import app.liftmatrix.core.prefs.PrefKeys
import app.liftmatrix.core.prefs.PreferenceStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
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

/** Where the calendar leads: a day's workout detail, Home on a date, or Home on today. */
data class CalendarActions(
    val onOpenDay: (LocalDate) -> Unit,
    val onGoTo: (LocalDate) -> Unit,
)

/** Month grid or history list (Detail §7). */
enum class CalendarView { MONTH, LIST }

/** What the calendar draws: the dates to mark under the current filter. */
data class CalendarData(
    val days: Map<LocalDate, CalendarDay> = emptyMap(),
    /** Any workout, comment or time at all, filter or not: without one the calendar shows its empty state. */
    val hasHistory: Boolean = true,
    val loaded: Boolean = false,
) {
    /** The marked dates in order: the list view shows them newest first. */
    val eventDates: List<LocalDate> = days.keys.sorted()
}

/**
 * The Calendar tab (Detail §7, §7.1, FR-050): month and list views over the whole history, filters, the selected
 * date and its workout panel. Everything reloads when sets, comments, times or categories change.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class CalendarViewModel(
    private val queries: CalendarQueries,
    private val preferences: PreferenceStore,
    private val currentDay: CurrentDay,
    val days: WorkoutDays,
    val numbers: NumberFormatter,
) : ViewModel() {
    val today: LocalDate get() = currentDay.today()

    /** The selected date: starts on the date Home is showing. */
    var selected by mutableStateOf(currentDay.date.value)
        private set

    var view by mutableStateOf(CalendarView.MONTH)

    private val currentFilter = MutableStateFlow(CalendarFilter())
    val filter: StateFlow<CalendarFilter> = currentFilter.asStateFlow()

    /** The week's first day: ISO (1 Monday … 7 Sunday), or null for the locale's. */
    val firstDayOfWeek: StateFlow<Int?> = preferences.observe(PrefKeys.FIRST_DAY_OF_WEEK)
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val categories: StateFlow<List<CategoryInfo>> = days.reference.map { it.categories }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val exercises: StateFlow<List<ExerciseInfo>> = days.reference
        .map { ref -> ref.exercises.values.sortedBy { it.displayName.lowercase() } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val data: StateFlow<CalendarData> = combine(queries.changes(), currentFilter) { _, filter -> filter }
        .mapLatest { filter -> withContext(Dispatchers.IO) { load(filter) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), CalendarData())

    init {
        viewModelScope.launch {
            val matchAll = preferences.get(PrefKeys.CALENDAR_CATEGORY_FILTER_MATCH_ALL)
            currentFilter.value = currentFilter.value.copy(matchAllCategories = matchAll)
        }
    }

    private fun load(filter: CalendarFilter): CalendarData {
        val all = queries.days(DateRange.ALL.start, DateRange.ALL.end, filter)
        return CalendarData(
            days = all.associateBy { it.date },
            hasHistory = if (filter.isActive) queries.eventDates().isNotEmpty() else all.isNotEmpty(),
            loaded = true,
        )
    }

    fun select(date: LocalDate) {
        selected = date
    }

    /** *Today* selects today (Detail §7.1). */
    fun selectToday(): LocalDate = today.also { selected = it }

    /** *Go to*: Home opens on [date] (Detail §7.1). */
    fun showOnHome(date: LocalDate) = currentDay.set(date)

    fun applyFilter(filter: CalendarFilter) {
        currentFilter.value = filter
        write(PrefKeys.CALENDAR_CATEGORY_FILTER_MATCH_ALL, filter.matchAllCategories)
    }

    /** *Reset* and the Filtered chip's clear: the categories unchecked, the exercise filter gone, match mode kept. */
    fun clearFilter() {
        currentFilter.value = CalendarFilter(matchAllCategories = currentFilter.value.matchAllCategories)
    }

    /** The filter sheet's *Show N workouts* for a filter not yet applied. */
    fun workoutCount(filter: CalendarFilter): Flow<Int> =
        queries.changes().mapLatest { withContext(Dispatchers.IO) { queries.workoutCount(filter) } }

    private fun <T> write(key: PrefKey<T>, value: T) {
        viewModelScope.launch { preferences.set(key, value) }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
