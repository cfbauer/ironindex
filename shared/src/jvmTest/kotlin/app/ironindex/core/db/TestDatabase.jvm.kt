package app.ironindex.core.db

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.db.SqlSchema
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import java.util.Properties

actual fun createTestDriver(): SqlDriver = jdbcTestDriver(JdbcSqliteDriver.IN_MEMORY)

/** sqlite-jdbc driver with the same pragmas as the app's driver; creates (and seeds) or migrates via the schema. */
fun jdbcTestDriver(url: String): SqlDriver =
    JdbcSqliteDriver(url, Properties().apply { put("foreign_keys", "true") }, DatabaseFactory.Schema)

actual fun openLiveTestDriver(path: String, schema: SqlSchema<QueryResult.Value<Unit>>): SqlDriver =
    JdbcSqliteDriver(
        "jdbc:sqlite:$path",
        Properties().apply {
            put("foreign_keys", "true")
            put("journal_mode", "WAL")
        },
        schema,
    )

actual fun openRawTestDriver(path: String): SqlDriver = JdbcSqliteDriver("jdbc:sqlite:$path", Properties())
