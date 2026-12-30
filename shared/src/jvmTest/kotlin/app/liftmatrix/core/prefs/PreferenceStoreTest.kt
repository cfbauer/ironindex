package app.liftmatrix.core.prefs

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import okio.Path.Companion.toPath
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class PreferenceStoreTest {
    private fun TestScope.newStore(): PreferenceStore {
        val file = Files.createTempDirectory("prefs").resolve(PreferenceStore.FILE_NAME)
        val scope = CoroutineScope(StandardTestDispatcher(testScheduler) + backgroundScope.coroutineContext)
        return PreferenceStore(
            PreferenceDataStoreFactory.createWithPath(scope = scope, produceFile = { file.toString().toPath() }),
        )
    }

    @Test
    fun registryNamesAreUniqueAndMatchDetailDefaults() {
        assertEquals(PrefKeys.all.size, PrefKeys.all.map { it.name }.toSet().size)
        assertEquals(180L, PrefKeys.REST_TIMER_SECONDS.default)
        assertEquals(0.5f, PrefKeys.REST_TIMER_VOLUME.default)
        assertEquals(true, PrefKeys.TRACK_PERSONAL_RECORDS.default)
        assertEquals("LIGHT", PrefKeys.APP_THEME.default)
        assertEquals("METRIC", PrefKeys.UNIT_SYSTEM.default)
        assertEquals(1, PrefKeys.ANALYSIS_BREAKDOWN_SETTINGS_TIME_PERIOD.default)
        val names = PrefKeys.all.map { it.name }
        assertFalse("workout_date" in names, "timer state is not a preference")
        assertFalse("start_millis" in names, "timer state is not a preference")
    }

    @Test
    fun derivedDefaults() {
        assertEquals(2.5, PrefKeys.defaultWeightIncrement(UnitSystem.METRIC))
        assertEquals(5.0, PrefKeys.defaultWeightIncrement(UnitSystem.IMPERIAL))
        assertEquals(7, PrefKeys.firstDayOfWeekFor(7))
        assertEquals(6, PrefKeys.firstDayOfWeekFor(6))
        assertEquals(1, PrefKeys.firstDayOfWeekFor(5), "Friday-first locales fall back to Monday")
    }

    @Test
    fun readsDefaultsThenWrittenValues() = runTest {
        val store = newStore()
        assertEquals(180L, store.get(PrefKeys.REST_TIMER_SECONDS))
        assertNull(store.get(PrefKeys.WEIGHT_INCREMENT))

        store.set(PrefKeys.REST_TIMER_SECONDS, 90L)
        store.set(PrefKeys.WEIGHT_INCREMENT, 1.25)
        assertEquals(90L, store.get(PrefKeys.REST_TIMER_SECONDS))
        assertEquals(1.25, store.get(PrefKeys.WEIGHT_INCREMENT))

        store.set(PrefKeys.WEIGHT_INCREMENT, null)
        assertNull(store.get(PrefKeys.WEIGHT_INCREMENT))
    }

    @Test
    fun restoreFollowsTheBackupContract() = runTest {
        val store = newStore()
        store.set(PrefKeys.KEEP_SCREEN_ON, true)
        store.set(PrefKeys.MARK_SETS_COMPLETE, true)

        // As read from a SQLite settings row: integers and booleans arrive as Long, reals as Double.
        store.restore(
            mapOf(
                "rest_timer_seconds" to 60L,
                "rest_timer_volume" to 0.75,
                "mark_sets_complete" to 1L,
                "unit_system" to "IMPERIAL",
                "weight_increment" to 5.0,
                "a_key_from_the_future" to "ignored",
            ),
        )

        assertEquals(60L, store.get(PrefKeys.REST_TIMER_SECONDS))
        assertEquals(0.75f, store.get(PrefKeys.REST_TIMER_VOLUME))
        assertTrue(store.get(PrefKeys.MARK_SETS_COMPLETE))
        assertEquals("IMPERIAL", store.get(PrefKeys.UNIT_SYSTEM))
        assertEquals(5.0, store.get(PrefKeys.WEIGHT_INCREMENT))
        assertFalse(store.get(PrefKeys.KEEP_SCREEN_ON), "missing from the file: reset to default, not kept")
        assertFalse(store.get(PrefKeys.TRAINING_LOG_INITIAL_LOAD), "first-run tutorials are turned off")
        assertTrue(store.get(PrefKeys.REP_MAXES_GRAPH_INFO_SHOWN), "info hints are marked shown")
    }

    @Test
    fun snapshotHoldsEveryBackedUpKey() = runTest {
        val store = newStore()
        store.set(PrefKeys.UNIT_SYSTEM, "IMPERIAL")
        val snapshot = store.snapshot()
        assertEquals(PrefKeys.all.map { it.name }.toSet(), snapshot.keys)
        assertEquals("IMPERIAL", snapshot["unit_system"])
        assertEquals(180L, snapshot["rest_timer_seconds"])
        assertFalse("start_millis" in snapshot)
    }
}
