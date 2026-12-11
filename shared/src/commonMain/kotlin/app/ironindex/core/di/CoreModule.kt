package app.ironindex.core.di

import app.ironindex.core.backup.BackupCreator
import app.ironindex.core.backup.MergeImporter
import app.ironindex.core.backup.RestoreService
import app.ironindex.core.data.CategoryRepository
import app.ironindex.core.data.CommentRepository
import app.ironindex.core.data.ExerciseRepository
import app.ironindex.core.data.RoutineRepository
import app.ironindex.core.data.TrainingLogRepository
import app.ironindex.core.data.WorkoutTimeRepository
import app.ironindex.core.db.DatabaseFactory
import app.ironindex.core.db.Transactions
import app.ironindex.core.domain.exercises.TypeChange
import app.ironindex.core.domain.exercises.WeightUnitChange
import app.ironindex.core.domain.history.CalendarQueries
import app.ironindex.core.domain.history.CopyWorkout
import app.ironindex.core.domain.history.DeleteHistory
import app.ironindex.core.domain.history.MoveWorkout
import app.ironindex.core.domain.logging.DayActions
import app.ironindex.core.domain.logging.Ordering
import app.ironindex.core.domain.logging.SetLifecycle
import app.ironindex.core.domain.records.PersonalRecordHook
import app.ironindex.core.domain.records.PersonalRecordTracker
import app.ironindex.core.domain.records.Recompute
import app.ironindex.core.domain.records.RecordTracking
import app.ironindex.core.domain.routines.ApplyRoutine
import app.ironindex.core.domain.timers.RestTimer
import app.ironindex.core.domain.timers.WorkoutTimer
import app.ironindex.core.export.CsvExporter
import app.ironindex.core.prefs.PreferenceStore
import app.ironindex.core.prefs.WorkoutTimerStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.koin.dsl.module

/**
 * Shared-core dependencies. The platform module must provide an `app.cash.sqldelight.db.SqlDriver` (configured as
 * [DatabaseFactory] requires), two `DataStore<Preferences>` qualified by [DataStores], and the platform interfaces in
 * `app.ironindex.core.platform`: at least `Clock` and `NameResolver`, plus `DatabaseFiles`, `WorkoutTimerNotifier`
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
    single { CsvExporter(get(), get(), get()) }
}
