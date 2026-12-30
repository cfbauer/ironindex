package app.liftmatrix.core.db

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.db.SqlSchema
import app.liftmatrix.db.LiftMatrixDb

/**
 * A new in-memory database, created and seeded through [DatabaseFactory.Schema] with foreign keys on, exactly as
 * the app's driver does. Implemented with the sqlite-jdbc driver on both JVM-based targets (jvm and Android host
 * tests), so every commonTest database test runs on both.
 */
expect fun createTestDriver(): SqlDriver

fun createTestDatabase(): LiftMatrixDb = DatabaseFactory.open(createTestDriver())

/**
 * The database file at [path], opened the way the app opens its live database: created and seeded through [schema]
 * when new, migrated when older, with foreign keys on and WAL journaling.
 */
expect fun openLiveTestDriver(path: String, schema: SqlSchema<QueryResult.Value<Unit>>): SqlDriver

/** The database file at [path], opened as it is: nothing created, migrated or seeded (a backup copy). */
expect fun openRawTestDriver(path: String): SqlDriver

/**
 * A new database file at [path], created through [schema] exactly as given, on one connection with foreign keys off
 * and a rollback journal: as `DatabaseFiles.create` makes the copy a FitNotes conversion fills.
 */
expect fun createNewTestDriver(path: String, schema: SqlSchema<QueryResult.Value<Unit>>): SqlDriver
