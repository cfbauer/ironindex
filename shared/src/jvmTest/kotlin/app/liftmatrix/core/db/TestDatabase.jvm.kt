package app.liftmatrix.core.db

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

actual fun createNewTestDriver(path: String, schema: SqlSchema<QueryResult.Value<Unit>>): SqlDriver {
    check(!java.io.File(path).exists()) { "$path already exists" }
    val driver = SingleConnectionDriver(java.sql.DriverManager.getConnection("jdbc:sqlite:$path"))
    object : app.cash.sqldelight.TransacterImpl(driver) {}.transaction { schema.create(driver) }
    driver.execute(null, "PRAGMA user_version = ${schema.version}", 0)
    return driver
}

/**
 * Keeps one connection for its whole life, as the Android driver does, so `ATTACH` and `PRAGMA foreign_keys` last
 * until it is closed. ([JdbcSqliteDriver] opens a connection per statement for a file outside a transaction.)
 */
private class SingleConnectionDriver(private val connection: java.sql.Connection) :
    app.cash.sqldelight.driver.jdbc.JdbcDriver() {
    override fun getConnection(): java.sql.Connection = connection

    override fun closeConnection(connection: java.sql.Connection) = Unit

    override fun close() = connection.close()

    override fun addListener(vararg queryKeys: String, listener: app.cash.sqldelight.Query.Listener) = Unit

    override fun removeListener(vararg queryKeys: String, listener: app.cash.sqldelight.Query.Listener) = Unit

    override fun notifyListeners(vararg queryKeys: String) = Unit
}
