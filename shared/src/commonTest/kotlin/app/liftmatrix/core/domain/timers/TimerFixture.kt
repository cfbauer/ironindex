package app.liftmatrix.core.domain.timers

import app.liftmatrix.core.backup.TempFolder
import app.liftmatrix.core.backup.dataStore
import app.liftmatrix.core.data.ExerciseRepository
import app.liftmatrix.core.data.TrainingLogRepository
import app.liftmatrix.core.data.WorkoutTimeRepository
import app.liftmatrix.core.db.AtomicityHarness
import app.liftmatrix.core.model.SetValues
import app.liftmatrix.core.platform.FakeClock
import app.liftmatrix.core.platform.FakeNameResolver
import app.liftmatrix.core.platform.FakeTimerHost
import app.liftmatrix.core.platform.FakeWorkoutTimerNotifier
import app.liftmatrix.core.prefs.PreferenceStore
import app.liftmatrix.core.prefs.WorkoutTimerStore
import kotlinx.coroutines.test.TestScope
import kotlinx.datetime.LocalDate

/**
 * Both timers over an in-memory seeded database, real preference and timer stores in a temp folder, a fake clock
 * (09:00 on 2026-11-28, UTC) and recording platform fakes. The rest timer counts on the test's virtual time.
 */
class TimerFixture(scope: TestScope) {
    val folder = TempFolder()
    val harness = AtomicityHarness()
    val database = harness.database
    val clock = FakeClock()
    val preferences = PreferenceStore(scope.dataStore(folder.path / PreferenceStore.FILE_NAME))
    val store = WorkoutTimerStore(scope.dataStore(folder.path / WorkoutTimerStore.FILE_NAME))
    val trainingLog = TrainingLogRepository(database, harness.transactions)
    val exercises = ExerciseRepository(database, harness.transactions, FakeNameResolver())
    val times = WorkoutTimeRepository(database)
    val host = FakeTimerHost()
    val notifier = FakeWorkoutTimerNotifier()
    val rest = RestTimer(host, preferences, exercises, scope.backgroundScope, scope.testScheduler.timeSource)
    val workout = WorkoutTimer(store, times, trainingLog, notifier, preferences, clock)

    fun log(exerciseId: Long, date: LocalDate, weight: Double, reps: Int, pending: Boolean = false): Long =
        trainingLog.insert(exerciseId, date, SetValues(weight, reps), isPending = pending, timerAutoStart = pending)

    companion object {
        const val BENCH = 37L
        const val SQUAT = 65L
        val TODAY = LocalDate(2026, 11, 28)
        val YESTERDAY = LocalDate(2026, 11, 27)
    }
}
