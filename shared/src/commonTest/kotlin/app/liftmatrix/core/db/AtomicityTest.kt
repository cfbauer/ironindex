package app.liftmatrix.core.db

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import app.liftmatrix.core.backup.BackupData
import app.liftmatrix.core.backup.FitNotesFixture
import app.liftmatrix.core.backup.Identification
import app.liftmatrix.core.backup.MergeImporter
import app.liftmatrix.core.backup.RestoreRecovery
import app.liftmatrix.core.backup.RestoreResult
import app.liftmatrix.core.backup.RestoreService
import app.liftmatrix.core.backup.TestInstall
import app.liftmatrix.core.backup.backup
import app.liftmatrix.core.backup.bytes
import app.liftmatrix.core.backup.dataStore
import app.liftmatrix.core.backup.set
import app.liftmatrix.core.backup.sql
import app.liftmatrix.core.data.CategoryRepository
import app.liftmatrix.core.data.CommentRepository
import app.liftmatrix.core.data.ExerciseRepository
import app.liftmatrix.core.data.NameSaveResult
import app.liftmatrix.core.data.RoutineRepository
import app.liftmatrix.core.data.RoutineSetDraft
import app.liftmatrix.core.data.TrainingLogRepository
import app.liftmatrix.core.domain.exercises.TypeChange
import app.liftmatrix.core.domain.exercises.WeightUnitChange
import app.liftmatrix.core.domain.exercises.WeightUnitChangeMode.JUST_CHANGE_UNIT
import app.liftmatrix.core.domain.history.CopyOptions
import app.liftmatrix.core.domain.history.CopyWorkout
import app.liftmatrix.core.domain.history.DateRange
import app.liftmatrix.core.domain.history.DeleteHistory
import app.liftmatrix.core.domain.history.MoveOptions
import app.liftmatrix.core.domain.history.MoveWorkout
import app.liftmatrix.core.domain.logging.DayActions
import app.liftmatrix.core.domain.logging.Ordering
import app.liftmatrix.core.domain.logging.SetLifecycle
import app.liftmatrix.core.domain.records.PersonalRecordTracker
import app.liftmatrix.core.domain.records.Recompute
import app.liftmatrix.core.domain.routines.ApplyPlan
import app.liftmatrix.core.domain.routines.ApplyRoutine
import app.liftmatrix.core.model.DistanceUnit
import app.liftmatrix.core.model.ExerciseType
import app.liftmatrix.core.model.PopulateSetsType
import app.liftmatrix.core.model.SetValues
import app.liftmatrix.core.model.WeightUnitChoice
import app.liftmatrix.core.platform.FakeClock
import app.liftmatrix.core.platform.FakeNameResolver
import app.liftmatrix.core.platform.SwapCrash
import app.liftmatrix.core.prefs.PrefKeys
import app.liftmatrix.core.prefs.PreferenceStore
import app.liftmatrix.core.prefs.UnitSystem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import okio.FileSystem
import okio.ForwardingFileSystem
import okio.IOException
import okio.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * SC-007, Constitution II: every multi-step operation commits whole or not at all (T190).
 *
 * The database operations run on one seeded history with set and workout comments, workout times, a routine with
 * predefined sets, a goal, favourites and a bar, and with the real personal-record tracker, so the recalculation is
 * part of each operation. [AtomicityHarness.assertAtomic] fails each one at write statement 1, 2, 3… and checks that
 * every table is row-identical after each failure, until the operation completes.
 *
 * *Add workouts* is failed the same way at every statement of its merge, from a Lift Matrix and from a FitNotes backup.
 * Restore swaps files rather than rows, so it is stopped at each of its file steps instead, and at the swap itself, as
 * if the process died there; the next launch's recovery must then leave all of the old data or all of the restored
 * data, with matching settings, and no leftover files.
 */
class AtomicityTest {
    private val f = History()

    // --- Workouts on the calendar -------------------------------------------------------------------------------

    @Test
    fun copyingAWorkout() {
        val sets = f.setsOn(MONDAY)

        f.harness.assertAtomic { f.copy.copy(MONDAY, TARGET, sets, CopyOptions(true, true, true)) }

        assertEquals(sets.size, f.setsOn(TARGET).size)
        f.assertNoOrphans()
    }

    @Test
    fun movingSomeOfAWorkoutsSets() {
        val moving = f.setsOn(MONDAY).take(2)

        f.harness.assertAtomic { f.move.move(MONDAY, TARGET, moving, MoveOptions()) }

        assertEquals(moving, f.setsOn(TARGET))
        f.assertNoOrphans()
    }

    @Test
    fun movingAWholeWorkoutWithItsCommentAndTime() {
        val moving = f.setsOn(WEDNESDAY)

        f.harness.assertAtomic { f.move.move(WEDNESDAY, TARGET, moving, MoveOptions(true, true)) }

        assertEquals(moving, f.setsOn(TARGET))
        assertEquals("Arms", f.comments.workoutComment(TARGET))
        f.assertNoOrphans()
    }

    @Test
    fun deletingHistoryInARange() {
        f.harness.assertAtomic { f.deleteHistory.delete(DateRange(MONDAY, WEDNESDAY), exerciseIds = null) }

        assertEquals(emptyList(), f.setsOn(MONDAY) + f.setsOn(WEDNESDAY))
        f.assertNoOrphans()
    }

    // --- One day's log ------------------------------------------------------------------------------------------

    @Test
    fun reorderingExercises() {
        f.harness.assertAtomic { f.ordering.reorderExercises(MONDAY, listOf(TREADMILL, SQUAT, BENCH)) }

        assertEquals(listOf(TREADMILL, SQUAT, BENCH), f.trainingLog.daySets(MONDAY).map { it.exerciseId }.distinct())
        f.assertNoOrphans()
    }

    @Test
    fun reorderingSets() {
        val bench = f.trainingLog.daySets(MONDAY).filter { it.exerciseId == BENCH }.map { it.id }

        f.harness.assertAtomic { f.ordering.reorderSets(BENCH, MONDAY, bench.reversed()) }

        f.assertNoOrphans()
    }

    @Test
    fun replacingAnExercise() {
        val bench = f.trainingLog.daySets(MONDAY).filter { it.exerciseId == BENCH }.map { it.id }

        f.harness.assertAtomic {
            f.dayActions.replaceExercise(MONDAY, BENCH, DUMBBELL_BENCH, ExerciseType.WEIGHT_AND_REPS, bench)
        }

        assertEquals(setOf(DUMBBELL_BENCH), bench.map { f.trainingLog.setById(it)!!.exerciseId }.toSet())
        f.assertNoOrphans()
    }

    @Test
    fun deletingASetWithAComment() {
        f.harness.assertAtomic { f.lifecycle.delete(f.commentedSet) }

        assertEquals(null, f.trainingLog.setById(f.commentedSet))
        f.assertNoOrphans()
    }

    // --- Exercises and categories -------------------------------------------------------------------------------

    @Test
    fun deletingAnExerciseUsedEverywhere() {
        f.harness.assertAtomic { f.exercises.delete(BENCH) }

        assertEquals(0L, f.harness.driver.long("SELECT count(*) FROM training_log WHERE exercise_id = $BENCH"))
        f.assertNoOrphans()
    }

    @Test
    fun deletingACategory() {
        f.harness.assertAtomic { f.categories.delete(BICEPS) }

        assertEquals(0L, f.harness.driver.long("SELECT count(*) FROM exercise WHERE category_id = $BICEPS"))
        f.assertNoOrphans()
    }

    @Test
    fun changingAnExercisesType() {
        f.harness.assertAtomic { f.typeChange.apply(BENCH, ExerciseType.DISTANCE) }

        f.assertNoOrphans()
    }

    @Test
    fun changingAnExercisesWeightUnitAndKeepingTheNumbers() {
        f.harness.assertAtomic {
            f.unitChange.apply(BENCH, WeightUnitChoice.IMPERIAL, UnitSystem.METRIC, JUST_CHANGE_UNIT)
        }

        f.assertNoOrphans()
    }

    // --- Routines -----------------------------------------------------------------------------------------------

    @Test
    fun applyingARoutineDay() {
        val plan = assertIs<ApplyPlan.Ready>(f.apply.planDay(f.routineDay, TARGET))

        f.harness.assertAtomic { f.apply.apply(TARGET, plan.exercises) }

        assertTrue(f.setsOn(TARGET).isNotEmpty())
        f.assertNoOrphans()
    }

    @Test
    fun copyingARoutine() {
        f.harness.assertAtomic { f.routines.copy(f.routine, "Push Pull Legs (2)") }

        assertEquals(2L, f.harness.driver.long("SELECT count(*) FROM Routine"))
        f.assertNoOrphans()
    }

    // --- Add workouts and restore -------------------------------------------------------------------------------

    @Test
    fun addingWorkoutsFromALiftMatrixBackup() = withInstalls { source, target ->
        BackupData.populate(source.files.driver)
        assertAddIsAtomic(target, source.backup(), "LiftMatrix_Backup.liftmatrix")
    }

    @Test
    fun addingWorkoutsFromAFitNotesBackup() = withInstalls { _, target ->
        assertAddIsAtomic(target, FitNotesFixture.bytes(target.folder), "FitNotes_Backup.fitnotes")
    }

    @Test
    fun aRestoreStoppedAtAnyStepLeavesTheOldOrTheRestoredDataAfterRecovery() = runTest {
        val source = TestInstall(this)
        val installs = mutableListOf(source)
        try {
            BackupData.populate(source.files.driver)
            BackupData.customise(source.preferences)
            val backup = source.backup()
            val clean = target(installs)
            assertEquals(RestoreResult.Restored, clean.restoreService().restore(backup))
            val restored = clean.state()

            val outcomes = mutableSetOf<RestoreRecovery>()
            // The swap itself, stopped just before and just after the rename.
            SwapCrash.entries.forEach { crash ->
                val target = target(installs)
                val old = target.state()
                target.install.files.crashAt = crash
                runCatching { target.restoreService().restore(backup) }
                target.install.files.crashAt = null
                outcomes += assertRecovered(target, old, restored, "a crash $crash")
            }

            // Every file change and settings write: the first `step` happen, then the process is gone.
            for (step in 0..MAX_RESTORE_STEPS) {
                val target = target(installs)
                val old = target.state()
                val clock = CrashClock(survivingSteps = step)
                val result = runCatching { target.restoreService(clock).restore(backup) }
                if (!clock.died) {
                    assertEquals(RestoreResult.Restored, result.getOrThrow())
                    assertEquals(restored, target.state(), "a restore that completes")
                    assertEquals(
                        setOf(RestoreRecovery.ROLLED_BACK, RestoreRecovery.FINISHED),
                        outcomes - RestoreRecovery.NONE,
                        "crashes both before and after the swap were recovered",
                    )
                    return@runTest
                }
                outcomes += assertRecovered(target, old, restored, "a crash at ${clock.crashedAt}")
            }
            fail("The restore did not complete within $MAX_RESTORE_STEPS steps")
        } finally {
            installs.forEach { it.folder.delete() }
        }
    }

    /** Fails *Add workouts* at each statement of its merge: nothing is added and no copy is left, until it works. */
    private suspend fun assertAddIsAtomic(target: TestInstall, bytes: ByteArray, name: String) {
        target.sql(
            set("Barbell Flat Bench Press", "2026-11-20", 100.0, 5),
            "INSERT INTO WorkoutComment (date, comment) VALUES ('2026-11-20', 'Live')",
        )
        val before = target.rows()
        for (failAfter in 0..MAX_MERGE_STATEMENTS) {
            val hook = FaultHook().apply { failAfterStatements = failAfter }
            val service = target.restoreService(faults = hook)
            assertIs<Identification.Identified>(service.identify(bytes, name))
            val result = service.add()
            assertEquals(emptyList(), target.strayFiles(), "the staging copy is deleted (fault after $failAfter)")
            if (result is RestoreResult.Added) {
                assertTrue(hook.statementsInLastWrite > 0, "the merge wrote inside Transactions.write")
                assertTrue(result.summary.setsAdded > 0)
                return
            }
            assertIs<RestoreResult.MergeFailed>(result, "fault after $failAfter statements")
            assertEquals(before, target.rows(), "a fault after $failAfter statements changed the data")
        }
        fail("Add workouts did not complete within $MAX_MERGE_STATEMENTS statements")
    }

    /**
     * The next launch after a stopped restore: [RestoreService.recover] runs before the database opens. The data and
     * settings are then all [old] or all [restored], and no restore file is left. Returns what the recovery did.
     */
    private suspend fun assertRecovered(target: Target, old: State, restored: State, stop: String): RestoreRecovery {
        val files = target.install.files
        if (files.isOpen) files.close()
        val recovery = target.restoreService().recover()
        files.reopen()
        when (target.state()) {
            old -> assertTrue(recovery != RestoreRecovery.FINISHED, "$stop: rolled back, not finished")
            restored -> assertTrue(recovery != RestoreRecovery.ROLLED_BACK, "$stop: finished, not rolled back")
            else -> fail("$stop: after recovery the data or settings are neither the old nor the restored ones")
        }
        assertEquals(emptyList(), target.install.strayFiles(), "$stop: no restore file is left")
        return recovery
    }

    private data class State(val rows: Map<String, List<String>>, val settings: Map<String, Any?>)

    /**
     * An install with data of its own, which a restore replaces, and settings whose writes can be crash points: its
     * own [PreferenceStore] on a [DyingDataStore], used for every read and restore in the restore test.
     */
    private class Target(val install: TestInstall, private val store: DyingDataStore) {
        val preferences = PreferenceStore(store)

        suspend fun state() = State(install.rows(), preferences.snapshot())

        /** A restore whose file changes and settings writes count on [clock]; with none, nothing fails. */
        fun restoreService(clock: CrashClock? = null): RestoreService {
            store.clock = clock
            val live = DatabaseFactory.open(install.files.driver)
            return RestoreService(
                files = install.files,
                preferences = preferences,
                timer = install.timer,
                timerNotifier = install.timerNotifier,
                restarter = install.restarter,
                merger = MergeImporter(live, Transactions(live)),
                fileSystem = clock?.let(::DyingFileSystem) ?: FileSystem.SYSTEM,
            )
        }
    }

    private suspend fun TestScope.target(installs: MutableList<TestInstall>): Target {
        val install = TestInstall(this).also { installs += it }
        install.sql(
            set("Barbell Squat", "2026-11-25", 150.0, 3),
            "INSERT INTO WorkoutComment (date, comment) VALUES ('2026-11-25', 'Leg day')",
        )
        val target = Target(install, DyingDataStore(dataStore(install.folder.path / "restore-test.preferences_pb")))
        target.preferences.set(PrefKeys.MARK_SETS_COMPLETE, true)
        return target
    }

    /**
     * Counts the steps a restore takes that a crash could stop: file changes and settings writes. After
     * [survivingSteps] of them the process is gone, and every later step fails too, as nothing runs after a crash.
     */
    private class CrashClock(private val survivingSteps: Int) {
        private var steps = 0
        var died = false
            private set
        var crashedAt: String? = null
            private set

        fun step(what: String) {
            if (died || steps >= survivingSteps) {
                if (!died) crashedAt = "step ${steps + 1} ($what)"
                died = true
                throw IOException("Simulated crash at step ${steps + 1} ($what)")
            }
            steps++
        }
    }

    /** The real file system, with each change a step of [clock]. */
    private class DyingFileSystem(private val clock: CrashClock) : ForwardingFileSystem(FileSystem.SYSTEM) {
        override fun onPathParameter(path: Path, functionName: String, parameterName: String): Path {
            if (functionName in CHANGES && parameterName != "target") clock.step("$functionName ${path.name}")
            return path
        }

        private companion object {
            val CHANGES = setOf("sink", "appendingSink", "openReadWrite", "delete", "atomicMove", "createDirectory")
        }
    }

    /** A settings file whose writes are steps of [clock] while one is set. */
    private class DyingDataStore(private val real: DataStore<Preferences>) : DataStore<Preferences> {
        var clock: CrashClock? = null

        override val data: Flow<Preferences> = real.data

        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences {
            clock?.step("settings")
            return real.updateData(transform)
        }
    }

    private fun withInstalls(body: suspend TestScope.(source: TestInstall, target: TestInstall) -> Unit) = runTest {
        val source = TestInstall(this)
        val target = TestInstall(this)
        try {
            body(source, target)
        } finally {
            source.folder.delete()
            target.folder.delete()
        }
    }

    /**
     * One seeded database on the harness with every service the operations use, the real personal-record tracker
     * and a varied history.
     */
    private class History {
        val harness = AtomicityHarness()
        private val database = harness.database
        private val transactions = harness.transactions
        private val names = FakeNameResolver()
        val trainingLog = TrainingLogRepository(database, transactions)
        val comments = CommentRepository(database, transactions, FakeClock())
        private val records = PersonalRecordTracker(database, Recompute(database, transactions)) { true }
        val copy = CopyWorkout(database, transactions, records)
        val move = MoveWorkout(database, transactions, records)
        val deleteHistory = DeleteHistory(database, transactions, records)
        val ordering = Ordering(database, transactions, records)
        val dayActions = DayActions(database, transactions, records)
        val lifecycle = SetLifecycle(trainingLog, transactions, records)
        val exercises = ExerciseRepository(database, transactions, names)
        val categories = CategoryRepository(database, transactions, names)
        val typeChange = TypeChange(database, transactions, records)
        val unitChange = WeightUnitChange(database, transactions, records)
        val routines = RoutineRepository(database, transactions)
        val apply = ApplyRoutine(database, transactions, records)

        val commentedSet: Long
        val routine: Long
        val routineDay: Long

        init {
            log(BENCH, MONDAY, 100.0, 5)
            commentedSet = log(BENCH, MONDAY, 102.5, 3)
            comments.saveSetComment(commentedSet, "Paused")
            log(SQUAT, MONDAY, 140.0, 5)
            log(SQUAT, MONDAY, 145.0, 3)
            trainingLog.insert(TREADMILL, MONDAY, SetValues(distance = 5.0, distanceUnit = DistanceUnit.KILOMETRES,
                durationSeconds = 1500))
            comments.saveWorkoutComment(MONDAY, "Push day")
            workoutTime(MONDAY, "18:00", "19:10")

            log(BENCH, WEDNESDAY, 105.0, 5)
            log(EZ_BAR_CURL, WEDNESDAY, 30.0, 10)
            comments.saveSetComment(log(EZ_BAR_CURL, WEDNESDAY, 32.5, 8), "Strict")
            trainingLog.insert(PLANK, WEDNESDAY, SetValues(durationSeconds = 90))
            comments.saveWorkoutComment(WEDNESDAY, "Arms")
            workoutTime(WEDNESDAY, "07:00", "08:00")

            log(DEADLIFT, FRIDAY, 180.0, 3)
            log(BENCH, FRIDAY, 95.0, 8)
            comments.saveWorkoutComment(TARGET, "Rest day plans")

            routine = (routines.create("Push Pull Legs", "Three days") as NameSaveResult.Saved).id
            routineDay = (routines.addDay(routine, "Day A") as NameSaveResult.Saved).id
            val (bench, squat, _) = routines.addExercises(routineDay, listOf(BENCH, SQUAT, EZ_BAR_CURL))
            routines.saveSets(
                bench,
                PopulateSetsType.PREDEFINED_SETS,
                listOf(RoutineSetDraft(values = SetValues(100.0, 5)), RoutineSetDraft(values = SetValues(105.0, 5))),
            )
            routines.saveSets(squat, PopulateSetsType.COPY_PREVIOUS_WORKOUT, emptyList())

            listOf(
                "INSERT INTO Goal (type_id, exercise_id, metric_weight, reps, unit, target_date, sort_order, " +
                    "distance, duration_seconds, start_date) VALUES (0, $BENCH, 120, 0, 2, NULL, 0, 0, 0, NULL)",
                "INSERT INTO ExerciseGraphFavourite (group_id, exercise_id, graph_type_id, sort_order, is_default, " +
                    "time_period, custom_start_date, custom_end_date) VALUES (1, $BENCH, 0, 0, 1, 2, NULL, NULL)",
                "INSERT INTO RepMaxGridFavourite (exercise_ids, rep_counts, is_default, sort_order) " +
                    "VALUES ('$BENCH,$EZ_BAR_CURL', '1,3,5', 0, 0)",
                "INSERT INTO Barbell (weight, unit, exercise_id) VALUES (15, 0, $BENCH)",
            ).forEach(harness.driver::exec)
            Recompute(database, transactions).all()
        }

        fun setsOn(date: LocalDate): List<Long> = trainingLog.daySets(date).map { it.id }

        fun assertNoOrphans() = OrphanAudit.assertNoOrphans(harness.driver)

        private fun log(exerciseId: Long, date: LocalDate, weight: Double, reps: Int): Long =
            trainingLog.insert(exerciseId, date, SetValues(weight, reps))

        private fun workoutTime(date: LocalDate, start: String, end: String) {
            database.workoutTimeQueries.upsert(date.toString(), "$date $start:00", "$date $end:00")
        }
    }

    private companion object {
        // Seeded exercises and categories (docs/seed-data.md).
        const val EZ_BAR_CURL = 28L
        const val BENCH = 37L
        const val DUMBBELL_BENCH = 38L
        const val DEADLIFT = 48L
        const val SQUAT = 65L
        const val PLANK = 92L
        const val TREADMILL = 99L
        const val BICEPS = 3L

        val MONDAY = LocalDate(2026, 11, 2)
        val WEDNESDAY = LocalDate(2026, 11, 4)
        val FRIDAY = LocalDate(2026, 11, 6)
        val TARGET = LocalDate(2026, 11, 9)

        const val MAX_RESTORE_STEPS = 100
        const val MAX_MERGE_STATEMENTS = 2_000
    }
}
