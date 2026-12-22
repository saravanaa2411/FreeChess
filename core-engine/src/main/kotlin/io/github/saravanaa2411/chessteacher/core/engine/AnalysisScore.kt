package io.github.saravanaa2411.chessteacher.core.engine

import io.github.saravanaa2411.chessteacher.core.engine.uci.UciScore
import io.github.saravanaa2411.chessteacher.core.engine.uci.UciScores

/**
 * A score from White's point of view.
 *
 * Positive is good for White. A mate stays a [Mate] and never becomes a large centipawn
 * number. Only [winProbabilityForWhite] turns it into a number.
 */
sealed interface AnalysisScore {

    /** A normal score in centipawns. Positive is good for White. */
    data class Centipawns(val cp: Int) : AnalysisScore

    /**
     * A forced mate in [moves] moves.
     * Positive: White mates in that many moves. Negative: White gets mated.
     */
    data class Mate(val moves: Int) : AnalysisScore

    /** The chance that White wins, from 0.0 to 1.0. Uses [UciScores.winProbabilityForWhite]. */
    val winProbabilityForWhite: Double
        get() = when (this) {
            is Centipawns -> UciScores.winProbabilityForWhite(cp)
            is Mate -> UciScores.winProbabilityForWhite(UciScore.Mate(moves), whiteToMove = true) ?: 0.5
        }
}

/** Turns an engine score (side to move) into a score from White's point of view. */
internal fun UciScore.toAnalysisScore(whiteToMove: Boolean): AnalysisScore = when (this) {
    is UciScore.Centipawns -> AnalysisScore.Centipawns(if (whiteToMove) value else -value)
    is UciScore.Mate -> AnalysisScore.Mate(if (whiteToMove) moves else -moves)
}
