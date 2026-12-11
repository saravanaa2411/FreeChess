package io.github.saravanaa2411.chessteacher.core.engine.uci

import kotlin.math.exp

/**
 * Turns engine scores into numbers that are easy to show on screen.
 */
object UciScores {

    /** A mate counts as this many centipawns, so it is always better than a normal score. */
    const val MATE_CENTIPAWNS: Int = 10_000

    /** The constant Lichess uses for its win probability curve. */
    private const val WIN_PROBABILITY_SCALE = 0.00368208

    /**
     * Converts a score from the side to move to White's point of view.
     * A positive result is good for White.
     *
     * @param whiteToMove true when White is the side to move
     * @return null when there is no score
     */
    fun whiteCentipawns(score: UciScore?, whiteToMove: Boolean): Int? {
        if (score == null) return null
        val forMover = when (score) {
            is UciScore.Centipawns -> score.value
            is UciScore.Mate ->
                if (score.moves > 0) {
                    // Mating sooner is better, so a small mate number leaves a bigger score.
                    MATE_CENTIPAWNS - score.moves
                } else {
                    // Getting mated sooner is worse.
                    -MATE_CENTIPAWNS - score.moves
                }
        }
        return if (whiteToMove) forMover else -forMover
    }

    /**
     * The chance that White wins, from 0.0 to 1.0. Draws count as half.
     * Uses the Lichess formula with [whiteCentipawns].
     */
    fun winProbabilityForWhite(whiteCentipawns: Int): Double {
        val clamped = whiteCentipawns.coerceIn(-MATE_CENTIPAWNS, MATE_CENTIPAWNS)
        return 1.0 / (1.0 + exp(-WIN_PROBABILITY_SCALE * clamped))
    }

    /** Same as [winProbabilityForWhite], but from a raw engine score. */
    fun winProbabilityForWhite(score: UciScore?, whiteToMove: Boolean): Double? =
        whiteCentipawns(score, whiteToMove)?.let(::winProbabilityForWhite)
}
