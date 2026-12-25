package app.liftmatrix.core.domain.history

import app.cash.sqldelight.coroutines.asFlow
import app.liftmatrix.core.data.toModel
import app.liftmatrix.core.domain.units.Units
import app.liftmatrix.core.model.LoggedSet
import app.liftmatrix.db.LiftMatrixDb
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.datetime.LocalDate
import kotlin.math.roundToLong

/** How a set's value is compared with a criterion (Detail §7). */
enum class Comparison { ANY, EXACTLY, AT_LEAST, AT_MOST }

/** One criterion of the exercise filter. Weights and distances compare to 2 decimals. */
data class SetCriterion(val comparison: Comparison, val value: Double = 0.0) {
    companion object {
        val ANY = SetCriterion(Comparison.ANY)
    }
}

/** The exercise filter: one exercise, and criteria that must all hold on the same set (Detail §7). */
data class ExerciseCriteria(
    val exerciseId: Long,
    val weightKg: SetCriterion = SetCriterion.ANY,
    val reps: SetCriterion = SetCriterion.ANY,
    val distanceMetres: SetCriterion = SetCriterion.ANY,
    val durationSeconds: SetCriterion = SetCriterion.ANY,
)

/**
 * The calendar's filters (Detail §7): categories, matching any (the default) or all of them, and an exercise filter.
 * A date passes when both parts pass. No categories and no exercise is no filter.
 */
data class CalendarFilter(
    val categoryIds: Set<Long> = emptySet(),
    val matchAllCategories: Boolean = false,
    val exercise: ExerciseCriteria? = null,
) {
    val isActive: Boolean get() = categoryIds.isNotEmpty() || exercise != null
}

/** A calendar date with something on it: the categories trained (the dots), and whether it has a comment or time. */
data class CalendarDay(
    val date: LocalDate,
    val categoryIds: Set<Long>,
    val hasComment: Boolean,
    val hasTime: Boolean,
) {
    /**
     * Whether the date is a workout (counted sets), not only a comment or a time: the workout panel shows only for
     * one (Detail §7.1). Every exercise has a category, so a workout always has at least one.
     */
    val hasSets: Boolean get() = categoryIds.isNotEmpty()
}

/**
 * Calendar and history-list queries (Detail §7, §7.1, FR-050). A workout is a date with counted sets (not pending,
 * not all-zero; FR-061). Unfiltered, the calendar shows every date with a workout, a workout comment or a workout
 * time; filtered, only workouts that pass the filter. A shown date's dots are every category trained that day, even
 * when a filter picked it for one category or exercise (US4 scenario 3).
 */
@Suppress("TooManyFunctions") // Five queries the screens use, and the small private helpers behind them.
class CalendarQueries(private val database: LiftMatrixDb) {
    /**
     * Emits once at once, then whenever anything the calendar draws may have changed: sets, workout comments,
     * workout times, or an exercise's category.
     */
    fun changes(): Flow<Unit> = merge(
        database.trainingLogQueries.countAll().asFlow(),
        database.workoutCommentQueries.datesWithComment().asFlow(),
        database.workoutTimeQueries.datesWithTime().asFlow(),
        database.exerciseQueries.countAll().asFlow(),
    ).map { }

    /** The dates from [start] to [end] (inclusive) to draw, in date order. */
    fun days(start: LocalDate, end: LocalDate, filter: CalendarFilter = CalendarFilter()): List<CalendarDay> {
        val categories = workoutCategories(start, end)
        val comments = commentDates(start, end)
        val times = timeDates(start, end)
        val shown = passing(categories, filter) + if (filter.isActive) emptySet() else comments + times
        return shown.sorted().map { date ->
            CalendarDay(date, categories[date].orEmpty(), hasComment = date in comments, hasTime = date in times)
        }
    }

    /**
     * Workouts in the whole history that pass [filter]: the navigation bar's *N workouts* (with the category part of
     * the filter, Detail §7.1) and the filter sheet's *Show N workouts* (with all of it).
     */
    fun workoutCount(filter: CalendarFilter = CalendarFilter()): Int =
        passing(workoutCategories(DateRange.ALL.start, DateRange.ALL.end), filter).size

    /** Every date previous and next can land on, in order: what [days] would show across the whole history. */
    fun eventDates(filter: CalendarFilter = CalendarFilter()): List<LocalDate> =
        days(DateRange.ALL.start, DateRange.ALL.end, filter).map { it.date }

    /** The nearest event date before [date], or null (*No more workouts found*). */
    fun previousEventDate(date: LocalDate, filter: CalendarFilter = CalendarFilter()): LocalDate? =
        eventDates(filter).lastOrNull { it < date }

    /** The nearest event date after [date], or null. */
    fun nextEventDate(date: LocalDate, filter: CalendarFilter = CalendarFilter()): LocalDate? =
        eventDates(filter).firstOrNull { it > date }

    /**
     * The latest workout before [date] (a date with counted sets; comment- and time-only dates don't count), or null:
     * what the empty day's *Copy Previous Workout* copies (Detail §4.1).
     */
    fun previousWorkoutDate(date: LocalDate): LocalDate? =
        database.trainingLogQueries.selectLatestWorkoutDateBefore(date.toString()).executeAsOneOrNull()
            ?.MAX?.let(LocalDate::parse)

    /** Workout dates in the range and the categories trained on each. */
    private fun workoutCategories(start: LocalDate, end: LocalDate): Map<LocalDate, Set<Long>> =
        database.trainingLogQueries.selectCalendarCategories(start.toString(), end.toString()).executeAsList()
            .groupBy({ LocalDate.parse(it.date) }, { it.category_id })
            .mapValues { it.value.toSet() }

    private fun passing(workouts: Map<LocalDate, Set<Long>>, filter: CalendarFilter): Set<LocalDate> {
        val chosen = filter.categoryIds
        val byCategory = workouts.filterValues { trained ->
            when {
                chosen.isEmpty() -> true
                filter.matchAllCategories -> trained.containsAll(chosen)
                else -> trained.any { it in chosen }
            }
        }.keys
        val criteria = filter.exercise ?: return byCategory
        return byCategory intersect matchingDates(criteria)
    }

    /** Dates with a counted set of the exercise that meets every criterion. */
    private fun matchingDates(criteria: ExerciseCriteria): Set<LocalDate> =
        database.trainingLogQueries.selectCountedSetsForExercise(criteria.exerciseId).executeAsList()
            .map { it.toModel() }
            .filter { criteria.matches(it) }
            .map { it.date }
            .toSet()

    private fun commentDates(start: LocalDate, end: LocalDate): Set<LocalDate> =
        database.workoutCommentQueries.datesWithCommentBetween(start.toString(), end.toString()).executeAsList()
            .map(LocalDate::parse).toSet()

    private fun timeDates(start: LocalDate, end: LocalDate): Set<LocalDate> =
        database.workoutTimeQueries.datesWithTimeBetween(start.toString(), end.toString()).executeAsList()
            .map(LocalDate::parse).toSet()
}

private fun ExerciseCriteria.matches(set: LoggedSet): Boolean {
    val values = set.values
    return weightKg.holdsFor(Units.hundredths(values.metricWeight), Units.hundredths(weightKg.value)) &&
        reps.holdsFor(values.reps.toLong(), reps.value.roundToLong()) &&
        distanceMetres.holdsFor(
            Units.hundredths(Units.toMetres(values.distance, values.distanceUnit)),
            Units.hundredths(distanceMetres.value),
        ) &&
        durationSeconds.holdsFor(values.durationSeconds, durationSeconds.value.roundToLong())
}

private fun SetCriterion.holdsFor(actual: Long, wanted: Long): Boolean = when (comparison) {
    Comparison.ANY -> true
    Comparison.EXACTLY -> actual == wanted
    Comparison.AT_LEAST -> actual >= wanted
    Comparison.AT_MOST -> actual <= wanted
}
