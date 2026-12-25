package app.liftmatrix.core.prefs

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import okio.Path.Companion.toPath
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

class WorkoutTimerStoreTest {
    private fun TestScope.dataStore(name: String) = Files.createTempDirectory("timer").resolve(name).let { file ->
        PreferenceDataStoreFactory.createWithPath(
            scope = CoroutineScope(StandardTestDispatcher(testScheduler) + backgroundScope.coroutineContext),
            produceFile = { file.toString().toPath() },
        )
    }

    @Test
    fun startThenClear() = runTest {
        val store = WorkoutTimerStore(dataStore(WorkoutTimerStore.FILE_NAME))
        assertNull(store.current())

        store.start(RunningWorkoutTimer("2026-11-29", 1_795_900_000_000))
        assertEquals(RunningWorkoutTimer("2026-11-29", 1_795_900_000_000), store.current())

        store.clear()
        assertNull(store.current())
    }

    @Test
    fun timerStateIsNotInTheBackupSnapshot() = runTest {
        val timer = WorkoutTimerStore(dataStore(WorkoutTimerStore.FILE_NAME))
        val settings = PreferenceStore(dataStore(PreferenceStore.FILE_NAME))
        timer.start(RunningWorkoutTimer("2026-11-29", 1L))

        val snapshot = settings.snapshot()

        assertFalse("workout_date" in snapshot)
        assertFalse("start_millis" in snapshot)
    }
}
