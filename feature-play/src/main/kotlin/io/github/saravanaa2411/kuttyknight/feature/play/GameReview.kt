package io.github.saravanaa2411.kuttyknight.feature.play

import io.github.saravanaa2411.kuttyknight.core.chess.Color
import io.github.saravanaa2411.kuttyknight.core.chess.GameState
import io.github.saravanaa2411.kuttyknight.core.data.game.GameExport
import io.github.saravanaa2411.kuttyknight.core.data.game.GameOutcome
import io.github.saravanaa2411.kuttyknight.core.data.game.SavedGame
import io.github.saravanaa2411.kuttyknight.ui.board.BoardUiState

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
    /** The level of the bot, or null for an imported game. */
    val level: Int?,
    /** The id of the bot the human played, or null for an old game without one. */
    val botId: String? = null,
    /** The outcome of the game. */
    val outcome: GameOutcome = GameOutcome.ONGOING,
    /** The FEN of the position shown on the board, for Copy FEN. */
    val fen: String = GameState.START_FEN,
    /** The PGN of the whole game for Share PGN and Save PGN, or null when it cannot be read. */
    val exportPgn: String? = null,
    /** True when the game came from PGN import. */
    val imported: Boolean = false,
    /** The White player from the PGN tags, or null when it is missing. */
    val whiteName: String? = null,
    /** The Black player from the PGN tags, or null when it is missing. */
    val blackName: String? = null,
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
    private val exportPgn: String?,
) {

    /** The review at move [index], or null for an index outside the game. */
    fun at(index: Int): GameReview? {
        val fen = fens.getOrNull(index) ?: return null
        val position = GameState.fromFen(fen) ?: return null
        return GameReview(
            gameId = game.id,
            title = game.title,
            resultText = game.resultText,
            board = BoardUiState.fromGame(position, orientation = game.humanColor ?: Color.WHITE),
            moves = sans,
            index = index,
            startedAt = game.startedAt,
            level = game.level,
            botId = game.botId,
            outcome = game.outcome,
            fen = fen,
            exportPgn = exportPgn,
            imported = game.imported,
            whiteName = game.whiteName,
            blackName = game.blackName,
        )
    }

    /** The index of the last position. */
    fun lastIndex(): Int = sans.size

    companion object {
        /** Reads [game], or returns null when its PGN cannot be replayed. */
        fun of(game: SavedGame, botName: String? = null): GameReviewSource? {
            val state = GameState.fromPgn(game.pgn) ?: return null
            val sans = state.moveHistory.toList()
            val fens = mutableListOf(state.toFen())
            while (state.undo() != null) fens += state.toFen()
            return GameReviewSource(
                game = game,
                fens = fens.asReversed(),
                sans = sans,
                exportPgn = GameExport.exportPgn(game, botName),
            )
        }
    }
}
