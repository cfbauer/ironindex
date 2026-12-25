package app.liftmatrix.core.domain.records

import app.liftmatrix.core.data.TrainingLogRepository
import app.liftmatrix.core.db.AtomicityHarness
import app.liftmatrix.core.domain.exercises.TypeChange
import app.liftmatrix.core.domain.history.MoveOptions
import app.liftmatrix.core.domain.history.MoveWorkout
import app.liftmatrix.core.domain.logging.DayActions
import app.liftmatrix.core.domain.logging.SaveResult
import app.liftmatrix.core.domain.logging.SetLifecycle
import app.liftmatrix.core.model.DistanceUnit
import app.liftmatrix.core.model.ExerciseType
import app.liftmatrix.core.model.SetValues
import kotlinx.datetime.LocalDate

/** An in-memory seeded database with the real personal-record tracker wired the way the app wires it. */
class RecordsFixture {
    val harness = AtomicityHarness()
    val database = harness.database
    val transactions = harness.transactions

    /** The `track_personal_records` preference. */
    var tracking = true
    val recompute = Recompute(database, transactions)
    val tracker = PersonalRecordTracker(database, recompute) { tracking }
    val trainingLog = TrainingLogRepository(database, transactions)
    val lifecycle = SetLifecycle(trainingLog, transactions, tracker)
    val dayActions = DayActions(database, transactions, tracker)
    val typeChange = TypeChange(database, transactions, tracker)

    /** Saves a set the way the Track tab does, with the exercise's type from the database. Returns its id. */
    fun save(exerciseId: Long, date: LocalDate, values: SetValues, selectedSetId: Long? = null): Long {
        val result = lifecycle.save(exerciseId, typeOf(exerciseId), date, values, selectedSetId)
        return (result as SaveResult.Saved).setId
    }

    fun save(
        exerciseId: Long,
        date: LocalDate,
        weight: Double = 0.0,
        reps: Int = 0,
        distance: Double = 0.0,
        unit: DistanceUnit = DistanceUnit.METRES,
        seconds: Long = 0,
    ): Long = save(exerciseId, date, SetValues(weight, reps, distance, unit, seconds))

    /** A row written straight to the table, with no personal-record update (a pending set, an imported row). */
    fun insert(exerciseId: Long, date: LocalDate, values: SetValues, pending: Boolean = false): Long =
        trainingLog.insert(exerciseId, date, values, isPending = pending, timerAutoStart = pending)

    /** Sets the type without the type-change cascade, for an exercise with no sets yet. */
    fun setType(exerciseId: Long, type: ExerciseType) {
        database.exerciseQueries.updateType(type.id, exerciseId)
    }

    fun typeOf(exerciseId: Long): ExerciseType =
        ExerciseType.fromId(database.exerciseQueries.selectById(exerciseId).executeAsOne().exercise_type_id)

    val moveWorkout = MoveWorkout(database, transactions, tracker)

    /** Moves one set to [date] with Move workout (Detail §7): it keeps its id and the exercise is recomputed. */
    fun move(setId: Long, date: LocalDate) {
        moveWorkout.move(trainingLog.setById(setId)!!.date, date, listOf(setId), MoveOptions())
    }

    fun flagged(exerciseId: Long): Set<Long> =
        trainingLog.exerciseHistory(exerciseId).filter { it.isPersonalRecord }.map { it.id }.toSet()

    fun isRecord(setId: Long): Boolean = trainingLog.setById(setId)!!.isPersonalRecord

    fun markRecord(setId: Long, isRecord: Boolean = true) {
        database.trainingLogQueries.updatePersonalRecord(isRecord, setId)
    }

    companion object {
        // Seeded exercises (docs/seed-data.md).
        const val BENCH = 37L
        const val DUMBBELL_BENCH = 38L
        const val SQUAT = 65L
        const val HANGING_LEG_RAISE = 91L
        const val PLANK = 92L
        const val TREADMILL = 99L
        const val OUTDOOR_RUNNING = 100L
        const val SLED_DRAG = 102L

        fun day(month: Int, day: Int): LocalDate = LocalDate(2026, month, day)
    }
}
