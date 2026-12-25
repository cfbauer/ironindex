package app.liftmatrix.core.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import okio.Path.Companion.toPath
import java.io.File

/**
 * The preference file on Android: `files/datastore/liftmatrix.preferences_pb`. Android backup includes exactly this
 * folder (research R14, res/xml/backup_rules.xml), so do not move it. Create one instance per process (DataStore
 * refuses two on the same file); dependency injection holds it as a singleton.
 */
fun createPreferenceDataStore(context: Context): DataStore<Preferences> =
    dataStoreAt(context.filesDir.resolve("datastore").resolve(PreferenceStore.FILE_NAME))

/**
 * The workout timer's running state: `no_backup/datastore/liftmatrix_workout_timer.preferences_pb`. Android never
 * backs up `noBackupFilesDir`, so a running timer never travels to another install (research R14). One instance per
 * process, like the preference file.
 */
fun createWorkoutTimerDataStore(context: Context): DataStore<Preferences> =
    dataStoreAt(context.noBackupFilesDir.resolve("datastore").resolve(WorkoutTimerStore.FILE_NAME))

private fun dataStoreAt(file: File): DataStore<Preferences> =
    PreferenceDataStoreFactory.createWithPath(produceFile = { file.absolutePath.toPath() })
