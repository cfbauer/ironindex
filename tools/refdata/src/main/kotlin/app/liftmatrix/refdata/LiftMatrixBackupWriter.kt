package app.liftmatrix.refdata

import app.cash.sqldelight.TransacterImpl
import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.jdbc.JdbcDriver
import app.liftmatrix.core.backup.SettingsSnapshot
import app.liftmatrix.core.db.DatabaseFactory
import app.liftmatrix.core.db.Transactions
import app.liftmatrix.core.domain.records.Recompute
import app.liftmatrix.core.prefs.PrefKeys
import java.io.File
import java.sql.Connection
import java.sql.DriverManager
import java.sql.PreparedStatement
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Writes Lift Matrix backups (contracts/backup-file.md): a database created and seeded as on a fresh install, the rows
 * added, personal records recalculated with the app's own rules, the `settings` row, and the file compacted with a
 * rollback journal, as Save Backup leaves it. [write] adds a [ReferenceHistory] with the default settings; [create]
 * takes any rows and settings (CsvEdgeCases).
 */
internal object LiftMatrixBackupWriter {
    data class Written(
        val workouts: Int,
        val sets: Int,
        val setComments: Int,
        val workoutComments: Int,
        val workoutTimes: Int,
        val measurementRecords: Int,
        val personalRecords: Int,
    )

    fun write(file: File, history: ReferenceHistory): Written = create(
        file = file,
        fill = { connection -> History(connection, history).insert() },
        report = { driver ->
            Written(
                workouts = history.workouts.size,
                sets = driver.count("training_log"),
                setComments = driver.count("Comment"),
                workoutComments = driver.count("WorkoutComment"),
                workoutTimes = driver.count("WorkoutTime"),
                measurementRecords = driver.count("MeasurementRecord"),
                personalRecords = driver.long("SELECT count(*) FROM training_log WHERE is_personal_record = 1")!!
                    .toInt(),
            )
        },
    )

    /** Every setting at its default, as on a fresh install. */
    val defaultSettings: Map<String, Any?> get() = PrefKeys.all.associate { it.name to it.default }

    /**
     * Writes a backup as Save Backup leaves it: a fresh install's seeded database, the rows [fill] adds on [file]'s
     * connection, personal records recalculated, the `settings` row from [settings], and the file compacted. [report]
     * reads the finished file before it is closed.
     */
    fun <T> create(
        file: File,
        settings: Map<String, Any?> = defaultSettings,
        fill: (Connection) -> Unit,
        report: (SqlDriver) -> T,
    ): T {
        deleteDatabase(file)
        DriverManager.getConnection("jdbc:sqlite:${file.path}").use { connection ->
            val driver = ConnectionDriver(connection)
            driver.execute(null, "PRAGMA foreign_keys = ON", 0)
            driver.transaction { DatabaseFactory.Schema.create(driver) }
            driver.execute(null, "PRAGMA user_version = ${DatabaseFactory.Schema.version}", 0)

            driver.transaction { fill(connection) }
            println("Recalculating personal records…")
            val database = DatabaseFactory.open(driver)
            Recompute(database, Transactions(database)).all()
            SettingsSnapshot.write(driver, settings)
            check(driver.long("PRAGMA foreign_key_check") == null) { "The written history breaks a foreign key" }
            driver.execute(null, "VACUUM", 0)
            return report(driver)
        }
    }

    /** The history's rows, inserted with batched statements on the one connection. */
    private class History(private val connection: Connection, private val history: ReferenceHistory) {
        private val exercises: Map<String, Long> =
            query("SELECT name, _id FROM exercise") { getString(1) to getLong(2) }.toMap()

        fun insert() {
            insertRoutine()
            insertWorkouts()
            insertRecords(measurement("bodyweight"), history.bodyweight)
            insertRecords(measurement("body_fat"), history.bodyFat)
        }

        private fun insertRoutine() {
            val routine = insertReturningId("INSERT INTO Routine (name) VALUES (?)", ReferenceHistory.ROUTINE_NAME)
            history.routine.forEachIndexed { order, day ->
                val section = insertReturningId(
                    "INSERT INTO RoutineSection (routine_id, name, sort_order) VALUES (?, ?, ?)",
                    routine,
                    day.name,
                    order,
                )
                day.exercises.forEachIndexed { position, name ->
                    insertReturningId(
                        "INSERT INTO RoutineSectionExercise (routine_section_id, exercise_id, sort_order) " +
                            "VALUES (?, ?, ?)",
                        section,
                        exerciseId(name),
                        position,
                    )
                }
            }
        }

        private fun insertWorkouts() {
            val sets = connection.prepareStatement(
                "INSERT INTO training_log (_id, exercise_id, date, metric_weight, reps, unit, distance, " +
                    "duration_seconds) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
            )
            val comments = connection.prepareStatement(
                "INSERT INTO Comment (date, owner_type_id, owner_id, comment) VALUES (?, 1, ?, ?)",
            )
            val workoutComments =
                connection.prepareStatement("INSERT INTO WorkoutComment (date, comment) VALUES (?, ?)")
            val times = connection.prepareStatement(
                "INSERT INTO WorkoutTime (workout_date, start_date_time, end_date_time) VALUES (?, ?, ?)",
            )
            var id = 0L
            history.workouts.forEach { workout ->
                val date = workout.date.toString()
                workout.sets.forEach { set ->
                    id++
                    sets.batch(
                        id,
                        exerciseId(set.exercise),
                        date,
                        set.weight,
                        set.reps,
                        set.unit,
                        set.distance,
                        set.durationSeconds,
                    )
                    set.comment?.let { comments.batch(date, id, it) }
                }
                workout.comment?.let { workoutComments.batch(date, it) }
                if (workout.start != null) times.batch(date, timestamp(workout.start), workout.end?.let(::timestamp))
            }
            listOf(sets, comments, workoutComments, times).forEach { statement ->
                statement.use { it.executeBatch() }
            }
        }

        private fun insertRecords(measurementId: Long, records: List<BodyRecord>) {
            connection.prepareStatement(
                "INSERT INTO MeasurementRecord (measurement_id, date, time, value, comment) VALUES (?, ?, ?, ?, ?)",
            ).use { statement ->
                records.forEach { record ->
                    statement.batch(measurementId, record.date.toString(), RECORD_TIME, record.value, record.comment)
                }
                statement.executeBatch()
            }
        }

        private fun exerciseId(name: String): Long =
            exercises[name] ?: error("\"$name\" is not a seeded exercise: update the split in ReferenceHistory")

        private fun measurement(builtinKey: String): Long =
            query("SELECT _id FROM Measurement WHERE builtin_key = '$builtinKey'") { getLong(1) }.single()

        private fun insertReturningId(sql: String, vararg values: Any?): Long {
            connection.prepareStatement(sql).use { statement ->
                statement.bind(values.toList())
                statement.executeUpdate()
            }
            return query("SELECT last_insert_rowid()") { getLong(1) }.single()
        }

        private fun <T> query(sql: String, row: java.sql.ResultSet.() -> T): List<T> =
            connection.createStatement().use { statement ->
                statement.executeQuery(sql).use { result ->
                    buildList { while (result.next()) add(result.row()) }
                }
            }

        private fun PreparedStatement.batch(vararg values: Any?) {
            bind(values.toList())
            addBatch()
        }

        private fun PreparedStatement.bind(values: List<Any?>) {
            values.forEachIndexed { index, value -> setObject(index + 1, value) }
        }
    }

    private fun timestamp(dateTime: LocalDateTime): String = dateTime.format(TIMESTAMP)

    private fun deleteDatabase(file: File) {
        listOf("", "-journal", "-wal", "-shm").forEach { File(file.path + it).delete() }
    }

    private fun SqlDriver.transaction(body: () -> Unit) {
        object : TransacterImpl(this) {}.transaction { body() }
    }

    private fun SqlDriver.count(table: String): Int = long("SELECT count(*) FROM $table")!!.toInt()

    private fun SqlDriver.long(sql: String): Long? = executeQuery(
        identifier = null,
        sql = sql,
        mapper = { cursor -> QueryResult.Value(if (cursor.next().value) cursor.getLong(0) else null) },
        parameters = 0,
    ).value

    /** The stored form of workout times (`Timestamps.format` in the app). */
    private val TIMESTAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

    private const val RECORD_TIME = "07:30:00"
}

/**
 * A SQLDelight driver on one JDBC connection for its whole life, as the app's Android driver has, so pragmas last and
 * the raw batched inserts share its transactions. The caller closes the connection.
 */
internal class ConnectionDriver(private val connection: Connection) : JdbcDriver() {
    override fun getConnection(): Connection = connection

    override fun closeConnection(connection: Connection) = Unit

    override fun close() = Unit

    override fun addListener(vararg queryKeys: String, listener: app.cash.sqldelight.Query.Listener) = Unit

    override fun removeListener(vararg queryKeys: String, listener: app.cash.sqldelight.Query.Listener) = Unit

    override fun notifyListeners(vararg queryKeys: String) = Unit
}
