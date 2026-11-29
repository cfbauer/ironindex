package app.ironindex.core.db

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import java.util.Properties

actual fun createTestDriver(): SqlDriver = jdbcTestDriver(JdbcSqliteDriver.IN_MEMORY)

/** sqlite-jdbc driver with the same pragmas as the app's driver; creates (and seeds) or migrates via the schema. */
fun jdbcTestDriver(url: String): SqlDriver =
    JdbcSqliteDriver(url, Properties().apply { put("foreign_keys", "true") }, DatabaseFactory.Schema)
