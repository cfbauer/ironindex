package app.liftmatrix.android.format

import app.liftmatrix.android.ui.format.formatLongDate
import app.liftmatrix.android.ui.format.formatMonthDay
import app.liftmatrix.android.ui.format.formatShortDate
import app.liftmatrix.android.ui.format.formatWeekday
import java.util.Locale
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The app's two date formats (tokens.md Conventions, Dates): long on its own line and in sentences, short where it
 * shares a line; and Home's title, the weekday over the date. They run on a device because the locale's order comes
 * from Android's `DateFormat`.
 */
class DatesTest {
    @Test
    fun theLongDateThisYearHasNoYear() {
        assertEquals("Tuesday, November 24", formatLongDate(NOV_24_2026, includeYear = false, Locale.US))
    }

    @Test
    fun theLongDateInAnotherYearEndsWithIt() {
        assertEquals("Monday, November 24, 2025", formatLongDate(NOV_24_2025, includeYear = true, Locale.US))
    }

    @Test
    fun theShortDateThisYearHasNoYear() {
        assertEquals("Tue, Nov 24", formatShortDate(NOV_24_2026, includeYear = false, Locale.US))
    }

    @Test
    fun theShortDateInAnotherYearEndsWithIt() {
        assertEquals("Mon, Nov 24, 2025", formatShortDate(NOV_24_2025, includeYear = true, Locale.US))
    }

    @Test
    fun homesTitleIsTheWeekdayOverTheDate() {
        assertEquals("Tuesday", formatWeekday(NOV_24_2026, Locale.US))
        assertEquals("November 24", formatMonthDay(NOV_24_2026, includeYear = false, Locale.US))
    }

    @Test
    fun homesSecondLineInAnotherYearEndsWithIt() {
        assertEquals("November 24, 2025", formatMonthDay(NOV_24_2025, includeYear = true, Locale.US))
    }

    /** German puts the day before the month, and the year after both. */
    @Test
    fun bothFollowTheLocalesOrder() {
        val german = Locale.GERMANY
        for (text in listOf(
            formatLongDate(NOV_24_2026, includeYear = false, german),
            formatShortDate(NOV_24_2026, includeYear = false, german),
            formatMonthDay(NOV_24_2026, includeYear = false, german),
        )) {
            assertTrue("day before month in \"$text\"", text.indexOf("24") < text.indexOf("Nov"))
            assertFalse("no year in \"$text\"", "2026" in text)
        }
        for (text in listOf(
            formatLongDate(NOV_24_2025, includeYear = true, german),
            formatShortDate(NOV_24_2025, includeYear = true, german),
            formatMonthDay(NOV_24_2025, includeYear = true, german),
        )) {
            assertTrue("day, month, then year in \"$text\"", text.indexOf("Nov") < text.indexOf("2025"))
            assertTrue("day before month in \"$text\"", text.indexOf("24") < text.indexOf("Nov"))
        }
    }

    private companion object {
        val NOV_24_2026 = LocalDate(2026, 11, 24)
        val NOV_24_2025 = LocalDate(2025, 11, 24)
    }
}
