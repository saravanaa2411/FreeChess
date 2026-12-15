package io.github.saravanaa2411.chessteacher.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Colors of the pieces on the board, per piece color.
 *
 * A piece is drawn with a filled glyph and an outlined edge. The fill and the outline
 * come from here, so the M6 themes and a high-contrast mode can change them without
 * touching the drawing code.
 */
data class PieceColors(
    val lightFill: Color,
    val lightOutline: Color,
    val darkFill: Color,
    val darkOutline: Color,
)

/** White fill with a black outline; near-black fill with a light outline. */
val DefaultPieceColors = PieceColors(
    lightFill = Color(0xFFFBF7EF),
    lightOutline = Color(0xFF1D1B18),
    darkFill = Color(0xFF1D1B18),
    darkOutline = Color(0xFFF5EFE2),
)

/** The piece colors of the current theme. */
val LocalPieceColors = staticCompositionLocalOf { DefaultPieceColors }
