package app.ironindex.android.ui.format

import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toJavaLocalDate

/** `EEEE, MMMM d` in the locale's order, with the year when asked (Detail §4.1). */
@Composable
@ReadOnlyComposable
fun longDate(date: LocalDate, includeYear: Boolean): String = formatLongDate(date, includeYear, currentLocale())

/** [longDate] outside composition, for example in an event handler. */
fun formatLongDate(date: LocalDate, includeYear: Boolean, locale: Locale): String {
    val skeleton = if (includeYear) "EEEEMMMMdy" else "EEEEMMMMd"
    return DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, skeleton), locale)
        .format(date.toJavaLocalDate())
}
