package io.github.saravanaa2411.chessteacher.ui.board

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.saravanaa2411.chessteacher.core.chess.Color as ChessColor
import io.github.saravanaa2411.chessteacher.core.chess.Piece
import io.github.saravanaa2411.chessteacher.core.chess.PieceType
import io.github.saravanaa2411.chessteacher.ui.theme.ChessTeacherTheme

/** Shows all 12 pieces on the four square states that must keep them readable. */
@Preview(name = "Piece contrast", widthDp = 360, heightDp = 600, showBackground = true)
@Composable
private fun PieceContrastPreview() {
    ChessTeacherTheme {
        val cell = 52.dp
        val types = listOf(
            PieceType.KING,
            PieceType.QUEEN,
            PieceType.ROOK,
            PieceType.BISHOP,
            PieceType.KNIGHT,
            PieceType.PAWN,
        )
        val backgrounds = listOf(
            Triple("Light square", LightSquare, null),
            Triple("Dark square", DarkSquare, null),
            Triple("Highlighted square", LightSquare, SelectedTint),
            Triple("Check square", LightSquare, CheckTint),
        )
        Column(Modifier.padding(8.dp)) {
            for ((label, square, tint) in backgrounds) {
                Text(text = label, fontSize = 12.sp)
                for (color in listOf(ChessColor.WHITE, ChessColor.BLACK)) {
                    Row {
                        for (type in types) {
                            PreviewSquare(
                                square = square,
                                tint = tint,
                                piece = Piece(color, type),
                                cell = cell,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewSquare(square: Color, tint: Color?, piece: Piece, cell: Dp) {
    Box(
        modifier = Modifier
            .size(cell)
            .background(square),
    ) {
        if (tint != null) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(tint),
            )
        }
        ChessPiece(
            piece = piece,
            fontSize = (cell.value * 0.74f).sp,
            modifier = Modifier.fillMaxSize(),
        )
    }
}
