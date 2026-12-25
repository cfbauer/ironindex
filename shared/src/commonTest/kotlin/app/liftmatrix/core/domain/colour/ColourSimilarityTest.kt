package app.liftmatrix.core.domain.colour

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The category picker's near-duplicate hint (docs/design/tokens.md "Hard to tell apart"). */
class ColourSimilarityTest {
    private fun argb(rgb: Int) = (0xFF000000L or rgb.toLong()).toInt()

    @Test
    fun deltaEIsZeroForTheSameColourAndAboutOneHundredForBlackAndWhite() {
        assertEquals(0.0, ColourSimilarity.deltaE76(argb(0x2980B9), argb(0x2980B9)), 1e-9)
        assertEquals(100.0, ColourSimilarity.deltaE76(argb(0x000000), argb(0xFFFFFF)), 0.01)
    }

    @Test
    fun paletteColoursThatLookAlikeAfterAdjustmentAreFlagged() {
        // Both show as #208F4F in the light theme.
        assertTrue(ColourSimilarity.hardToTellApart(argb(0x2ECC71), argb(0x27AE60)))
        // #A163BA and #A062BA in the dark theme.
        assertTrue(ColourSimilarity.hardToTellApart(argb(0x9B59B6), argb(0x8E44AD)))
        assertTrue(ColourSimilarity.hardToTellApart(argb(0xE67E22), argb(0xE67E22)), "the same colour")
    }

    @Test
    fun distinctColoursAreNotFlagged() {
        assertFalse(ColourSimilarity.hardToTellApart(argb(0xF1C40F), argb(0x2980B9)))
        assertFalse(ColourSimilarity.hardToTellApart(argb(0x54B2B6), argb(0xC0392B)))
    }
}
