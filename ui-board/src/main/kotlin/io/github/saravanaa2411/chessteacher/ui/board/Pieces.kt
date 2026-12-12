package io.github.saravanaa2411.chessteacher.ui.board

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import io.github.saravanaa2411.chessteacher.core.chess.Color as ChessColor
import io.github.saravanaa2411.chessteacher.core.chess.Piece
import io.github.saravanaa2411.chessteacher.core.chess.PieceType

/**
 * Pieces are Unicode chess glyphs. They come with the system font, so there is no
 * third-party artwork and no license to record. A later milestone can swap in SVG pieces.
 */
internal fun glyphOf(piece: Piece): String = when (piece.color) {
    ChessColor.WHITE -> when (piece.type) {
        PieceType.KING -> "\u2654"
        PieceType.QUEEN -> "\u2655"
        PieceType.ROOK -> "\u2656"
        PieceType.BISHOP -> "\u2657"
        PieceType.KNIGHT -> "\u2658"
        PieceType.PAWN -> "\u2659"
    }

    ChessColor.BLACK -> when (piece.type) {
        PieceType.KING -> "\u265A"
        PieceType.QUEEN -> "\u265B"
        PieceType.ROOK -> "\u265C"
        PieceType.BISHOP -> "\u265D"
        PieceType.KNIGHT -> "\u265E"
        PieceType.PAWN -> "\u265F"
    }
}

/** Draws one piece at the given text size. */
@Composable
internal fun ChessPiece(
    piece: Piece,
    fontSize: TextUnit,
    modifier: Modifier = Modifier,
) {
    val glyphColor = if (piece.color == ChessColor.WHITE) Color(0xFFFBF7EF) else Color(0xFF1D1B18)
    val shadowColor = if (piece.color == ChessColor.WHITE) {
        Color(0xFF1D1B18).copy(alpha = 0.75f)
    } else {
        Color(0xFFFFF9EE).copy(alpha = 0.45f)
    }
    Text(
        text = glyphOf(piece),
        modifier = modifier,
        color = glyphColor,
        fontSize = fontSize,
        textAlign = TextAlign.Center,
        style = TextStyle(
            shadow = Shadow(color = shadowColor, blurRadius = fontSize.value * 0.06f),
        ),
    )
}
