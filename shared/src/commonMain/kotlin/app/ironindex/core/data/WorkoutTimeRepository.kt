package app.ironindex.core.data

import app.ironindex.db.IronIndexDb
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime

/** A date's workout time: start and end, either of which may be missing while a timer runs. */
data class WorkoutTimes(val start: LocalDateTime?, val end: LocalDateTime?)

/** Read side of `WorkoutTime` (Detail §4.6). The timer and the time dialog arrive with User Story 7. */
class WorkoutTimeRepository(private val database: IronIndexDb) {
    fun forDate(date: LocalDate): WorkoutTimes? =
        database.workoutTimeQueries.selectForDate(date.toString()).executeAsOneOrNull()?.let {
            WorkoutTimes(parseTimestamp(it.start_date_time), parseTimestamp(it.end_date_time))
        }

    /** Stored `yyyy-MM-dd HH:mm:ss` (Detail §3.2) to a local date-time. */
    private fun parseTimestamp(text: String?): LocalDateTime? =
        text?.takeIf { it.length >= TIMESTAMP_LENGTH }?.let { LocalDateTime.parse(it.replace(' ', 'T')) }

    private companion object {
        const val TIMESTAMP_LENGTH = 19
    }
}
