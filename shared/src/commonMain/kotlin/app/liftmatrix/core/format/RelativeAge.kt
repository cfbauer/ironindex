package app.liftmatrix.core.format

import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil

/**
 * "Last used" in the exercise list (Detail §5): *Never*, *Today*, *Yesterday*, or N days, weeks (of 7 days), months
 * (of 30 days) or years (of 365 days) ago. Only which wording applies is decided here; the words come from string
 * resources.
 */
sealed interface RelativeAge {
    data object Never : RelativeAge
    data object Today : RelativeAge
    data object Yesterday : RelativeAge
    data class Ago(val unit: Unit, val count: Int) : RelativeAge

    enum class Unit { DAYS, WEEKS, MONTHS, YEARS }

    companion object {
        private const val DAYS_PER_WEEK = 7
        private const val DAYS_PER_MONTH = 30
        private const val DAYS_PER_YEAR = 365

        fun of(lastUsed: LocalDate?, today: LocalDate): RelativeAge {
            val days = lastUsed?.daysUntil(today)
            return when {
                days == null -> Never
                days <= 0 -> Today
                days == 1 -> Yesterday
                days < DAYS_PER_WEEK -> Ago(Unit.DAYS, days)
                days < DAYS_PER_MONTH -> Ago(Unit.WEEKS, days / DAYS_PER_WEEK)
                days < DAYS_PER_YEAR -> Ago(Unit.MONTHS, days / DAYS_PER_MONTH)
                else -> Ago(Unit.YEARS, days / DAYS_PER_YEAR)
            }
        }
    }
}
