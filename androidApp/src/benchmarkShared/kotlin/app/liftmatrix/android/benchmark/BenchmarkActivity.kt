package app.liftmatrix.android.benchmark

import android.os.Bundle
import android.util.TypedValue
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import app.liftmatrix.android.perf.Interaction
import app.liftmatrix.android.perf.Interactions
import app.liftmatrix.core.backup.BackupCreator
import app.liftmatrix.core.backup.BackupFile
import app.liftmatrix.core.backup.Identification
import app.liftmatrix.core.backup.RestoreResult
import app.liftmatrix.core.backup.RestoreService
import app.liftmatrix.core.platform.FileGateway
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.android.ext.android.inject

/**
 * Benchmark and profile builds only (T181, T182): runs SC-003b's work on the reference histories these builds carry
 * as assets (`refdata/…`, from tools/refdata), so the Macrobenchmarks need neither the system file picker nor the
 * share sheet.
 * The benchmark module starts it with `am start -n <package>/app.liftmatrix.android.benchmark.BenchmarkActivity
 * --es action <action> --es file <asset>`:
 * - `replace`: *Replace all data* with the file, a Lift Matrix or FitNotes backup, as Restore / Import does once it
 *   is confirmed. The app then restarts into Home.
 * - `add`: *Add workouts* from the file; the screen then shows "Done".
 * - `backup`: a full backup, made and written to the share folder as *Share backup* does; the screen then shows
 *   "Done".
 *
 * Each is timed as an [Interaction] from reading its file to its result. Anything else shows "Failed" or "Refused"
 * with the reason, and the benchmark waiting for "Done" or Home times out.
 */
class BenchmarkActivity : ComponentActivity() {
    private val restore: RestoreService by inject()
    private val backups: BackupCreator by inject()
    private val files: FileGateway by inject()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val status = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, STATUS_TEXT_SP)
            val padding = (STATUS_PADDING_DP * resources.displayMetrics.density).toInt()
            setPadding(padding, padding, padding, padding)
            text = WORKING
        }
        setContentView(status)
        if (savedInstanceState != null) return
        val action = intent.getStringExtra(EXTRA_ACTION)
        val file = intent.getStringExtra(EXTRA_FILE)
        lifecycleScope.launch {
            status.text = withContext(Dispatchers.IO) { run(action, file) }
        }
    }

    @Suppress("TooGenericExceptionCaught") // Any failure is shown, so the benchmark's log says why it stopped.
    private suspend fun run(action: String?, file: String?): String = try {
        when (action) {
            ACTION_BACKUP -> backup()
            ACTION_REPLACE -> replace(checkNotNull(file) { "No file" })
            ACTION_ADD -> add(checkNotNull(file) { "No file" })
            else -> "Failed: unknown action $action"
        }
    } catch (failure: Exception) {
        "Failed: $failure"
    }

    private suspend fun backup(): String {
        Interactions.begin(Interaction.BACKUP)
        val backup = backups.create(includeTimestamp = false)
        files.writeExport(backup.name, BackupFile.MIME_TYPE, backup.bytes)
        Interactions.end(Interaction.BACKUP)
        return "$DONE: ${backup.name}, ${backup.bytes.size} bytes"
    }

    /** On success the app restarts, and TaskRestarter ends the section first. */
    private suspend fun replace(file: String): String {
        Interactions.begin(Interaction.REPLACE_ALL_DATA)
        identify(file)?.let { return it }
        return "Refused: ${restore.replace()}"
    }

    private suspend fun add(file: String): String {
        Interactions.begin(Interaction.ADD_WORKOUTS)
        identify(file)?.let { return it }
        val result = restore.add()
        Interactions.end(Interaction.ADD_WORKOUTS)
        return if (result is RestoreResult.Added) "$DONE: ${result.summary}" else "Refused: $result"
    }

    /** Stages [file] for [RestoreService.replace] or [RestoreService.add]; returns why not if it is refused. */
    private fun identify(file: String): String? {
        val bytes = assets.open(file).use { it.readBytes() }
        return when (val identified = restore.identify(bytes, file.substringAfterLast('/'))) {
            is Identification.Identified -> null
            is Identification.Refused -> "Refused: ${identified.result}"
        }
    }

    private companion object {
        const val EXTRA_ACTION = "action"
        const val EXTRA_FILE = "file"
        const val ACTION_BACKUP = "backup"
        const val ACTION_REPLACE = "replace"
        const val ACTION_ADD = "add"
        const val WORKING = "Working…"
        const val DONE = "Done"
        const val STATUS_TEXT_SP = 20f
        const val STATUS_PADDING_DP = 24
    }
}
