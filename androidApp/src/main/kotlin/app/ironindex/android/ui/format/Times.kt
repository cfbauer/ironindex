package app.ironindex.android.ui.format

import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import app.ironindex.android.R
import app.ironindex.core.data.WorkoutTimes
import java.time.format.DateTimeFormatter
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toJavaLocalDateTime

/**
 * A workout time as the calendar shows it (Detail §4.6, §7): `18:02 – 19:10 · 1 h 8 min` in the device's 12 or 24
 * hour clock, with the end's date when it differs from the start's, `18:02 –` while the timer runs, or null.
 */
@Composable
fun workoutTimeText(times: WorkoutTimes?, includeDuration: Boolean = true): String? {
    val start = times?.start ?: return null
    val context = LocalContext.current
    val locale = currentLocale()
    val pattern = DateFormat.getBestDateTimePattern(locale, if (DateFormat.is24HourFormat(context)) "Hm" else "hm")
    val clock = DateTimeFormatter.ofPattern(pattern, locale)
    fun time(at: LocalDateTime) = clock.format(at.toJavaLocalDateTime())
    val end = times.end
    val minutes = end?.let { (it.toInstant(TimeZone.UTC) - start.toInstant(TimeZone.UTC)).inWholeMinutes }
    val duration = when {
        minutes == null || minutes < 0 || !includeDuration -> null
        minutes >= MINUTES_PER_HOUR ->
            stringResource(R.string.duration_hours_minutes, minutes / MINUTES_PER_HOUR, minutes % MINUTES_PER_HOUR)
        else -> stringResource(R.string.duration_minutes, minutes)
    }
    val endText = when {
        end == null -> null
        end.date == start.date -> time(end)
        else -> "${time(end)} ${formatSkeleton(end.date, "MMMd", locale)}"
    }
    val range = "${time(start)} –" + (endText?.let { " $it" } ?: "")
    return duration?.let { "$range · $it" } ?: range
}

private const val MINUTES_PER_HOUR = 60L
