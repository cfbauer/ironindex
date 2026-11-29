package app.ironindex.core.db

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.android.AndroidSqliteDriver

/**
 * The Android SQLite driver for the live database.
 *
 * - The file lives in the default databases directory (`Context.getDatabasePath`), which Android backup includes
 *   (research R14). Do not move it to the no-backup directory.
 * - `SQLiteOpenHelper` sets `PRAGMA user_version` to the schema version and runs [DatabaseFactory.Schema] once, at
 *   creation, which seeds the built-in rows.
 * - Every connection turns on foreign keys and WAL journaling.
 */
fun createAndroidDriver(context: Context, name: String = DatabaseFactory.DATABASE_NAME): SqlDriver =
    AndroidSqliteDriver(
        schema = DatabaseFactory.Schema,
        context = context,
        name = name,
        callback = object : AndroidSqliteDriver.Callback(DatabaseFactory.Schema) {
            override fun onConfigure(db: SupportSQLiteDatabase) {
                super.onConfigure(db)
                db.setForeignKeyConstraintsEnabled(true)
                db.enableWriteAheadLogging()
            }
        },
    )
