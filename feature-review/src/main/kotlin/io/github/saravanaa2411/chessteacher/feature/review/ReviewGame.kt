package io.github.saravanaa2411.chessteacher.feature.review

import io.github.saravanaa2411.chessteacher.core.chess.Color
import io.github.saravanaa2411.chessteacher.core.chess.GameState
import io.github.saravanaa2411.chessteacher.core.data.game.GameOutcome
import io.github.saravanaa2411.chessteacher.core.data.game.SavedGame
import io.github.saravanaa2411.chessteacher.ui.board.BoardUiState

/** One saved game, ready for the review screen: the board and the moves of the game. */
data class ReviewGame(
    val gameId: Long,
    val title: String?,
    val outcome: GameOutcome,
    val humanColor: Color,
    val level: Int,
    val startedAt: Long,
    val botId: String?,
    val board: BoardUiState,
    val moves: List<String>,
    /** The number of moves played: the board shows the position after this many moves. */
    val index: Int,
) {

    val moveCount: Int get() = moves.size

    /** The side that moves next in the position on the board. */
    val turn: Color get() = board.sideToMove
}

/** Loads a saved game for review. Returns null when its PGN cannot be replayed. */
internal fun loadReviewGame(game: SavedGame): ReviewGame? {
    val state = GameState.fromPgn(game.pgn) ?: return null
    val sans = state.moveHistory.toList()
    return ReviewGame(
        gameId = game.id,
        title = game.title,
        outcome = game.outcome,
        humanColor = game.humanColor,
        level = game.level,
        startedAt = game.startedAt,
        botId = game.botId,
        board = BoardUiState.fromGame(state, orientation = game.humanColor),
        moves = sans,
        index = sans.size,
    )
}
