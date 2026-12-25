package app.liftmatrix.core.domain.exercises

import app.liftmatrix.core.data.CategoryRepository
import app.liftmatrix.core.data.CommentRepository
import app.liftmatrix.core.data.ExerciseRepository
import app.liftmatrix.core.data.TrainingLogRepository
import app.liftmatrix.core.db.AtomicityHarness
import app.liftmatrix.core.db.OrphanAudit
import app.liftmatrix.core.domain.logging.RecordingRecordHook
import app.liftmatrix.core.model.GoalType
import app.liftmatrix.core.model.GraphType
import app.liftmatrix.core.model.SetValues
import app.liftmatrix.core.platform.FakeClock
import app.liftmatrix.core.platform.FakeNameResolver
import kotlinx.datetime.LocalDate

/** An in-memory seeded database with the exercise and category services wired the way the app wires them. */
class ExerciseFixture {
    val harness = AtomicityHarness()
    val database = harness.database
    val transactions = harness.transactions
    val records = RecordingRecordHook()
    val names = FakeNameResolver()
    val exercises = ExerciseRepository(database, transactions, names)
    val categories = CategoryRepository(database, transactions, names)
    val trainingLog = TrainingLogRepository(database, transactions)
    val comments = CommentRepository(database, transactions, FakeClock())
    val typeChange = TypeChange(database, transactions, records)
    val unitChange = WeightUnitChange(database, transactions, records)

    fun log(exerciseId: Long, date: LocalDate = DAY, weight: Double = 0.0, reps: Int = 0, distance: Double = 0.0,
        seconds: Long = 0): Long =
        trainingLog.insert(exerciseId, date, SetValues(metricWeight = weight, reps = reps, distance = distance,
            durationSeconds = seconds))

    /** A routine with one section holding [exerciseId] and one predefined set; returns the set's id. */
    fun routineSet(
        exerciseId: Long,
        weight: Double = 0.0,
        reps: Int = 0,
        distance: Double = 0.0,
        seconds: Long = 0,
    ): Long {
        val routines = database.routineQueries
        routines.insertRoutine("Routine for $exerciseId", null)
        val routine = routines.lastInsertedId().executeAsOne()
        routines.insertSection(routine, "Day A", 0)
        val section = routines.lastInsertedId().executeAsOne()
        routines.insertSectionExercise(section, exerciseId, 0, 1)
        val entry = routines.lastInsertedId().executeAsOne()
        routines.insertSet(entry, weight, reps, 0, distance, seconds, 2)
        return routines.lastInsertedId().executeAsOne()
    }

    fun goal(exerciseId: Long, type: GoalType, weight: Double = 0.0, reps: Int = 0): Long {
        database.goalQueries.insert(type.id, exerciseId, weight, reps, 2, null, 0, 0.0, 0, null)
        return database.routineQueries.lastInsertedId().executeAsOne()
    }

    fun graphFavourite(group: Long, type: GraphType, vararg exerciseIds: Long) {
        exerciseIds.forEach { id ->
            database.exerciseGraphFavouriteQueries.insert(group, id, type.id, 0, false, 0, null, null)
        }
    }

    fun routineSetRow(id: Long) = database.driverRow(
        "SELECT metric_weight, reps, distance, duration_seconds FROM RoutineSectionExerciseSet WHERE _id = $id",
    )

    fun goalTypes(exerciseId: Long): List<GoalType> =
        database.goalQueries.selectForExercise(exerciseId).executeAsList().map { GoalType.fromId(it.type_id) }

    fun goalWeight(exerciseId: Long): Double =
        database.goalQueries.selectForExercise(exerciseId).executeAsList().single().metric_weight

    fun favouriteGroups(): Map<Long, List<Long>> =
        database.exerciseGraphFavouriteQueries.selectAll().executeAsList()
            .groupBy({ it.group_id }, { it.exercise_id })

    fun assertNoOrphans() = OrphanAudit.assertNoOrphans(harness.driver)

    /** One row of a single-row query as text values, for the few tables without a typed read query. */
    private fun app.liftmatrix.db.LiftMatrixDb.driverRow(sql: String): List<String> =
        harness.driver.executeQuery(
            identifier = null,
            sql = sql,
            mapper = { cursor ->
                cursor.next()
                app.cash.sqldelight.db.QueryResult.Value((0 until COLUMNS).map { cursor.getString(it).orEmpty() })
            },
            parameters = 0,
        ).value

    companion object {
        val DAY = LocalDate(2026, 11, 20)
        val LATER = LocalDate(2026, 11, 27)
        private const val COLUMNS = 4

        // Seeded exercises and categories (docs/seed-data.md).
        const val BENCH = 37L
        const val DUMBBELL_BENCH = 38L
        const val SQUAT = 65L
        const val TREADMILL = 99L
        const val EZ_BAR_CURL = 28L
        const val BICEPS = 3L
        const val CHEST = 4L
    }
}
