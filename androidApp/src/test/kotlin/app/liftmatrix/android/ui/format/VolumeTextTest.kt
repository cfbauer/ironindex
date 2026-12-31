package app.liftmatrix.android.ui.format

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

/** The History tab's volumes: thousands grouped in the locale's style, with up to one decimal (T317, Detail §5). */
class VolumeTextTest {
    @Test
    fun underAThousandHasNoSeparator() {
        assertEquals("0", formatVolume(0.0, Locale.US))
        assertEquals("999", formatVolume(999.0, Locale.US))
        assertEquals("999.5", formatVolume(999.5, Locale.US))
        assertEquals("999,5", formatVolume(999.5, Locale.GERMANY))
    }

    @Test
    fun thousandsAreGroupedInTheLocalesStyle() {
        assertEquals("3,705", formatVolume(3705.0, Locale.US))
        assertEquals("1,234,567", formatVolume(1_234_567.0, Locale.US))
        assertEquals("3.705", formatVolume(3705.0, Locale.GERMANY))
    }

    @Test
    fun aDecimalIsKeptToOnePlace() {
        assertEquals("3,705.5", formatVolume(3705.5, Locale.US))
        assertEquals("3,705.3", formatVolume(3705.26, Locale.US))
        assertEquals("3.705,5", formatVolume(3705.5, Locale.GERMANY))
    }

    /** Pounds are stored as kilograms, so a whole number of them comes back a hair off. */
    @Test
    fun aHairOffAWholeNumberShowsTheWholeNumber() {
        assertEquals("3,705", formatVolume(3704.9999999, Locale.US))
        assertEquals("3,705", formatVolume(3705.0000001, Locale.US))
    }
}
