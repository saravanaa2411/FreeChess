package io.github.saravanaa2411.kuttyknight.ui.board

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import io.github.saravanaa2411.kuttyknight.core.chess.Color as ChessColor
import io.github.saravanaa2411.kuttyknight.ui.theme.LocalBoardColors
import kotlin.math.min

/** The two arrow colors. */
data class ArrowColors(
    val hint: Color,
    val alternative: Color,
)

/**
 * Draws [arrows] over a square board turned for [orientation].
 *
 * It only draws: it takes no input, so the board below keeps working. The modifier must cover
 * the same square as the board. [ArrowStyle.HINT] is solid and thick, [ArrowStyle.ALTERNATIVE]
 * is dashed and thin, so the two never look the same without color.
 */
@Composable
fun ArrowOverlay(
    arrows: List<BoardArrow>,
    orientation: ChessColor,
    modifier: Modifier = Modifier,
    colors: ArrowColors? = null,
) {
    if (arrows.isEmpty()) return
    val palette = LocalBoardColors.current
    val resolved = colors ?: ArrowColors(palette.arrowHint, palette.arrowAlternative)
    Canvas(modifier) {
        val cell = min(size.width, size.height) / 8f
        for (arrow in arrows) {
            val shape = ArrowGeometry.shape(arrow, orientation)
            if (shape.line.size < 2) continue
            val color = when (arrow.style) {
                ArrowStyle.HINT -> resolved.hint
                ArrowStyle.ALTERNATIVE -> resolved.alternative
            }
            val width = if (arrow.style == ArrowStyle.HINT) cell * 0.14f else cell * 0.08f

            val line = Path()
            shape.line.forEachIndexed { index, point ->
                val x = point.x * cell
                val y = point.y * cell
                if (index == 0) line.moveTo(x, y) else line.lineTo(x, y)
            }
            drawPath(
                path = line,
                color = color,
                style = Stroke(
                    width = width,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                    pathEffect = if (arrow.style == ArrowStyle.ALTERNATIVE) {
                        PathEffect.dashPathEffect(floatArrayOf(cell * 0.16f, cell * 0.12f))
                    } else {
                        null
                    },
                ),
            )

            val head = Path()
            shape.head.forEachIndexed { index, point ->
                val x = point.x * cell
                val y = point.y * cell
                if (index == 0) head.moveTo(x, y) else head.lineTo(x, y)
            }
            head.close()
            drawPath(path = head, color = color)
        }
    }
}

/** Compose offset for an [ArrowPoint], for callers that do their own drawing. */
fun ArrowPoint.toOffset(cell: Float): Offset = Offset(x * cell, y * cell)
