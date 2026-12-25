package app.liftmatrix.core.domain.colour

import kotlin.math.cbrt
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Whether two category colours are hard to tell apart (docs/design/tokens.md "Hard to tell apart"): their display
 * colours are closer than ΔE 15 (CIE76) in either theme. The category edit dialog shows a hint, not an error, when the
 * picked colour is that close to one another category uses (Detail §5).
 */
object ColourSimilarity {
    const val HARD_TO_TELL_APART: Double = 15.0

    fun hardToTellApart(a: Int, b: Int): Boolean =
        listOf(false, true).any { dark ->
            deltaE76(DisplayColour.forTheme(a, dark), DisplayColour.forTheme(b, dark)) < HARD_TO_TELL_APART
        }

    /** CIE76 colour difference: the distance between two opaque sRGB colours in CIELAB (D65), 0 to about 100. */
    fun deltaE76(a: Int, b: Int): Double {
        val (l1, a1, b1) = lab(a)
        val (l2, a2, b2) = lab(b)
        return sqrt((l1 - l2).pow(2) + (a1 - a2).pow(2) + (b1 - b2).pow(2))
    }

    private fun lab(argb: Int): List<Double> {
        val rgb = listOf(argb shr RED_SHIFT, argb shr GREEN_SHIFT, argb).map { linear((it and MASK) / MAX) }
        val (x, y, z) = TO_XYZ.map { row -> row.zip(rgb).sumOf { (m, c) -> m * c } }
        val (fx, fy, fz) = listOf(x / WHITE_X, y, z / WHITE_Z).map(::f)
        return listOf(L_SCALE * fy - L_OFFSET, A_SCALE * (fx - fy), B_SCALE * (fy - fz))
    }

    private fun linear(c: Double): Double =
        if (c <= SRGB_THRESHOLD) c / SRGB_LINEAR_DIVISOR else ((c + SRGB_OFFSET) / SRGB_SCALE).pow(SRGB_GAMMA)

    private fun f(t: Double): Double = if (t > EPSILON) cbrt(t) else t / F_DIVISOR + F_OFFSET

    /** Linear sRGB (D65) to XYZ, the standard matrix. */
    @Suppress("MagicNumber")
    private val TO_XYZ = listOf(
        listOf(0.4124564, 0.3575761, 0.1804375),
        listOf(0.2126729, 0.7151522, 0.0721750),
        listOf(0.0193339, 0.1191920, 0.9503041),
    )
    private const val WHITE_X = 0.95047
    private const val WHITE_Z = 1.08883
    private const val EPSILON = 216.0 / 24389.0
    private const val F_DIVISOR = 3 * (6.0 / 29) * (6.0 / 29)
    private const val F_OFFSET = 4.0 / 29
    private const val L_SCALE = 116.0
    private const val L_OFFSET = 16.0
    private const val A_SCALE = 500.0
    private const val B_SCALE = 200.0
    private const val SRGB_THRESHOLD = 0.04045
    private const val SRGB_LINEAR_DIVISOR = 12.92
    private const val SRGB_OFFSET = 0.055
    private const val SRGB_SCALE = 1.055
    private const val SRGB_GAMMA = 2.4
    private const val RED_SHIFT = 16
    private const val GREEN_SHIFT = 8
    private const val MASK = 0xFF
    private const val MAX = 255.0
}
