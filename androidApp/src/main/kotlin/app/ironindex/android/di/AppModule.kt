package app.ironindex.android.di

import app.cash.sqldelight.db.SqlDriver
import app.ironindex.android.platform.LocaleNumberFormatter
import app.ironindex.android.platform.StoredNameResolver
import app.ironindex.android.platform.SystemClock
import app.ironindex.core.db.createAndroidDriver
import app.ironindex.core.di.DataStores
import app.ironindex.core.platform.Clock
import app.ironindex.core.platform.NameResolver
import app.ironindex.core.platform.NumberFormatter
import app.ironindex.core.prefs.createPreferenceDataStore
import app.ironindex.core.prefs.createWorkoutTimerDataStore
import org.koin.android.ext.koin.androidContext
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
}
