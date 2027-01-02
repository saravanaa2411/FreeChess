package io.github.saravanaa2411.kuttyknight.ui.board

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import io.github.saravanaa2411.kuttyknight.ui.theme.BoardColors

/**
 * The shape of every highlight. Color is never the only signal:
 * - last move: four corner brackets,
 * - selected square: an inset frame,
 * - king in check: a diamond outline,
 * - legal move target: a dot,
 * - legal capture target: a ring.
 */
internal object HighlightShape {
    /** Length of each bracket leg, as a fraction of the square. */
    const val BRACKET_LENGTH = 0.30f

    /** Distance of highlight shapes from the square edge. */
    const val INSET = 0.07f

    /** Stroke width of a highlight shape, as a fraction of the square. */
    const val STROKE = 0.08f
}

/** Four corner brackets inside a square of side [cell]. Each pair is one line. */
internal fun lastMoveBrackets(cell: Float): List<Pair<Offset, Offset>> {
    val inset = cell * HighlightShape.INSET
    val end = inset + cell * HighlightShape.BRACKET_LENGTH
    val far = cell - inset
    return listOf(
        Offset(inset, inset) to Offset(end, inset),
        Offset(inset, inset) to Offset(inset, end),
        Offset(far, inset) to Offset(far - cell * HighlightShape.BRACKET_LENGTH, inset),
        Offset(far, inset) to Offset(far, end),
        Offset(inset, far) to Offset(end, far),
        Offset(inset, far) to Offset(inset, far - cell * HighlightShape.BRACKET_LENGTH),
        Offset(far, far) to Offset(far - cell * HighlightShape.BRACKET_LENGTH, far),
        Offset(far, far) to Offset(far, far - cell * HighlightShape.BRACKET_LENGTH),
    )
}

/** The inset frame rectangle of the selected square, inside a square of side [cell]. */
internal fun selectedFrame(cell: Float): Rect {
    val inset = cell * HighlightShape.INSET
    return Rect(inset, inset, cell - inset, cell - inset)
}

/** The four corners of the check diamond, inside a square of side [cell]. */
internal fun checkDiamond(cell: Float): List<Offset> {
    val inset = cell * HighlightShape.INSET
    val middle = cell / 2f
    val far = cell - inset
    return listOf(
        Offset(middle, inset),
        Offset(far, middle),
        Offset(middle, far),
        Offset(inset, middle),
    )
}

/** Draws the last-move, selected and check shapes over the square, before the piece. */
@Composable
internal fun BoardHighlights(
    isLastMove: Boolean,
    isSelected: Boolean,
    isCheck: Boolean,
    colors: BoardColors,
    modifier: Modifier = Modifier,
) {
    if (!isLastMove && !isSelected && !isCheck) return
    Canvas(modifier.fillMaxSize()) {
        val cell = minOf(size.width, size.height)
        val stroke = cell * HighlightShape.STROKE
        if (isLastMove) {
            for ((start, end) in lastMoveBrackets(cell)) {
                drawLine(
                    color = colors.lastMove,
                    start = start,
                    end = end,
                    strokeWidth = stroke,
                    cap = StrokeCap.Square,
                )
            }
        }
        if (isSelected) {
            val frame = selectedFrame(cell)
            drawRect(
                color = colors.selected,
                topLeft = frame.topLeft,
                size = frame.size,
                style = Stroke(width = stroke),
            )
        }
        if (isCheck) {
            val points = checkDiamond(cell)
            val diamond = Path().apply {
                moveTo(points[0].x, points[0].y)
                lineTo(points[1].x, points[1].y)
                lineTo(points[2].x, points[2].y)
                lineTo(points[3].x, points[3].y)
                close()
            }
            drawPath(
                path = diamond,
                color = colors.check,
                style = Stroke(width = stroke),
            )
        }
    }
}
