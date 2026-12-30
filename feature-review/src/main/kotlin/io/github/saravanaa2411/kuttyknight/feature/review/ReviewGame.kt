package io.github.saravanaa2411.kuttyknight.feature.review

import io.github.saravanaa2411.kuttyknight.core.chess.Color
import io.github.saravanaa2411.kuttyknight.core.chess.GameState
import io.github.saravanaa2411.kuttyknight.core.data.game.GameOutcome
import io.github.saravanaa2411.kuttyknight.core.data.game.SavedGame
import io.github.saravanaa2411.kuttyknight.ui.board.BoardUiState

/** One saved game, ready for the review screen: the board and the moves of the game. */
data class ReviewGame(
    val gameId: Long,
    val title: String?,
    val outcome: GameOutcome,
    /** The color the human played, or null for an imported game. */
    val humanColor: Color?,
    /** The level of the bot, or null for an imported game. */
    val level: Int?,
    val startedAt: Long,
    val botId: String?,
    val board: BoardUiState,
    val moves: List<String>,
    /** The number of moves played: the board shows the position after this many moves. */
    val index: Int,
    /** True when the game came from PGN import. */
    val imported: Boolean = false,
    /** The FEN the game started from: the standard start, or a custom FEN. */
    val startFen: String = GameState.START_FEN,
    /** The moves of the game in UCI, for the opening lookup by position. */
    val uciMoves: List<String> = emptyList(),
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
        board = BoardUiState.fromGame(state, orientation = game.humanColor ?: Color.WHITE),
        moves = sans,
        index = sans.size,
        imported = game.imported,
        startFen = state.startFen,
        uciMoves = state.uciHistory,
    )
}
