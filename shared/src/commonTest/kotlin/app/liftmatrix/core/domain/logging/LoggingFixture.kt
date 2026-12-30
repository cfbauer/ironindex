package app.liftmatrix.core.domain.logging

import app.liftmatrix.core.data.CommentRepository
import app.liftmatrix.core.data.TrainingLogRepository
import app.liftmatrix.core.db.AtomicityHarness
import app.liftmatrix.core.db.OrphanAudit
import app.liftmatrix.core.domain.records.PersonalRecordHook
import app.liftmatrix.core.model.DistanceUnit
import app.liftmatrix.core.model.LoggedSet
import app.liftmatrix.core.model.SetValues
import app.liftmatrix.core.platform.FakeClock
import kotlinx.datetime.LocalDate

/** Seeded exercise ids used by the logging tests (docs/seed-data.md). */
object Seeded {
    const val PUSHDOWN = 21L
    const val BENCH = 37L
    const val DUMBBELL_BENCH = 38L
    const val SQUAT = 65L
    const val HANGING_LEG_RAISE = 91L
    const val PLANK = 92L
    const val TREADMILL = 99L
    const val SLED_DRAG = 102L
}

/** Records personal-record hook calls instead of computing records; the records tests use the real tracker. */
class RecordingRecordHook : PersonalRecordHook {
    val saved = mutableListOf<LoggedSet>()
    val changed = mutableListOf<Set<Long>>()

    override fun afterSetSaved(set: LoggedSet) {
        saved += set
    }

    override fun afterExercisesChanged(exerciseIds: Set<Long>) {
        changed += exerciseIds
    }
}

/** An in-memory seeded database with the logging services wired the way the app wires them. */
class LoggingFixture {
    val harness = AtomicityHarness()
    val database = harness.database
    val transactions = harness.transactions
    val clock = FakeClock()
    val records = RecordingRecordHook()
    val trainingLog = TrainingLogRepository(database, transactions)
    val comments = CommentRepository(database, transactions, clock)
    val lifecycle = SetLifecycle(trainingLog, transactions, records)
    val ordering = Ordering(database, transactions, records)
    val dayActions = DayActions(database, transactions, records)

    fun log(
        exerciseId: Long,
        date: LocalDate,
        weight: Double = 0.0,
        reps: Int = 0,
        distance: Double = 0.0,
        unit: DistanceUnit = DistanceUnit.METRES,
        seconds: Long = 0,
        pending: Boolean = false,
        timerAutoStart: Boolean = pending,
    ): Long = trainingLog.insert(
        exerciseId = exerciseId,
        date = date,
        values = SetValues(weight, reps, distance, unit, seconds),
        isPending = pending,
        timerAutoStart = timerAutoStart,
    )

    fun assertNoOrphans() = OrphanAudit.assertNoOrphans(harness.driver)

    companion object {
        val TODAY = LocalDate(2026, 11, 28)
        val YESTERDAY = LocalDate(2026, 11, 27)
        val LAST_WEEK = LocalDate(2026, 11, 21)
    }
}
