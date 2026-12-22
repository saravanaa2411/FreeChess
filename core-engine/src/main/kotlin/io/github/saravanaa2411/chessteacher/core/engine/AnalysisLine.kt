package io.github.saravanaa2411.chessteacher.core.engine

/**
 * One line from the engine, from White's point of view.
 *
 * [rank] is the MultiPV index: 1 is the best line.
 */
data class AnalysisLine(
    val rank: Int,
    /** The first move of [pv], in UCI text, for example "e2e4". */
    val firstMove: String,
    /** The whole line, as UCI moves. */
    val pv: List<String>,
    /** The score from White's point of view. Null for a forced move, which needs no search. */
    val score: AnalysisScore?,
    /** The depth the line was searched to. 0 when there was no search. */
    val depth: Int,
) {
    /** The chance that White wins, from 0.0 to 1.0. Null when the line has no score. */
    val winProbabilityForWhite: Double?
        get() = score?.winProbabilityForWhite
}
