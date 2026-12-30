package io.github.saravanaa2411.kuttyknight.feature.play

import io.github.saravanaa2411.kuttyknight.core.chess.Color
import io.github.saravanaa2411.kuttyknight.core.chess.DrawReason
import io.github.saravanaa2411.kuttyknight.core.chess.GameResult
import io.github.saravanaa2411.kuttyknight.core.data.bot.Bot
import io.github.saravanaa2411.kuttyknight.core.data.game.SavedGame
import io.github.saravanaa2411.kuttyknight.core.data.opening.Opening
import io.github.saravanaa2411.kuttyknight.core.data.settings.AppMode
import io.github.saravanaa2411.kuttyknight.core.data.settings.SoundVolume
import io.github.saravanaa2411.kuttyknight.core.engine.LevelMapping
import io.github.saravanaa2411.kuttyknight.ui.board.BoardArrow
import io.github.saravanaa2411.kuttyknight.ui.board.BoardUiState

/**
 * What the line under the board says. The screen turns it into words, so every text lives in
 * the string resources and a translation needs no code change.
 */
sealed interface PlayStatus {
    data object WhiteToMove : PlayStatus
    data object BlackToMove : PlayStatus
    data class Check(val side: Color) : PlayStatus
    data object Thinking : PlayStatus
    data object EngineProblem : PlayStatus
    data class Finished(val result: GameResult, val resigned: Boolean) : PlayStatus
}

/** Debug-only data of the last bot move. Null in release builds. */
data class BotDebugInfo(
    val sourceText: String,
    val scoreLossCp: Int?,
    val mistakes: Int,
    val botMoves: Int,
)

/** The loss text of the debug line: cp, or why there is no number. */
internal fun botDebugLossText(debug: BotDebugInfo): String = when {
    debug.sourceText == MoveSource.BOOK.label -> "n/a (book)"
    debug.scoreLossCp != null -> "${debug.scoreLossCp} cp"
    else -> "n/a (no score)"
}

/** One message the bot says during a game. Never saved with the game. */
data class BotMessage(
    val id: Long,
    val event: io.github.saravanaa2411.kuttyknight.core.data.messages.ReactionEvent,
    val text: String,
    val botName: String,
    val botAvatar: String,
    /** The game token this message belongs to. A new game drops old messages. */
    val gameToken: Int,
)

/** What the play screen shows. The board snapshot holds the position and the highlights. */
data class PlayUiState(
    val board: BoardUiState,
    val moveHistory: List<String>,
    val result: GameResult,
    val canUndo: Boolean,
    /** The color, bot and level the start dialog shows. */
    val setup: GameSetup = GameSetup(),
    /** The bots the start dialog lists. */
    val bots: List<Bot> = emptyList(),
    /** True after the human started or resumed a game. */
    val gameStarted: Boolean = false,
    /** The unfinished game from an earlier session, while the screen waits for an answer. */
    val resumeGame: SavedGame? = null,
    /** The bot of the unfinished game, or null when no bot matches it. */
    val resumeBot: Bot? = null,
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
    /** Who is playing. Every screen reads it from the settings. */
    val mode: AppMode = AppMode.ADULT,
    /** How loud the sounds play. */
    val soundVolume: SoundVolume = SoundVolume.LOW,
    /** True when the board shows the file and rank letters. */
    val showCoordinates: Boolean = true,
    /** Debug-only line of the last bot move. Null in release builds. */
    val botDebug: BotDebugInfo? = null,
    /** The message of the bot now, or null when it is silent. Never saved. */
    val botMessage: BotMessage? = null,
    /** True when the bot says messages during a game. */
    val botChatEnabled: Boolean = true,
    /** The saved row id of the current game, or null until it is saved. */
    val savedGameId: Long? = null,
    /** The latest known opening name of the game, or null when none is known yet. */
    val opening: Opening? = null,
) {

    /** True when the first hint step is done and the arrow is next. */
    val showArrowNext: Boolean get() = hintStage == HintStage.PIECE

    /** True while the start dialog is open. */
    val showSetup: Boolean get() = !gameStarted && resumeGame == null

    /** The side that won, or null for a draw or an unfinished game. */
    val winner: Color?
        get() = when (result) {
            GameResult.WhiteWins -> Color.WHITE
            GameResult.BlackWins -> Color.BLACK
            else -> null
        }

    /** What the line under the board says now. */
    val status: PlayStatus
        get() = when {
            engineError != null -> PlayStatus.EngineProblem
            result.isOver || resigned -> PlayStatus.Finished(result, resigned)
            thinking -> PlayStatus.Thinking
            board.checkSquare != null -> PlayStatus.Check(board.sideToMove)
            board.sideToMove == Color.WHITE -> PlayStatus.WhiteToMove
            else -> PlayStatus.BlackToMove
        }

    /** The resign button only works during a running game. */
    val canResign: Boolean get() = !result.isOver && engineError == null
}

/** The reason of a draw, to pick the string for it. */
val GameResult.drawReason: DrawReason?
    get() = (this as? GameResult.Draw)?.reason
