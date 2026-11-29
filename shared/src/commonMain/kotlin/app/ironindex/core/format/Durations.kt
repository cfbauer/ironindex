package app.ironindex.core.format

/** Duration text for shares and displays: `1h 05m 09s`, `5m 00s`, `45s` (Detail §4.7). */
object Durations {
    private const val SECONDS_PER_MINUTE = 60L
    private const val SECONDS_PER_HOUR = 3_600L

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

    private fun two(value: Long): String = value.toString().padStart(2, '0')
}
