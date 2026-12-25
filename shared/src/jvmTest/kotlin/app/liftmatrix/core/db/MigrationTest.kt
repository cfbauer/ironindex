package app.liftmatrix.core.db

import app.liftmatrix.core.model.CommentOwnerType
import java.io.File
import java.nio.file.Files
import java.sql.DriverManager
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Upgrade test (Constitution: a migration test per schema change; data-model.md, Migration policy).
 *
 * Every released schema version N has a fixture database `fixtures/vN.db` holding seeded rows plus user data. Each
 * fixture is opened with the current code, which migrates it to the current version, and the test checks that:
 * - `user_version` is the current schema version,
 * - no built-in row (a row with a `builtin_key`) was added, renamed or removed (FR-020a),
 * - no user row was lost, and nothing is orphaned.
 *
 * When version N+1 ships: add its `.sqm` migration, keep `vN.db`, and add `vN+1.db` with [writeFixture].
 */
class MigrationTest {
    @Test
    fun everyFixtureUpgradesToTheCurrentVersion() {
        val fixtures = fixtureDirectory().listFiles { file -> file.name.matches(Regex("v\\d+\\.db")) }.orEmpty()
        assertTrue(fixtures.isNotEmpty(), "no fixture databases found")

        fixtures.sortedBy { it.name }.forEach { fixture ->
            val copy = Files.createTempFile("liftmatrix-${fixture.nameWithoutExtension}-", ".db").toFile()
            try {
                fixture.copyTo(copy, overwrite = true)
                val builtinBefore = builtinRows(copy)
                val userRowsBefore = userRowCounts(copy)

                val driver = jdbcTestDriver("jdbc:sqlite:${copy.absolutePath}")
                try {
                    assertEquals(DatabaseFactory.Schema.version, DatabaseFactory.userVersion(driver), fixture.name)
                    OrphanAudit.assertNoOrphans(driver)
                } finally {
                    driver.close()
                }

                assertEquals(builtinBefore, builtinRows(copy), "${fixture.name}: built-in rows changed")
                assertEquals(userRowsBefore, userRowCounts(copy), "${fixture.name}: user rows changed")
            } finally {
                copy.delete()
            }
        }
    }

    /** Writes `v<current>.db` when run with `-Pliftmatrix.fixtureOut=<directory>`; otherwise does nothing. */
    @Test
    fun writeFixture() {
        val out = System.getProperty("liftmatrix.fixtureOut") ?: return
        val file = File(out, "v${DatabaseFactory.Schema.version}.db")
        file.delete()
        val driver = jdbcTestDriver("jdbc:sqlite:${file.absolutePath}")
        val db = DatabaseFactory.open(driver)
        db.transaction {
            val categoryId = db.categoryQueries.run {
                insert("Grip", null, 0xFF5D4037.toInt(), 1)
                lastInsertedId().executeAsOne()
            }
            val ownExercise = db.exerciseQueries.run {
                insert("Farmer Carry", categoryId, 2, "Heavy handles", 0)
                lastInsertedId().executeAsOne()
            }
            val bench = 37L
            val run = 99L
            db.trainingLogQueries.insert(bench, "2026-11-20", 100.0, 5, 2, 0.0, 0, null, false, true, false, false)
            val commented = db.trainingLogQueries.lastInsertedId().executeAsOne()
            db.trainingLogQueries.insert(bench, "2026-11-20", 95.0, 6, 2, 0.0, 0, null, false, false, false, false)
            db.trainingLogQueries.insert(run, "2026-11-21", 0.0, 0, 3, 5.0, 1_800, null, false, false, false, false)
            db.trainingLogQueries.insert(
                ownExercise, "2026-11-21", 40.0, 0, 2, 30.0, 0, null, false, false, false, false,
            )
            db.commentQueries.insert("2026-11-20 18:30:00", CommentOwnerType.SET, commented, "Felt strong")
            db.workoutCommentQueries.upsert("2026-11-20", "Push day")
            db.workoutTimeQueries.upsert("2026-11-20", "2026-11-20 18:00:00", "2026-11-20 19:05:09")

            db.routineQueries.insertRoutine("Upper / Lower", null)
            val routineId = db.routineQueries.lastInsertedId().executeAsOne()
            db.routineQueries.insertSection(routineId, "Day 1", 0)
            val sectionId = db.routineQueries.lastInsertedId().executeAsOne()
            db.routineQueries.insertSectionExercise(sectionId, bench, 0, 1)
            val sectionExerciseId = db.routineQueries.lastInsertedId().executeAsOne()
            db.routineQueries.insertSet(sectionExerciseId, 100.0, 5, 0, 0.0, 0, 2)

            db.goalQueries.insert(0, bench, 120.0, 1, 2, "2027-06-01", 0, 0.0, 0, "2026-11-01")
            db.measurementQueries.insertRecord(1, "2026-11-20", "07:30:00", 82.5, null)
            db.exerciseGraphFavouriteQueries.insert(1, bench, 0, 0, true, 3, null, null)
            db.repMaxGridFavouriteQueries.insert("37,65", "1,3,5", true, 0)
        }
        driver.close()
    }

    private fun fixtureDirectory(): File =
        File(requireNotNull(javaClass.getResource("/fixtures")) { "fixtures resource directory missing" }.toURI())

    private fun builtinRows(file: File): Set<String> = query(
        file,
        "SELECT 'Category', _id, builtin_key, name FROM Category WHERE builtin_key IS NOT NULL " +
            "UNION ALL SELECT 'exercise', _id, builtin_key, name FROM exercise WHERE builtin_key IS NOT NULL " +
            "UNION ALL SELECT 'Measurement', _id, builtin_key, name FROM Measurement WHERE builtin_key IS NOT NULL",
    ).toSet()

    private fun userRowCounts(file: File): List<String> = query(
        file,
        "SELECT 'training_log', count(*) FROM training_log UNION ALL SELECT 'Comment', count(*) FROM Comment " +
            "UNION ALL SELECT 'WorkoutComment', count(*) FROM WorkoutComment " +
            "UNION ALL SELECT 'WorkoutTime', count(*) FROM WorkoutTime " +
            "UNION ALL SELECT 'Routine', count(*) FROM Routine UNION ALL SELECT 'Goal', count(*) FROM Goal " +
            "UNION ALL SELECT 'MeasurementRecord', count(*) FROM MeasurementRecord",
    )

    private fun query(file: File, sql: String): List<String> =
        DriverManager.getConnection("jdbc:sqlite:${file.absolutePath}").use { connection ->
            connection.createStatement().use { statement ->
                statement.executeQuery(sql).use { rows ->
                    val columns = rows.metaData.columnCount
                    buildList {
                        while (rows.next()) add((1..columns).joinToString("|") { rows.getString(it).orEmpty() })
                    }
                }
            }
        }
}
