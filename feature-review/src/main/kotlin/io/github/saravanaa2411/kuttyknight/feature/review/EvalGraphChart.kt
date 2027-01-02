package io.github.saravanaa2411.kuttyknight.feature.review

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import io.github.saravanaa2411.kuttyknight.ui.theme.LocalKuttyColors

/**
 * The eval graph: White's win chance over the game, from 0 to 100%, with a line at 50%.
 *
 * It has a fixed height ([EVAL_GRAPH_HEIGHT_DP]) in every state. Each move has a dot: White
 * moves are light with a dark outline, Black moves are dark with a light outline. Mistake
 * dots are squares and Blunder dots are diamonds, so shape shows the label too. The selected
 * dot is larger with a ring. A tap or drag selects the nearest move. [description] is the text
 * a screen reader reads instead.
 */
@Composable
internal fun EvalGraphChart(
    graph: EvalGraph,
    currentIndex: Int,
    verdicts: List<MoveVerdict?>,
    description: String,
    onSelectMove: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalKuttyColors.current
    val lineColor = colors.evalGraphLine
    val midColor = colors.evalGraphMid
    val ringColor = colors.evalGraphRing
    val background = colors.evalGraphBackground
    val lightDot = colors.evalLightDot
    val darkDot = colors.evalDarkDot
    val lastPly = graph.points.lastOrNull()?.ply?.coerceAtLeast(1) ?: 1
    val layout = evalGraphLayout(graph, verdicts, currentIndex)
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(EVAL_GRAPH_HEIGHT_DP.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(background)
            .clearAndSetSemantics { contentDescription = description }
            .pointerInput(lastPly) {
                detectTapGestures { offset ->
                    if (size.width > 0) {
                        onSelectMove(nearestMovePly(offset.x / size.width, lastPly))
                    }
                }
            }
            .pointerInput(lastPly) {
                detectDragGestures(
                    onDragStart = { offset ->
                        if (size.width > 0) {
                            onSelectMove(nearestMovePly(offset.x / size.width, lastPly))
                        }
                    },
                    onDrag = { change, _ ->
                        if (size.width > 0) {
                            onSelectMove(nearestMovePly(change.position.x / size.width, lastPly))
                        }
                    },
                )
            },
    ) {
        val points = graph.points
        if (points.isEmpty()) return@Canvas
        val width = size.width
        val height = size.height
        val padY = 8.dp.toPx().coerceAtMost(height / 4f)
        val plotHeight = (height - 2f * padY).coerceAtLeast(1f)
        fun x(ply: Int): Float = width * ply / lastPly
        fun y(win: Double): Float = padY + plotHeight * (1.0 - win.coerceIn(0.0, 1.0)).toFloat()
        drawLine(midColor, Offset(0f, padY + plotHeight / 2f), Offset(width, padY + plotHeight / 2f), strokeWidth = 1.dp.toPx())
        val stroke = 2.dp.toPx()
        for (index in 1 until points.size) {
            val from = points[index - 1]
            val to = points[index]
            drawLine(
                color = lineColor,
                start = Offset(x(from.ply), y(from.whiteWin)),
                end = Offset(x(to.ply), y(to.whiteWin)),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )
        }
        val radius = evalDotRadiusPx(width, lastPly, 2.4.dp.toPx())
        val outlineWidth = (radius * 0.45f).coerceIn(0.6.dp.toPx(), 1.2.dp.toPx())
        val ringWidth = 1.2.dp.toPx()
        val selectedRadius = radius * 1.9f
        // Dots first, then the selected dot on top so its ring is never covered.
        for (dot in layout.dots.filterNot { it.selected }) {
            drawMoveDot(dot, radius, outlineWidth, width, padY, plotHeight, lightDot, darkDot)
        }
        val selected = layout.dots.firstOrNull { it.selected }
        if (selected != null) {
            val center = Offset(selected.xFraction * width, padY + selected.yFraction * plotHeight)
            drawMoveShape(selected, center, selectedRadius, outlineWidth, lightDot, darkDot)
            drawCircle(ringColor, selectedRadius + ringWidth, center, style = Stroke(ringWidth))
        }
    }
}

/** Draws one move dot at its place in the fixed graph area. */
private fun DrawScope.drawMoveDot(
    dot: EvalDot,
    radius: Float,
    outlineWidth: Float,
    width: Float,
    padY: Float,
    plotHeight: Float,
    lightDot: Color,
    darkDot: Color,
) {
    val center = Offset(dot.xFraction * width, padY + dot.yFraction * plotHeight)
    drawMoveShape(dot, center, radius, outlineWidth, lightDot, darkDot)
}

private fun DrawScope.drawMoveShape(
    dot: EvalDot,
    center: Offset,
    radius: Float,
    outlineWidth: Float,
    lightDot: Color,
    darkDot: Color,
) {
    val fill = if (dot.white) lightDot else darkDot
    val outline = if (dot.white) darkDot else lightDot
    when (dot.shape) {
        EvalDotShape.CIRCLE -> {
            drawCircle(fill, radius, center)
            drawCircle(outline, radius, center, style = Stroke(outlineWidth))
        }

        EvalDotShape.SQUARE -> {
            val corner = Offset(center.x - radius, center.y - radius)
            val size = Size(radius * 2f, radius * 2f)
            drawRect(fill, corner, size)
            drawRect(outline, corner, size, style = Stroke(outlineWidth))
        }

        EvalDotShape.DIAMOND -> {
            val path = Path().apply {
                moveTo(center.x, center.y - radius * 1.25f)
                lineTo(center.x + radius * 1.25f, center.y)
                lineTo(center.x, center.y + radius * 1.25f)
                lineTo(center.x - radius * 1.25f, center.y)
                close()
            }
            drawPath(path, fill)
            drawPath(path, outline, style = Stroke(outlineWidth))
        }
    }
}
