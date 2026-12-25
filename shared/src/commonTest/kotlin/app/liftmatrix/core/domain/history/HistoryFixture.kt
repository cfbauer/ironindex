package app.liftmatrix.core.domain.history

import app.liftmatrix.core.data.CommentRepository
import app.liftmatrix.core.data.TrainingLogRepository
import app.liftmatrix.core.data.WorkoutTimeRepository
import app.liftmatrix.core.db.AtomicityHarness
import app.liftmatrix.core.db.OrphanAudit
import app.liftmatrix.core.domain.records.PersonalRecordTracker
import app.liftmatrix.core.domain.records.Recompute
import app.liftmatrix.core.model.DistanceUnit
import app.liftmatrix.core.model.LoggedSet
import app.liftmatrix.core.model.SetValues
import app.liftmatrix.core.platform.FakeClock
import kotlinx.datetime.LocalDate

/** An in-memory seeded database with the history services and the real personal-record tracker. */
class HistoryFixture {
    val harness = AtomicityHarness()
    val database = harness.database
    val transactions = harness.transactions
    val trainingLog = TrainingLogRepository(database, transactions)
    val comments = CommentRepository(database, transactions, FakeClock())
    val times = WorkoutTimeRepository(database)
    val records = PersonalRecordTracker(database, Recompute(database, transactions)) { true }
    val copy = CopyWorkout(database, transactions, records)
    val move = MoveWorkout(database, transactions, records)
    val deleteHistory = DeleteHistory(database, transactions, records)
    val calendar = CalendarQueries(database)

    @Suppress("LongParameterList")
    fun log(
        exerciseId: Long,
        date: LocalDate,
        weight: Double = 0.0,
        reps: Int = 0,
        distance: Double = 0.0,
        unit: DistanceUnit = DistanceUnit.METRES,
        seconds: Long = 0,
        pending: Boolean = false,
    ): Long = trainingLog.insert(
        exerciseId = exerciseId,
        date = date,
        values = SetValues(weight, reps, distance, unit, seconds),
        isPending = pending,
        timerAutoStart = pending,
    )

    fun markRecord(setId: Long) = database.trainingLogQueries.updatePersonalRecord(true, setId)

    fun setComment(setId: Long, text: String) = comments.saveSetComment(setId, text)

    fun workoutComment(date: LocalDate, text: String) = comments.saveWorkoutComment(date, text)

    /** A workout time on [date] from [start] to [end], given as `HH:mm`. */
    fun workoutTime(date: LocalDate, start: String, end: String) {
        val (from, to) = stamps(date, start, end)
        database.workoutTimeQueries.upsert(date.toString(), from, to)
    }

    /** Every set on [date], exercises in position order, sets in id order (Detail §4.3). */
    fun day(date: LocalDate): List<LoggedSet> = trainingLog.daySets(date)

    fun timeOn(date: LocalDate): Pair<String?, String?>? =
        database.workoutTimeQueries.selectForDate(date.toString()).executeAsOneOrNull()
            ?.let { it.start_date_time to it.end_date_time }

    fun assertNoOrphans() = OrphanAudit.assertNoOrphans(harness.driver)

    companion object {
        // Seeded exercises and their categories (docs/seed-data.md).
        const val PUSHDOWN = 21L // Triceps
        const val EZ_BAR_CURL = 28L // Biceps
        const val BENCH = 37L // Chest
        const val DUMBBELL_BENCH = 38L // Chest
        const val DEADLIFT = 48L // Back
        const val SQUAT = 65L // Quads
        const val PLANK = 92L // Abs
        const val TREADMILL = 99L // Cardio

        const val TRICEPS = 2L
        const val BICEPS = 3L
        const val CHEST = 4L
        const val BACK = 5L
        const val QUADS = 6L
        const val ABS = 10L

        fun day(month: Int, day: Int): LocalDate = LocalDate(2026, month, day)

        /** Stored start and end timestamps on [date] for `HH:mm` clock times. */
        fun stamps(date: LocalDate, start: String, end: String): Pair<String, String> =
            "$date $start:00" to "$date $end:00"
    }
}
