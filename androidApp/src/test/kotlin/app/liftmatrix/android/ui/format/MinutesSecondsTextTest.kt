package app.liftmatrix.android.ui.format

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

/** The rest timer dialog's M:SS (T301, design "Set rest timer"). */
class MinutesSecondsTextTest {
    @Test
    fun showsMinutesAndTwoDigitSeconds() {
        assertEquals("3:00", minutesSecondsText(180, Locale.US))
        assertEquals("1:15", minutesSecondsText(75, Locale.US))
        assertEquals("0:05", minutesSecondsText(5, Locale.US))
        assertEquals("0:01", minutesSecondsText(1, Locale.US))
    }

    @Test
    fun anHourStaysInMinutes() {
        assertEquals("59:55", minutesSecondsText(3595, Locale.US))
        assertEquals("60:00", minutesSecondsText(3600, Locale.US))
    }

    @Test
    fun nothingBelowZero() {
        assertEquals("0:00", minutesSecondsText(0, Locale.US))
        assertEquals("0:00", minutesSecondsText(-3, Locale.US))
    }

    @Test
    fun digitsFollowTheLocale() {
        assertEquals("٣:٠٠", minutesSecondsText(180, Locale.forLanguageTag("ar-EG")))
    }
}
