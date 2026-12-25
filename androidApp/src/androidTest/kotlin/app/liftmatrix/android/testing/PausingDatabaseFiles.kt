package app.liftmatrix.android.testing

import app.cash.sqldelight.db.SqlDriver
import app.liftmatrix.core.platform.DatabaseFiles
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The app's database files, with the first `open` or `close` after [pauseNextStep] held until [release], so a test
 * can check the progress dialog while restore or *Add workouts* is part-way (Detail §13.2).
 */
class PausingDatabaseFiles(private val real: DatabaseFiles) : DatabaseFiles by real {
    private val armed = AtomicBoolean(false)

    @Volatile
    private var paused = CountDownLatch(0)

    @Volatile
    private var gate = CountDownLatch(0)

    fun pauseNextStep() {
        paused = CountDownLatch(1)
        gate = CountDownLatch(1)
        armed.set(true)
    }

    /** True once the work has reached the step it is held at. */
    fun awaitPaused(): Boolean = paused.await(PAUSE_TIMEOUT_MS, TimeUnit.MILLISECONDS)

    fun release() {
        armed.set(false)
        gate.countDown()
    }

    override fun open(path: String): SqlDriver {
        pause()
        return real.open(path)
    }

    override fun close() {
        pause()
        real.close()
    }

    private fun pause() {
        if (!armed.compareAndSet(true, false)) return
        paused.countDown()
        gate.await(HOLD_TIMEOUT_MS, TimeUnit.MILLISECONDS)
    }

    private companion object {
        const val PAUSE_TIMEOUT_MS = 5_000L
        const val HOLD_TIMEOUT_MS = 15_000L
    }
}
