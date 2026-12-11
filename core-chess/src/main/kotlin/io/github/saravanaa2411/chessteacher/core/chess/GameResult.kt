package io.github.saravanaa2411.chessteacher.core.chess

/** Why a game ended in a draw. */
enum class DrawReason {
    Stalemate,
    FiftyMove,
    ThreefoldRepetition,
    InsufficientMaterial,
}

/** The result of a game. */
sealed interface GameResult {

    data object WhiteWins : GameResult

    data object BlackWins : GameResult

    data class Draw(val reason: DrawReason) : GameResult

    data object Ongoing : GameResult

    val isOver: Boolean get() = this !is Ongoing
}
