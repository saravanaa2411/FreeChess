package io.github.saravanaa2411.chessteacher.core.engine.uci

/**
 * A score from the engine, always from the side to move.
 *
 * Positive is good for the side to move, negative is bad for it.
 */
sealed interface UciScore {
    /** A normal score in centipawns. 100 centipawns is about one pawn. */
    data class Centipawns(val value: Int) : UciScore

    /** A forced mate. Positive: the side to move mates in [moves]. Negative: it gets mated. */
    data class Mate(val moves: Int) : UciScore
}
