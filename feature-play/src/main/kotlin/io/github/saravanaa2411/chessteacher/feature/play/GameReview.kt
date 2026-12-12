package io.github.saravanaa2411.chessteacher.feature.play

import io.github.saravanaa2411.chessteacher.core.chess.GameState
import io.github.saravanaa2411.chessteacher.core.data.game.SavedGame
import io.github.saravanaa2411.chessteacher.ui.board.BoardUiState

/** One saved game, ready for review: the board at [index] and the moves of the game. */
data class GameReview(
    val gameId: Long,
    val title: String,
    val resultText: String,
    val board: BoardUiState,
    val moves: List<String>,
    /** The number of moves played: the board shows the position after this many moves. */
    val index: Int,
    val startedAt: Long,
    val level: Int,
) {

    val moveCount: Int get() = moves.size

    val canGoPrevious: Boolean get() = index > 0

    val canGoNext: Boolean get() = index < moveCount

    /** "Move 12 of 40", or "Start position" at the first position. */
    val moveLabel: String
        get() = if (index == 0) "Start position" else "Move $index of $moveCount"
}

/**
 * The positions of one saved game, from the start to the end, so the review can step through
 * them without parsing the PGN again.
 */
internal class GameReviewSource private constructor(
    private val game: SavedGame,
    private val fens: List<String>,
    private val sans: List<String>,
) {

    /** The review at move [index], or null for an index outside the game. */
    fun at(index: Int): GameReview? {
        val fen = fens.getOrNull(index) ?: return null
        val position = GameState.fromFen(fen) ?: return null
        return GameReview(
            gameId = game.id,
            title = game.title ?: "Game",
            resultText = game.resultText ?: "In progress",
            board = BoardUiState.fromGame(position, orientation = game.humanColor),
            moves = sans,
            index = index,
            startedAt = game.startedAt,
            level = game.level,
        )
    }

    /** The index of the last position. */
    fun lastIndex(): Int = sans.size

    companion object {
        /** Reads [game], or returns null when its PGN cannot be replayed. */
        fun of(game: SavedGame): GameReviewSource? {
            val state = GameState.fromPgn(game.pgn) ?: return null
            val sans = state.moveHistory.toList()
            val fens = mutableListOf(state.toFen())
            while (state.undo() != null) fens += state.toFen()
            return GameReviewSource(game, fens.asReversed(), sans)
        }
    }
}
