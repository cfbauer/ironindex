package app.liftmatrix.core.format

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

/** The day title on Home and in the workout sheet (Detail §4.1). */
class DateTitleTest {
    private val today = LocalDate(2026, 11, 28)

    @Test
    fun todayYesterdayAndTomorrow() {
        assertEquals(DateTitle.Today, DateTitle.of(today, today))
        assertEquals(DateTitle.Yesterday, DateTitle.of(LocalDate(2026, 11, 27), today))
        assertEquals(DateTitle.Tomorrow, DateTitle.of(LocalDate(2026, 11, 29), today))
    }

    @Test
    fun otherDatesThisYearOmitTheYear() {
        listOf(LocalDate(2026, 11, 26), LocalDate(2026, 1, 1), LocalDate(2026, 12, 31)).forEach { date ->
            assertEquals(DateTitle.Date(date, includeYear = false), DateTitle.of(date, today))
        }
    }

    @Test
    fun datesInOtherYearsIncludeTheYear() {
        listOf(LocalDate(2025, 12, 31), LocalDate(2027, 1, 1)).forEach { date ->
            assertEquals(DateTitle.Date(date, includeYear = true), DateTitle.of(date, today))
        }
    }

    @Test
    fun relativeTitlesCrossYearBoundaries() {
        val newYearsDay = LocalDate(2027, 1, 1)
        assertEquals(DateTitle.Yesterday, DateTitle.of(LocalDate(2026, 12, 31), newYearsDay))
        assertEquals(DateTitle.Tomorrow, DateTitle.of(LocalDate(2027, 1, 1), LocalDate(2026, 12, 31)))
    }
}
