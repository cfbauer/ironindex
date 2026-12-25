package app.liftmatrix.core.domain.colour

/**
 * The 20 colours a category can be given, as stored (opaque ARGB), in the picker's order (Detail §5). Screens draw
 * [DisplayColour] of each, never the stored value. A new category defaults to the first colour no category uses.
 */
object CategoryPalette {
    val COLOURS: List<Int> = listOf(
        0x54B2B6, 0x2ECC71, 0x3498DB, 0x9B59B6, 0x607D8B, 0x16A085, 0x27AE60, 0x2980B9, 0x8E44AD, 0x2C3E50,
        0xF1C40F, 0xE67E22, 0xE74C3C, 0x8D6E63, 0xBDBDBD, 0xF39C12, 0xD35400, 0xC0392B, 0x5D4037, 0x757575,
    ).map { (OPAQUE or it.toLong()).toInt() }

    private const val OPAQUE = 0xFF000000L
}
