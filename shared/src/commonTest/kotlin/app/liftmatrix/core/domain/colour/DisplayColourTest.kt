package app.liftmatrix.core.domain.colour

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Category display colour (Detail §5, docs/design/tokens.md "Category display colours"): keep the hue, mix toward
 * white (dark) or black (light) in 2 % steps until 3:1 against surfaceContainerHighest; passing colours unchanged.
 * Expected values are the tokens board's.
 */
class DisplayColourTest {
    private fun argb(rgb: Long): Int = (0xFF000000 or rgb).toInt()

    /** picked → (dark display, light display), all 20 palette colours from the tokens board. */
    private val expected = mapOf(
        0x54B2B6L to (0x54B2B6L to 0x40878AL),
        0x2ECC71L to (0x2ECC71L to 0x208F4FL),
        0x3498DBL to (0x3498DBL to 0x2D83BCL),
        0x9B59B6L to (0xA163BAL to 0x9B59B6L),
        0x607D8BL to (0x63808DL to 0x607D8BL),
        0x16A085L to (0x16A085L to 0x138D75L),
        0x27AE60L to (0x27AE60L to 0x208F4FL),
        0x2980B9L to (0x2D83BAL to 0x2980B9L),
        0x8E44ADL to (0xA062BAL to 0x8E44ADL),
        0x2C3E50L to (0x707C88L to 0x2C3E50L),
        0xF1C40FL to (0xF1C40FL to 0x957A09L),
        0xE67E22L to (0xE67E22L to 0xBD671CL),
        0xE74C3CL to (0xE74C3CL to 0xE24A3BL),
        0x8D6E63L to (0x927469L to 0x8D6E63L),
        0xBDBDBDL to (0xBDBDBDL to 0x7D7D7DL),
        0xF39C12L to (0xF39C12L to 0xAF700DL),
        0xD35400L to (0xD35400L to 0xD35400L),
        0xC0392BL to (0xCA594DL to 0xC0392BL),
        0x5D4037L to (0x8E7973L to 0x5D4037L),
        0x757575L to (0x7B7B7BL to 0x757575L),
    )

    @Test
    fun matchesTheTokensBoardForTheWholePalette() {
        expected.forEach { (picked, display) ->
            val (dark, light) = display
            val name = picked.toString(16)
            assertEquals(argb(dark), DisplayColour.forTheme(argb(picked), dark = true), "dark #$name")
            assertEquals(argb(light), DisplayColour.forTheme(argb(picked), dark = false), "light #$name")
        }
    }

    @Test
    fun everyDisplayColourReachesThreeToOne() {
        expected.keys.forEach { picked ->
            val dark = DisplayColour.forTheme(argb(picked), dark = true)
            val light = DisplayColour.forTheme(argb(picked), dark = false)
            assertTrue(DisplayColour.contrastRatio(dark, DisplayColour.DARK_REFERENCE) >= 3.0)
            assertTrue(DisplayColour.contrastRatio(light, DisplayColour.LIGHT_REFERENCE) >= 3.0)
        }
    }

    @Test
    fun coloursThatAlreadyPassAreUnchanged() {
        assertEquals(argb(0xF1C40F), DisplayColour.forTheme(argb(0xF1C40F), dark = true))
        assertEquals(argb(0x2C3E50), DisplayColour.forTheme(argb(0x2C3E50), dark = false))
    }

    @Test
    fun contrastRatioFollowsWcag() {
        assertEquals(21.0, DisplayColour.contrastRatio(argb(0x000000), argb(0xFFFFFF)), 0.01)
        assertEquals(1.0, DisplayColour.contrastRatio(argb(0x777777), argb(0x777777)), 0.0001)
        assertEquals(14.8, DisplayColour.contrastRatio(argb(0xC5F23A), argb(0x0D0E11)), 0.05)
    }

    @Test
    fun keepsTheStoredAlpha() {
        val translucent = (0x80000000 or 0x2C3E50).toInt()
        assertEquals(0x80, DisplayColour.forTheme(translucent, dark = true) ushr 24)
    }
}
