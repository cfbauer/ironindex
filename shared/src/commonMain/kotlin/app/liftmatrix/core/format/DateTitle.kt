package app.liftmatrix.core.format

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus

/**
 * Which title a day gets on Home and in the workout sheet (Detail §4.1): *Today*, *Yesterday*, *Tomorrow*, or the
 * date as `EEEE, MMMM d`, with the year when it isn't the current year.
 *
 * This decides only which title applies. The words and the date pattern come from the platform's string resources
 * and locale (FR-005), so they stay out of shared code.
 */
sealed interface DateTitle {
    data object Today : DateTitle
    data object Yesterday : DateTitle
    data object Tomorrow : DateTitle
    data class Date(val date: LocalDate, val includeYear: Boolean) : DateTitle

    companion object {
        private val ONE_DAY = DatePeriod(days = 1)

        fun of(date: LocalDate, today: LocalDate): DateTitle = when (date) {
            today -> Today
            today.minus(ONE_DAY) -> Yesterday
            today.plus(ONE_DAY) -> Tomorrow
            else -> Date(date, includeYear = date.year != today.year)
        }
    }
}
