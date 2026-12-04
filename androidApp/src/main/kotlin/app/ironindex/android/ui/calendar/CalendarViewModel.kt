package app.ironindex.android.ui.calendar

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.ironindex.android.ui.CurrentDay
import app.ironindex.core.data.CategoryInfo
import app.ironindex.core.data.ExerciseInfo
import app.ironindex.core.domain.history.CalendarDay
import app.ironindex.core.domain.history.CalendarFilter
import app.ironindex.core.domain.history.CalendarQueries
import app.ironindex.core.domain.history.DateRange
import app.ironindex.core.platform.NumberFormatter
import app.ironindex.core.prefs.PrefKey
import app.ironindex.core.prefs.PrefKeys
import app.ironindex.core.prefs.PreferenceStore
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

/** The calendar's switches (Detail §14 Calendar keys) and the week start. */
data class CalendarSettings(
    val categoryDots: Boolean = true,
    val workoutPanel: Boolean = false,
    val navigationBar: Boolean = true,
    val listCategoryDots: Boolean = true,
    val listCategoryNames: Boolean = true,
    val listSets: Boolean = true,
    /** ISO day (1 Monday … 7 Sunday), or null for the locale's. */
    val firstDayOfWeek: Int? = null,
)

/** What the calendar draws: the dates to mark under the current filter, and the navigation bar's count. */
data class CalendarData(
    val days: Map<LocalDate, CalendarDay> = emptyMap(),
    /** Workouts passing the category filter (Detail §7.1: the navigation bar ignores the exercise filter). */
    val workoutCount: Int = 0,
    /** Any workout, comment or time at all, filter or not: without one the calendar shows its empty state. */
    val hasHistory: Boolean = true,
    val loaded: Boolean = false,
) {
    /** Dates previous and next can land on, in order. */
    val eventDates: List<LocalDate> = days.keys.sorted()
}

/**
 * The Calendar tab (Detail §7, §7.1, FR-050): month and list views over the whole history, filters, the selected
 * date and its workout panel. Everything reloads when sets, comments, times or categories change.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@Suppress("TooManyFunctions") // One small setter per switch on the screen.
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

    val settings: StateFlow<CalendarSettings> = combine(
        combine(
            listOf(
                PrefKeys.CALENDAR_CATEGORY_DOTS_VISIBLE,
                PrefKeys.CALENDAR_DETAIL_VISIBLE,
                PrefKeys.CALENDAR_NAVIGATION_BAR_VISIBLE,
                PrefKeys.CALENDAR_HISTORY_CATEGORY_DOTS_VISIBLE,
                PrefKeys.CALENDAR_HISTORY_CATEGORY_NAMES_VISIBLE,
                PrefKeys.CALENDAR_HISTORY_SETS_VISIBLE,
            ).map(preferences::observe),
        ) { it.toList() },
        preferences.observe(PrefKeys.FIRST_DAY_OF_WEEK),
    ) { flags, week ->
        CalendarSettings(
            categoryDots = flags[DOTS],
            workoutPanel = flags[PANEL],
            navigationBar = flags[NAV],
            listCategoryDots = flags[LIST_DOTS],
            listCategoryNames = flags[LIST_NAMES],
            listSets = flags[LIST_SETS],
            firstDayOfWeek = week,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, CalendarSettings())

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
        val categoryOnly = filter.copy(exercise = null)
        return CalendarData(
            days = all.associateBy { it.date },
            workoutCount = queries.workoutCount(categoryOnly),
            hasHistory = if (filter.isActive) queries.eventDates().isNotEmpty() else all.isNotEmpty(),
            loaded = true,
        )
    }

    fun select(date: LocalDate) {
        selected = date
    }

    /** *Today* selects today (Detail §7.1). */
    fun selectToday(): LocalDate = today.also { selected = it }

    /** The nearest date with events before the selected one, selected; null at the start (*No more workouts*). */
    fun selectPrevious(): LocalDate? = data.value.eventDates.lastOrNull { it < selected }?.also { selected = it }

    fun selectNext(): LocalDate? = data.value.eventDates.firstOrNull { it > selected }?.also { selected = it }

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

    fun setCategoryDots(on: Boolean) = write(PrefKeys.CALENDAR_CATEGORY_DOTS_VISIBLE, on)

    fun setWorkoutPanel(on: Boolean) = write(PrefKeys.CALENDAR_DETAIL_VISIBLE, on)

    fun setNavigationBar(on: Boolean) = write(PrefKeys.CALENDAR_NAVIGATION_BAR_VISIBLE, on)

    fun setListCategoryDots(on: Boolean) = write(PrefKeys.CALENDAR_HISTORY_CATEGORY_DOTS_VISIBLE, on)

    fun setListCategoryNames(on: Boolean) = write(PrefKeys.CALENDAR_HISTORY_CATEGORY_NAMES_VISIBLE, on)

    fun setListSets(on: Boolean) = write(PrefKeys.CALENDAR_HISTORY_SETS_VISIBLE, on)

    private fun <T> write(key: PrefKey<T>, value: T) {
        viewModelScope.launch { preferences.set(key, value) }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
        const val DOTS = 0
        const val PANEL = 1
        const val NAV = 2
        const val LIST_DOTS = 3
        const val LIST_NAMES = 4
        const val LIST_SETS = 5
    }
}
