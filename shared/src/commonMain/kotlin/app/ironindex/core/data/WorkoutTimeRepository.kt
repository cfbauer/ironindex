package app.ironindex.core.data

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToOneOrNull
import app.ironindex.core.format.Timestamps
import app.ironindex.db.IronIndexDb
import app.ironindex.db.WorkoutTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime

/** A date's workout time: start and end, either of which may be missing while a timer runs. */
data class WorkoutTimes(val start: LocalDateTime?, val end: LocalDateTime?)

/** Read side of `WorkoutTime` (Detail §4.6). The timer and the time dialog arrive with User Story 7. */
class WorkoutTimeRepository(private val database: IronIndexDb) {
    fun forDate(date: LocalDate): WorkoutTimes? =
        database.workoutTimeQueries.selectForDate(date.toString()).executeAsOneOrNull()?.toTimes()

    /** [forDate], re-emitted whenever workout times change. */
    fun observe(date: LocalDate): Flow<WorkoutTimes?> =
        database.workoutTimeQueries.selectForDate(date.toString()).asFlow().mapToOneOrNull(Dispatchers.IO)
            .map { it?.toTimes() }

    private fun WorkoutTime.toTimes() = WorkoutTimes(Timestamps.parse(start_date_time), Timestamps.parse(end_date_time))
}
