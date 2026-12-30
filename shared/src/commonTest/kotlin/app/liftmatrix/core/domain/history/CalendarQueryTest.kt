package app.liftmatrix.core.domain.history

import app.liftmatrix.core.domain.history.HistoryFixture.Companion.BACK
import app.liftmatrix.core.domain.history.HistoryFixture.Companion.BENCH
import app.liftmatrix.core.domain.history.HistoryFixture.Companion.CHEST
import app.liftmatrix.core.domain.history.HistoryFixture.Companion.DEADLIFT
import app.liftmatrix.core.domain.history.HistoryFixture.Companion.PLANK
import app.liftmatrix.core.domain.history.HistoryFixture.Companion.QUADS
import app.liftmatrix.core.domain.history.HistoryFixture.Companion.SQUAT
import app.liftmatrix.core.domain.history.HistoryFixture.Companion.TREADMILL
import app.liftmatrix.core.domain.history.HistoryFixture.Companion.day
import app.liftmatrix.core.model.DistanceUnit
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Calendar days, dots, filters and workout counts (Detail §7, §7.1, FR-050, US4 scenario 3). */
class CalendarQueryTest {
    private val f = HistoryFixture()
    private val start = day(11, 1)
    private val end = day(11, 30)

    private fun dates(filter: CalendarFilter = CalendarFilter()): List<LocalDate> =
        f.calendar.days(start, end, filter).map { it.date }

    // Days and dots

    @Test
    fun everyDateWithSetsACommentOrATimeIsShownWithTheCategoriesTrained() {
        f.log(BENCH, day(11, 2), 100.0, 5)
        f.log(SQUAT, day(11, 2), 140.0, 5)
        f.log(BENCH, day(11, 2), 105.0, 3)
        f.workoutComment(day(11, 4), "Rest day")
        f.workoutTime(day(11, 6), "18:00", "19:00")

        val days = f.calendar.days(start, end)

        assertEquals(
            listOf(
                CalendarDay(day(11, 2), setOf(CHEST, QUADS), hasComment = false, hasTime = false),
                CalendarDay(day(11, 4), emptySet(), hasComment = true, hasTime = false),
                CalendarDay(day(11, 6), emptySet(), hasComment = false, hasTime = true),
            ),
            days,
        )
        // Only the workout gets the workout panel (Detail §7.1).
        assertEquals(listOf(true, false, false), days.map { it.hasSets })
    }

    @Test
    fun pendingAndAllZeroSetsAreNotWorkouts() {
        f.log(BENCH, day(11, 2), 100.0, 5, pending = true)
        f.log(BENCH, day(11, 3))
        f.log(SQUAT, day(11, 4), 140.0, 5)
        f.log(BENCH, day(11, 4), 100.0, 5, pending = true)

        assertEquals(listOf(CalendarDay(day(11, 4), setOf(QUADS), false, false)), f.calendar.days(start, end))
        assertEquals(1, f.calendar.workoutCount())
    }

    @Test
    fun theRangeIsInclusive() {
        listOf(day(10, 31), day(11, 1), day(11, 30), day(12, 1)).forEach { f.log(BENCH, it, 100.0, 5) }
        assertEquals(listOf(day(11, 1), day(11, 30)), dates())
    }

    // Category filter

    @Test
    fun matchAnyShowsDaysWithAnyChosenCategory() {
        logWeek()
        assertEquals(listOf(day(11, 2), day(11, 3), day(11, 5)), dates(CalendarFilter(setOf(CHEST, BACK))))
    }

    @Test
    fun matchAllShowsDaysWithEveryChosenCategory() {
        logWeek()
        val filter = CalendarFilter(setOf(CHEST, QUADS), matchAllCategories = true)
        assertEquals(listOf(day(11, 2)), dates(filter))
    }

    @Test
    fun aFilteredDayStillShowsEveryCategoryTrained() {
        logWeek()
        val days = f.calendar.days(start, end, CalendarFilter(setOf(BACK)))
        assertEquals(listOf(CalendarDay(day(11, 5), setOf(BACK, CHEST), false, false)), days)
    }

    @Test
    fun aFilterHidesDatesWithOnlyACommentOrTime() {
        logWeek()
        f.workoutComment(day(11, 9), "Rest day")
        assertEquals(listOf(day(11, 2), day(11, 3), day(11, 5)), dates(CalendarFilter(setOf(CHEST))))
    }

    // Exercise filter

    @Test
    fun anExerciseFilterShowsEveryCategoryOnAMatchingDay() {
        // US4 scenario 3.
        logWeek()
        val days = f.calendar.days(start, end, CalendarFilter(exercise = ExerciseCriteria(SQUAT)))
        assertEquals(
            listOf(
                CalendarDay(day(11, 2), setOf(CHEST, QUADS), false, false),
                CalendarDay(day(11, 4), setOf(QUADS), false, false),
            ),
            days,
        )
    }

    @Test
    fun weightAndRepsCriteriaMustHoldOnTheSameSet() {
        f.log(SQUAT, day(11, 2), 150.0, 3)
        f.log(SQUAT, day(11, 2), 100.0, 8)
        f.log(SQUAT, day(11, 3), 150.0, 5)
        val heavyFives = ExerciseCriteria(
            SQUAT,
            weightKg = SetCriterion(Comparison.AT_LEAST, 150.0),
            reps = SetCriterion(Comparison.AT_LEAST, 5.0),
        )
        assertEquals(listOf(day(11, 3)), dates(CalendarFilter(exercise = heavyFives)))
    }

    @Test
    fun exactlyAtLeastAtMostAndAny() {
        f.log(SQUAT, day(11, 2), 140.0, 5)
        f.log(SQUAT, day(11, 3), 150.0, 5)
        f.log(SQUAT, day(11, 4), 160.0, 5)
        fun weight(comparison: Comparison, kg: Double = 150.0) =
            dates(CalendarFilter(exercise = ExerciseCriteria(SQUAT, weightKg = SetCriterion(comparison, kg))))

        assertEquals(listOf(day(11, 3)), weight(Comparison.EXACTLY))
        assertEquals(listOf(day(11, 3), day(11, 4)), weight(Comparison.AT_LEAST))
        assertEquals(listOf(day(11, 2), day(11, 3)), weight(Comparison.AT_MOST))
        assertEquals(listOf(day(11, 2), day(11, 3), day(11, 4)), weight(Comparison.ANY))
    }

    @Test
    fun weightsCompareToTwoDecimals() {
        f.log(BENCH, day(11, 2), 225 / 2.20462, 5) // 225 lbs, stored unrounded: 102.06 kg
        val exactly = ExerciseCriteria(BENCH, weightKg = SetCriterion(Comparison.EXACTLY, 102.06))
        assertEquals(listOf(day(11, 2)), dates(CalendarFilter(exercise = exactly)))
    }

    @Test
    fun distancesCompareInMetresAcrossUnits() {
        f.log(TREADMILL, day(11, 2), distance = 5.0, unit = DistanceUnit.KILOMETRES, seconds = 1_500)
        f.log(TREADMILL, day(11, 3), distance = 3.0, unit = DistanceUnit.MILES, seconds = 1_500)
        fun distance(comparison: Comparison, metres: Double): List<LocalDate> {
            val criteria = ExerciseCriteria(TREADMILL, distanceMetres = SetCriterion(comparison, metres))
            return dates(CalendarFilter(exercise = criteria))
        }

        assertEquals(listOf(day(11, 2)), distance(Comparison.EXACTLY, 5_000.0))
        assertEquals(listOf(day(11, 3)), distance(Comparison.AT_MOST, 4_900.0))
    }

    @Test
    fun durationsCompareInSeconds() {
        f.log(PLANK, day(11, 2), seconds = 60)
        f.log(PLANK, day(11, 3), seconds = 95)
        val long = ExerciseCriteria(PLANK, durationSeconds = SetCriterion(Comparison.AT_LEAST, 90.0))
        assertEquals(listOf(day(11, 3)), dates(CalendarFilter(exercise = long)))
    }

    @Test
    fun pendingSetsNeverMatchAnExerciseFilter() {
        f.log(SQUAT, day(11, 2), 200.0, 5, pending = true)
        f.log(SQUAT, day(11, 2), 100.0, 5)
        val heavy = ExerciseCriteria(SQUAT, weightKg = SetCriterion(Comparison.AT_LEAST, 150.0))
        assertEquals(emptyList(), dates(CalendarFilter(exercise = heavy)))
    }

    @Test
    fun categoryAndExerciseFiltersMustBothPass() {
        logWeek()
        val filter = CalendarFilter(setOf(CHEST), exercise = ExerciseCriteria(SQUAT))
        assertEquals(listOf(day(11, 2)), dates(filter))
    }

    // Workout count and navigation

    @Test
    fun theWorkoutCountIsDatesWithSetsThatPassTheFilter() {
        logWeek()
        f.log(DEADLIFT, day(10, 15), 180.0, 3) // outside any month shown: the count is the whole history
        f.workoutComment(day(11, 9), "Rest day")
        f.workoutTime(day(11, 10), "18:00", "19:00")

        assertEquals(5, f.calendar.workoutCount(), "comment- and time-only dates are not workouts")
        assertEquals(2, f.calendar.workoutCount(CalendarFilter(setOf(BACK))))
        assertEquals(2, f.calendar.workoutCount(CalendarFilter(exercise = ExerciseCriteria(SQUAT))))
    }

    @Test
    fun previousAndNextFindTheNearestEventDate() {
        logWeek()
        f.workoutComment(day(11, 9), "Rest day")

        assertEquals(day(11, 5), f.calendar.previousEventDate(day(11, 9)))
        assertEquals(day(11, 9), f.calendar.nextEventDate(day(11, 5)))
        assertNull(f.calendar.nextEventDate(day(11, 9)))
        assertNull(f.calendar.previousEventDate(day(11, 2)))
        assertEquals(
            listOf(day(11, 2), day(11, 3), day(11, 4), day(11, 5), day(11, 9)),
            f.calendar.eventDates(),
        )
    }

    @Test
    fun withAFilterNavigationSkipsDatesThatDoNotMatch() {
        logWeek()
        f.workoutComment(day(11, 9), "Rest day")
        val back = CalendarFilter(setOf(BACK))
        assertEquals(listOf(day(11, 5)), f.calendar.eventDates(back))
        assertEquals(day(11, 5), f.calendar.nextEventDate(day(11, 2), back))
        assertNull(f.calendar.nextEventDate(day(11, 5), back))
    }

    // Copy Previous Workout (Detail §4.1)

    @Test
    fun thePreviousWorkoutIsTheLatestEarlierDateWithCountedSets() {
        logWeek()
        f.workoutComment(day(11, 8), "Rest day")
        f.log(BENCH, day(11, 9), 100.0, 5, pending = true)
        f.log(SQUAT, day(11, 10))

        assertEquals(day(11, 5), f.calendar.previousWorkoutDate(day(11, 12)))
        assertEquals(day(11, 4), f.calendar.previousWorkoutDate(day(11, 5)))
        assertNull(f.calendar.previousWorkoutDate(day(11, 2)))
    }

    /** Nov 2 chest and quads; Nov 3 chest; Nov 4 quads; Nov 5 back and chest. */
    private fun logWeek() {
        f.log(BENCH, day(11, 2), 100.0, 5)
        f.log(SQUAT, day(11, 2), 140.0, 5)
        f.log(BENCH, day(11, 3), 100.0, 5)
        f.log(SQUAT, day(11, 4), 140.0, 5)
        f.log(DEADLIFT, day(11, 5), 180.0, 3)
        f.log(BENCH, day(11, 5), 100.0, 5)
    }
}
