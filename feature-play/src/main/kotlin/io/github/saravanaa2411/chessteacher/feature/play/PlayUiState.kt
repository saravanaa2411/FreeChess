package io.github.saravanaa2411.chessteacher.feature.play

import io.github.saravanaa2411.chessteacher.core.chess.Color
import io.github.saravanaa2411.chessteacher.core.chess.DrawReason
import io.github.saravanaa2411.chessteacher.core.chess.GameResult
import io.github.saravanaa2411.chessteacher.core.data.game.SavedGame
import io.github.saravanaa2411.chessteacher.core.engine.LevelMapping
import io.github.saravanaa2411.chessteacher.ui.board.BoardArrow
import io.github.saravanaa2411.chessteacher.ui.board.BoardUiState

/** What the play screen shows. The board snapshot holds the position and the highlights. */
data class PlayUiState(
    val board: BoardUiState,
    val moveHistory: List<String>,
    val result: GameResult,
    val canUndo: Boolean,
    /** The color and level the start dialog shows. */
    val setup: GameSetup = GameSetup(),
    /** True after the human started or resumed a game. */
    val gameStarted: Boolean = false,
    /** The unfinished game from an earlier session, while the screen waits for an answer. */
    val resumeGame: SavedGame? = null,
    /** The color the human plays in this game. */
    val humanColor: Color = Color.WHITE,
    /** The level of this game, 1 to 20. */
    val level: Int = LevelMapping.DEFAULT_LEVEL,
    /** True while the engine searches for its move. */
    val thinking: Boolean = false,
    /** True when the engine is started and ready for a search. */
    val engineReady: Boolean = false,
    /** A text for the user when the engine failed. Null while all is well. */
    val engineError: String? = null,
    /** True after the human resigned. */
    val resigned: Boolean = false,
    /** A text for the user when the game could not be saved. Null while all is well. */
    val saveError: String? = null,
    /** The arrows drawn over the board, for example a hint. */
    val arrows: List<BoardArrow> = emptyList(),
    /** True when the Hint button works. */
    val hintsEnabled: Boolean = true,
    /** How far the two-step hint is. */
    val hintStage: HintStage = HintStage.NONE,
    /** True while the hint search runs. */
    val hintBusy: Boolean = false,
    /** A text for the user when the hint failed. Null while all is well. */
    val hintError: String? = null,
    /** The number of hints used in this game. */
    val hintsUsed: Int = 0,
    /** True when the Hint button is enabled. The view model works this out. */
    val canHint: Boolean = false,
    /** True when the game makes sounds. */
    val soundEnabled: Boolean = true,
    /** True when a move gives a short vibration. */
    val hapticsEnabled: Boolean = false,
) {

    /** "Hint", or "Show arrow" when the piece is already shown. */
    val hintButtonText: String get() = if (hintStage == HintStage.PIECE) "Show arrow" else "Hint"

    /** True while the start dialog is open. */
    val showSetup: Boolean get() = !gameStarted && resumeGame == null

    /** The text of the resume prompt, or null when there is nothing to resume. */
    val resumeText: String?
        get() = resumeGame?.let { saved ->
            val moves = if (saved.moveCount == 1) "1 move" else "${saved.moveCount} moves"
            "You have an unfinished game: $moves, level ${saved.level}."
        }

    /** A short text for the status area, for example "White to move - check". */
    val statusText: String
        get() = when {
            engineError != null -> "The engine has a problem"
            result.isOver -> result.label()
            thinking -> "The engine is thinking..."
            board.sideToMove == Color.WHITE ->
                if (board.checkSquare != null) "White to move - check" else "White to move"

            else -> if (board.checkSquare != null) "Black to move - check" else "Black to move"
        }

    /** The result in words, or null while the game runs. */
    val resultText: String?
        get() = when {
            !result.isOver -> null
            resigned -> "You resigned. ${result.label()}."
            result is GameResult.Draw -> result.label()
            winner == humanColor -> "You win! ${result.label()}."
            else -> "You lose. ${result.label()}."
        }

    /** The side that won, or null for a draw or an unfinished game. */
    val winner: Color?
        get() = when (result) {
            GameResult.WhiteWins -> Color.WHITE
            GameResult.BlackWins -> Color.BLACK
            else -> null
        }

    /** "Level 5 (about 1100)" for the level of this game. */
    val levelLabel: String get() = LevelMapping.label(level)

    /** "You play White". */
    val colorLabel: String
        get() = if (humanColor == Color.WHITE) "You play White" else "You play Black"

    /** The resign button only works during a running game. */
    val canResign: Boolean get() = !result.isOver && engineError == null
}

/** A readable name for a finished game. */
fun GameResult.label(): String = when (this) {
    GameResult.WhiteWins -> "White wins"
    GameResult.BlackWins -> "Black wins"
    is GameResult.Draw -> "Draw by ${reason.label()}"
    GameResult.Ongoing -> "Game ongoing"
}

private fun DrawReason.label(): String = when (this) {
    DrawReason.Stalemate -> "stalemate"
    DrawReason.FiftyMove -> "the fifty-move rule"
    DrawReason.ThreefoldRepetition -> "threefold repetition"
    DrawReason.InsufficientMaterial -> "insufficient material"
}
