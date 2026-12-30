package app.liftmatrix.core.db

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.db.SqlSchema
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile

/**
 * The Android SQLite driver for the live database.
 *
 * - The file lives in the default databases directory (`Context.getDatabasePath`), which Android backup includes
 *   (research R14). Do not move it to the no-backup directory.
 * - `SQLiteOpenHelper` sets `PRAGMA user_version` to the schema version and runs [schema] once, at creation, which
 *   seeds the built-in rows. [schema] is only ever replaced by tests.
 * - Every connection turns on foreign keys and WAL journaling.
 */
fun createAndroidDriver(
    context: Context,
    name: String = DatabaseFactory.DATABASE_NAME,
    schema: SqlSchema<QueryResult.Value<Unit>> = DatabaseFactory.Schema,
): SqlDriver =
    AndroidSqliteDriver(
        schema = schema,
        context = context,
        name = name,
        callback = object : AndroidSqliteDriver.Callback(schema) {
            override fun onConfigure(db: SupportSQLiteDatabase) {
                super.onConfigure(db)
                db.setForeignKeyConstraintsEnabled(true)
                db.enableWriteAheadLogging()
            }
        },
    )

/**
 * Opens another database file, a backup copy, as it is (contracts/platform-interfaces.md, `DatabaseFiles.open`):
 * - nothing is created, migrated or seeded: the open helper is told the file's own schema version, read from its
 *   header, so it finds nothing to do;
 * - a damaged file is reported, never deleted (the open helper's default would delete it);
 * - Android adds its `android_metadata` table on open; the backup drops it again from its copy.
 *
 * Throws when the file can't be read or has no schema version, which is never the case for a Lift Matrix database.
 */
fun openDatabaseFile(context: Context, path: String): SqlDriver {
    val version = schemaVersionInHeader(File(path))
    if (version < 1) throw IOException("Not a Lift Matrix database: schema version $version")
    return AndroidSqliteDriver(
        schema = DatabaseFactory.Schema,
        context = context,
        name = path,
        callback = AsIsCallback(version),
    )
}

/**
 * Creates a new database file (contracts/platform-interfaces.md, `DatabaseFiles.create`): the open helper runs
 * [schema] once, exactly as given, and sets `user_version` to its version. No foreign keys and no WAL: the caller
 * turns on what it needs. Android adds its `android_metadata` table.
 */
fun createDatabaseFile(context: Context, path: String, schema: SqlSchema<QueryResult.Value<Unit>>): SqlDriver {
    if (File(path).exists()) throw IOException("Already exists: $path")
    return AndroidSqliteDriver(schema = schema, context = context, name = path)
}

/** `PRAGMA user_version` as stored in the database header: 4 bytes, big-endian, at offset 60. */
private fun schemaVersionInHeader(file: File): Int =
    RandomAccessFile(file, "r").use { header ->
        if (header.length() < HEADER_SIZE) throw IOException("Too short for a SQLite database: ${file.name}")
        header.seek(USER_VERSION_OFFSET)
        header.readInt()
    }

/** No creation, no migration, and a damaged file is kept for the caller to refuse. */
private class AsIsCallback(version: Int) : SupportSQLiteOpenHelper.Callback(version) {
    override fun onCreate(db: SupportSQLiteDatabase) = Unit

    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    override fun onDowngrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    override fun onCorruption(db: SupportSQLiteDatabase) = Unit
}

private const val HEADER_SIZE = 100L
private const val USER_VERSION_OFFSET = 60L
