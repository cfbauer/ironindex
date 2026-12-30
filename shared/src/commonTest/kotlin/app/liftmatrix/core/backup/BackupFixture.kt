package app.liftmatrix.core.backup

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import app.cash.sqldelight.db.AfterVersion
import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.db.SqlSchema
import app.liftmatrix.core.db.DatabaseFactory
import app.liftmatrix.core.db.FaultHook
import app.liftmatrix.core.db.FaultInjectingDriver
import app.liftmatrix.core.db.Transactions
import app.liftmatrix.core.db.exec
import app.liftmatrix.core.db.openRawTestDriver
import app.liftmatrix.core.db.tableRows
import app.liftmatrix.core.domain.records.Recompute
import app.liftmatrix.core.platform.FakeAppRestarter
import app.liftmatrix.core.platform.FakeClock
import app.liftmatrix.core.platform.FakeDatabaseFiles
import app.liftmatrix.core.platform.FakeWorkoutTimerNotifier
import app.liftmatrix.core.prefs.PrefKeys
import app.liftmatrix.core.prefs.PreferenceStore
import app.liftmatrix.core.prefs.WorkoutTimerStore
import app.liftmatrix.db.LiftMatrixDb
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath
import kotlin.random.Random

/** A new temporary folder for one test; [delete] removes it and everything in it. */
class TempFolder {
    val path: Path = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "liftmatrix-test-${Random.nextLong().toULong()}"

    init {
        FileSystem.SYSTEM.createDirectories(path)
    }

    fun file(name: String): String = (path / name).toString()

    fun delete() {
        FileSystem.SYSTEM.deleteRecursively(path)
    }
}

/**
 * One app install in its own folder: the live database file, the preference file and the workout timer file, with
 * fakes for the timer notification and the app restart.
 */
class TestInstall(
    scope: TestScope,
    schema: SqlSchema<QueryResult.Value<Unit>> = DatabaseFactory.Schema,
    val folder: TempFolder = TempFolder(),
) {
    val files = FakeDatabaseFiles(folder.file(DatabaseFactory.DATABASE_NAME), schema)
    val preferences = PreferenceStore(scope.dataStore(folder.path / PreferenceStore.FILE_NAME))
    val timer = WorkoutTimerStore(scope.dataStore(folder.path / WorkoutTimerStore.FILE_NAME))
    val timerNotifier = FakeWorkoutTimerNotifier()
    val restarter = FakeAppRestarter()
    val clock = FakeClock()

    /** The live database; read it again after a restore, which reopens the file. */
    val database: LiftMatrixDb get() = DatabaseFactory.open(files.driver)

    fun backupCreator(): BackupCreator = BackupCreator(files, preferences, clock)

    /** A restore by an app whose schema is [schema]; [faults] makes *Add workouts* fail part-way (SC-007). */
    fun restoreService(
        schema: SqlSchema<QueryResult.Value<Unit>> = DatabaseFactory.Schema,
        faults: FaultHook? = null,
    ): RestoreService {
        val live = DatabaseFactory.open(faults?.let { FaultInjectingDriver(files.driver, it) } ?: files.driver)
        val merger = MergeImporter(live, Transactions(live, faults))
        return RestoreService(files, preferences, timer, timerNotifier, restarter, merger, schema)
    }

    fun liveBytes(): ByteArray = FileSystem.SYSTEM.read(files.databasePath.toPath()) { readByteArray() }

    fun rows(): Map<String, List<String>> = files.driver.tableRows()

    /** Files next to the live database other than its own (`-wal` and `-shm` included): restore leftovers. */
    fun strayFiles(): List<String> {
        val own = DatabaseFactory.DATABASE_NAME.let { setOf(it, "$it-wal", "$it-shm") }
        return FileSystem.SYSTEM.list(folder.path).map { it.name }
            .filter { it.startsWith(DatabaseFactory.DATABASE_NAME) && it !in own }
    }
}

fun TestScope.dataStore(path: Path): DataStore<Preferences> =
    PreferenceDataStoreFactory.createWithPath(
        scope = CoroutineScope(StandardTestDispatcher(testScheduler) + backgroundScope.coroutineContext),
        produceFile = { path },
    )

/** Writes [bytes] to a new file in this folder and opens it as it is, to look inside a backup. */
fun TempFolder.openBackup(bytes: ByteArray, name: String = "inspect-${Random.nextInt(0, Int.MAX_VALUE)}.liftmatrix"):
    SqlDriver {
    val path = file(name)
    FileSystem.SYSTEM.write(path.toPath()) { write(bytes) }
    return openRawTestDriver(path)
}

/** Reads a backup back into bytes after a test changed it through [openBackup]. */
fun TempFolder.bytesOf(name: String): ByteArray = FileSystem.SYSTEM.read(file(name).toPath()) { readByteArray() }

/** The schema one version on from the app's: [onCreate] makes a new database at that version, [onMigrate] upgrades. */
class NextVersionSchema(
    private val onCreate: (SqlDriver) -> Unit,
    private val onMigrate: (SqlDriver) -> Unit = onCreate,
) : SqlSchema<QueryResult.Value<Unit>> {
    private val base = DatabaseFactory.Schema

    override val version: Long = base.version + 1

    override fun create(driver: SqlDriver): QueryResult.Value<Unit> {
        base.create(driver)
        onCreate(driver)
        return QueryResult.Unit
    }

    override fun migrate(
        driver: SqlDriver,
        oldVersion: Long,
        newVersion: Long,
        vararg callbacks: AfterVersion,
    ): QueryResult.Value<Unit> {
        if (oldVersion < base.version) base.migrate(driver, oldVersion, base.version, *callbacks)
        if (newVersion > base.version) onMigrate(driver)
        return QueryResult.Unit
    }
}

/** Varied data for round trips: a user row in every user table, and preferences that differ from the defaults. */
object BackupData {
    const val BENCH = 37L
    const val SQUAT = 65L
    const val TREADMILL = 99L

    /** Adds the rows, then recomputes personal records so the flags are what a restore would compute. */
    fun populate(driver: SqlDriver) {
        STATEMENTS.forEach(driver::exec)
        val database = DatabaseFactory.open(driver)
        Recompute(database, Transactions(database)).all()
    }

    /** Sets every kind of preference to something other than its default, tutorials and hints included. */
    suspend fun customise(preferences: PreferenceStore) {
        preferences.set(PrefKeys.APP_THEME, "DARK")
        preferences.set(PrefKeys.UNIT_SYSTEM, "IMPERIAL")
        preferences.set(PrefKeys.FIRST_DAY_OF_WEEK, 7)
        preferences.set(PrefKeys.WEIGHT_INCREMENT, 1.25)
        preferences.set(PrefKeys.KEEP_SCREEN_ON, true)
        preferences.set(PrefKeys.REST_TIMER_SECONDS, 95L)
        preferences.set(PrefKeys.REST_TIMER_VOLUME, 0.7f)
        preferences.set(PrefKeys.REST_TIMER_SHOW_HINT, false)
        preferences.set(PrefKeys.ANALYSIS_BREAKDOWN_SETTINGS_TIME_PERIOD, 3)
        preferences.set(PrefKeys.WORKOUT_GRAPH_SETTINGS_GRAPH_TYPE, 4)
        preferences.set(PrefKeys.AUTOMATIC_BACKUP_ERROR_MESSAGE, "Drive is full, \"try\" later")
        preferences.set(PrefKeys.AUTOMATIC_BACKUP_LAST_SUCCESS_TIMESTAMP, 1_764_320_000_000L)
        PrefKeys.shownValues.forEach { (key, shown) -> preferences.set(key, shown) }
    }

    private val STATEMENTS = listOf(
        "INSERT INTO Category (name, builtin_key, colour, sort_order) VALUES ('Grip', NULL, -10724260, 9)",
        """INSERT INTO exercise (name, category_id, exercise_type_id, notes, weight_unit_id)
           VALUES ('Farmer Carry', (SELECT max(_id) FROM Category), 2, 'Heavy, "fat" handles', 1)""",
        "INSERT INTO Routine (name, notes) VALUES ('5x5', 'Three days a week')",
        "INSERT INTO RoutineSection (routine_id, name, sort_order) VALUES ((SELECT max(_id) FROM Routine), 'Day A', 0)",
        """INSERT INTO RoutineSectionExercise (routine_section_id, exercise_id, sort_order, populate_sets_type)
           VALUES ((SELECT max(_id) FROM RoutineSection), $BENCH, 0, 1)""",
        """INSERT INTO RoutineSectionExerciseSet
           (routine_section_exercise_id, metric_weight, reps, sort_order, distance, duration_seconds, unit)
           VALUES ((SELECT max(_id) FROM RoutineSectionExercise), 105, 3, 0, 0, 0, 2)""",
        """INSERT INTO training_log (exercise_id, date, metric_weight, reps, unit, distance, duration_seconds,
           routine_section_exercise_set_id, timer_auto_start, is_personal_record, is_complete, is_pending_update)
           VALUES ($BENCH, '2026-11-20', 100, 5, 2, 0, 0, NULL, 0, 0, 1, 0),
                  ($BENCH, '2026-11-20', 62.5, 8, 2, 0, 0, NULL, 0, 0, 0, 0),
                  ($TREADMILL, '2026-11-21', 0, 0, 3, 5.25, 1800, NULL, 0, 0, 0, 0),
                  ((SELECT _id FROM exercise WHERE name = 'Farmer Carry'), '2026-11-22', 40, 0, 2, 30, 0, NULL, 0, 0,
                   0, 0),
                  ($SQUAT, '2026-11-22', 140, 3, 2, 0, 0, NULL, 0, 0, 0, 0),
                  ($BENCH, '2026-11-24', 105, 3, 2, 0, 0, (SELECT max(_id) FROM RoutineSectionExerciseSet), 1, 0,
                   0, 1)""",
        """INSERT INTO Comment (date, owner_type_id, owner_id, comment)
           VALUES ('2026-11-20 18:30:00', 1, (SELECT min(_id) FROM training_log), 'Felt strong')""",
        "INSERT INTO WorkoutComment (date, comment) VALUES ('2026-11-20', 'Push day')",
        """INSERT INTO WorkoutTime (workout_date, start_date_time, end_date_time)
           VALUES ('2026-11-20', '2026-11-20 18:00:00', '2026-11-20 19:05:09')""",
        """INSERT INTO Goal (type_id, exercise_id, metric_weight, reps, unit, target_date, sort_order, distance,
           duration_seconds, start_date) VALUES (0, $BENCH, 120, 0, 2, '2027-03-01', 0, 0, 0, '2026-11-01')""",
        """INSERT INTO ExerciseGraphFavourite (group_id, exercise_id, graph_type_id, sort_order, is_default,
           time_period, custom_start_date, custom_end_date) VALUES (1, $BENCH, 0, 0, 1, 2, NULL, NULL)""",
        """INSERT INTO RepMaxGridFavourite (exercise_ids, rep_counts, is_default, sort_order)
           VALUES ('$BENCH,$SQUAT', '1,3,5', 1, 0)""",
        "INSERT INTO MeasurementUnit (type, long_name, short_name) VALUES (4, 'Kilonewtons', 'kN')",
        """INSERT INTO Measurement (name, builtin_key, unit_id, goal_type, goal_value, custom, enabled, sort_order)
           VALUES ('Grip strength', NULL, (SELECT max(_id) FROM MeasurementUnit), 1, 0.6, 1, 1, 20)""",
        """INSERT INTO MeasurementRecord (measurement_id, date, time, value, comment)
           VALUES ((SELECT max(_id) FROM Measurement), '2026-11-20', '07:30:00', 0.45, 'Left hand')""",
        """INSERT INTO Plate (weight, unit, count, enabled, colour, width_ratio, height_ratio)
           VALUES (0.75, 0, 2, 1, -16777216, 0.3, 0.4)""",
        "INSERT INTO Barbell (weight, unit, exercise_id) VALUES (15, 0, $BENCH)",
    )
}
