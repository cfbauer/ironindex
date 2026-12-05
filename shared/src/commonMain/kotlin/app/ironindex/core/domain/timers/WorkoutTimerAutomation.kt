package app.ironindex.core.domain.timers

import kotlinx.datetime.LocalDate

/**
 * The workout timer's automatic start, run after sets are added to a date (Detail §4.6, §6): applying a routine calls
 * it once the new sets are committed. The workout timer (T137) implements it with the auto-start rules; until then
 * [None] is bound and nothing starts.
 */
fun interface WorkoutTimerAutomation {
    suspend fun afterSetsAdded(date: LocalDate)

    companion object {
        val None: WorkoutTimerAutomation = WorkoutTimerAutomation {}
    }
}
