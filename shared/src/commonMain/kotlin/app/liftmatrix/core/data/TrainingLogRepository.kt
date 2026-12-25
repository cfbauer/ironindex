package app.liftmatrix.core.data

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.liftmatrix.core.db.Transactions
import app.liftmatrix.core.model.CommentOwnerType
import app.liftmatrix.core.model.DistanceUnit
import app.liftmatrix.core.model.LoggedSet
import app.liftmatrix.core.model.SetValues
import app.liftmatrix.db.LiftMatrixDb
import app.liftmatrix.db.Training_log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.datetime.LocalDate

/**
 * Reads and writes `training_log` rows (data-model.md). Values are stored exactly as given: weight in kilograms
 * (converted from pounds by the caller, without rounding, so a weight typed in pounds reads back the same), distance
 * in its own unit, never unit 0. Deletes remove the sets' comments in the same transaction (research R3).
 */
// One cohesive repository over training_log: reads, observes and writes, all with the same row mapping.
@Suppress("TooManyFunctions")
class TrainingLogRepository(
    private val database: LiftMatrixDb,
    private val transactions: Transactions,
) {
    private val queries get() = database.trainingLogQueries

    /** Every set on [date], exercises in position order (minimum id), sets by id (Detail §4.3). */
    fun daySets(date: LocalDate): List<LoggedSet> =
        queries.selectDay(date.toString()).executeAsList().map { it.toModel() }

    /** [daySets], re-emitted whenever `training_log` changes. */
    fun observeDay(date: LocalDate): Flow<List<LoggedSet>> =
        queries.selectDay(date.toString()).asFlow().mapToList(Dispatchers.IO).map { rows -> rows.map { it.toModel() } }

    /**
     * Dates with data for Home's "skip empty dates" mode (Detail §4.1): training sets, a workout comment or a workout
     * time. Measurement records join when the body tracker ships.
     */
    fun observeDatesWithData(): Flow<Set<LocalDate>> = combine(
        queries.datesWithSets().asFlow().mapToList(Dispatchers.IO),
        database.workoutCommentQueries.datesWithComment().asFlow().mapToList(Dispatchers.IO),
        database.workoutTimeQueries.datesWithTime().asFlow().mapToList(Dispatchers.IO),
    ) { sets, comments, times -> (sets + comments + times).map(LocalDate::parse).toSet() }

    /** One exercise's sets on [date], kept current: the Track tab. */
    fun observeExerciseDay(exerciseId: Long, date: LocalDate): Flow<List<LoggedSet>> =
        queries.selectExerciseDay(exerciseId, date.toString()).asFlow().mapToList(Dispatchers.IO)
            .map { rows -> rows.map { it.toModel() } }

    /** One exercise's history, newest date first, kept current: the History tab. */
    fun observeExerciseHistory(exerciseId: Long): Flow<List<LoggedSet>> =
        queries.selectExerciseHistory(exerciseId).asFlow().mapToList(Dispatchers.IO)
            .map { rows -> rows.map { it.toModel() } }

    fun exerciseDaySets(exerciseId: Long, date: LocalDate): List<LoggedSet> =
        queries.selectExerciseDay(exerciseId, date.toString()).executeAsList().map { it.toModel() }

    /** Newest date first, sets in order within a date. */
    fun exerciseHistory(exerciseId: Long): List<LoggedSet> =
        queries.selectExerciseHistory(exerciseId).executeAsList().map { it.toModel() }

    fun setById(id: Long): LoggedSet? = queries.selectById(id).executeAsOneOrNull()?.toModel()

    /** The sets on [date] that count: neither pending nor all-zero (FR-061), in id order. */
    fun countedSets(date: LocalDate): List<LoggedSet> =
        queries.selectCountedSetsOnDate(date.toString()).executeAsList().map { it.toModel() }

    /** The prefill source: first non-zero, non-pending set of the exercise's most recent real day (Detail §4.2). */
    fun firstRealSetOfLatestDay(exerciseId: Long): LoggedSet? =
        queries.selectFirstRealSetOfLatestDay(exerciseId).executeAsOneOrNull()?.toModel()

    @Suppress("LongParameterList")
    fun insert(
        exerciseId: Long,
        date: LocalDate,
        values: SetValues,
        isPending: Boolean = false,
        timerAutoStart: Boolean = false,
        routineSetId: Long? = null,
    ): Long = transactions.write {
        queries.insert(
            exercise_id = exerciseId,
            date = date.toString(),
            metric_weight = values.metricWeight,
            reps = values.reps,
            unit = values.distanceUnit.id,
            distance = values.distance,
            duration_seconds = values.durationSeconds,
            routine_section_exercise_set_id = routineSetId,
            timer_auto_start = timerAutoStart,
            is_personal_record = false,
            is_complete = false,
            is_pending_update = isPending,
        )
        queries.lastInsertedId().executeAsOne()
    }

    /** New values for a set; it is no longer pending. Optionally clears `timer_auto_start` (Detail §4.2). */
    fun updateValues(id: Long, values: SetValues, clearTimerAutoStart: Boolean) {
        transactions.write {
            queries.updateValues(
                metricWeight = values.metricWeight,
                reps = values.reps,
                unit = values.distanceUnit.id,
                distance = values.distance,
                durationSeconds = values.durationSeconds,
                id = id,
            )
            if (clearTimerAutoStart) queries.clearTimerAutoStart(id)
        }
    }

    fun setComplete(id: Long, complete: Boolean) {
        queries.updateComplete(complete, id)
    }

    /** Deletes the set and its comment together. Returns the deleted set, or null if there was none. */
    fun delete(id: Long): LoggedSet? = transactions.write {
        val set = queries.selectById(id).executeAsOneOrNull()?.toModel()
        if (set != null) {
            database.commentQueries.deleteForOwner(CommentOwnerType.SET, id)
            queries.deleteById(id)
        }
        set
    }

    /** Deletes all of an exercise's sets on [date] with their comments. Returns what was deleted. */
    fun deleteExerciseOnDate(exerciseId: Long, date: LocalDate): List<LoggedSet> = transactions.write {
        val sets = queries.selectExerciseDay(exerciseId, date.toString()).executeAsList().map { it.toModel() }
        sets.forEach { database.commentQueries.deleteForOwner(CommentOwnerType.SET, it.id) }
        queries.deleteExerciseOnDate(exerciseId, date.toString())
        sets
    }
}

/** Database row to domain set. */
internal fun Training_log.toModel(): LoggedSet = LoggedSet(
    id = _id,
    exerciseId = exercise_id,
    date = LocalDate.parse(date),
    values = SetValues(
        metricWeight = metric_weight,
        reps = reps,
        distance = distance,
        distanceUnit = DistanceUnit.fromId(unit),
        durationSeconds = duration_seconds,
    ),
    routineSetId = routine_section_exercise_set_id,
    timerAutoStart = timer_auto_start,
    isPersonalRecord = is_personal_record,
    isComplete = is_complete,
    isPending = is_pending_update,
)
