package app.liftmatrix.core.data

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToOneOrNull
import app.liftmatrix.core.format.Timestamps
import app.liftmatrix.db.LiftMatrixDb
import app.liftmatrix.db.WorkoutTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime

/** A date's workout time: start and end, either of which may be missing while a timer runs. */
data class WorkoutTimes(val start: LocalDateTime?, val end: LocalDateTime?)

/**
 * `WorkoutTime` (Detail §4.6, data-model.md WorkoutTime): one row per date. Saving inserts or replaces the date's row;
 * the workout timer saves through here when it stops, and so does the workout time dialog.
 */
class WorkoutTimeRepository(private val database: LiftMatrixDb) {
    fun forDate(date: LocalDate): WorkoutTimes? =
        database.workoutTimeQueries.selectForDate(date.toString()).executeAsOneOrNull()?.toTimes()

    /** [forDate], re-emitted whenever workout times change. */
    fun observe(date: LocalDate): Flow<WorkoutTimes?> =
        database.workoutTimeQueries.selectForDate(date.toString()).asFlow().mapToOneOrNull(Dispatchers.IO)
            .map { it?.toTimes() }

    /** The date's workout time becomes [times], replacing any it had. */
    fun save(date: LocalDate, times: WorkoutTimes) {
        database.workoutTimeQueries.upsert(
            date.toString(),
            times.start?.let(Timestamps::format),
            times.end?.let(Timestamps::format),
        )
    }

    /** Removes the date's workout time, if it has one. */
    fun delete(date: LocalDate) {
        database.workoutTimeQueries.deleteForDate(date.toString())
    }

    private fun WorkoutTime.toTimes() = WorkoutTimes(Timestamps.parse(start_date_time), Timestamps.parse(end_date_time))
}
