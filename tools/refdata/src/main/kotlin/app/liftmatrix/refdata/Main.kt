package app.liftmatrix.refdata

import java.io.File
import java.time.LocalDate
import kotlin.system.exitProcess

/**
 * Writes the reference history for the performance gates (plan.md, Performance Goals; SC-002 to SC-003b): 10 years of
 * training, about 100,000 sets, as a Lift Matrix backup and, from the same rows, as a FitNotes version 22 backup for
 * the import timings of SC-003b. It then reports the database size against Android cloud backup's 25 MB per-app
 * limit (research R14).
 *
 * ```
 * ./gradlew :tools:refdata:run
 * ./gradlew :tools:refdata:run --args="--out /tmp/refdata --sets 100000 --years 10 --end 2026-12-31 --seed 1"
 * ```
 *
 * The same options always write the same files. `--end` defaults to today, so the last workout is today's log.
 * A second history for *Add workouts* onto the reference history takes another `--seed`.
 */
fun main(args: Array<String>) {
    val options = try {
        Options.parse(args)
    } catch (problem: IllegalArgumentException) {
        System.err.println("${problem.message}\n\n${Options.USAGE}")
        exitProcess(2)
    }
    val folder = File(options.out).apply { mkdirs() }
    val liftMatrix = File(folder, "LiftMatrix_Reference.liftmatrix")
    val fitNotes = File(folder, "FitNotes_Reference.fitnotes")

    println("Generating ${options.sets} sets over ${options.years} years to ${options.end} (seed ${options.seed})…")
    val history = ReferenceHistory.generate(options)
    val written = LiftMatrixBackupWriter.write(liftMatrix, history)
    FitNotesExport.write(from = liftMatrix, to = fitNotes)

    println()
    println("Wrote ${liftMatrix.absolutePath}")
    println("  ${written.sets} sets, ${written.workouts} workouts, ${written.setComments} set comments,")
    println("  ${written.workoutComments} workout comments, ${written.workoutTimes} workout times,")
    println("  ${written.measurementRecords} measurement records, ${written.personalRecords} personal records")
    println("Wrote ${fitNotes.absolutePath} (FitNotes version ${FitNotesExport.USER_VERSION}, same rows)")
    println()
    println(sizeReport(liftMatrix, fitNotes))
}

/** The backup file is the database with its WAL checkpointed and no free pages, so its size is the database's. */
internal fun sizeReport(liftMatrix: File, fitNotes: File): String {
    val size = liftMatrix.length()
    val verdict = if (size <= ANDROID_BACKUP_LIMIT) {
        "within Android cloud backup's 25 MB per-app limit (${percent(size)} of it)"
    } else {
        "OVER Android cloud backup's 25 MB per-app limit (${percent(size)} of it): backups would stop without an " +
            "error the user sees (research R14)"
    }
    return "Database size: ${megabytes(size)}, $verdict.\nFitNotes file: ${megabytes(fitNotes.length())}."
}

private fun megabytes(bytes: Long) = "%.1f MB".format(bytes / MEGABYTE)

private fun percent(bytes: Long) = "%.0f%%".format(bytes * 100.0 / ANDROID_BACKUP_LIMIT)

private const val MEGABYTE = 1024.0 * 1024.0

/** Android Auto Backup's quota per app (research R14), counting the database and the preferences. */
private const val ANDROID_BACKUP_LIMIT = 25L * 1024 * 1024

/** Command-line options; every one has the reference default. */
internal data class Options(
    val out: String = "build/refdata",
    val sets: Int = 100_000,
    val years: Int = 10,
    val end: LocalDate = LocalDate.now(),
    val seed: Long = 1,
) {
    companion object {
        const val USAGE = "Options: --out <folder> --sets <count> --years <count> --end <yyyy-MM-dd> --seed <number>"

        fun parse(args: Array<String>): Options {
            require(args.size % 2 == 0) { "Each option takes one value." }
            return args.toList().chunked(2).fold(Options()) { options, (name, value) ->
                when (name) {
                    "--out" -> options.copy(out = value)
                    "--sets" -> options.copy(sets = number(name, value).toInt())
                    "--years" -> options.copy(years = number(name, value).toInt())
                    "--end" -> options.copy(end = date(value))
                    "--seed" -> options.copy(seed = number(name, value))
                    else -> throw IllegalArgumentException("Unknown option $name.")
                }
            }.also {
                require(it.sets > 0) { "--sets must be above 0." }
                require(it.years > 0) { "--years must be above 0." }
            }
        }

        private fun number(name: String, value: String): Long =
            requireNotNull(value.toLongOrNull()) { "$name needs a whole number, not \"$value\"." }

        private fun date(value: String): LocalDate = try {
            LocalDate.parse(value)
        } catch (_: java.time.format.DateTimeParseException) {
            throw IllegalArgumentException("--end needs a date as yyyy-MM-dd, not \"$value\".")
        }
    }
}
