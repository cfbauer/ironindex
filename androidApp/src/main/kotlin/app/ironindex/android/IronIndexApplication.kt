package app.ironindex.android

import android.app.Application
import app.ironindex.android.di.appModule
import app.ironindex.core.backup.RestoreService
import app.ironindex.core.db.DatabaseFactory
import app.ironindex.core.di.coreModule
import app.ironindex.db.IronIndexDb
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.koin.android.ext.android.get
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import java.io.File

class IronIndexApplication : Application() {
    /** Work that outlives a screen, such as opening the database. */
    val applicationScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        startKoin {
            androidContext(this@IronIndexApplication)
            modules(coreModule, appModule)
        }
        finishInterruptedRestore()
        // Open (and on first launch create and seed) the database off the main thread, before the first screen asks
        // for it (research R4: no database work on the main thread; SC-002 cold start).
        applicationScope.launch(Dispatchers.IO) {
            get<IronIndexDb>().categoryQueries.countAll().executeAsOne()
        }
    }

    /**
     * A restore the last process didn't live through is rolled back or finished before anything opens the database
     * (Detail §13.2, SC-007). Launch only waits when a restore file was left behind, which almost never happens.
     */
    private fun finishInterruptedRestore() {
        val database = getDatabasePath(DatabaseFactory.DATABASE_NAME).absolutePath
        val leftBehind = listOf(RestoreService.markerPath(database), RestoreService.stagingPath(database))
            .any { File(it).exists() }
        if (leftBehind) runBlocking(Dispatchers.IO) { get<RestoreService>().recover() }
    }
}
