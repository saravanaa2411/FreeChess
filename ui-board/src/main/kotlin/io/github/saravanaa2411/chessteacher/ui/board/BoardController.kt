package io.github.saravanaa2411.chessteacher.ui.board

import io.github.saravanaa2411.chessteacher.core.chess.Color
import io.github.saravanaa2411.chessteacher.core.chess.GameState
import io.github.saravanaa2411.chessteacher.core.chess.Move
import io.github.saravanaa2411.chessteacher.core.chess.MoveResult
import io.github.saravanaa2411.chessteacher.core.chess.PieceType
import io.github.saravanaa2411.chessteacher.core.chess.Square

/**
 * The input logic of a two-human board: selection, moves, promotion, flip, undo and new game.
 *
 * It has no Android code, so it can be tested on the JVM. After each call, ask for [uiState].
 */
class BoardController(initialGame: GameState = GameState.startPosition()) {

    private var gameState = initialGame
    private var orientation = Color.WHITE
    private var selected: Square? = null
    private var lastMove: Move? = null
    private var pendingPromotion: BoardUiState.PromotionRequest? = null
    private val moves = mutableListOf<Move>()
    private var lastResult: MoveResult? = null

    /** The current game. Read only, so callers can read the position and the move history. */
    val game: GameState get() = gameState

    val canUndo: Boolean get() = moves.isNotEmpty()

    /**
     * The result of the move just played, once. The next call gives null, so a caller never
     * uses the same move twice, for example for a sound.
     */
    fun takeLastResult(): MoveResult? {
        val result = lastResult
        lastResult = null
        return result
    }

    /** A new snapshot for the UI. */
    fun uiState(): BoardUiState = BoardUiState.fromGame(
        game = gameState,
        orientation = orientation,
        selected = selected,
        lastMove = lastMove,
        pendingPromotion = pendingPromotion,
    )

    /** Handles a tap on [square]. */
    fun tap(square: Square) {
        if (pendingPromotion != null || gameState.result.isOver) return

        val chosen = selected
        if (chosen == null) {
            selectIfOwnPiece(square)
            return
        }
        if (square == chosen) {
            selected = null
            return
        }

        val candidate = gameState.legalMovesFrom(chosen).firstOrNull { it.to == square }
        if (candidate != null) {
            move(candidate)
            return
        }
        selectIfOwnPiece(square)
    }

    /**
     * Handles a drag from [from] that ends on [to].
     *
     * A drop on the start square, or a drop outside the board (the board reports [from]
     * again), cancels the drag and keeps the piece selected.
     */
    fun drop(from: Square, to: Square) {
        if (pendingPromotion != null || gameState.result.isOver) return
        val moving = gameState.pieceAt(from) ?: return
        if (moving.color != gameState.sideToMove) return
        if (from == to) {
            selected = from
            return
        }
        selected = from
        val candidate = gameState.legalMovesFrom(from).firstOrNull { it.to == to }
        if (candidate != null) {
            move(candidate)
        } else {
            selected = null
        }
    }

    /** Finishes a pending pawn promotion with [type]. Returns null when no move is waiting. */
    fun choosePromotion(type: PieceType): MoveResult? {
        val request = pendingPromotion ?: return null
        if (type !in PROMOTION_TYPES) return null
        pendingPromotion = null
        return play(Move(request.from, request.to, type))
    }

    /** Drops a pending pawn promotion and keeps the pawn on its square. */
    fun cancelPromotion() {
        pendingPromotion = null
    }

    /** Turns the board around. */
    fun flip() {
        orientation = orientation.opposite()
    }

    /** Turns the board so that [side] is at the bottom. */
    fun setOrientation(side: Color) {
        orientation = side
    }

    /**
     * Plays [move] as it comes, for example a move from the engine.
     *
     * The move is played as it is: a pawn promotion gets the piece of the move, with no
     * picker. An illegal move changes nothing.
     */
    fun playMove(move: Move): MoveResult {
        if (pendingPromotion != null || gameState.result.isOver) {
            return MoveResult.Illegal("No move is allowed now")
        }
        return play(move)
    }

    /**
     * Selects [square] when a piece of the side to move stands there, for example to show the
     * piece of a hint. Any other square clears the selection.
     */
    fun select(square: Square) {
        if (pendingPromotion != null) return
        selectIfOwnPiece(square)
    }

    /**
     * Shows [game], for example a game read back from storage. The selection and any pending
     * promotion are dropped, and the last move is not highlighted.
     */
    fun restore(game: GameState) {
        gameState = game
        lastResult = null
        selected = null
        lastMove = null
        pendingPromotion = null
        moves.clear()
    }

    /** Starts a fresh game with the same starting position as the first game. */
    fun newGame() {
        gameState = GameState.startPosition()
        lastResult = null
        selected = null
        lastMove = null
        pendingPromotion = null
        moves.clear()
    }

    /** Takes back the last move and returns it, or null when there is nothing to take back. */
    fun undo(): Move? {
        if (pendingPromotion != null) {
            pendingPromotion = null
            return null
        }
        lastResult = null
        val undone = gameState.undo() ?: return null
        if (moves.isNotEmpty()) moves.removeAt(moves.lastIndex)
        selected = null
        lastMove = moves.lastOrNull()
        return undone
    }

    private fun selectIfOwnPiece(square: Square) {
        val piece = gameState.pieceAt(square)
        selected = if (piece != null && piece.color == gameState.sideToMove) square else null
    }

    private fun move(candidate: Move) {
        if (candidate.promotion != null) {
            pendingPromotion = BoardUiState.PromotionRequest(
                from = candidate.from,
                to = candidate.to,
                color = gameState.sideToMove,
            )
            return
        }
        play(candidate)
    }

    private fun play(move: Move): MoveResult {
        val result = gameState.makeMove(move)
        if (result is MoveResult.Played) {
            moves += move
            lastMove = move
            selected = null
            lastResult = result
        }
        return result
    }

    private companion object {
        val PROMOTION_TYPES = listOf(
            PieceType.QUEEN,
            PieceType.ROOK,
            PieceType.BISHOP,
            PieceType.KNIGHT,
        )
    }
}
