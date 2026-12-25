package app.liftmatrix.android.di

import app.cash.sqldelight.db.SqlDriver
import app.liftmatrix.android.platform.AndroidDatabaseFiles
import app.liftmatrix.android.platform.AndroidFileGateway
import app.liftmatrix.android.platform.AndroidPermissionGate
import app.liftmatrix.android.platform.LocaleNumberFormatter
import app.liftmatrix.android.platform.ReopenableDriver
import app.liftmatrix.android.platform.StoredNameResolver
import app.liftmatrix.android.platform.SystemClock
import app.liftmatrix.android.platform.TaskRestarter
import app.liftmatrix.android.service.AndroidTimerHost
import app.liftmatrix.android.service.AndroidWorkoutTimerNotifier
import app.liftmatrix.android.service.NotificationAccent
import app.liftmatrix.android.service.RestTimerAlert
import app.liftmatrix.android.ui.backup.BackupViewModel
import app.liftmatrix.android.ui.backup.ExportViewModel
import app.liftmatrix.android.ui.backup.RestoreViewModel
import app.liftmatrix.android.ui.CurrentDay
import app.liftmatrix.android.ui.LaunchRequests
import app.liftmatrix.android.ui.calendar.CalendarMode
import app.liftmatrix.android.ui.calendar.CalendarPickViewModel
import app.liftmatrix.android.ui.calendar.CalendarViewModel
import app.liftmatrix.android.ui.calendar.WorkoutDays
import app.liftmatrix.android.ui.calendar.WorkoutDetailMode
import app.liftmatrix.android.ui.calendar.WorkoutDetailViewModel
import app.liftmatrix.android.ui.calendar.WorkoutTransfer
import app.liftmatrix.android.ui.categories.CategoryListViewModel
import app.liftmatrix.android.ui.exercises.ExerciseEditViewModel
import app.liftmatrix.android.ui.exercises.ExerciseListViewModel
import app.liftmatrix.android.ui.home.HomeViewModel
import app.liftmatrix.android.ui.home.WorkoutTimeActions
import app.liftmatrix.android.ui.routines.RoutineEditViewModel
import app.liftmatrix.android.ui.routines.RoutineListViewModel
import app.liftmatrix.android.ui.routines.RoutineViewModel
import app.liftmatrix.android.ui.settings.DeleteHistoryViewModel
import app.liftmatrix.android.ui.settings.RecalculateRecordsViewModel
import app.liftmatrix.android.ui.settings.SettingsViewModel
import app.liftmatrix.android.ui.training.TrainingViewModel
import app.liftmatrix.android.ui.welcome.WelcomeViewModel
import app.liftmatrix.core.db.createAndroidDriver
import app.liftmatrix.core.di.DataStores
import app.liftmatrix.core.platform.AppRestarter
import app.liftmatrix.core.platform.Clock
import app.liftmatrix.core.platform.DatabaseFiles
import app.liftmatrix.core.platform.FileGateway
import app.liftmatrix.core.platform.NameResolver
import app.liftmatrix.core.platform.NumberFormatter
import app.liftmatrix.core.platform.PermissionGate
import app.liftmatrix.core.platform.TimerHost
import app.liftmatrix.core.platform.WorkoutTimerNotifier
import app.liftmatrix.core.prefs.createPreferenceDataStore
import app.liftmatrix.core.prefs.createWorkoutTimerDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.datetime.LocalDate
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/**
 * Android implementations of what the shared core needs. Platform interfaces are added here as the stories that use
 * them are built (files in US5, timers in US7, Drive in US11).
 */
val appModule = module {
    // One live driver that a restore can close and reopen (Detail §13.2).
    single { ReopenableDriver { createAndroidDriver(androidContext()) } }
    single<SqlDriver> { get<ReopenableDriver>() }
    single<DatabaseFiles> { AndroidDatabaseFiles(androidContext(), get()) }
    single<FileGateway> { AndroidFileGateway(androidContext()) }
    single<AppRestarter> { TaskRestarter(androidContext()) }
    single { NotificationAccent(get(), CoroutineScope(SupervisorJob() + Dispatchers.Default)) }
    single<WorkoutTimerNotifier> { AndroidWorkoutTimerNotifier(androidContext(), get()) }
    single { RestTimerAlert(androidContext()) }
    single { AndroidTimerHost(androidContext(), get(), get()) }
    single<TimerHost> { get<AndroidTimerHost>() }
    single<PermissionGate> { AndroidPermissionGate(androidContext()) }
    single { LaunchRequests() }
    single(DataStores.SETTINGS) { createPreferenceDataStore(androidContext()) }
    single(DataStores.WORKOUT_TIMER) { createWorkoutTimerDataStore(androidContext()) }
    single<Clock> { SystemClock() }
    single<NameResolver> { StoredNameResolver() }
    single<NumberFormatter> { LocaleNumberFormatter() }
    single { CurrentDay(get()) }
    single {
        WorkoutDays(get(), get(), get(), get(), get(), get(), CoroutineScope(SupervisorJob() + Dispatchers.Default))
    }
    single { WorkoutTransfer(get(), get(), get(), get(), get(), get()) }
    single { WorkoutTimeActions(get(), get(), get(), get(), CoroutineScope(SupervisorJob() + Dispatchers.Default)) }

    viewModel { WelcomeViewModel(get(), get()) }
    viewModel { HomeViewModel(get(), get(), get(), get(), get(), get(), get(), get(), get()) }
    viewModel { ExerciseListViewModel(get(), get(), get(), get()) }
    viewModel { (id: Long?, categoryId: Long?, name: String?) ->
        ExerciseEditViewModel(id, categoryId, name, get(), get(), get(), get(), get(), get(), get())
    }
    viewModel { CategoryListViewModel(get(), get(), get()) }
    viewModel { RoutineListViewModel(get()) }
    viewModel { (id: Long) -> RoutineViewModel(id, get(), get(), get(), get(), get(), get()) }
    viewModel { (id: Long?) -> RoutineEditViewModel(id, get(), get(), get(), get(), get(), get()) }
    viewModel { (exerciseId: Long) ->
        TrainingViewModel(
            exerciseId, get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(),
        )
    }
    viewModel { SettingsViewModel(get(), get(), get(), get()) }
    viewModel { RecalculateRecordsViewModel(get()) }
    viewModel { DeleteHistoryViewModel(get(), get(), get(), get()) }
    viewModel { BackupViewModel(get(), get(), get()) }
    viewModel { ExportViewModel(get(), get(), get()) }
    viewModel { RestoreViewModel(get(), get()) }
    viewModel { CalendarViewModel(get(), get(), get(), get(), get()) }
    viewModel { (date: LocalDate, mode: WorkoutDetailMode) ->
        WorkoutDetailViewModel(date, mode, get(), get(), get(), get(), get())
    }
    viewModel { (mode: CalendarMode, date: LocalDate) -> CalendarPickViewModel(mode, date, get(), get(), get(), get()) }
}
