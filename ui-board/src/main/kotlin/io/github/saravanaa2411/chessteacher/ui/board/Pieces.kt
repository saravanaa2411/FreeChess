package io.github.saravanaa2411.chessteacher.ui.board

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import io.github.saravanaa2411.chessteacher.core.chess.Color as ChessColor
import io.github.saravanaa2411.chessteacher.core.chess.Piece
import io.github.saravanaa2411.chessteacher.core.chess.PieceType
import io.github.saravanaa2411.chessteacher.ui.theme.LocalPieceColors

/**
 * Outline constants for the pieces. The stroke width follows the piece size, so it also
 * follows the Kids piece scale and the text scale.
 */
internal object PieceOutline {
    /** Outline width as a fraction of the piece size. Keep it between 4 and 6 percent. */
    const val FRACTION_OF_SIZE = 0.06f

    /** The outline is never thinner than this, so small pieces stay readable. */
    const val MIN_WIDTH_DP = 1f

    /** Stroke width in dp for a piece whose glyph size is [pieceSizeDp] dp. */
    fun widthDp(pieceSizeDp: Float): Float = maxOf(MIN_WIDTH_DP, pieceSizeDp * FRACTION_OF_SIZE)
}

/** Asks the font to show the plain text glyph, not a colored emoji glyph. */
private const val TEXT_VARIATION_SELECTOR = "\uFE0E"

/**
 * Pieces are Unicode chess glyphs. They come with the system font, so there is no
 * third-party artwork and no license to record. A later milestone can swap in SVG pieces.
 *
 * Both colors use the solid (filled) glyph set U+265A..U+265F. The color of a piece comes
 * from its fill and outline, not from the glyph. [TEXT_VARIATION_SELECTOR] stops Android
 * from replacing the glyph with a colored emoji.
 */
internal fun glyphOf(piece: Piece): String = when (piece.type) {
    PieceType.KING -> "\u265A"
    PieceType.QUEEN -> "\u265B"
    PieceType.ROOK -> "\u265C"
    PieceType.BISHOP -> "\u265D"
    PieceType.KNIGHT -> "\u265E"
    PieceType.PAWN -> "\u265F"
} + TEXT_VARIATION_SELECTOR

/**
 * Draws one piece at the given text size: a stroke pass in the outline color, then the
 * fill pass on top. The colors come from [LocalPieceColors].
 */
@Composable
internal fun ChessPiece(
    piece: Piece,
    fontSize: TextUnit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalPieceColors.current
    val fill = if (piece.color == ChessColor.WHITE) colors.lightFill else colors.darkFill
    val outline = if (piece.color == ChessColor.WHITE) colors.lightOutline else colors.darkOutline
    val density = LocalDensity.current
    val pieceSizeDp = with(density) { fontSize.toDp().value }
    val outlinePx = with(density) { PieceOutline.widthDp(pieceSizeDp).dp.toPx() }
    val glyph = glyphOf(piece)
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        // The outline pass adds no text for the screen reader. The fill pass keeps the
        // single text node the piece had before.
        Text(
            text = glyph,
            modifier = Modifier.clearAndSetSemantics {},
            color = outline,
            fontSize = fontSize,
            textAlign = TextAlign.Center,
            style = TextStyle(
                drawStyle = Stroke(width = outlinePx, join = StrokeJoin.Round),
            ),
        )
        Text(
            text = glyph,
            color = fill,
            fontSize = fontSize,
            textAlign = TextAlign.Center,
        )
    }
}
