package io.github.saravanaa2411.chessteacher.ui.board

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.saravanaa2411.chessteacher.core.chess.Piece
import io.github.saravanaa2411.chessteacher.core.chess.PieceType
import io.github.saravanaa2411.chessteacher.core.chess.Square
import kotlin.math.roundToInt

private val LightSquare = Color(0xFFEDE0C8)
private val DarkSquare = Color(0xFFB58863)
private val SelectedTint = Color(0x99F5C542)
private val LastMoveTint = Color(0x66F5C542)
private val CheckTint = Color(0x99D64545)

private data class DragState(val from: Square, val position: Offset)

/**
 * A chessboard that scales to the width of its parent. It shows legal-move dots, capture
 * rings, the last move and a king in check. Tap a piece and then a target, or drag the piece.
 *
 * The board only draws and reports input. [BoardController] or a view model holds the game.
 */
@Composable
fun ChessBoard(
    state: BoardUiState,
    onSquareTap: (Square) -> Unit,
    onDrop: (Square, Square) -> Unit,
    onPromotionChoice: (PieceType) -> Unit,
    onPromotionCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var dragState by remember { mutableStateOf<DragState?>(null) }
    val promotion = state.pendingPromotion

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f),
    ) {
        val cell = maxWidth / 8
        val cellPx = with(LocalDensity.current) { cell.toPx() }
        val pieceSize = (cell.value * 0.74f).sp
        val labelSize = (cell.value * 0.18f).sp

        fun squareAtPosition(position: Offset): Square? {
            if (cellPx <= 0f || position.x < 0f || position.y < 0f) return null
            val col = (position.x / cellPx).toInt()
            val row = (position.y / cellPx).toInt()
            if (row !in 0..7 || col !in 0..7) return null
            return state.squareAt(row, col)
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(state.orientation, cellPx) {
                    if (cellPx <= 0f) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val from = squareAtPosition(down.position) ?: return@awaitEachGesture
                        var dragging = false
                        var total = Offset.Zero
                        var lastPosition = down.position
                        var released = false
                        while (!released) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            lastPosition = change.position
                            if (change.pressed) {
                                total += change.position - change.previousPosition
                                if (!dragging && total.getDistance() > viewConfiguration.touchSlop) {
                                    dragging = true
                                }
                                if (dragging) {
                                    dragState = DragState(from, change.position)
                                    change.consume()
                                }
                            } else {
                                released = true
                            }
                        }
                        dragState = null
                        if (dragging) {
                            val to = squareAtPosition(lastPosition)
                            when {
                                to == null -> Unit
                                to == from -> onSquareTap(from)
                                else -> onDrop(from, to)
                            }
                        } else {
                            onSquareTap(from)
                        }
                    }
                },
        ) {
            Column(Modifier.fillMaxSize()) {
                for (row in 0..7) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    ) {
                        for (col in 0..7) {
                            val square = state.squareAt(row, col)
                            val piece = state.pieces[square]
                            val isSelected = state.selected == square
                            val isLastMove = state.lastMove != null &&
                                (state.lastMove.from == square || state.lastMove.to == square)
                            val targetMove = state.selectedMoves().firstOrNull { it.to == square }
                            val isCapture = targetMove?.let(state::isCapture) == true
                            val isCheck = state.checkSquare == square

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .background(if (square.isLight) LightSquare else DarkSquare)
                                    .semantics {
                                        contentDescription = state.describe(square)
                                        selected = isSelected
                                        onClick(label = state.describe(square)) {
                                            onSquareTap(square)
                                            true
                                        }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (isLastMove) {
                                    Box(
                                        Modifier
                                            .fillMaxSize()
                                            .background(LastMoveTint),
                                    )
                                }
                                if (isSelected) {
                                    Box(
                                        Modifier
                                            .fillMaxSize()
                                            .background(SelectedTint),
                                    )
                                }
                                if (isCheck) {
                                    Box(
                                        Modifier
                                            .fillMaxSize()
                                            .background(CheckTint),
                                    )
                                }

                                if (piece != null) {
                                    ChessPiece(
                                        piece = piece,
                                        fontSize = pieceSize,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }

                                if (targetMove != null) {
                                    if (isCapture) {
                                        Box(
                                            Modifier
                                                .fillMaxSize()
                                                .padding(cell * 0.06f)
                                                .border(3.dp, Color(0xAA1D1B18), CircleShape),
                                        )
                                    } else {
                                        Box(
                                            Modifier
                                                .size(cell * 0.30f)
                                                .background(Color(0x881D1B18), CircleShape),
                                        )
                                    }
                                }

                                if (col == 0) {
                                    Text(
                                        text = "${square.rank + 1}",
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .padding(2.dp),
                                        color = if (square.isLight) DarkSquare else LightSquare,
                                        fontSize = labelSize,
                                    )
                                }
                                if (row == 7) {
                                    Text(
                                        text = "${'a' + square.file}",
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(2.dp),
                                        color = if (square.isLight) DarkSquare else LightSquare,
                                        fontSize = labelSize,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            dragState?.let { drag ->
                val piece = state.pieces[drag.from]
                if (piece != null) {
                    ChessPiece(
                        piece = piece,
                        fontSize = pieceSize,
                        modifier = Modifier
                            .offset {
                                IntOffset(
                                    (drag.position.x - cellPx / 2f).roundToInt(),
                                    (drag.position.y - cellPx / 2f).roundToInt(),
                                )
                            }
                            .size(cell),
                    )
                }
            }
        }
    }

    if (promotion != null) {
        PromotionDialog(
            color = promotion.color,
            onChoose = onPromotionChoice,
            onCancel = onPromotionCancel,
        )
    }
}

@Composable
private fun PromotionDialog(
    color: io.github.saravanaa2411.chessteacher.core.chess.Color,
    onChoose: (PieceType) -> Unit,
    onCancel: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("Promote the pawn") },
        text = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                val types = listOf(
                    PieceType.QUEEN,
                    PieceType.ROOK,
                    PieceType.BISHOP,
                    PieceType.KNIGHT,
                )
                for (type in types) {
                    TextButton(onClick = { onChoose(type) }) {
                        ChessPiece(
                            piece = Piece(color, type),
                            fontSize = 34.sp,
                            modifier = Modifier.padding(4.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onCancel) { Text("Cancel") }
        },
    )
}
