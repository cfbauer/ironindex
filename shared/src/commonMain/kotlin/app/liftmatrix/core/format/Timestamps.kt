package app.liftmatrix.core.format

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.plus

/** Stored timestamp text: `yyyy-MM-dd HH:mm:ss` (Detail §3.2), never locale-formatted. */
object Timestamps {
    private const val LENGTH = 19

    fun format(dateTime: LocalDateTime): String =
        "${dateTime.date} ${two(dateTime.hour)}:${two(dateTime.minute)}:${two(dateTime.second)}"

    /** A stored timestamp, or null when [text] is missing or not in the stored form. */
    fun parse(text: String?): LocalDateTime? {
        if (text == null || text.length < LENGTH) return null
        return runCatching { LocalDateTime.parse(text.replace(' ', 'T')) }.getOrNull()
    }

    /**
     * [text] moved by [days] whole days, keeping the time of day: a copied or moved workout time lands on the new
     * date with the same clock times and duration (Detail §7). Text that isn't a stored timestamp is kept as it is.
     */
    fun shiftDays(text: String?, days: Int): String? {
        val parsed = parse(text) ?: return text
        return format(LocalDateTime(parsed.date.plus(DatePeriod(days = days)), parsed.time))
    }

    private fun two(value: Int): String = value.toString().padStart(2, '0')
}
