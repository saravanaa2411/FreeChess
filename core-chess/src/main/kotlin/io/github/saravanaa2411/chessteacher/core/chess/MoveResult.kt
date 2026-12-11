package io.github.saravanaa2411.chessteacher.core.chess

/** The outcome of a request to play a move. An illegal move never throws. */
sealed interface MoveResult {

    /** The move was played. [san] is its notation, for example `Nf3` or `exd5+`. */
    data class Played(val move: Move, val san: String) : MoveResult

    /** The move was not played. [reason] says why. */
    data class Illegal(val reason: String) : MoveResult

    val isPlayed: Boolean get() = this is Played
}
