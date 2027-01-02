package io.github.saravanaa2411.kuttyknight.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.cos
import kotlin.math.sin

/** The small original line icons of the app. Each one is drawn here, not copied from a set. */
enum class KuttyIcon {
    PLAY,
    PUZZLES,
    OPENINGS,
    GAMES,
    SETTINGS,
    ENGINE,
    MENU,
}

/** Draws [icon] with [tint] inside the given bounds. The shapes use a 24 by 24 grid. */
@Composable
fun KuttyIconGlyph(icon: KuttyIcon, modifier: Modifier = Modifier, tint: Color) {
    Canvas(modifier) {
        val u = size.minDimension / 24f
        val stroke = Stroke(width = 2f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun point(x: Float, y: Float) = Offset(x * u, y * u)
        fun line(x1: Float, y1: Float, x2: Float, y2: Float) =
            drawLine(tint, point(x1, y1), point(x2, y2), strokeWidth = 2f * u, cap = StrokeCap.Round)
        fun dot(x: Float, y: Float, radius: Float) = drawCircle(tint, radius * u, point(x, y))
        fun roundBox(x: Float, y: Float, w: Float, h: Float) = drawRoundRect(
            color = tint,
            topLeft = point(x, y),
            size = Size(w * u, h * u),
            cornerRadius = CornerRadius(1.5f * u, 1.5f * u),
            style = stroke,
        )

        when (icon) {
            KuttyIcon.PLAY -> {
                val path = Path().apply {
                    moveTo(8f * u, 5f * u)
                    lineTo(19f * u, 12f * u)
                    lineTo(8f * u, 19f * u)
                    close()
                }
                drawPath(path, tint)
            }

            KuttyIcon.PUZZLES -> {
                roundBox(4f, 4f, 6.5f, 6.5f)
                roundBox(13.5f, 4f, 6.5f, 6.5f)
                roundBox(4f, 13.5f, 6.5f, 6.5f)
                drawCircle(tint, 3.25f * u, point(16.75f, 16.75f), style = stroke)
            }

            KuttyIcon.OPENINGS -> {
                val left = Path().apply {
                    moveTo(12f * u, 6f * u)
                    cubicTo(9.5f * u, 4.2f * u, 6.5f * u, 4.2f * u, 4f * u, 5.2f * u)
                    lineTo(4f * u, 19f * u)
                    cubicTo(6.5f * u, 18f * u, 9.5f * u, 18f * u, 12f * u, 20f * u)
                    close()
                }
                val right = Path().apply {
                    moveTo(12f * u, 6f * u)
                    cubicTo(14.5f * u, 4.2f * u, 17.5f * u, 4.2f * u, 20f * u, 5.2f * u)
                    lineTo(20f * u, 19f * u)
                    cubicTo(17.5f * u, 18f * u, 14.5f * u, 18f * u, 12f * u, 20f * u)
                    close()
                }
                drawPath(left, tint, style = stroke)
                drawPath(right, tint, style = stroke)
                line(12f, 6f, 12f, 20f)
            }

            KuttyIcon.GAMES -> {
                for (y in listOf(6.5f, 12f, 17.5f)) {
                    dot(5.5f, y, 1.4f)
                    line(10f, y, 20f, y)
                }
            }

            KuttyIcon.SETTINGS -> {
                drawCircle(tint, 3.2f * u, point(12f, 12f), style = stroke)
                for (step in 0 until 8) {
                    val angle = step * (Math.PI / 4f)
                    val dx = cos(angle).toFloat()
                    val dy = sin(angle).toFloat()
                    line(12f + dx * 6.6f, 12f + dy * 6.6f, 12f + dx * 9.2f, 12f + dy * 9.2f)
                }
            }

            KuttyIcon.ENGINE -> {
                roundBox(7f, 7f, 10f, 10f)
                line(10f, 4f, 10f, 7f)
                line(14f, 4f, 14f, 7f)
                line(10f, 17f, 10f, 20f)
                line(14f, 17f, 14f, 20f)
                line(4f, 10f, 7f, 10f)
                line(4f, 14f, 7f, 14f)
                line(17f, 10f, 20f, 10f)
                line(17f, 14f, 20f, 14f)
            }

            KuttyIcon.MENU -> {
                dot(12f, 5.5f, 1.9f)
                dot(12f, 12f, 1.9f)
                dot(12f, 18.5f, 1.9f)
            }
        }
    }
}
