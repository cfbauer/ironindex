package app.liftmatrix.core.prefs

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** A workout timer that is running: the date it belongs to (`yyyy-MM-dd`) and when it started. */
data class RunningWorkoutTimer(val workoutDate: String, val startEpochMillis: Long)

/**
 * The workout timer's running state (Detail §4.6: `workout_date`, `start_millis`).
 *
 * It is device state, not a setting, so it lives in its own file outside every backup: not in the backup file's
 * `settings` row and not in Android backup (on Android the file is in the no-backup folder, research R14). A
 * restored or transferred install therefore never shows a timer that was running on another device. Finished
 * workout times are `WorkoutTime` rows in the database and are backed up as usual.
 */
class WorkoutTimerStore(private val dataStore: DataStore<Preferences>) {
    val running: Flow<RunningWorkoutTimer?> = dataStore.data.map(::read).distinctUntilChanged()

    suspend fun current(): RunningWorkoutTimer? = read(dataStore.data.first())

    suspend fun start(timer: RunningWorkoutTimer) {
        dataStore.edit {
            it[WORKOUT_DATE] = timer.workoutDate
            it[START_MILLIS] = timer.startEpochMillis
        }
    }

    /** Stop or Cancel Timer, and every restore (Detail §13.2): the timer is no longer running. */
    suspend fun clear() {
        dataStore.edit {
            it.remove(WORKOUT_DATE)
            it.remove(START_MILLIS)
        }
    }

    private fun read(preferences: Preferences): RunningWorkoutTimer? {
        val date = preferences[WORKOUT_DATE]
        val start = preferences[START_MILLIS]
        return if (date != null && start != null) RunningWorkoutTimer(date, start) else null
    }

    companion object {
        /** File name; the platform puts it where no backup reaches (Android: `noBackupFilesDir`). */
        const val FILE_NAME: String = "liftmatrix_workout_timer.preferences_pb"

        private val WORKOUT_DATE = stringPreferencesKey("workout_date")
        private val START_MILLIS = longPreferencesKey("start_millis")
    }
}
