package io.github.saravanaa2411.chessteacher.core.engine

import io.github.saravanaa2411.chessteacher.core.chess.MoveFeatures
import kotlin.random.Random

/**
 * Picks the move of a bot from the engine's top lines, using its style.
 *
 * The engine score stays the base. A style adds a small bonus or penalty for moves with
 * features it likes or dislikes (see [StyleWeightsTable]). Lines that lose more than
 * [maxLossCp] against the best line are dropped before the style is used, so the style
 * never turns a good move into a blunder. A mate for us is always played, and a line that
 * gets us mated is never chosen when the best line is not mated.
 */
object StyleMoveChooser {

    /**
     * Returns the UCI move to play, or null when [candidates] is empty.
     *
     * [features] maps a UCI move to its [MoveFeatures]. A move without an entry counts as
     * a move with no features. [maxLossCp] overrides the style default when it is not null.
     */
    fun choose(
        candidates: List<CandidateMove>,
        features: Map<String, MoveFeatures>,
        style: PlayStyle,
        maxLossCp: Int? = null,
        rng: Random = Random.Default,
    ): String? {
        if (candidates.isEmpty()) return null
        val weights = StyleWeightsTable.forStyle(style)
        val limit = (maxLossCp ?: weights.maxLossCp).coerceAtLeast(0)
        val best = candidates.maxByOrNull { it.strength } ?: return null
        if (best.isMateForUs) return best.uci

        val bestStrength = best.strength
        val bestIsMated = best.isMated
        val kept = candidates.filter { candidate ->
            if (candidate.isMated && !bestIsMated) return@filter false
            bestStrength - candidate.strength <= limit
        }
        if (kept.isEmpty()) return best.uci

        val scored = kept.map { candidate ->
            val moveFeatures = features[candidate.uci] ?: MoveFeatures()
            val engineTerm = (candidate.strength - bestStrength).toDouble()
            candidate to engineTerm + featureScore(moveFeatures, weights, bestStrength)
        }.sortedWith(
            compareByDescending<Pair<CandidateMove, Double>> { it.second }
                .thenByDescending { it.first.strength },
        )
        val top = scored.first()
        if (weights.isNeutral || scored.size == 1) return top.first.uci

        val second = scored[1]
        val gap = top.second - second.second
        if (gap >= StyleWeightsTable.RANDOM_PICK_GAP) return top.first.uci
        val topChance = 0.6 + 0.4 * (gap / StyleWeightsTable.RANDOM_PICK_GAP)
        return if (rng.nextDouble() < topChance) top.first.uci else second.first.uci
    }

    private fun featureScore(features: MoveFeatures, weights: StyleWeights, bestStrength: Int): Double {
        val tradeWeight = if (bestStrength < 0) weights.tradeQueensWhenBehind else weights.tradeQueens
        return (if (features.isCapture) weights.capture else 0.0) +
            (if (features.givesCheck) weights.check else 0.0) +
            (if (features.isCastle) weights.castle else 0.0) +
            (if (features.isPromotion) weights.promotion else 0.0) +
            (if (features.isPawnPush) weights.pawnPush else 0.0) +
            (if (features.isQuietDevelopingMove) weights.quietDevelopment else 0.0) +
            (if (features.movesPieceTowardEnemyKing) weights.towardKing else 0.0) +
            (if (features.tradesQueens) tradeWeight else 0.0) +
            (if (features.retreatsPiece) weights.retreat else 0.0)
    }
}
