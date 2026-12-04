package app.ironindex.android.di

import app.cash.sqldelight.db.SqlDriver
import app.ironindex.android.platform.LocaleNumberFormatter
import app.ironindex.android.platform.StoredNameResolver
import app.ironindex.android.platform.SystemClock
import app.ironindex.android.ui.CurrentDay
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
import app.ironindex.android.ui.settings.DeleteHistoryViewModel
import app.ironindex.android.ui.settings.RecalculateRecordsViewModel
import app.ironindex.android.ui.settings.SettingsViewModel
import app.ironindex.android.ui.training.TrainingViewModel
import app.ironindex.android.ui.welcome.WelcomeViewModel
import app.ironindex.core.db.createAndroidDriver
import app.ironindex.core.di.DataStores
import app.ironindex.core.platform.Clock
import app.ironindex.core.platform.NameResolver
import app.ironindex.core.platform.NumberFormatter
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
 * them are built (timers in US7, files in US5, Drive in US11).
 */
val appModule = module {
    single<SqlDriver> { createAndroidDriver(androidContext()) }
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

    viewModel { WelcomeViewModel(get(), get()) }
    viewModel { HomeViewModel(get(), get(), get(), get(), get(), get(), get(), get(), get()) }
    viewModel { ExerciseListViewModel(get(), get(), get(), get()) }
    viewModel { (id: Long?, categoryId: Long?, name: String?) ->
        ExerciseEditViewModel(id, categoryId, name, get(), get(), get(), get(), get(), get(), get())
    }
    viewModel { CategoryListViewModel(get(), get(), get()) }
    viewModel { (exerciseId: Long) ->
        TrainingViewModel(exerciseId, get(), get(), get(), get(), get(), get(), get(), get(), get())
    }
    viewModel { SettingsViewModel(get(), get(), get()) }
    viewModel { RecalculateRecordsViewModel(get()) }
    viewModel { DeleteHistoryViewModel(get(), get(), get(), get()) }
    viewModel { CalendarViewModel(get(), get(), get(), get(), get()) }
    viewModel { (date: LocalDate, mode: WorkoutDetailMode) ->
        WorkoutDetailViewModel(date, mode, get(), get(), get(), get(), get())
    }
    viewModel { (mode: CalendarMode, date: LocalDate) -> CalendarPickViewModel(mode, date, get(), get(), get(), get()) }
}
