package app.liftmatrix.core.domain.routines

import app.liftmatrix.core.data.NameSaveResult
import app.liftmatrix.core.data.RoutineRepository
import app.liftmatrix.core.data.RoutineSetDraft
import app.liftmatrix.core.data.SetsSaveResult
import app.liftmatrix.core.data.TrainingLogRepository
import app.liftmatrix.core.db.AtomicityHarness
import app.liftmatrix.core.db.OrphanAudit
import app.liftmatrix.core.domain.logging.SetLifecycle
import app.liftmatrix.core.domain.records.PersonalRecordTracker
import app.liftmatrix.core.domain.records.Recompute
import app.liftmatrix.core.model.DistanceUnit
import app.liftmatrix.core.model.LoggedSet
import app.liftmatrix.core.model.PopulateSetsType
import app.liftmatrix.core.model.SetValues
import kotlinx.datetime.LocalDate

/** An in-memory seeded database with the routine services and the real personal-record tracker. */
class RoutineFixture {
    val harness = AtomicityHarness()
    val database = harness.database
    val transactions = harness.transactions
    val trainingLog = TrainingLogRepository(database, transactions)
    val records = PersonalRecordTracker(database, Recompute(database, transactions)) { true }
    val lifecycle = SetLifecycle(trainingLog, transactions, records)
    val routines = RoutineRepository(database, transactions)
    val apply = ApplyRoutine(database, transactions, records)

    fun routine(name: String = "Push Pull Legs", notes: String? = null): Long =
        (routines.create(name, notes) as NameSaveResult.Saved).id

    fun day(routineId: Long, name: String = "Day A"): Long =
        (routines.addDay(routineId, name) as NameSaveResult.Saved).id

    /** Adds [exerciseId] to [sectionId] and returns the new entry's id. */
    fun entry(sectionId: Long, exerciseId: Long): Long = routines.addExercises(sectionId, listOf(exerciseId)).single()

    /** Makes [entryId] a predefined-sets entry with [sets]; returns the predefined sets' ids in order. */
    fun predefined(entryId: Long, vararg sets: SetValues): List<Long> {
        val result = routines.saveSets(
            entryId,
            PopulateSetsType.PREDEFINED_SETS,
            sets.map { RoutineSetDraft(values = it) },
        )
        check(result == SetsSaveResult.Saved)
        return routines.sets(entryId).map { it.id }
    }

    fun copyPrevious(entryId: Long) {
        check(routines.saveSets(entryId, PopulateSetsType.COPY_PREVIOUS_WORKOUT, emptyList()) == SetsSaveResult.Saved)
    }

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
        routineSetId: Long? = null,
    ): Long = trainingLog.insert(
        exerciseId = exerciseId,
        date = date,
        values = SetValues(weight, reps, distance, unit, seconds),
        isPending = pending,
        timerAutoStart = pending,
        routineSetId = routineSetId,
    )

    fun dayOf(date: LocalDate): List<LoggedSet> = trainingLog.daySets(date)

    fun assertNoOrphans() = OrphanAudit.assertNoOrphans(harness.driver)

    companion object {
        // Seeded exercises (docs/seed-data.md).
        const val BENCH = 37L // Weight and reps
        const val DEADLIFT = 48L // Weight and reps
        const val SQUAT = 65L // Weight and reps
        const val PLANK = 92L // Time
        const val TREADMILL = 99L // Distance and time
        const val SLED_DRAG = 102L // Weight and distance

        val TODAY = LocalDate(2026, 11, 28)
        val LAST_WEEK = LocalDate(2026, 11, 21)
        val TWO_WEEKS_AGO = LocalDate(2026, 11, 14)
    }
}
