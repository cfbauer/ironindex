package app.liftmatrix.core.backup

import app.cash.sqldelight.db.SqlPreparedStatement
import app.liftmatrix.core.prefs.PrefKey

/** How one preference is stored in a `settings` column, and read back from one (see [SettingsSnapshot]). */
internal object StoredSetting {
    /** A stored value the app can't use for its key; the restore then resets the key to its default. */
    object Unusable

    fun sqlType(key: PrefKey<*>): String = when (key) {
        is PrefKey.Bool, is PrefKey.IntKey, is PrefKey.OptionalInt, is PrefKey.LongKey, is PrefKey.OptionalLong ->
            "INTEGER"
        is PrefKey.FloatKey, is PrefKey.OptionalDouble -> "REAL"
        is PrefKey.Text, is PrefKey.OptionalText -> "TEXT"
    }

    /** Binds [value] (the type `PreferenceStore.snapshot()` gives for [key], or null) at [index]. */
    fun bind(statement: SqlPreparedStatement, index: Int, key: PrefKey<*>, value: Any?) {
        when (key) {
            is PrefKey.Bool -> statement.bindLong(index, (value as? Boolean)?.let { if (it) 1L else 0L })
            is PrefKey.IntKey, is PrefKey.OptionalInt, is PrefKey.LongKey, is PrefKey.OptionalLong ->
                statement.bindLong(index, (value as? Number)?.toLong())
            is PrefKey.FloatKey, is PrefKey.OptionalDouble ->
                statement.bindDouble(index, (value as? Number)?.let(::decimal))
            is PrefKey.Text, is PrefKey.OptionalText -> statement.bindString(index, value as? String)
        }
    }

    /** A non-null value as SQLite returned it (Long, Double or String) in [key]'s type, or [Unusable]. */
    fun typed(key: PrefKey<*>, stored: Any): Any = when (key) {
        is PrefKey.Bool -> asBoolean(stored)
        is PrefKey.IntKey, is PrefKey.OptionalInt -> asInt(stored)
        is PrefKey.LongKey, is PrefKey.OptionalLong -> stored.takeIf { it is Long } ?: Unusable
        is PrefKey.FloatKey -> (stored as? Number)?.toFloat() ?: Unusable
        is PrefKey.OptionalDouble -> (stored as? Number)?.toDouble() ?: Unusable
        is PrefKey.Text -> stored.takeIf { it is String && key.choices?.contains(it) != false } ?: Unusable
        is PrefKey.OptionalText -> stored.takeIf { it is String } ?: Unusable
    }

    private fun asBoolean(stored: Any): Any = when (stored) {
        0L -> false
        1L -> true
        else -> Unusable
    }

    private fun asInt(stored: Any): Any =
        (stored as? Long)?.takeIf { it in Int.MIN_VALUE..Int.MAX_VALUE }?.toInt() ?: Unusable

    /** A float as the decimal it shows (0.7, not 0.699999988…), so the file reads naturally. */
    private fun decimal(value: Number): Double = if (value is Float) value.toString().toDouble() else value.toDouble()
}
