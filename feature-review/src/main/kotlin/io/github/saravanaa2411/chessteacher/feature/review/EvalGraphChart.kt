package io.github.saravanaa2411.chessteacher.feature.review

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp

/**
 * The eval graph: White's win chance over the game, from 0 to 100%, with a line at 50% and
 * a dot on the shown move. [description] is the text a screen reader reads instead.
 */
@Composable
internal fun EvalGraphChart(
    graph: EvalGraph,
    currentIndex: Int,
    description: String,
    modifier: Modifier = Modifier,
) {
    val lineColor = MaterialTheme.colorScheme.primary
    val midColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f)
    val markerColor = MaterialTheme.colorScheme.onSurface
    val background = MaterialTheme.colorScheme.surfaceVariant
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(background)
            .clearAndSetSemantics { contentDescription = description },
    ) {
        val points = graph.points
        if (points.isEmpty()) return@Canvas
        val lastPly = points.last().ply.coerceAtLeast(1)
        val width = size.width
        val height = size.height
        fun x(ply: Int): Float = width * ply / lastPly
        fun y(win: Double): Float = height * (1.0 - win.coerceIn(0.0, 1.0)).toFloat()
        drawLine(midColor, Offset(0f, height / 2f), Offset(width, height / 2f), strokeWidth = 1.dp.toPx())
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
        val current = points.getOrNull(currentIndex.coerceIn(0, points.lastIndex)) ?: return@Canvas
        drawCircle(
            color = markerColor,
            radius = 3.dp.toPx(),
            center = Offset(x(current.ply), y(current.whiteWin)),
        )
    }
}
