package io.github.saravanaa2411.kuttyknight.feature.review

import kotlin.math.roundToInt

/** The fixed height of the eval graph. It never changes with the selection or the review state. */
internal const val EVAL_GRAPH_HEIGHT_DP: Int = 72

/** The fixed height of the selected-move details area above the graph. */
internal const val EVAL_DETAILS_HEIGHT_DP: Int = 40

/** The shape of one move dot on the eval graph. Shape shows Mistake and Blunder as well as color. */
internal enum class EvalDotShape {
    CIRCLE,
    SQUARE,
    DIAMOND,
}

/** One move dot of the eval graph, in fractions of the graph width and height (0 to 1). */
internal data class EvalDot(
    val ply: Int,
    /** True for a White move (odd ply), false for a Black move (even ply). */
    val white: Boolean,
    val label: MoveLabel?,
    val xFraction: Float,
    val yFraction: Float,
    val shape: EvalDotShape,
    val selected: Boolean,
)

/** The layout of the graph. The height is fixed and does not depend on the selection. */
internal data class EvalGraphLayout(
    val heightDp: Int,
    val dots: List<EvalDot>,
)

/** Mistake and Blunder dots differ by shape, not only by color. */
internal fun evalDotShape(label: MoveLabel?): EvalDotShape = when (label) {
    MoveLabel.MISTAKE -> EvalDotShape.SQUARE
    MoveLabel.BLUNDER -> EvalDotShape.DIAMOND
    else -> EvalDotShape.CIRCLE
}

/**
 * The dots of the graph: one for every move of both players (positions 1 to the last ply),
 * with the shape from its label and the selected flag for [selectedPly].
 */
internal fun evalGraphLayout(
    graph: EvalGraph,
    verdicts: List<MoveVerdict?>,
    selectedPly: Int,
): EvalGraphLayout {
    val lastPly = graph.points.lastOrNull()?.ply?.coerceAtLeast(1) ?: 1
    val dots = graph.points.filter { it.ply >= 1 }.map { point ->
        val label = verdicts.getOrNull(point.ply - 1)?.label
        EvalDot(
            ply = point.ply,
            white = point.ply % 2 == 1,
            label = label,
            xFraction = point.ply.toFloat() / lastPly,
            yFraction = (1.0 - point.whiteWin.coerceIn(0.0, 1.0)).toFloat(),
            shape = evalDotShape(label),
            selected = point.ply == selectedPly,
        )
    }
    return EvalGraphLayout(heightDp = EVAL_GRAPH_HEIGHT_DP, dots = dots)
}

/**
 * The dot radius in pixels: smaller in a long game, so the dots never pile up. The radius
 * stays under a third of the distance between two moves.
 */
internal fun evalDotRadiusPx(widthPx: Float, lastPly: Int, baseRadiusPx: Float): Float {
    if (widthPx <= 0f || lastPly <= 0) return baseRadiusPx
    val spacing = widthPx / lastPly
    return minOf(baseRadiusPx, spacing * 0.32f)
}

/**
 * The move ply nearest to a touch at [xFraction] (0 at the left edge, 1 at the right edge).
 * The whole graph is the touch area, so the area is wider than the dot.
 */
internal fun nearestMovePly(xFraction: Float, lastPly: Int): Int {
    if (lastPly <= 1) return 1
    return (xFraction.coerceIn(0f, 1f) * lastPly).roundToInt().coerceIn(1, lastPly)
}
