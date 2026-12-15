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
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.saravanaa2411.chessteacher.core.chess.Piece
import io.github.saravanaa2411.chessteacher.core.chess.PieceType
import io.github.saravanaa2411.chessteacher.core.chess.Square
import io.github.saravanaa2411.chessteacher.core.chess.Color as ChessColor
import kotlin.math.roundToInt

internal val LightSquare = Color(0xFFEDE0C8)
internal val DarkSquare = Color(0xFFB58863)
internal val SelectedTint = Color(0x99F5C542)
internal val LastMoveTint = Color(0x66F5C542)
internal val CheckTint = Color(0x99D64545)

private data class DragState(val from: Square, val position: Offset)

/**
 * A square chessboard that fits the space it is given: the side is the smaller of the
 * available width and height. It shows legal-move dots, capture rings, the last move and
 * a king in check. Tap a piece and then a target, or drag the piece.
 *
 * The board only draws and reports input. [BoardController] or a view model holds the game.
 * [arrows] are drawn over the board and also read out by the screen reader.
 * [mode] sets the piece size, Adult or Kids. [showCoordinates] prints the file and
 * rank letters in the corners.
 */
@Composable
fun ChessBoard(
    state: BoardUiState,
    onSquareTap: (Square) -> Unit,
    onDrop: (Square, Square) -> Unit,
    onPromotionChoice: (PieceType) -> Unit,
    onPromotionCancel: () -> Unit,
    modifier: Modifier = Modifier,
    arrows: List<BoardArrow> = emptyList(),
    mode: PieceMode = PieceMode.ADULT,
    showCoordinates: Boolean = true,
) {
    var dragState by remember { mutableStateOf<DragState?>(null) }
    var boardPx by remember { mutableStateOf(0f) }
    val promotion = state.pendingPromotion
    val orientation = state.orientation

    BoxWithConstraints(modifier) {
        val density = LocalDensity.current
        val availableWidthPx = with(density) { maxWidth.toPx() }
        val availableHeightPx = if (maxHeight == Dp.Infinity) {
            Float.POSITIVE_INFINITY
        } else {
            with(density) { maxHeight.toPx() }
        }
        val sidePx = boardSidePx(availableWidthPx, availableHeightPx)
        if (sidePx <= 0f) return@BoxWithConstraints

        val side: Dp = with(density) { sidePx.toDp() }
        val cell: Dp = side / 8
        val labelSize = (cell.value * 0.18f).sp

        Box(
            modifier = Modifier
                .size(side)
                .align(Alignment.Center)
                .onSizeChanged { size -> boardPx = minOf(size.width, size.height).toFloat() }
                .pointerInput(orientation, boardPx) {
                    if (boardPx <= 0f) return@pointerInput
                    val flipped = orientation == ChessColor.BLACK
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val from = squareAtOffset(boardPx, down.position.x, down.position.y, flipped)
                            ?: return@awaitEachGesture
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
                        if (!dragging) {
                            onSquareTap(from)
                            return@awaitEachGesture
                        }
                        // A drop outside the board cancels the drag. It reports the start
                        // square, so the piece stays selected.
                        val to = squareAtOffset(boardPx, lastPosition.x, lastPosition.y, flipped)
                        onDrop(from, to ?: from)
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
                            val squareText = squareDescription(state, arrows, square, piece)

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .background(if (square.isLight) LightSquare else DarkSquare)
                                    .semantics {
                                        contentDescription = squareText
                                        selected = isSelected
                                        onClick(label = squareText) {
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
                                        squareSize = cell,
                                        mode = mode,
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

                                if (showCoordinates && col == 0) {
                                    Text(
                                        text = "${square.rank + 1}",
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .padding(2.dp),
                                        color = if (square.isLight) DarkSquare else LightSquare,
                                        fontSize = labelSize,
                                    )
                                }
                                if (showCoordinates && row == 7) {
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

            if (arrows.isNotEmpty()) {
                ArrowOverlay(
                    arrows = arrows,
                    orientation = orientation,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            dragState?.let { drag ->
                val piece = state.pieces[drag.from]
                if (piece != null) {
                    ChessPiece(
                        piece = piece,
                        squareSize = cell,
                        mode = mode,
                        modifier = Modifier
                            .offset {
                                IntOffset(
                                    (drag.position.x - sidePx / 16f).roundToInt(),
                                    (drag.position.y - sidePx / 16f).roundToInt(),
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
            mode = mode,
            onChoose = onPromotionChoice,
            onCancel = onPromotionCancel,
        )
    }
}

@Composable
/** The square text, with the arrows that start on it, for the screen reader. */
private fun squareDescription(
    state: BoardUiState,
    arrows: List<BoardArrow>,
    square: Square,
    piece: Piece?,
): String {
    val text = state.describe(square)
    val arrowText = arrows
        .filter { it.from == square }
        .joinToString(". ") { it.describe(piece?.type) }
    return if (arrowText.isEmpty()) text else "$text. $arrowText"
}

@Composable
private fun PromotionDialog(
    color: ChessColor,
    mode: PieceMode,
    onChoose: (PieceType) -> Unit,
    onCancel: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(R.string.promote_pawn)) },
        text = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                val types = listOf(
                    PieceType.QUEEN,
                    PieceType.ROOK,
                    PieceType.BISHOP,
                    PieceType.KNIGHT,
                )
                val pieceSquare = 44.dp
                for (type in types) {
                    TextButton(onClick = { onChoose(type) }) {
                        ChessPiece(
                            piece = Piece(color, type),
                            squareSize = pieceSquare,
                            mode = mode,
                            modifier = Modifier.size(pieceSquare),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) }
        },
    )
}
