package app.liftmatrix.core.domain.colour

import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * The colour a category is drawn in (Detail §5, docs/design/tokens.md "Category display colours"). The stored colour
 * is never shown as is: each theme keeps its hue and mixes it toward white (dark) or black (light) in 2 % steps,
 * stopping at the first step that reaches 3 : 1 against `surfaceContainerHighest`, the surface a dot is hardest to
 * see on. A colour that already passes is unchanged. Applies to every category and to the colour picker's swatches.
 */
object DisplayColour {
    /** Dark `surfaceContainerHighest`. */
    val DARK_REFERENCE: Int = 0xFF2D323A.toInt()

    /** Light `surfaceContainerHighest`. */
    val LIGHT_REFERENCE: Int = 0xFFDCE0E6.toInt()

    private const val MIN_CONTRAST = 3.0
    private const val STEPS = 50
    private const val STEP = 0.02
    private const val WHITE = 255.0
    private const val BLACK = 0.0

    fun forTheme(argb: Int, dark: Boolean): Int {
        val reference = if (dark) DARK_REFERENCE else LIGHT_REFERENCE
        val target = if (dark) WHITE else BLACK
        val alpha = argb ushr ALPHA_SHIFT
        val channels = channels(argb)
        for (step in 0..STEPS) {
            val mixed = channels.map { roundHalfUp(it + (target - it) * step * STEP) }
            val candidate = (alpha shl ALPHA_SHIFT) or
                (mixed[0] shl RED_SHIFT) or
                (mixed[1] shl GREEN_SHIFT) or
                mixed[2]
            if (contrastRatio(candidate, reference) >= MIN_CONTRAST) return candidate
        }
        return argb
    }

    /** WCAG 2 contrast ratio between two opaque colours (alpha ignored), 1.0 to 21.0. */
    fun contrastRatio(a: Int, b: Int): Double {
        val la = relativeLuminance(a)
        val lb = relativeLuminance(b)
        return (max(la, lb) + LUMINANCE_OFFSET) / (min(la, lb) + LUMINANCE_OFFSET)
    }

    private fun relativeLuminance(argb: Int): Double {
        val (r, g, b) = channels(argb).map { linear(it / WHITE) }
        return RED_WEIGHT * r + GREEN_WEIGHT * g + BLUE_WEIGHT * b
    }

    private fun linear(channel: Double): Double =
        if (channel <= SRGB_THRESHOLD) {
            channel / SRGB_LINEAR_DIVISOR
        } else {
            ((channel + SRGB_OFFSET) / SRGB_SCALE).pow(SRGB_GAMMA)
        }

    private fun channels(argb: Int): List<Double> = listOf(
        (argb shr RED_SHIFT and CHANNEL_MASK).toDouble(),
        (argb shr GREEN_SHIFT and CHANNEL_MASK).toDouble(),
        (argb and CHANNEL_MASK).toDouble(),
    )

    /** Matches JavaScript's `Math.round`, which the tokens board uses. */
    private fun roundHalfUp(value: Double): Int = floor(value + HALF).toInt()

    private const val HALF = 0.5
    private const val ALPHA_SHIFT = 24
    private const val RED_SHIFT = 16
    private const val GREEN_SHIFT = 8
    private const val CHANNEL_MASK = 0xFF
    private const val LUMINANCE_OFFSET = 0.05
    private const val RED_WEIGHT = 0.2126
    private const val GREEN_WEIGHT = 0.7152
    private const val BLUE_WEIGHT = 0.0722
    private const val SRGB_THRESHOLD = 0.03928
    private const val SRGB_LINEAR_DIVISOR = 12.92
    private const val SRGB_OFFSET = 0.055
    private const val SRGB_SCALE = 1.055
    private const val SRGB_GAMMA = 2.4
}
