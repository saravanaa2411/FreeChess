package io.github.saravanaa2411.kuttyknight.feature.review

import io.github.saravanaa2411.kuttyknight.core.chess.Color
import io.github.saravanaa2411.kuttyknight.core.engine.AnalysisScore

/** The eval bar shown for the side at the bottom of the board. */
data class EvalDisplay(
    /** "+0.35", "-1.20", "0.00", "M3" or "-M3", from the view of the side at the bottom. */
    val text: String,
    /** The part of the bar for the side at the bottom, from 0.0 to 1.0. */
    val bottomShare: Double,
)

/**
 * Turns an engine score from White's point of view into the eval bar display for [orientation].
 *
 * The bar, the number and the mate text follow the side at the bottom: when the board is
 * flipped, the sign and the filled side swap. A mate never becomes a centipawn number.
 */
fun evalDisplay(score: AnalysisScore?, orientation: Color): EvalDisplay? {
    if (score == null) return null
    val whiteShare = score.winProbabilityForWhite
    val bottomShare = if (orientation == Color.WHITE) whiteShare else 1.0 - whiteShare
    return EvalDisplay(text = scoreText(score, orientation) ?: return null, bottomShare = bottomShare)
}

/** The score text for the side at the bottom: "+0.35", "-1.20", "M3" or "-M3". */
fun scoreText(score: AnalysisScore?, orientation: Color): String? {
    if (score == null) return null
    return when (score) {
        is AnalysisScore.Centipawns -> formatCentipawns(
            if (orientation == Color.WHITE) score.cp else -score.cp,
        )

        is AnalysisScore.Mate -> {
            val moves = if (orientation == Color.WHITE) score.moves else -score.moves
            if (moves > 0) "M$moves" else "-M${-moves}"
        }
    }
}

/**
 * The screen reader text of the eval bar: "Eval bar: White ahead by 0.35", "Eval bar: level"
 * or "Eval bar: White mates in 3". The side is always named, so the text is true for either
 * board orientation. [whiteWord] and [blackWord] come from string resources.
 */
fun evalBarDescription(score: AnalysisScore?, whiteWord: String, blackWord: String): String? {
    if (score == null) return null
    return when (score) {
        is AnalysisScore.Centipawns -> when {
            score.cp == 0 -> "Eval bar: level"
            score.cp > 0 -> "Eval bar: $whiteWord ahead by ${formatUnsigned(score.cp)}"
            else -> "Eval bar: $blackWord ahead by ${formatUnsigned(score.cp)}"
        }

        is AnalysisScore.Mate -> {
            val side = if (score.moves >= 0) whiteWord else blackWord
            "Eval bar: $side mates in ${kotlin.math.abs(score.moves)}"
        }
    }
}

/** "0.35" or "1.20", without a sign. */
private fun formatUnsigned(cp: Int): String {
    val abs = kotlin.math.abs(cp)
    return "${abs / 100}.${(abs % 100).toString().padStart(2, '0')}"
}

/** "+0.35", "-1.20" or "0.00". */
private fun formatCentipawns(cp: Int): String {
    if (cp == 0) return "0.00"
    val sign = if (cp > 0) "+" else "-"
    val abs = kotlin.math.abs(cp)
    return "$sign${abs / 100}.${(abs % 100).toString().padStart(2, '0')}"
}
