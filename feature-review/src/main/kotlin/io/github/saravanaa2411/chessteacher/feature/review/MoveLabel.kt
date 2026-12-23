package io.github.saravanaa2411.chessteacher.feature.review

import io.github.saravanaa2411.chessteacher.core.data.review.ReviewScore
import kotlin.math.roundToInt

/**
 * The label of one move, from the loss in win probability of the move.
 *
 * [stored] is the key in the database ("best", "good", "inaccuracy", "mistake", "blunder").
 * The screen text comes from string resources, in Kids or Adult words.
 */
enum class MoveLabel(val stored: String) {
    BEST("best"),
    GOOD("good"),
    INACCURACY("inaccuracy"),
    MISTAKE("mistake"),
    BLUNDER("blunder");

    /** True when the best move of the position is shown as an arrow for this label. */
    val showsBestMove: Boolean get() = this == MISTAKE || this == BLUNDER

    companion object {
        /** Reads a stored label key, or null for null or text we did not write. */
        fun fromStored(text: String?): MoveLabel? = entries.firstOrNull { it.stored == text }
    }
}

/** The label of a move and the loss in win probability that gave it. */
data class MoveVerdict(
    val label: MoveLabel,
    /** The drop in the win probability of the side that moves, from 0.0 to 1.0. */
    val loss: Double,
) {
    /** The loss in whole percentage points, 0 to 100. */
    val lossPercent: Int get() = (loss * 100).roundToInt().coerceIn(0, 100)
}

/** Loss limits in win probability. A smaller loss than [INACCURACY_LOSS] is a Good move. */
internal const val INACCURACY_LOSS = 0.10
internal const val MISTAKE_LOSS = 0.20
internal const val BLUNDER_LOSS = 0.30

/**
 * Labels the move at 1-based [ply] from its scores before and after, both from White's point
 * of view.
 *
 * The loss is the drop in the win probability of the side that moves, made with
 * `UciScores.winProbabilityForWhite`. Centipawns are never compared directly, so a small
 * change in an already decided position is not a mistake. Mate scores count as a win for the
 * mating side. A move that is the engine's best move, for example the only legal move of a
 * forced position, is always [MoveLabel.BEST]. Returns null when there is no label: bad ply,
 * or no best move and a missing score.
 */
fun classifyMove(
    ply: Int,
    playedMove: String,
    bestMove: String?,
    scoreBefore: ReviewScore?,
    scoreAfter: ReviewScore?,
): MoveVerdict? {
    if (ply < 1) return null
    val before = scoreBefore?.toAnalysisScore()
    val after = scoreAfter?.toAnalysisScore()
    val loss = if (before != null && after != null) {
        val whiteMoves = ply % 2 == 1
        val beforeShare = if (whiteMoves) before.winProbabilityForWhite else 1.0 - before.winProbabilityForWhite
        val afterShare = if (whiteMoves) after.winProbabilityForWhite else 1.0 - after.winProbabilityForWhite
        (beforeShare - afterShare).coerceAtLeast(0.0)
    } else {
        null
    }
    if (bestMove != null && playedMove == bestMove) {
        return MoveVerdict(MoveLabel.BEST, loss ?: 0.0)
    }
    if (loss == null) return null
    val label = when {
        loss < INACCURACY_LOSS -> MoveLabel.GOOD
        loss < MISTAKE_LOSS -> MoveLabel.INACCURACY
        loss < BLUNDER_LOSS -> MoveLabel.MISTAKE
        else -> MoveLabel.BLUNDER
    }
    return MoveVerdict(label, loss)
}
