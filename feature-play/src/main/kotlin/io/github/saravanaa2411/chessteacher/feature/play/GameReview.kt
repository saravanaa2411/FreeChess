package io.github.saravanaa2411.chessteacher.feature.play

import io.github.saravanaa2411.chessteacher.core.chess.GameState
import io.github.saravanaa2411.chessteacher.core.data.game.SavedGame
import io.github.saravanaa2411.chessteacher.ui.board.BoardUiState

/** One saved game, ready for review: the board at [index] and the moves of the game. */
data class GameReview(
    val gameId: Long,
    /** The name of the game, or null when it has none. The screen shows its own word then. */
    val title: String?,
    /** The result in the words of the data layer, or null while the game runs. */
    val resultText: String?,
    val board: BoardUiState,
    val moves: List<String>,
    /** The number of moves played: the board shows the position after this many moves. */
    val index: Int,
    val startedAt: Long,
    val level: Int,
    /** The id of the bot the human played, or null for an old game without one. */
    val botId: String? = null,
) {

    val moveCount: Int get() = moves.size

    val canGoPrevious: Boolean get() = index > 0

    val canGoNext: Boolean get() = index < moveCount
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
            title = game.title,
            resultText = game.resultText,
            board = BoardUiState.fromGame(position, orientation = game.humanColor),
            moves = sans,
            index = index,
            startedAt = game.startedAt,
            level = game.level,
            botId = game.botId,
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
