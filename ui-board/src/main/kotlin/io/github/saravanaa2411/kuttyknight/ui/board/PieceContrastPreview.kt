package io.github.saravanaa2411.kuttyknight.ui.board

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.saravanaa2411.kuttyknight.core.chess.Color as ChessColor
import io.github.saravanaa2411.kuttyknight.core.chess.Piece
import io.github.saravanaa2411.kuttyknight.core.chess.PieceType
import io.github.saravanaa2411.kuttyknight.ui.theme.KuttyKnightTheme
import io.github.saravanaa2411.kuttyknight.ui.theme.LocalBoardColors
import io.github.saravanaa2411.kuttyknight.ui.theme.LocalKuttyColors

/**
 * Shows all 12 pieces on the four square states that must keep them readable, in one
 * mode. Each square has a border and a center cross, so overflow and off-center pieces
 * are visible in the preview.
 */
@Composable
private fun PieceContrastContent(mode: PieceMode) {
    KuttyKnightTheme {
        val colors = LocalBoardColors.current
        val theme = LocalKuttyColors.current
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
            Triple("Light square", colors.light, null),
            Triple("Dark square", colors.dark, null),
            Triple("Selected square", colors.light, colors.selected),
            Triple("Check square", colors.dark, colors.check),
        )
        Column(Modifier.padding(8.dp)) {
            Text(text = "Mode: $mode", fontSize = 12.sp)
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
                                mode = mode,
                                guide = colors.previewGuide,
                                border = theme.outline,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Preview(name = "Piece contrast adult", widthDp = 360, heightDp = 580, showBackground = true)
@Composable
private fun PieceContrastAdultPreview() {
    PieceContrastContent(PieceMode.ADULT)
}

@Preview(name = "Piece contrast kids", widthDp = 360, heightDp = 580, showBackground = true)
@Composable
private fun PieceContrastKidsPreview() {
    PieceContrastContent(PieceMode.KIDS)
}

@Composable
private fun PreviewSquare(
    square: Color,
    tint: Color?,
    piece: Piece,
    cell: Dp,
    mode: PieceMode,
    guide: Color,
    border: Color,
) {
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
            squareSize = cell,
            mode = mode,
            modifier = Modifier.fillMaxSize(),
        )
        // Square border and center cross, drawn over the piece so overflow is visible.
        Canvas(Modifier.fillMaxSize()) {
            drawLine(
                color = guide,
                start = Offset(size.width / 2f, 0f),
                end = Offset(size.width / 2f, size.height),
                strokeWidth = 1.dp.toPx(),
            )
            drawLine(
                color = guide,
                start = Offset(0f, size.height / 2f),
                end = Offset(size.width, size.height / 2f),
                strokeWidth = 1.dp.toPx(),
            )
        }
        Box(
            Modifier
                .fillMaxSize()
                .border(1.dp, border),
        )
    }
}
