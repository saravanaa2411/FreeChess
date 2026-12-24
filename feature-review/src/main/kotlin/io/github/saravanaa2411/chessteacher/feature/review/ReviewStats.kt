package io.github.saravanaa2411.chessteacher.feature.review

import io.github.saravanaa2411.chessteacher.core.chess.Color
import io.github.saravanaa2411.chessteacher.core.data.review.ReviewPly
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sqrt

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
 * The accuracy constants, in one table. They follow Lichess (lichess.org/page/accuracy and
 * its AccuracyPercent.scala).
 *
 * The curve turns the win% a move gave away into an accuracy %:
 * Accuracy% = [CURVE_SCALE] * exp(-[CURVE_DECAY] * lossPoints) + [CURVE_OFFSET]
 *             + [UNCERTAINTY_BONUS], clamped to 0..100.
 */
object AccuracyTable {
    /** Multiplier A of the per-move accuracy curve. */
    const val CURVE_SCALE: Double = 103.1668

    /** Decay K of the per-move accuracy curve, per lost point of win probability. */
    const val CURVE_DECAY: Double = 0.04354

    /** Offset B of the per-move accuracy curve. */
    const val CURVE_OFFSET: Double = -3.1669

    /** The Lichess +1 uncertainty bonus, for the imperfect engine analysis. */
    const val UNCERTAINTY_BONUS: Double = 1.0

    /** One window for about this many plies. */
    const val PLIES_PER_WINDOW: Int = 10

    /** A window is never smaller than this. */
    const val MIN_WINDOW: Int = 2

    /** A window is never bigger than this. */
    const val MAX_WINDOW: Int = 8

    /** A smaller volatility weight counts as this. */
    const val MIN_WEIGHT: Double = 0.5

    /** A bigger volatility weight counts as this. */
    const val MAX_WEIGHT: Double = 12.0

    /** The best and worst accuracy %. */
    const val BEST: Double = 100.0
    const val WORST: Double = 0.0
}

/**
 * The accuracy % of one move from the win-probability points the mover lost.
 *
 * This is the Lichess curve: a loss of 0 points gives 100%, 10 points give about 64%, and
 * 20 points give about 41%. A loss of 0 or less scores 100%.
 */
fun moveAccuracyPercent(lossPoints: Double): Double {
    if (lossPoints <= 0.0) return AccuracyTable.BEST
    val raw = AccuracyTable.CURVE_SCALE * exp(-AccuracyTable.CURVE_DECAY * lossPoints) +
        AccuracyTable.CURVE_OFFSET + AccuracyTable.UNCERTAINTY_BONUS
    return raw.coerceIn(AccuracyTable.WORST, AccuracyTable.BEST)
}

/**
 * The accuracy % for each side, from the same win-probability losses as the move labels.
 *
 * Each move scores with [moveAccuracyPercent]. A side's game accuracy is the Lichess
 * combined average: the mean of a volatility-weighted mean and a harmonic mean of its move
 * accuracies, rounded to whole percent. The volatility weights are the standard deviations
 * of White's win% in sliding windows of 2 to 8 positions, clamped to 0.5..12.
 *
 * [whiteWinPercent] holds White's win% (0 to 100) for position 0 to moveCount, so it must
 * have one more entry than [verdicts]. A side with no labelled move has null, and so does a
 * missing win% series.
 */
fun accuracyOf(verdicts: List<MoveVerdict?>, whiteWinPercent: List<Double>): ReviewAccuracy {
    val moves = verdicts.size
    if (moves == 0 || whiteWinPercent.size < moves + 1) return ReviewAccuracy()
    val win = whiteWinPercent.subList(0, moves + 1).map { it.coerceIn(0.0, 100.0) }
    val weights = volatilityWeights(win)
    val white = SideMoves()
    val black = SideMoves()
    verdicts.forEachIndexed { index, verdict ->
        if (verdict == null) return@forEachIndexed
        val accuracy = moveAccuracyPercent(verdict.loss * 100.0)
        val weight = weights[index]
        if ((index + 1) % 2 == 1) white.add(accuracy, weight) else black.add(accuracy, weight)
    }
    return ReviewAccuracy(white = white.accuracy(), black = black.accuracy())
}

/** The move accuracies and volatility weights of one side. */
private class SideMoves {
    private val accuracies = mutableListOf<Double>()
    private val weights = mutableListOf<Double>()

    fun add(accuracy: Double, weight: Double) {
        accuracies += accuracy
        weights += weight
    }

    /** Mean of the volatility-weighted mean and the harmonic mean, rounded. */
    fun accuracy(): Int? {
        if (accuracies.isEmpty()) return null
        val weighted = accuracies.indices.sumOf { accuracies[it] * weights[it] } / weights.sum()
        val harmonic = if (accuracies.any { it <= 0.0 }) {
            0.0
        } else {
            accuracies.size / accuracies.sumOf { 1.0 / it }
        }
        return ((weighted + harmonic) / 2.0).roundToInt().coerceIn(0, 100)
    }
}

/** One volatility weight per move, from the standard deviation of White's win% in windows. */
private fun volatilityWeights(win: List<Double>): List<Double> {
    val points = win.size
    val moves = points - 1
    val windowSize = ((points - 1) / AccuracyTable.PLIES_PER_WINDOW)
        .coerceIn(AccuracyTable.MIN_WINDOW, AccuracyTable.MAX_WINDOW)
        .coerceAtMost(points)
    val windows = ArrayList<List<Double>>(moves)
    val first = win.subList(0, windowSize)
    repeat(windowSize - 2) { if (windows.size < moves) windows += first }
    var start = 0
    while (windows.size < moves) {
        val from = start.coerceAtMost(points - windowSize)
        windows += win.subList(from, from + windowSize)
        start++
    }
    return windows.map { stdDeviation(it).coerceIn(AccuracyTable.MIN_WEIGHT, AccuracyTable.MAX_WEIGHT) }
}

private fun stdDeviation(values: List<Double>): Double {
    val mean = values.average()
    return sqrt(values.sumOf { (it - mean) * (it - mean) } / values.size)
}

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
