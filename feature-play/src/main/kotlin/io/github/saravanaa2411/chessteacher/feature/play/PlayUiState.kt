package io.github.saravanaa2411.chessteacher.feature.play

import io.github.saravanaa2411.chessteacher.core.chess.DrawReason
import io.github.saravanaa2411.chessteacher.core.chess.GameResult
import io.github.saravanaa2411.chessteacher.ui.board.BoardUiState

/** What the play screen shows. The board snapshot holds the position and the highlights. */
data class PlayUiState(
    val board: BoardUiState,
    val moveHistory: List<String>,
    val result: GameResult,
    val canUndo: Boolean,
) {

    /** A short line for the status area, for example "White to move - check". */
    val statusText: String
        get() = when {
            result.isOver -> result.label()
            board.sideToMove == io.github.saravanaa2411.chessteacher.core.chess.Color.WHITE ->
                if (board.checkSquare != null) "White to move - check" else "White to move"

            else -> if (board.checkSquare != null) "Black to move - check" else "Black to move"
        }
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
