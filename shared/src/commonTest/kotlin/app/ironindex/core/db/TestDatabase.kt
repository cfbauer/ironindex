package app.ironindex.core.db

import app.cash.sqldelight.db.SqlDriver
import app.ironindex.db.IronIndexDb

/**
 * A new in-memory database, created and seeded through [DatabaseFactory.Schema] with foreign keys on, exactly as
 * the app's driver does. Implemented with the sqlite-jdbc driver on both JVM-based targets (jvm and Android host
 * tests), so every commonTest database test runs on both.
 */
expect fun createTestDriver(): SqlDriver

fun createTestDatabase(): IronIndexDb = DatabaseFactory.open(createTestDriver())
