package app.liftmatrix.core.db

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver

/** Every table's rows, each row rendered with SQLite's `quote()` and ordered by rowid, for row-for-row comparisons. */
fun SqlDriver.tableRows(): Map<String, List<String>> =
    tableNames().associateWith { table ->
        val columns = strings("SELECT name FROM pragma_table_info('$table') ORDER BY cid")
        val row = columns.joinToString(" || ',' || ") { "quote(\"$it\")" }
        strings("SELECT $row FROM \"$table\" ORDER BY rowid")
    }

fun SqlDriver.tableNames(): List<String> =
    strings("SELECT name FROM sqlite_master WHERE type = 'table' ORDER BY name")

/** The first column of every row of [sql], with SQL NULL read as an empty string. */
fun SqlDriver.strings(sql: String): List<String> =
    executeQuery(
        identifier = null,
        sql = sql,
        mapper = { cursor ->
            val rows = mutableListOf<String>()
            while (cursor.next().value) rows += cursor.getString(0).orEmpty()
            QueryResult.Value(rows)
        },
        parameters = 0,
    ).value

/** The first column of the first row of [sql] as a number. */
fun SqlDriver.long(sql: String): Long =
    executeQuery(
        identifier = null,
        sql = sql,
        mapper = { cursor -> QueryResult.Value(if (cursor.next().value) cursor.getLong(0) else null) },
        parameters = 0,
    ).value ?: error("No row for $sql")

fun SqlDriver.exec(sql: String) {
    execute(identifier = null, sql = sql, parameters = 0)
}
