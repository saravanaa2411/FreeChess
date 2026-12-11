package io.github.saravanaa2411.chessteacher.core.engine

/** What one search gave back. */
sealed interface BestMoveResult {

    /** The engine found a move. */
    data class Move(
        /** The move in UCI form, for example "e2e4". */
        val move: String,
        /** The expected reply, when the engine sent one. */
        val ponder: String?,
    ) : BestMoveResult

    /** The position has no move, for example after mate or stalemate. */
    data object NoMove : BestMoveResult

    /** The search failed. [message] says why, in words a user can read. */
    data class Failure(val message: String) : BestMoveResult
}
