package app.ironindex.core.data

import app.ironindex.core.format.Timestamps
import app.ironindex.db.IronIndexDb
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime

/** A date's workout time: start and end, either of which may be missing while a timer runs. */
data class WorkoutTimes(val start: LocalDateTime?, val end: LocalDateTime?)

/** Read side of `WorkoutTime` (Detail §4.6). The timer and the time dialog arrive with User Story 7. */
class WorkoutTimeRepository(private val database: IronIndexDb) {
    fun forDate(date: LocalDate): WorkoutTimes? =
        database.workoutTimeQueries.selectForDate(date.toString()).executeAsOneOrNull()?.let {
            WorkoutTimes(Timestamps.parse(it.start_date_time), Timestamps.parse(it.end_date_time))
        }
}
