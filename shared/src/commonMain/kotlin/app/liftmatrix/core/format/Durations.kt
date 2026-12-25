package app.liftmatrix.core.format

/** Duration text for shares and displays (Detail §4.7), and for exports (Detail §13.4). */
object Durations {
    private const val SECONDS_PER_MINUTE = 60L
    private const val SECONDS_PER_HOUR = 3_600L

    /** Share and display text: `1h 05m 09s`, `5m 00s`, `45s`. */
    fun format(totalSeconds: Long): String {
        val hours = totalSeconds / SECONDS_PER_HOUR
        val minutes = totalSeconds % SECONDS_PER_HOUR / SECONDS_PER_MINUTE
        val seconds = totalSeconds % SECONDS_PER_MINUTE
        return when {
            hours > 0 -> "${hours}h ${two(minutes)}m ${two(seconds)}s"
            minutes > 0 -> "${minutes}m ${two(seconds)}s"
            else -> "${seconds}s"
        }
    }

    /** Clock-style duration for exports: `H:MM:SS`, hours unpadded (`0:04:00`, `1:02:05`, Detail §13.4). */
    fun clock(totalSeconds: Long): String {
        val hours = totalSeconds / SECONDS_PER_HOUR
        val minutes = totalSeconds % SECONDS_PER_HOUR / SECONDS_PER_MINUTE
        return "$hours:${two(minutes)}:${two(totalSeconds % SECONDS_PER_MINUTE)}"
    }

    private fun two(value: Long): String = value.toString().padStart(2, '0')
}
