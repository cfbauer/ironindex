package app.liftmatrix.android.ui.format

import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import app.liftmatrix.android.R
import app.liftmatrix.core.data.WorkoutTimes
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toJavaLocalDateTime

/**
 * A workout time as the calendar shows it (Detail §4.6, §7): `18:02 – 19:10 · 1 h 8 min` in the device's 12 or 24
 * hour clock, with the end's date when it differs from the start's, `18:02 –` while the timer runs, or null.
 */
@Composable
fun workoutTimeText(times: WorkoutTimes?, includeDuration: Boolean = true): String? =
    workoutTime(times, includeDuration, spoken = false)

/**
 * The same time as TalkBack reads it: `18:02 to 19:10, 1 hour 8 minutes`, or `from 18:02` while the timer runs
 * (Workout detail design).
 */
@Composable
fun workoutTimeSpoken(times: WorkoutTimes?): String? = workoutTime(times, includeDuration = true, spoken = true)

@Composable
private fun workoutTime(times: WorkoutTimes?, includeDuration: Boolean, spoken: Boolean): String? {
    val start = times?.start ?: return null
    val locale = currentLocale()
    val clock = clockFormatter()
    fun time(at: LocalDateTime) = clock.format(at.toJavaLocalDateTime())
    val end = times.end
    val minutes = end?.let { (it.toInstant(TimeZone.UTC) - start.toInstant(TimeZone.UTC)).inWholeMinutes }
    val duration = minutes?.takeIf { it >= 0 && includeDuration }?.let { durationText(it, spoken) }
    val endText = when {
        end == null -> null
        end.date == start.date -> time(end)
        else -> stringResource(R.string.time_on_date, time(end), formatSkeleton(end.date, "MMMd", locale))
    }
    val range = when {
        endText == null && spoken -> stringResource(R.string.time_range_open_spoken, time(start))
        endText == null -> stringResource(R.string.time_range_open, time(start))
        spoken -> stringResource(R.string.time_range_spoken, time(start), endText)
        else -> stringResource(R.string.time_range, time(start), endText)
    }
    return when {
        duration == null -> range
        spoken -> listText(listOf(range, duration))
        else -> dotText(listOf(range, duration))
    }
}

/** `1 h 8 min`, or spoken, `1 hour 8 minutes` (whole hours drop the minutes). */
@Composable
private fun durationText(minutes: Long, spoken: Boolean): String {
    val hours = (minutes / MINUTES_PER_HOUR).toInt()
    val rest = (minutes % MINUTES_PER_HOUR).toInt()
    return when {
        !spoken && hours > 0 -> stringResource(R.string.duration_hours_minutes, hours, rest)
        !spoken -> stringResource(R.string.duration_minutes, rest)
        hours == 0 -> pluralStringResource(R.plurals.duration_minutes_spoken, rest, rest)
        rest == 0 -> pluralStringResource(R.plurals.duration_hours_spoken, hours, hours)
        else -> stringResource(
            R.string.duration_hours_minutes_spoken,
            pluralStringResource(R.plurals.duration_hours_spoken, hours, hours),
            pluralStringResource(R.plurals.duration_minutes_spoken, rest, rest),
        )
    }
}

/**
 * A timer's reading: `m:ss` under an hour and `h:mm:ss` from an hour on, as the design's rest-timer pill and dialog
 * show it (`0:53`, `3:00`, `1:00:00`). Digits follow the locale.
 */
fun clockText(totalSeconds: Long, locale: Locale = Locale.getDefault(Locale.Category.FORMAT)): String {
    val seconds = totalSeconds.coerceAtLeast(0)
    val hours = seconds / SECONDS_PER_HOUR
    val minutes = seconds % SECONDS_PER_HOUR / SECONDS_PER_MINUTE
    val rest = seconds % SECONDS_PER_MINUTE
    return if (hours > 0) {
        String.format(locale, "%d:%02d:%02d", hours, minutes, rest)
    } else {
        String.format(locale, "%d:%02d", minutes, rest)
    }
}

/** The device's 12 or 24 hour clock time of [at], such as `18:02` or `6:02 PM`. */
@Composable
fun clockTime(at: LocalDateTime): String = clockFormatter().format(at.toJavaLocalDateTime())

@Composable
private fun clockFormatter(): DateTimeFormatter {
    val context = LocalContext.current
    val locale = currentLocale()
    val pattern = DateFormat.getBestDateTimePattern(locale, if (DateFormat.is24HourFormat(context)) "Hm" else "hm")
    return DateTimeFormatter.ofPattern(pattern, locale)
}

private const val MINUTES_PER_HOUR = 60L
private const val SECONDS_PER_MINUTE = 60L
private const val SECONDS_PER_HOUR = 3600L
