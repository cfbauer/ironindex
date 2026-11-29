package app.ironindex.core.di

import app.ironindex.core.db.DatabaseFactory
import app.ironindex.core.db.Transactions
import app.ironindex.core.prefs.PreferenceStore
import app.ironindex.core.prefs.WorkoutTimerStore
import org.koin.dsl.module

/**
 * Shared-core dependencies. The platform module must provide an `app.cash.sqldelight.db.SqlDriver` (configured as
 * [DatabaseFactory] requires), two `DataStore<Preferences>` qualified by [DataStores], and the platform interfaces in
 * `app.ironindex.core.platform`.
 */
val coreModule = module {
    single { DatabaseFactory.open(get()) }
    single { Transactions(get()) }
    single { PreferenceStore(get(DataStores.SETTINGS)) }
    single { WorkoutTimerStore(get(DataStores.WORKOUT_TIMER)) }
}
