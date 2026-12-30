package app.liftmatrix.core.db

import app.cash.sqldelight.db.SqlDriver
import app.liftmatrix.db.LiftMatrixDb
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * Proves a multi-step operation is atomic (Constitution II, SC-007).
 *
 * [assertAtomic] runs the operation repeatedly, failing it at write statement 1, then 2, then 3 and so on inside
 * [Transactions.write], and checks after each failure that every table is row-for-row identical to before. It stops
 * when the operation completes without reaching the fault.
 */
class AtomicityHarness {
    val hook = FaultHook()
    val driver: SqlDriver = FaultInjectingDriver(createTestDriver(), hook)
    val database: LiftMatrixDb = DatabaseFactory.open(driver)
    val transactions = Transactions(database, hook)

    /** Every table's rows, each row rendered with SQLite's `quote()`, ordered by rowid. */
    fun snapshot(): Map<String, List<String>> = driver.tableRows()

    fun assertAtomic(maxStatements: Int = MAX_STATEMENTS, operation: () -> Unit) {
        for (failAfter in 0..maxStatements) {
            val before = snapshot()
            hook.failAfterStatements = failAfter
            try {
                operation()
            } catch (_: InjectedFault) {
                hook.failAfterStatements = null
                assertEquals(before, snapshot(), "Database changed after a fault at write statement ${failAfter + 1}")
                continue
            } finally {
                hook.failAfterStatements = null
            }
            assertTrue(
                hook.statementsInLastWrite > 0,
                "The operation wrote nothing inside Transactions.write, so its atomicity was not tested",
            )
            return
        }
        fail("The operation did not complete within $maxStatements write statements")
    }

    private companion object {
        const val MAX_STATEMENTS = 10_000
    }
}

class AtomicityHarnessTest {
    @Test
    fun forcedFailureInsideTheHelperLeavesTheDatabaseUnchanged() {
        val harness = AtomicityHarness()
        val before = harness.snapshot()
        harness.hook.failAfterStatements = 2

        assertFailsWith<InjectedFault> {
            harness.transactions.write {
                harness.database.categoryQueries.insert("One", null, 0, 1)
                harness.database.categoryQueries.insert("Two", null, 0, 2)
                harness.database.categoryQueries.insert("Three", null, 0, 3)
            }
        }

        harness.hook.failAfterStatements = null
        assertEquals(before, harness.snapshot())
    }

    @Test
    fun assertAtomicFailsEachStatementInTurnThenCompletes() {
        val harness = AtomicityHarness()
        var attempts = 0
        harness.assertAtomic {
            attempts++
            harness.transactions.write {
                harness.database.categoryQueries.insert("One", null, 0, 1)
                harness.database.categoryQueries.insert("Two", null, 0, 2)
            }
        }
        assertEquals(3, attempts, "fault at statement 1, fault at statement 2, then success")
        assertEquals(13L, harness.database.categoryQueries.countAll().executeAsOne())
    }

    @Test
    fun writesOutsideTheHelperAreReportedAsUntested() {
        val harness = AtomicityHarness()
        assertFailsWith<AssertionError> {
            harness.assertAtomic { harness.database.categoryQueries.insert("Loose", null, 0, 1) }
        }
    }
}
