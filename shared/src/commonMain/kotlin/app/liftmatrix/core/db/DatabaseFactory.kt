package app.liftmatrix.core.db

import app.cash.sqldelight.ColumnAdapter
import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.db.SqlSchema
import app.liftmatrix.db.Barbell
import app.liftmatrix.db.Category
import app.liftmatrix.db.Comment
import app.liftmatrix.db.Exercise
import app.liftmatrix.db.ExerciseGraphFavourite
import app.liftmatrix.db.Goal
import app.liftmatrix.db.LiftMatrixDb
import app.liftmatrix.db.Measurement
import app.liftmatrix.db.MeasurementUnit
import app.liftmatrix.db.Plate
import app.liftmatrix.db.RepMaxGridFavourite
import app.liftmatrix.db.RoutineSection
import app.liftmatrix.db.RoutineSectionExercise
import app.liftmatrix.db.RoutineSectionExerciseSet
import app.liftmatrix.db.Training_log

/**
 * Opens the Lift Matrix database on a platform driver (Detail §3.5, data-model.md).
 *
 * Every platform driver must:
 * - run `PRAGMA foreign_keys = ON` on every connection (research R3),
 * - use WAL journaling,
 * - be created with [Schema], so `PRAGMA user_version` is the SQLDelight schema version and a new database is seeded
 *   exactly once, at creation (never by a migration).
 *
 * Android: `createAndroidDriver` in androidMain. Tests: `createTestDriver` in the JVM test source sets.
 */
object DatabaseFactory {
    /** File name in the platform's default databases directory, which Android backup includes (research R14). */
    const val DATABASE_NAME: String = "liftmatrix.db"

    /** The SQLDelight schema, plus seeding when a new database is created (seed-data.md). */
    val Schema: SqlSchema<QueryResult.Value<Unit>> = SeedingSchema(LiftMatrixDb.Schema)

    /** The same tables and indexes with no seed rows: the copy a FitNotes backup is converted into (Detail §13.5). */
    val UnseededSchema: SqlSchema<QueryResult.Value<Unit>> = LiftMatrixDb.Schema

    /** Wraps a configured driver in the generated database API. */
    fun open(driver: SqlDriver): LiftMatrixDb = LiftMatrixDb(
        driver = driver,
        BarbellAdapter = Barbell.Adapter(unitAdapter = IntAdapter),
        CategoryAdapter = Category.Adapter(colourAdapter = IntAdapter, sort_orderAdapter = IntAdapter),
        CommentAdapter = Comment.Adapter(owner_type_idAdapter = IntAdapter),
        ExerciseGraphFavouriteAdapter = ExerciseGraphFavourite.Adapter(
            graph_type_idAdapter = IntAdapter,
            sort_orderAdapter = IntAdapter,
            time_periodAdapter = IntAdapter,
        ),
        GoalAdapter = Goal.Adapter(
            type_idAdapter = IntAdapter,
            repsAdapter = IntAdapter,
            unitAdapter = IntAdapter,
            sort_orderAdapter = IntAdapter,
        ),
        MeasurementAdapter = Measurement.Adapter(goal_typeAdapter = IntAdapter, sort_orderAdapter = IntAdapter),
        MeasurementUnitAdapter = MeasurementUnit.Adapter(typeAdapter = IntAdapter),
        PlateAdapter = Plate.Adapter(unitAdapter = IntAdapter, countAdapter = IntAdapter, colourAdapter = IntAdapter),
        RepMaxGridFavouriteAdapter = RepMaxGridFavourite.Adapter(sort_orderAdapter = IntAdapter),
        RoutineSectionAdapter = RoutineSection.Adapter(sort_orderAdapter = IntAdapter),
        RoutineSectionExerciseAdapter = RoutineSectionExercise.Adapter(
            sort_orderAdapter = IntAdapter,
            populate_sets_typeAdapter = IntAdapter,
        ),
        RoutineSectionExerciseSetAdapter = RoutineSectionExerciseSet.Adapter(
            repsAdapter = IntAdapter,
            sort_orderAdapter = IntAdapter,
            unitAdapter = IntAdapter,
        ),
        exerciseAdapter = Exercise.Adapter(
            exercise_type_idAdapter = IntAdapter,
            default_graph_idAdapter = IntAdapter,
            default_rest_timeAdapter = IntAdapter,
            weight_unit_idAdapter = IntAdapter,
        ),
        training_logAdapter = Training_log.Adapter(repsAdapter = IntAdapter, unitAdapter = IntAdapter),
    )

    /** `PRAGMA user_version` of the open database (Detail §3.5). */
    fun userVersion(driver: SqlDriver): Long = pragmaLong(driver, "PRAGMA user_version")

    /** Whether foreign-key enforcement is on for this connection. */
    fun foreignKeysEnabled(driver: SqlDriver): Boolean = pragmaLong(driver, "PRAGMA foreign_keys") == 1L

    private fun pragmaLong(driver: SqlDriver, sql: String): Long =
        driver.executeQuery(
            identifier = null,
            sql = sql,
            mapper = { cursor -> QueryResult.Value(if (cursor.next().value) cursor.getLong(0) ?: 0L else 0L) },
            parameters = 0,
        ).value
}

/** Integer enum and count columns are stored as SQLite INTEGER (Long). */
internal object IntAdapter : ColumnAdapter<Int, Long> {
    override fun decode(databaseValue: Long): Int = databaseValue.toInt()
    override fun encode(value: Int): Long = value.toLong()
}

/**
 * Creates the version-1 tables, then seeds them in the same step. Migrations are delegated unchanged, so an
 * upgraded or restored database never gets seed rows added (data-model.md, Migration policy).
 */
private class SeedingSchema(
    private val base: SqlSchema<QueryResult.Value<Unit>>,
) : SqlSchema<QueryResult.Value<Unit>> by base {
    override fun create(driver: SqlDriver): QueryResult.Value<Unit> {
        base.create(driver)
        Seed.populate(DatabaseFactory.open(driver))
        return QueryResult.Unit
    }
}
