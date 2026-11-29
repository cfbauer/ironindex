package app.ironindex.core.format

import kotlinx.datetime.LocalDateTime

/** Stored timestamp text: `yyyy-MM-dd HH:mm:ss` (Detail §3.2), never locale-formatted. */
object Timestamps {
    fun format(dateTime: LocalDateTime): String =
        "${dateTime.date} ${two(dateTime.hour)}:${two(dateTime.minute)}:${two(dateTime.second)}"

    private fun two(value: Int): String = value.toString().padStart(2, '0')
}
