package app.liftmatrix.android

import android.app.Application
import app.liftmatrix.android.di.appModule
import app.liftmatrix.android.service.TimerNotifications
import app.liftmatrix.core.backup.BackupCreator
import app.liftmatrix.core.backup.RestoreService
import app.liftmatrix.core.db.DatabaseFactory
import app.liftmatrix.core.di.coreModule
import app.liftmatrix.core.domain.timers.WorkoutTimer
import app.liftmatrix.db.LiftMatrixDb
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.koin.android.ext.android.get
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import java.io.File

class LiftMatrixApplication : Application() {
    /** Work that outlives a screen, such as opening the database. */
    val applicationScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        startKoin {
            androidContext(this@LiftMatrixApplication)
            modules(coreModule, appModule)
        }
        finishInterruptedRestore()
        TimerNotifications.createChannels(this)
        // Open (and on first launch create and seed) the database off the main thread, before the first screen asks
        // for it (research R4: no database work on the main thread; SC-002 cold start).
        applicationScope.launch(Dispatchers.IO) {
            get<LiftMatrixDb>().categoryQueries.countAll().executeAsOne()
            // A workout timer that was running when the last process ended shows its notification again (Detail §4.6).
            get<WorkoutTimer>().resume()
        }
    }

    /**
     * A restore the last process didn't live through is rolled back or finished before anything opens the database
     * (Detail §13.2, SC-007), and a backup it was making loses its half-made working copy. Launch only waits when a
     * restore file was left behind, which almost never happens.
     */
    private fun finishInterruptedRestore() {
        val database = getDatabasePath(DatabaseFactory.DATABASE_NAME).absolutePath
        val leftBehind = listOf(
            RestoreService.markerPath(database),
            RestoreService.stagingPath(database),
            RestoreService.conversionPath(database), // Alone between a FitNotes conversion's delete and its move.
        ).any { File(it).exists() }
        if (leftBehind) runBlocking(Dispatchers.IO) { get<RestoreService>().recover() }
        // The working copy sits in databases/, which Android backup includes (research R14): never leave one there.
        val copy = BackupCreator.workingCopyPath(database)
        SQLITE_SIDE_SUFFIXES.forEach { File("$copy$it").delete() }
    }

    private companion object {
        /** A database file and the side files SQLite may leave next to it. */
        val SQLITE_SIDE_SUFFIXES = listOf("", "-journal", "-wal", "-shm")
    }
}
