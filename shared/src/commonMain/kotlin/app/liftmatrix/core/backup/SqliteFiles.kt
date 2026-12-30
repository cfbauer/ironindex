package app.liftmatrix.core.backup

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlCursor
import app.cash.sqldelight.db.SqlDriver
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath

/** SQLite file handling shared by backup and restore. */
internal object SqliteFiles {
    /** The first 16 bytes of every SQLite 3 database file. */
    private val HEADER = "SQLite format 3\u0000".encodeToByteArray()

    private val SIDE_FILE_SUFFIXES = listOf("-wal", "-shm", "-journal")

    fun hasSqliteHeader(bytes: ByteArray): Boolean =
        bytes.size >= HEADER.size && bytes.copyOfRange(0, HEADER.size).contentEquals(HEADER)

    fun wal(database: Path): Path = "$database-wal".toPath()

    /** Deletes [database] and the side files SQLite may have left next to it. Missing files are fine. */
    fun delete(fileSystem: FileSystem, database: Path) {
        fileSystem.delete(database)
        SIDE_FILE_SUFFIXES.forEach { fileSystem.delete("$database$it".toPath()) }
    }

    /** A rollback journal instead of WAL, so the file is complete on its own and opens with no `-wal` or `-shm`. */
    fun useRollbackJournal(driver: SqlDriver) {
        runReturningRow(driver, "PRAGMA journal_mode = DELETE")
    }

    /**
     * Runs a statement that returns a row, such as a PRAGMA that changes a setting. The row is read because Android
     * only runs a query when its cursor is first moved.
     */
    fun runReturningRow(driver: SqlDriver, sql: String) {
        driver.executeQuery(null, sql, { cursor -> QueryResult.Value(cursor.next().value) }, 0)
    }

    fun userVersion(driver: SqlDriver): Long =
        driver.executeQuery(
            identifier = null,
            sql = "PRAGMA user_version",
            mapper = { cursor -> QueryResult.Value(if (cursor.next().value) cursor.getLong(0) ?: 0L else 0L) },
            parameters = 0,
        ).value

    fun setUserVersion(driver: SqlDriver, version: Long) {
        driver.execute(null, "PRAGMA user_version = $version", 0)
    }

    /** Table names, lower-cased (SQLite table names are case-insensitive). */
    fun tableNames(driver: SqlDriver): Set<String> =
        driver.executeQuery(
            identifier = null,
            sql = "SELECT lower(name) FROM sqlite_master WHERE type = 'table'",
            mapper = { cursor ->
                val names = mutableSetOf<String>()
                while (cursor.next().value) cursor.getString(0)?.let(names::add)
                QueryResult.Value(names)
            },
            parameters = 0,
        ).value

    /** SQLite's structural check: true when the file isn't damaged. */
    fun passesQuickCheck(driver: SqlDriver): Boolean =
        driver.executeQuery(
            identifier = null,
            sql = "PRAGMA quick_check",
            mapper = { cursor -> QueryResult.Value(cursor.next().value && cursor.getString(0) == "ok") },
            parameters = 0,
        ).value

    /** Writes [text] to [path] and flushes it to storage, so it survives a crash or power loss. */
    fun writeDurably(fileSystem: FileSystem, path: Path, text: String) {
        val bytes = text.encodeToByteArray()
        fileSystem.openReadWrite(path).use { handle ->
            handle.resize(0)
            handle.write(0, bytes, 0, bytes.size)
            handle.flush()
        }
    }
}

/** Reads a row's columns left to right, so no column index is written out. */
internal class CursorColumns(private val cursor: SqlCursor) {
    private var index = 0

    fun long(): Long? = cursor.getLong(index++)

    fun int(): Int? = long()?.toInt()

    fun double(): Double? = cursor.getDouble(index++)

    fun string(): String? = cursor.getString(index++)

    fun boolean(): Boolean = long() == 1L
}

/** Every row of [sql], each read by [read]. */
internal fun <T> SqlDriver.readRows(sql: String, read: CursorColumns.() -> T): List<T> =
    executeQuery(
        identifier = null,
        sql = sql,
        mapper = { cursor ->
            val rows = mutableListOf<T>()
            while (cursor.next().value) rows += CursorColumns(cursor).read()
            QueryResult.Value(rows)
        },
        parameters = 0,
    ).value

/** Runs [block] on each row of [sql] while the cursor is open, without holding every row in memory. */
internal fun SqlDriver.forEachRow(sql: String, block: CursorColumns.() -> Unit) {
    executeQuery(
        identifier = null,
        sql = sql,
        mapper = { cursor ->
            while (cursor.next().value) CursorColumns(cursor).block()
            QueryResult.Unit
        },
        parameters = 0,
    )
}
