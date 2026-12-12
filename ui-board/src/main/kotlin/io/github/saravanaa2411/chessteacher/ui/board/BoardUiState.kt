package io.github.saravanaa2411.chessteacher.ui.board

import io.github.saravanaa2411.chessteacher.core.chess.Color
import io.github.saravanaa2411.chessteacher.core.chess.GameResult
import io.github.saravanaa2411.chessteacher.core.chess.GameState
import io.github.saravanaa2411.chessteacher.core.chess.Move
import io.github.saravanaa2411.chessteacher.core.chess.Piece
import io.github.saravanaa2411.chessteacher.core.chess.PieceType
import io.github.saravanaa2411.chessteacher.core.chess.Square

/**
 * Everything the board draws. It is a snapshot: the controller makes a new one after a change.
 *
 * [orientation] is the side at the bottom of the screen. Display row 0 is the top row and
 * display column 0 is the left column.
 */
data class BoardUiState(
    val pieces: Map<Square, Piece>,
    val sideToMove: Color,
    val legalMoves: List<Move>,
    val orientation: Color = Color.WHITE,
    val selected: Square? = null,
    val lastMove: Move? = null,
    val checkSquare: Square? = null,
    val pendingPromotion: PromotionRequest? = null,
    val result: GameResult = GameResult.Ongoing,
) {

    /** A pawn move that waits for the player to pick the new piece. */
    data class PromotionRequest(val from: Square, val to: Square, val color: Color)

    val isOver: Boolean get() = result.isOver

    /** The legal moves from the selected square, or an empty list. */
    fun selectedMoves(): List<Move> =
        selected?.let { square -> legalMoves.filter { it.from == square } } ?: emptyList()

    /** The squares that the selected piece can move to. */
    fun targets(): Set<Square> = selectedMoves().mapTo(linkedSetOf()) { it.to }

    /** True when [move] takes a piece, including an en passant capture. */
    fun isCapture(move: Move): Boolean {
        if (pieces[move.to] != null) return true
        val moving = pieces[move.from] ?: return false
        return moving.type == PieceType.PAWN && move.from.file != move.to.file
    }

    /** The display row for [square], from 0 at the top to 7 at the bottom. */
    fun rowOf(square: Square): Int =
        if (orientation == Color.WHITE) 7 - square.rank else square.rank

    /** The display column for [square], from 0 at the left to 7 at the right. */
    fun colOf(square: Square): Int =
        if (orientation == Color.WHITE) square.file else 7 - square.file

    /** The square at a display row and column. */
    fun squareAt(row: Int, col: Int): Square {
        require(row in 0..7 && col in 0..7) { "Bad board position: $row, $col" }
        return if (orientation == Color.WHITE) {
            Square(col, 7 - row)
        } else {
            Square(7 - col, row)
        }
    }

    /** The piece at a display row and column, or null when the square is empty. */
    fun pieceAt(row: Int, col: Int): Piece? = pieces[squareAt(row, col)]

    /** A short text for screen readers, for example "white pawn on e2, selected". */
    fun describe(square: Square): String {
        val piece = pieces[square]
        val base = if (piece == null) {
            "Empty square ${square.name}"
        } else {
            "${piece.color.name.lowercase()} ${piece.type.name.lowercase()} on ${square.name}"
        }
        val notes = mutableListOf<String>()
        if (square == selected) notes += "selected"
        val targetMove = selectedMoves().firstOrNull { it.to == square }
        if (targetMove != null) {
            notes += if (isCapture(targetMove)) "capture" else "legal move"
        }
        if (lastMove != null && (lastMove.from == square || lastMove.to == square)) {
            notes += "last move"
        }
        if (checkSquare == square) notes += "in check"
        return if (notes.isEmpty()) base else "$base, ${notes.joinToString(", ")}"
    }

    companion object {
        /** Reads the current position of [game] into a board snapshot. */
        fun fromGame(
            game: GameState,
            orientation: Color = Color.WHITE,
            selected: Square? = null,
            lastMove: Move? = null,
            pendingPromotion: PromotionRequest? = null,
        ): BoardUiState {
            val pieces = LinkedHashMap<Square, Piece>()
            for (file in 0..7) {
                for (rank in 0..7) {
                    val square = Square(file, rank)
                    game.pieceAt(square)?.let { pieces[square] = it }
                }
            }
            return BoardUiState(
                pieces = pieces,
                sideToMove = game.sideToMove,
                legalMoves = game.legalMoves(),
                orientation = orientation,
                selected = selected,
                lastMove = lastMove,
                checkSquare = if (game.isCheck) game.kingSquare() else null,
                pendingPromotion = pendingPromotion,
                result = game.result,
            )
        }
    }
}
