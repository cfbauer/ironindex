package app.liftmatrix.core.db

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import app.liftmatrix.core.model.CommentOwnerType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * Finds rows left behind by a destructive operation (FR-090, research R3). Run [assertNoOrphans] after every
 * destructive-operation test.
 *
 * Foreign keys cover most links; this also checks the three references that can't be foreign keys:
 * - `Comment.owner_id` (polymorphic: owner type 1 = a `training_log` set),
 * - `Barbell.exercise_id` (0 is the default-bar sentinel),
 * - `RepMaxGridFavourite.exercise_ids` (comma-joined).
 */
object OrphanAudit {
    fun findOrphans(driver: SqlDriver): List<String> = buildList {
        strings(driver, "SELECT \"table\" || ' row ' || rowid || ' -> ' || parent FROM pragma_foreign_key_check")
            .forEach { add("foreign key: $it") }

        strings(
            driver,
            "SELECT _id FROM Comment WHERE owner_type_id = ${CommentOwnerType.SET} " +
                "AND owner_id NOT IN (SELECT _id FROM training_log)",
        ).forEach { add("Comment $it: set no longer exists") }

        strings(
            driver,
            "SELECT _id FROM Barbell WHERE exercise_id <> 0 AND exercise_id NOT IN (SELECT _id FROM exercise)",
        ).forEach { add("Barbell $it: exercise no longer exists") }

        val exerciseIds = strings(driver, "SELECT _id FROM exercise").toSet()
        pairs(driver, "SELECT _id, exercise_ids FROM RepMaxGridFavourite").forEach { (id, list) ->
            val ids = list.split(',').map { it.trim() }.filter { it.isNotEmpty() }
            if (ids.isEmpty()) add("RepMaxGridFavourite $id: no exercises left")
            ids.filterNot { it in exerciseIds }
                .forEach { add("RepMaxGridFavourite $id: exercise $it no longer exists") }
        }
    }

    fun assertNoOrphans(driver: SqlDriver) {
        val orphans = findOrphans(driver)
        if (orphans.isNotEmpty()) fail("Orphaned rows:\n" + orphans.joinToString("\n"))
    }

    private fun strings(driver: SqlDriver, sql: String): List<String> =
        driver.executeQuery(
            identifier = null,
            sql = sql,
            mapper = { cursor ->
                val rows = mutableListOf<String>()
                while (cursor.next().value) rows += cursor.getString(0).orEmpty()
                QueryResult.Value(rows)
            },
            parameters = 0,
        ).value

    private fun pairs(driver: SqlDriver, sql: String): List<Pair<String, String>> =
        driver.executeQuery(
            identifier = null,
            sql = sql,
            mapper = { cursor ->
                val rows = mutableListOf<Pair<String, String>>()
                while (cursor.next().value) rows += cursor.getString(0).orEmpty() to cursor.getString(1).orEmpty()
                QueryResult.Value(rows)
            },
            parameters = 0,
        ).value
}

class OrphanAuditTest {
    private val driver = createTestDriver()
    private val db = DatabaseFactory.open(driver)

    @Test
    fun aNewDatabaseHasNoOrphans() {
        OrphanAudit.assertNoOrphans(driver)
    }

    @Test
    fun findsEachKindOfAppLevelOrphan() {
        db.commentQueries.insert("2026-11-28 10:00:00", CommentOwnerType.SET, 999_999, "left behind")
        db.barbellQueries.insert(15.0, 0, 999_999)
        db.repMaxGridFavouriteQueries.insert("1,999999", "1,5", false, 0)
        db.repMaxGridFavouriteQueries.insert("", "1", false, 1)

        val orphans = OrphanAudit.findOrphans(driver)

        assertEquals(4, orphans.size, orphans.joinToString("\n"))
        assertTrue(orphans.any { it.startsWith("Comment") })
        assertTrue(orphans.any { it.startsWith("Barbell") })
        assertTrue(orphans.any { it.contains("exercise 999999") })
        assertTrue(orphans.any { it.contains("no exercises left") })
    }

    @Test
    fun deletingAnExerciseCascadesThroughForeignKeys() {
        val exerciseId = 37L
        db.trainingLogQueries.insert(exerciseId, "2026-11-28", 100.0, 5, 2, 0.0, 0, null, false, false, false, false)
        db.goalQueries.insert(0, exerciseId, 120.0, 1, 2, null, 0, 0.0, 0, null)

        db.exerciseQueries.deleteById(exerciseId)

        assertTrue(db.trainingLogQueries.selectExerciseHistory(exerciseId).executeAsList().isEmpty())
        assertTrue(db.goalQueries.selectForExercise(exerciseId).executeAsList().isEmpty())
        OrphanAudit.assertNoOrphans(driver)
    }
}
