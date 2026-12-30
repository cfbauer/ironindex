package app.liftmatrix.core.domain.units

import app.liftmatrix.core.model.DistanceUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Weight and distance conversion, storage rounding and locale number entry (Detail §3.2, FR-092). */
class UnitConversionTest {
    private fun assertClose(expected: Double, actual: Double, tolerance: Double = 1e-9) {
        assertEquals(expected, actual, tolerance)
    }

    @Test
    fun kilogramsToPoundsUses2Point20462() {
        assertClose(220.462, Units.kgToLbs(100.0))
        assertClose(0.0, Units.kgToLbs(0.0))
    }

    @Test
    fun poundsToKilogramsDividesBy2Point20462() {
        assertClose(100.0, Units.lbsToKg(220.462))
        assertEquals(102.06, Units.roundForStorage(Units.lbsToKg(225.0)))
    }

    @Test
    fun keepDisplayedNumberFactorsForJustChangeUnit() {
        // Detail §5: multiply stored kg by 2.20462 when switching to Kg, by 0.45359… when switching to Lbs.
        assertClose(2.20462, Units.KEEP_NUMBER_TO_KG_FACTOR)
        assertClose(0.453592, Units.KEEP_NUMBER_TO_LBS_FACTOR, 1e-6)
        assertClose(100.0, Units.kgToLbs(100.0 * Units.KEEP_NUMBER_TO_LBS_FACTOR))
    }

    @Test
    fun storageRoundsToTwoDecimals() {
        assertEquals(62.5, Units.roundForStorage(62.5))
        assertEquals(1.13, Units.roundForStorage(1.125))
        assertEquals(1.01, Units.roundForStorage(1.005))
        assertEquals(45.36, Units.roundForStorage(Units.lbsToKg(100.0)))
    }

    @Test
    fun distanceConvertsThroughMetres() {
        assertClose(1000.0, Units.toMetres(1.0, DistanceUnit.KILOMETRES))
        assertClose(1609.344, Units.toMetres(1.0, DistanceUnit.MILES))
        assertClose(0.3048, Units.toMetres(1.0, DistanceUnit.FEET))
        assertClose(5.0, Units.toMetres(5.0, DistanceUnit.METRES))
        assertClose(1.0, Units.convertDistance(5280.0, DistanceUnit.FEET, DistanceUnit.MILES))
        assertClose(3.106855961, Units.convertDistance(5.0, DistanceUnit.KILOMETRES, DistanceUnit.MILES), 1e-9)
    }

    @Test
    fun parsesTheLocaleDecimalSeparator() {
        assertEquals(62.5, Units.parseDecimal("62,5", decimalSeparator = ','))
        assertEquals(62.5, Units.parseDecimal("62.5", decimalSeparator = ','), "a '.' key is always accepted")
        assertEquals(62.5, Units.parseDecimal("62.5", decimalSeparator = '.'))
        assertEquals(1.5, Units.parseDecimal(" 1,5 ", decimalSeparator = ','))
        assertEquals(100.0, Units.parseDecimal("100", decimalSeparator = ','))
        assertEquals(0.5, Units.parseDecimal(",5", decimalSeparator = ','))
        assertEquals(5.0, Units.parseDecimal("5,", decimalSeparator = ','))
    }

    /**
     * Locales such as `ar-EG` and `fa` show numbers in their own digits ("٦٢٫٥"), so a prefilled field and a native
     * keyboard both give them; they read as the same value (FR-005).
     */
    @Test
    fun parsesTheLocaleDigits() {
        assertEquals(62.5, Units.parseDecimal("٦٢٫٥", decimalSeparator = '٫'), "Arabic-Indic digits")
        assertEquals(62.5, Units.parseDecimal("۶۲٫۵", decimalSeparator = '٫'), "Persian digits")
        assertEquals(100.0, Units.parseDecimal("१००", decimalSeparator = '.'), "Devanagari digits")
        assertEquals(62.5, Units.parseDecimal("٦٢.٥", decimalSeparator = '٫'), "a '.' key is still accepted")
        assertEquals(12.0, Units.parseDecimal("1٢", decimalSeparator = '.'), "mixed digits from two keyboards")
        assertNull(Units.parseDecimal("٫", decimalSeparator = '٫'))
        assertNull(Units.parseDecimal("½", decimalSeparator = '.'), "a fraction character is not a digit")
    }

    @Test
    fun rejectsTextThatIsNotOneDecimalNumber() {
        assertNull(Units.parseDecimal("", decimalSeparator = '.'))
        assertNull(Units.parseDecimal("abc", decimalSeparator = '.'))
        assertNull(Units.parseDecimal("1,000.5", decimalSeparator = '.'), "no grouping separators")
        assertNull(Units.parseDecimal("1.2.3", decimalSeparator = '.'))
        assertNull(Units.parseDecimal("1,5", decimalSeparator = '.'), "',' is not the decimal separator here")
        assertNull(Units.parseDecimal("-5", decimalSeparator = '.'), "values are never negative")
        assertNull(Units.parseDecimal(",", decimalSeparator = ','))
    }

    @Test
    fun storageAndExportsAlwaysUseAPoint() {
        assertEquals("62.5", Units.formatForStorage(62.5))
        assertEquals("100", Units.formatForStorage(100.0))
        assertEquals("1.25", Units.formatForStorage(1.25))
        assertEquals("102.06", Units.formatForStorage(Units.lbsToKg(225.0)))
    }
}
