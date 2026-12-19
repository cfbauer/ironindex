package app.ironindex.android.ui.format

import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toJavaLocalDate

/**
 * The long date, `EEEE, MMMM d` in the locale's order ("Tuesday, November 24"), with the year when asked: for a date
 * on its own line or in a sentence (Detail §4.1; tokens.md Conventions, Dates). Callers ask for the year only when it
 * isn't the current one.
 */
@Composable
@ReadOnlyComposable
fun longDate(date: LocalDate, includeYear: Boolean): String = formatLongDate(date, includeYear, currentLocale())

/** [longDate] outside composition, for example in an event handler. */
fun formatLongDate(date: LocalDate, includeYear: Boolean, locale: Locale): String {
    val skeleton = if (includeYear) "EEEEMMMMdy" else "EEEEMMMMd"
    return DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, skeleton), locale)
        .format(date.toJavaLocalDate())
}

/**
 * The short date, `EEE, MMM d` in the locale's order ("Tue, Nov 24"), with the year when asked: where the date shares
 * a compact line with other words, such as "Copy to Thu, Nov 26" (tokens.md Conventions, Dates). Callers ask for the
 * year only when it isn't the current one.
 */
@Composable
@ReadOnlyComposable
fun shortDate(date: LocalDate, includeYear: Boolean): String = formatShortDate(date, includeYear, currentLocale())

/** [shortDate] outside composition, for example in a toast. */
fun formatShortDate(date: LocalDate, includeYear: Boolean, locale: Locale): String =
    formatSkeleton(date, if (includeYear) "EEEMMMdy" else "EEEMMMd", locale)

/** [date] in the locale's order for a [DateFormat] skeleton, such as `EEEEMMMd` for "Thursday, Nov 19". */
@Composable
@ReadOnlyComposable
fun skeletonDate(date: LocalDate, skeleton: String): String = formatSkeleton(date, skeleton, currentLocale())

/** [skeletonDate] outside composition. */
fun formatSkeleton(date: LocalDate, skeleton: String, locale: Locale): String =
    DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, skeleton), locale)
        .format(date.toJavaLocalDate())
