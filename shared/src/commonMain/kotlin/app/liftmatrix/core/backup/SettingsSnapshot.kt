package app.liftmatrix.core.backup

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlCursor
import app.cash.sqldelight.db.SqlDriver
import app.liftmatrix.core.prefs.PrefKey
import app.liftmatrix.core.prefs.PrefKeys

/**
 * The backup file's `settings` table (contracts/backup-file.md, Detail §13.1): one row, with a column per key in
 * [PrefKeys.all] typed INTEGER (whole numbers, and booleans as 0 or 1), REAL or TEXT, and NULL for an unset key.
 *
 * It is written only into a backup copy and read only from a restore copy, never the live database. Reading is
 * forgiving, because the file comes from outside the app: an unknown column is ignored, and a value of the wrong type
 * or outside a key's choices is left out, so the restore resets that key to its default.
 */
object SettingsSnapshot {
    const val TABLE: String = "settings"

    /** Replaces the table in the database [driver] has open with one row holding [values] (by key name). */
    fun write(driver: SqlDriver, values: Map<String, Any?>) {
        drop(driver)
        val keys = PrefKeys.all
        val columns = keys.joinToString { "\"${it.name}\" ${StoredSetting.sqlType(it)}" }
        // Qualified with `main`, so an attached database's own `settings` table (FitNotes has one) is never touched.
        driver.execute(null, "CREATE TABLE main.$TABLE ($columns)", 0)
        val names = keys.joinToString { "\"${it.name}\"" }
        val placeholders = keys.joinToString { "?" }
        driver.execute(null, "INSERT INTO main.$TABLE ($names) VALUES ($placeholders)", keys.size) {
            keys.forEachIndexed { index, key -> StoredSetting.bind(this, index, key, values[key.name]) }
        }
    }

    /**
     * The row's usable values for the keys the app knows, typed as `PreferenceStore.restore` takes them. A key with
     * no usable value is absent. Empty when the table or its row is missing.
     */
    fun read(driver: SqlDriver): Map<String, Any?> {
        val present = if (exists(driver)) columnNames(driver) else emptySet()
        val keys = PrefKeys.all.filter { it.name in present }
        if (keys.isEmpty()) return emptyMap()
        val columns = keys.joinToString { "typeof(\"${it.name}\"), \"${it.name}\"" }
        return driver.executeQuery(
            identifier = null,
            sql = "SELECT $columns FROM $TABLE LIMIT 1",
            mapper = { cursor ->
                QueryResult.Value(if (cursor.next().value) usableValues(cursor, keys) else emptyMap())
            },
            parameters = 0,
        ).value
    }

    fun exists(driver: SqlDriver): Boolean =
        driver.executeQuery(
            identifier = null,
            sql = "SELECT count(*) FROM sqlite_master WHERE type = 'table' AND lower(name) = '$TABLE'",
            mapper = { cursor -> QueryResult.Value(cursor.next().value && cursor.getLong(0) == 1L) },
            parameters = 0,
        ).value

    /** A restored database keeps no `settings` table. */
    fun drop(driver: SqlDriver) {
        driver.execute(null, "DROP TABLE IF EXISTS main.$TABLE", 0)
    }

    private fun columnNames(driver: SqlDriver): Set<String> =
        driver.executeQuery(
            identifier = null,
            sql = "SELECT name FROM pragma_table_info('$TABLE')",
            mapper = { cursor ->
                val names = mutableSetOf<String>()
                while (cursor.next().value) cursor.getString(0)?.let(names::add)
                QueryResult.Value(names)
            },
            parameters = 0,
        ).value

    /** Each key's pair of columns: SQLite's `typeof()`, then the value. A value the key can't use is left out. */
    private fun usableValues(cursor: SqlCursor, keys: List<PrefKey<*>>): Map<String, Any?> {
        val values = mutableMapOf<String, Any?>()
        keys.forEachIndexed { index, key ->
            val column = index * 2 + 1
            val value = when (cursor.getString(index * 2)) {
                "integer" -> cursor.getLong(column)?.let { StoredSetting.typed(key, it) }
                "real" -> cursor.getDouble(column)?.let { StoredSetting.typed(key, it) }
                "text" -> cursor.getString(column)?.let { StoredSetting.typed(key, it) }
                "null" -> null
                else -> StoredSetting.Unusable
            }
            if (value != StoredSetting.Unusable) values[key.name] = value
        }
        return values
    }
}
