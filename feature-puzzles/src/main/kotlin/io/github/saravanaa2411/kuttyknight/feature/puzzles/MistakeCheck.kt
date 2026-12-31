package io.github.saravanaa2411.kuttyknight.feature.puzzles

import io.github.saravanaa2411.kuttyknight.core.engine.AnalysisLine
import io.github.saravanaa2411.kuttyknight.core.engine.AnalysisScore

/** What the engine check decides for one mistake position. */
sealed interface MistakeCheck {
    /** A clear answer exists: these moves are accepted, best first. */
    data class Accepted(val moves: List<String>, val bestMove: String) : MistakeCheck

    /** No clear answer, my old move still qualifies, or only one legal move. */
    data object Skipped : MistakeCheck
}

/** The win-probability margin, in percentage points, for a move to count as good. */
const val MISTAKE_WIN_MARGIN_POINTS: Double = 5.0

/**
 * Applies the exact mistake check rules to the top 3 engine lines:
 * - Only one legal move: skip.
 * - Accept every line within 5 win-probability points (mover's chance) of the best line.
 * - Skip when all 3 lines qualify, when my old move is one of the qualifying moves, or
 *   when no line has a score.
 */
fun evaluateMistakeCheck(
    fen: String,
    playedMove: String,
    lines: List<AnalysisLine>,
    legalMoveCount: Int,
): MistakeCheck {
    if (legalMoveCount <= 1) return MistakeCheck.Skipped
    val whiteToMove = fen.trim().split(Regex("\\s+")).getOrNull(1) != "b"
    val top = lines.filter { it.score != null }.sortedBy { it.rank }.take(3)
    if (top.isEmpty()) return MistakeCheck.Skipped
    fun moverShare(score: AnalysisScore): Double =
        if (whiteToMove) score.winProbabilityForWhite else 1.0 - score.winProbabilityForWhite
    val bestShare = moverShare(top.first().score!!)
    val margin = MISTAKE_WIN_MARGIN_POINTS / 100.0
    val qualified = top.filter { line ->
        val share = moverShare(line.score!!)
        bestShare - share <= margin + 1e-9
    }
    // All 3 lines qualify: there is no clear answer.
    if (top.size == 3 && qualified.size == 3) return MistakeCheck.Skipped
    val oldMove = playedMove.trim().lowercase()
    if (qualified.any { it.firstMove.trim().lowercase() == oldMove }) {
        return MistakeCheck.Skipped
    }
    val moves = qualified.map { it.firstMove.trim().lowercase() }.distinct()
    if (moves.isEmpty()) return MistakeCheck.Skipped
    return MistakeCheck.Accepted(moves = moves, bestMove = moves.first())
}
