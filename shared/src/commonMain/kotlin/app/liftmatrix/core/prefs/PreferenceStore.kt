package app.liftmatrix.core.prefs

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/**
 * Preferences, kept outside the database in a DataStore file (Detail §2, research R5). Reads fall back to each
 * key's defined default. The platform supplies the [DataStore]; on Android it lives under `files/datastore/`, the
 * path Android backup includes (research R14).
 */
// One cohesive API over one DataStore file: get, set, observe, snapshot and restore plus their type mapping.
@Suppress("TooManyFunctions")
class PreferenceStore(private val dataStore: DataStore<Preferences>) {
    fun <T> observe(key: PrefKey<T>): Flow<T> = dataStore.data.map { read(it, key) }.distinctUntilChanged()

    suspend fun <T> get(key: PrefKey<T>): T = read(dataStore.data.first(), key)

    suspend fun <T> set(key: PrefKey<T>, value: T) {
        dataStore.edit { write(it, key, value) }
    }

    suspend fun reset(key: PrefKey<*>) {
        dataStore.edit { it.remove(storageKey(key)) }
    }

    /** Every key and its current value (default when unset): the backup file's `settings` row. */
    suspend fun snapshot(): Map<String, Any?> {
        val preferences = dataStore.data.first()
        return PrefKeys.all.associate { it.name to read(preferences, it) }
    }

    /**
     * Writes a backup's `settings` row back (contracts/backup-file.md): a key present in [values] is restored
     * exactly, a key missing from it is reset to its default (never kept from the live settings), unknown keys are
     * ignored, and first-run tutorials and hints are marked as shown. One DataStore edit, so it applies all or nothing.
     */
    suspend fun restore(values: Map<String, Any?>) {
        dataStore.edit { preferences ->
            PrefKeys.all.forEach { key ->
                if (key.name in values) {
                    writeRaw(preferences, key, values[key.name])
                } else {
                    preferences.remove(storageKey(key))
                }
            }
            PrefKeys.shownValues.forEach { (key, shown) -> preferences[booleanPreferencesKey(key.name)] = shown }
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun <T> read(preferences: Preferences, key: PrefKey<T>): T =
        (preferences[storageKey(key)] ?: key.default) as T

    private fun <T> write(preferences: MutablePreferences, key: PrefKey<T>, value: T) {
        if (value == null) preferences.remove(storageKey(key)) else writeRaw(preferences, key, value)
    }

    /** Writes a value that may come from a SQLite column (Long for integers and booleans, Double for reals). */
    private fun writeRaw(preferences: MutablePreferences, key: PrefKey<*>, raw: Any?) {
        if (raw == null) {
            preferences.remove(storageKey(key))
            return
        }
        when (key) {
            is PrefKey.Bool -> preferences[booleanPreferencesKey(key.name)] = asBoolean(raw)
            is PrefKey.IntKey -> preferences[intPreferencesKey(key.name)] = asNumber(raw).toInt()
            is PrefKey.OptionalInt -> preferences[intPreferencesKey(key.name)] = asNumber(raw).toInt()
            is PrefKey.LongKey -> preferences[longPreferencesKey(key.name)] = asNumber(raw).toLong()
            is PrefKey.OptionalLong -> preferences[longPreferencesKey(key.name)] = asNumber(raw).toLong()
            is PrefKey.FloatKey -> preferences[floatPreferencesKey(key.name)] = asNumber(raw).toFloat()
            is PrefKey.OptionalDouble -> preferences[doublePreferencesKey(key.name)] = asNumber(raw).toDouble()
            is PrefKey.Text -> preferences[stringPreferencesKey(key.name)] = raw.toString()
            is PrefKey.OptionalText -> preferences[stringPreferencesKey(key.name)] = raw.toString()
        }
    }

    private fun asBoolean(raw: Any): Boolean = when (raw) {
        is Boolean -> raw
        is Number -> raw.toLong() != 0L
        else -> raw.toString().toBooleanStrict()
    }

    private fun asNumber(raw: Any): Number = raw as? Number ?: raw.toString().toDouble()

    private fun storageKey(key: PrefKey<*>): Preferences.Key<*> = when (key) {
        is PrefKey.Bool -> booleanPreferencesKey(key.name)
        is PrefKey.IntKey, is PrefKey.OptionalInt -> intPreferencesKey(key.name)
        is PrefKey.LongKey, is PrefKey.OptionalLong -> longPreferencesKey(key.name)
        is PrefKey.FloatKey -> floatPreferencesKey(key.name)
        is PrefKey.OptionalDouble -> doublePreferencesKey(key.name)
        is PrefKey.Text, is PrefKey.OptionalText -> stringPreferencesKey(key.name)
    }

    companion object {
        /** DataStore file name; the platform places it under `files/datastore/` (research R14). */
        const val FILE_NAME: String = "liftmatrix.preferences_pb"
    }
}
