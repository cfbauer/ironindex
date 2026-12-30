package app.liftmatrix.core.db

import app.cash.sqldelight.TransactionWithReturn
import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.db.SqlPreparedStatement
import app.liftmatrix.db.LiftMatrixDb

/**
 * The one way to run a multi-row or destructive write (Constitution II, SC-007): copy, move, reorder, delete,
 * type and unit changes, routine apply, restore. Everything inside [write] commits together or not at all.
 *
 * Calls are blocking; callers run them off the main thread (research R4).
 */
class Transactions(
    private val database: LiftMatrixDb,
    private val faultHook: FaultHook? = null,
) {
    fun <R> write(body: TransactionWithReturn<R>.() -> R): R {
        faultHook?.enter()
        try {
            return database.transactionWithResult { body() }
        } finally {
            faultHook?.exit()
        }
    }
}

/**
 * Test-only fault injection for the atomicity harness (T018, SC-007). Inert unless [failAfterStatements] is set.
 *
 * While a [Transactions.write] is running, [FaultInjectingDriver] reports every write statement here; once more than
 * [failAfterStatements] have run, the next one throws [InjectedFault] instead of executing.
 */
class FaultHook {
    var failAfterStatements: Int? = null

    /** Write statements run inside the outermost [Transactions.write] most recently entered. */
    var statementsInLastWrite: Int = 0
        private set

    private var depth = 0

    internal fun enter() {
        if (depth == 0) statementsInLastWrite = 0
        depth++
    }

    internal fun exit() {
        depth--
    }

    internal fun beforeStatement() {
        if (depth == 0) return
        val limit = failAfterStatements
        if (limit != null && statementsInLastWrite >= limit) throw InjectedFault(statementsInLastWrite + 1)
        statementsInLastWrite++
    }
}

class InjectedFault(statement: Int) : RuntimeException("Injected fault at write statement $statement")

/** Wraps a driver so [FaultHook] sees every write statement. Used only by tests. */
class FaultInjectingDriver(
    private val delegate: SqlDriver,
    private val hook: FaultHook,
) : SqlDriver by delegate {
    override fun execute(
        identifier: Int?,
        sql: String,
        parameters: Int,
        binders: (SqlPreparedStatement.() -> Unit)?,
    ): QueryResult<Long> {
        hook.beforeStatement()
        return delegate.execute(identifier, sql, parameters, binders)
    }
}
