package app.liftmatrix.core.di

import app.liftmatrix.core.backup.BackupCreator
import app.liftmatrix.core.backup.MergeImporter
import app.liftmatrix.core.backup.RestoreService
import app.liftmatrix.core.data.CategoryRepository
import app.liftmatrix.core.data.CommentRepository
import app.liftmatrix.core.data.ExerciseRepository
import app.liftmatrix.core.data.RoutineRepository
import app.liftmatrix.core.data.TrainingLogRepository
import app.liftmatrix.core.data.WorkoutTimeRepository
import app.liftmatrix.core.db.DatabaseFactory
import app.liftmatrix.core.db.Transactions
import app.liftmatrix.core.domain.exercises.TypeChange
import app.liftmatrix.core.domain.exercises.WeightUnitChange
import app.liftmatrix.core.domain.history.CalendarQueries
import app.liftmatrix.core.domain.history.CopyWorkout
import app.liftmatrix.core.domain.history.DeleteHistory
import app.liftmatrix.core.domain.history.MoveWorkout
import app.liftmatrix.core.domain.logging.DayActions
import app.liftmatrix.core.domain.logging.Ordering
import app.liftmatrix.core.domain.logging.SetLifecycle
import app.liftmatrix.core.domain.records.PersonalRecordHook
import app.liftmatrix.core.domain.records.PersonalRecordTracker
import app.liftmatrix.core.domain.records.Recompute
import app.liftmatrix.core.domain.records.RecordTracking
import app.liftmatrix.core.domain.routines.ApplyRoutine
import app.liftmatrix.core.domain.timers.RestTimer
import app.liftmatrix.core.domain.timers.WorkoutTimer
import app.liftmatrix.core.export.CsvExporter
import app.liftmatrix.core.prefs.PreferenceStore
import app.liftmatrix.core.prefs.WorkoutTimerStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.koin.dsl.module

/**
 * Shared-core dependencies. The platform module must provide an `app.cash.sqldelight.db.SqlDriver` (configured as
 * [DatabaseFactory] requires), two `DataStore<Preferences>` qualified by [DataStores], and the platform interfaces in
 * `app.liftmatrix.core.platform`: at least `Clock` and `NameResolver`, plus `DatabaseFiles`, `WorkoutTimerNotifier`
 * and `AppRestarter` before backup or restore is used, and `TimerHost` before the rest timer is.
 */
val coreModule = module {
    single { DatabaseFactory.open(get()) }
    single { Transactions(get()) }
    single { PreferenceStore(get(DataStores.SETTINGS)) }
    single { WorkoutTimerStore(get(DataStores.WORKOUT_TIMER)) }

    // Personal records (Detail §12): the preference is followed from its own scope so the tracker can read it inside a
    // transaction.
    single { RecordTracking(get(), CoroutineScope(SupervisorJob() + Dispatchers.Default)) }
    single { Recompute(get(), get()) }
    single<PersonalRecordHook> {
        val tracking = get<RecordTracking>()
        PersonalRecordTracker(get(), get()) { tracking.isOn }
    }

    single { TrainingLogRepository(get(), get()) }
    single { CommentRepository(get(), get(), get()) }
    single { ExerciseRepository(get(), get(), get()) }
    single { CategoryRepository(get(), get(), get()) }
    single { WorkoutTimeRepository(get()) }
    single { SetLifecycle(get(), get(), get()) }
    single { Ordering(get(), get(), get()) }
    single { DayActions(get(), get(), get()) }
    single { TypeChange(get(), get(), get()) }
    single { WeightUnitChange(get(), get(), get()) }
    single { CopyWorkout(get(), get(), get()) }
    single { MoveWorkout(get(), get(), get()) }
    single { DeleteHistory(get(), get(), get()) }
    single { CalendarQueries(get()) }
    single { RoutineRepository(get(), get()) }
    // Timers (Detail §4.5, §4.6).
    single { RestTimer(get(), get(), get(), CoroutineScope(SupervisorJob() + Dispatchers.Default)) }
    single { WorkoutTimer(get(), get(), get(), get(), get(), get()) }
    single { ApplyRoutine(get(), get(), get()) }

    // Backup, restore and export (Detail §13).
    single { BackupCreator(get(), get(), get()) }
    single { MergeImporter(get(), get()) }
    single { RestoreService(get(), get(), get(), get(), get(), get()) }
    single { CsvExporter(get(), get(), get(), get()) }
}
