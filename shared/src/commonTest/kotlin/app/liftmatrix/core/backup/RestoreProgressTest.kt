package app.liftmatrix.core.backup

import app.liftmatrix.core.db.FaultHook
import app.liftmatrix.core.db.Transactions
import app.liftmatrix.core.db.exec
import app.liftmatrix.core.db.long
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * The progress dialog's bar (Detail §13.2, T199): *Replace all data* and *Add workouts* each report progress from 0
 * to 1 that never goes backwards, through preparing the copy (migration or conversion), recalculating records and the
 * swap or merge. It reaches 1 only when the work succeeded.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class RestoreProgressTest {
    @Test
    fun replacingWithALiftMatrixBackupReportsProgressUpToOne() = withInstalls { source, target ->
        BackupData.populate(source.files.driver)
        val service = target.restoreService()
        assertIs<Identification.Identified>(service.identify(source.backup(), "LiftMatrix_Backup.liftmatrix"))

        val progress = recording(service) { assertEquals(RestoreResult.Restored, service.replace()) }

        assertSucceeded(progress)
        assertTrue(progress.count { it > 0f && it < 1f } >= MIN_STEPS, "steps between 0 and 1: $progress")
    }

    @Test
    fun replacingWithAFitNotesBackupReportsProgressUpToOne() = withInstalls { _, target ->
        val service = target.restoreService()
        assertIs<Identification.Identified>(service.identify(FitNotesFixture.bytes(target.folder), "a.fitnotes"))

        val progress = recording(service) { assertEquals(RestoreResult.Restored, service.replace()) }

        assertSucceeded(progress)
        assertTrue(progress.count { it > 0f && it < 1f } >= MIN_STEPS, "steps between 0 and 1: $progress")
    }

    @Test
    fun addingReportsProgressUpToOne() = withInstalls { source, target ->
        (1..SETS).forEach { reps ->
            source.files.driver.exec(set("Barbell Flat Bench Press", "2026-01-01", 20.0, reps))
        }
        val service = target.restoreService()
        assertIs<Identification.Identified>(service.identify(source.backup(), "LiftMatrix_Backup.liftmatrix"))

        val progress = recording(service) { assertIs<RestoreResult.Added>(service.add()) }

        assertSucceeded(progress)
        assertTrue(progress.size >= MIN_MERGE_STEPS, "steps while merging $SETS sets: $progress")
    }

    @Test
    fun mergeProgressCountsOneStepPerRowProcessed() = withInstalls { source, target ->
        source.sql(
            set("Barbell Flat Bench Press", "2026-01-01", 100.0, 5),
            set("Barbell Flat Bench Press", "2026-01-02", 100.0, 5),
            set("Barbell Squat", "2026-01-02", 140.0, 3),
            "INSERT INTO WorkoutComment (date, comment) VALUES ('2026-01-02', 'Legs')",
            "INSERT INTO MeasurementRecord (measurement_id, date, time, value, comment) VALUES (1, '2026-01-02', " +
                "'07:00:00', 80, NULL)",
        )
        val staged = source.files.driver
        val tables = listOf(
            "Category", "exercise", "training_log", "WorkoutComment", "WorkoutTime", "Measurement", "MeasurementRecord",
        )
        // Plus one step for each of the two exercises that got sets: their records are recalculated.
        val rows = (tables.sumOf { staged.long("SELECT count(*) FROM $it") } + 2).toInt()
        val live = target.database
        val calls = mutableListOf<Pair<Int, Int>>()

        MergeImporter(live, Transactions(live)).merge(staged, tracksRecords = true) { done, total ->
            calls += done to total
        }

        assertEquals((1..rows).map { it to rows }, calls)
    }

    @Test
    fun aFailedConversionNeverReachesOne() = withInstalls { _, target ->
        val service = target.restoreService()
        assertIs<Identification.Identified>(service.identify(FitNotesFixture.bytes(target.folder), "a.fitnotes"))
        target.files.createFailure = "No space left on device"

        val progress = recording(service) { assertIs<RestoreResult.ConversionFailed>(service.add()) }

        assertFailed(progress)
    }

    @Test
    fun aFailedMergeNeverReachesOne() = withInstalls { source, target ->
        BackupData.populate(source.files.driver)
        val service = target.restoreService(faults = FaultHook().apply { failAfterStatements = FAIL_AFTER })
        assertIs<Identification.Identified>(service.identify(source.backup(), "LiftMatrix_Backup.liftmatrix"))

        val progress = recording(service) { assertIs<RestoreResult.MergeFailed>(service.add()) }

        assertFailed(progress)
    }

    @Test
    fun aFailedMigrationNeverReachesOne() = withInstalls { source, _ ->
        val nextVersion = NextVersionSchema(onCreate = {}, onMigrate = { error("Migration 1 to 2 broke") })
        val target = TestInstall(this, nextVersion)
        try {
            val service = target.restoreService(nextVersion)
            assertIs<Identification.Identified>(service.identify(source.backup(), "old.liftmatrix"))

            val progress = recording(service) { assertIs<RestoreResult.MigrationFailed>(service.replace()) }

            assertFailed(progress)
        } finally {
            target.folder.delete()
        }
    }

    @Test
    fun eachRunStartsAgainFromZero() = withInstalls { source, target ->
        source.sql(set("Barbell Squat", "2026-11-20", 100.0, 5))
        val backup = source.backup()
        val service = target.restoreService()
        assertIs<Identification.Identified>(service.identify(backup, "first.liftmatrix"))
        assertSucceeded(recording(service) { service.add() })

        assertIs<Identification.Identified>(service.identify(backup, "second.liftmatrix"))

        assertSucceeded(recording(service) { service.add() })
    }

    // --- Helpers -------------------------------------------------------------------------------------------------

    /** Every progress value [service] reports while [block] runs, the current one first. */
    private suspend fun TestScope.recording(service: RestoreService, block: suspend () -> Unit): List<Float> {
        val seen = mutableListOf<Float>()
        // Unconfined: the collector runs as each value is set, so no value is skipped.
        val collector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            service.progress.collect { seen += it }
        }
        block()
        collector.cancel()
        return seen
    }

    private fun assertProgresses(values: List<Float>) {
        assertEquals(0f, values.first(), "starts at 0: $values")
        assertTrue(values.all { it in 0f..1f }, "within 0 and 1: $values")
        assertTrue(values.zipWithNext().all { (a, b) -> b >= a }, "never goes backwards: $values")
    }

    private fun assertSucceeded(values: List<Float>) {
        assertProgresses(values)
        assertEquals(1f, values.last(), "ends at 1: $values")
        assertEquals(1, values.count { it == 1f }, "reaches 1 only at the end: $values")
    }

    private fun assertFailed(values: List<Float>) {
        assertProgresses(values)
        assertTrue(values.last() < 1f, "a failure never reaches 1: $values")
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

    private companion object {
        const val SETS = 300
        const val MIN_STEPS = 5
        const val MIN_MERGE_STEPS = 30
        const val FAIL_AFTER = 5
    }
}
