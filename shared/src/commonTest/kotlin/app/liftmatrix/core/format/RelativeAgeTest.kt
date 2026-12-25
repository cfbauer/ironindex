package app.liftmatrix.core.format

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

/** "Last used" in the exercise list (Detail §5): Never, Today, Yesterday, N days / weeks / months / years ago. */
class RelativeAgeTest {
    private val today = LocalDate(2026, 11, 29)

    @Test
    fun neverTodayAndYesterday() {
        assertEquals(RelativeAge.Never, RelativeAge.of(null, today))
        assertEquals(RelativeAge.Today, RelativeAge.of(today, today))
        assertEquals(RelativeAge.Yesterday, RelativeAge.of(LocalDate(2026, 11, 28), today))
    }

    @Test
    fun daysThenWeeksOfSevenThenMonthsOfThirtyThenYearsOf365() {
        assertEquals(RelativeAge.Ago(RelativeAge.Unit.DAYS, 6), RelativeAge.of(LocalDate(2026, 11, 23), today))
        assertEquals(RelativeAge.Ago(RelativeAge.Unit.WEEKS, 1), RelativeAge.of(LocalDate(2026, 11, 22), today))
        assertEquals(RelativeAge.Ago(RelativeAge.Unit.WEEKS, 4), RelativeAge.of(LocalDate(2026, 10, 31), today))
        assertEquals(RelativeAge.Ago(RelativeAge.Unit.MONTHS, 1), RelativeAge.of(LocalDate(2026, 10, 30), today))
        assertEquals(RelativeAge.Ago(RelativeAge.Unit.MONTHS, 12), RelativeAge.of(LocalDate(2025, 11, 30), today))
        assertEquals(RelativeAge.Ago(RelativeAge.Unit.YEARS, 1), RelativeAge.of(LocalDate(2025, 11, 29), today))
        assertEquals(RelativeAge.Ago(RelativeAge.Unit.YEARS, 3), RelativeAge.of(LocalDate(2023, 11, 1), today))
    }

    @Test
    fun aFutureDateCountsAsToday() {
        assertEquals(RelativeAge.Today, RelativeAge.of(LocalDate(2026, 12, 5), today))
    }
}
