package app.ironindex.android.di

import app.cash.sqldelight.db.SqlDriver
import app.ironindex.android.platform.AndroidDatabaseFiles
import app.ironindex.android.platform.AndroidFileGateway
import app.ironindex.android.platform.AndroidPermissionGate
import app.ironindex.android.platform.LocaleNumberFormatter
import app.ironindex.android.platform.ReopenableDriver
import app.ironindex.android.platform.StoredNameResolver
import app.ironindex.android.platform.SystemClock
import app.ironindex.android.platform.TaskRestarter
import app.ironindex.android.service.AndroidTimerHost
import app.ironindex.android.service.AndroidWorkoutTimerNotifier
import app.ironindex.android.service.RestTimerAlert
import app.ironindex.android.ui.backup.BackupViewModel
import app.ironindex.android.ui.backup.ExportViewModel
import app.ironindex.android.ui.backup.RestoreViewModel
import app.ironindex.android.ui.CurrentDay
import app.ironindex.android.ui.LaunchRequests
import app.ironindex.android.ui.calendar.CalendarMode
import app.ironindex.android.ui.calendar.CalendarPickViewModel
import app.ironindex.android.ui.calendar.CalendarViewModel
import app.ironindex.android.ui.calendar.WorkoutDays
import app.ironindex.android.ui.calendar.WorkoutDetailMode
import app.ironindex.android.ui.calendar.WorkoutDetailViewModel
import app.ironindex.android.ui.calendar.WorkoutTransfer
import app.ironindex.android.ui.categories.CategoryListViewModel
import app.ironindex.android.ui.exercises.ExerciseEditViewModel
import app.ironindex.android.ui.exercises.ExerciseListViewModel
import app.ironindex.android.ui.home.HomeViewModel
import app.ironindex.android.ui.home.WorkoutTimeActions
import app.ironindex.android.ui.routines.RoutineEditViewModel
import app.ironindex.android.ui.routines.RoutineListViewModel
import app.ironindex.android.ui.routines.RoutineViewModel
import app.ironindex.android.ui.settings.DeleteHistoryViewModel
import app.ironindex.android.ui.settings.RecalculateRecordsViewModel
import app.ironindex.android.ui.settings.SettingsViewModel
import app.ironindex.android.ui.training.TrainingViewModel
import app.ironindex.android.ui.welcome.WelcomeViewModel
import app.ironindex.core.db.createAndroidDriver
import app.ironindex.core.di.DataStores
import app.ironindex.core.platform.AppRestarter
import app.ironindex.core.platform.Clock
import app.ironindex.core.platform.DatabaseFiles
import app.ironindex.core.platform.FileGateway
import app.ironindex.core.platform.NameResolver
import app.ironindex.core.platform.NumberFormatter
import app.ironindex.core.platform.PermissionGate
import app.ironindex.core.platform.TimerHost
import app.ironindex.core.platform.WorkoutTimerNotifier
import app.ironindex.core.prefs.createPreferenceDataStore
import app.ironindex.core.prefs.createWorkoutTimerDataStore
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
    single<WorkoutTimerNotifier> { AndroidWorkoutTimerNotifier(androidContext()) }
    single { RestTimerAlert(androidContext()) }
    single { AndroidTimerHost(androidContext(), get()) }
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
