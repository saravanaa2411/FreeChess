package io.github.saravanaa2411.chessteacher.feature.review

import io.github.saravanaa2411.chessteacher.core.chess.Color
import io.github.saravanaa2411.chessteacher.core.data.review.ReviewPly
import kotlin.math.roundToInt

/** Accuracy % of White and Black over the reviewed moves; null for a side with no move. */
data class ReviewAccuracy(
    val white: Int? = null,
    val black: Int? = null,
)

/** One point of the eval graph: the position after [ply] half moves and White's win chance. */
data class EvalPoint(
    val ply: Int,
    val whiteWin: Double,
)

/** A Mistake or Blunder of the review, for the key moments list and the graph summary. */
data class KeyMoment(
    val ply: Int,
    val side: Color,
    val label: MoveLabel,
    val lossPercent: Int,
)

/** The numbers of the eval graph, also used for its screen reader description. */
data class EvalGraphSummary(
    val moves: Int,
    val startPercent: Int,
    val endPercent: Int,
    val highPercent: Int,
    val lowPercent: Int,
    val biggestSwing: KeyMoment?,
)

/** The eval graph over the game: White's win chance from position 0 to moveCount. */
data class EvalGraph(
    val points: List<EvalPoint>,
    val summary: EvalGraphSummary,
)

/**
 * The accuracy % for each side, from the same win-probability losses as the move labels.
 *
 * Each labelled move scores 100 * (1 - loss) percent, and a side's accuracy is the mean of
 * its moves, rounded to whole percent. A Best move scores 100% even when its two scores
 * differ a little, because the engine found no better move. A side with no labelled move
 * has null.
 */
fun accuracyOf(verdicts: List<MoveVerdict?>): ReviewAccuracy {
    val white = mutableListOf<Double>()
    val black = mutableListOf<Double>()
    verdicts.forEachIndexed { index, verdict ->
        if (verdict == null) return@forEachIndexed
        val loss = if (verdict.label == MoveLabel.BEST) 0.0 else verdict.loss
        val moveAccuracy = 100.0 * (1.0 - loss.coerceIn(0.0, 1.0))
        if ((index + 1) % 2 == 1) white += moveAccuracy else black += moveAccuracy
    }
    return ReviewAccuracy(white = averagePercent(white), black = averagePercent(black))
}

private fun averagePercent(values: List<Double>): Int? =
    if (values.isEmpty()) null else values.average().roundToInt().coerceIn(0, 100)

/** The key moments: every Mistake and Blunder, in move order. */
fun keyMomentsOf(verdicts: List<MoveVerdict?>): List<KeyMoment> =
    verdicts.mapIndexedNotNull { index, verdict ->
        if (verdict == null || !verdict.label.showsBestMove) return@mapIndexedNotNull null
        val ply = index + 1
        KeyMoment(ply, sideForPly(ply), verdict.label, verdict.lossPercent)
    }

/**
 * Builds the eval graph from the reviewed plies.
 *
 * Position 0 takes the score before move 1, and position k takes the score after move k.
 * A position without a score keeps the last known win chance. The biggest swing is the
 * largest win-probability loss of any labelled move. Returns null when there is no score.
 */
fun buildEvalGraph(
    plies: Collection<ReviewPly>,
    verdicts: List<MoveVerdict?>,
    moveCount: Int,
): EvalGraph? {
    if (moveCount <= 0) return null
    val byPly = plies.associateBy { it.ply }
    val raw = ArrayList<Double?>(moveCount + 1)
    raw += byPly[1]?.scoreBefore?.toAnalysisScore()?.winProbabilityForWhite
    for (ply in 1..moveCount) {
        raw += byPly[ply]?.scoreAfter?.toAnalysisScore()?.winProbabilityForWhite
    }
    var last: Double = raw.firstOrNull { it != null } ?: return null
    val points = raw.mapIndexed { ply, value ->
        if (value != null) last = value
        EvalPoint(ply, value ?: last)
    }
    val wins = points.map { it.whiteWin }
    val biggest = verdicts.mapIndexedNotNull { index, verdict ->
        verdict?.let { (index + 1) to it }
    }
        .filter { (ply, verdict) -> ply in 1..moveCount && verdict.loss > 0.0 }
        .maxByOrNull { it.second.loss }
    val summary = EvalGraphSummary(
        moves = moveCount,
        startPercent = percent(points.first().whiteWin),
        endPercent = percent(points.last().whiteWin),
        highPercent = percent(wins.max()),
        lowPercent = percent(wins.min()),
        biggestSwing = biggest?.let { (ply, verdict) ->
            KeyMoment(ply, sideForPly(ply), verdict.label, verdict.lossPercent)
        },
    )
    return EvalGraph(points, summary)
}

/**
 * The screen reader text of the eval graph.
 *
 * [whiteWord], [blackWord] and [labelName] come from string resources, so Kids mode can use
 * its friendly label words. The text names the start, end, high and low win chance, and the
 * biggest change of the game.
 */
fun evalGraphDescription(
    summary: EvalGraphSummary,
    whiteWord: String,
    blackWord: String,
    labelName: (MoveLabel) -> String,
): String {
    val movesWord = if (summary.moves == 1) "move" else "moves"
    val text = "Win chance graph for ${summary.moves} $movesWord. " +
        "$whiteWord starts at ${summary.startPercent}% and ends at ${summary.endPercent}%. " +
        "Highest ${summary.highPercent}%, lowest ${summary.lowPercent}%."
    val swing = summary.biggestSwing ?: return text
    val side = if (swing.side == Color.WHITE) whiteWord else blackWord
    val moveNumber = (swing.ply + 1) / 2
    return "$text Biggest change after move $moveNumber, $side: " +
        "${labelName(swing.label)}, loss ${swing.lossPercent}%."
}

private fun sideForPly(ply: Int): Color = if (ply % 2 == 1) Color.WHITE else Color.BLACK

private fun percent(win: Double): Int = (win * 100).roundToInt().coerceIn(0, 100)
