package io.github.saravanaa2411.kuttyknight.ui.board

import io.github.saravanaa2411.kuttyknight.core.chess.Color
import io.github.saravanaa2411.kuttyknight.core.chess.PieceType
import io.github.saravanaa2411.kuttyknight.core.chess.Square
import kotlin.math.abs
import kotlin.math.hypot

/**
 * How an arrow looks. The shape carries the meaning too, so the two styles differ in more
 * than color: [HINT] is solid and thick, [ALTERNATIVE] is dashed and thin.
 */
enum class ArrowStyle {
    HINT,
    ALTERNATIVE;

    /** The word the screen reader says first. */
    val label: String get() = if (this == HINT) "Hint" else "Alternative"
}

/**
 * One arrow on the board, from [from] to [to]. [label] is an optional extra text, for example
 * an opening name. The board does not know what the arrow means.
 *
 * [spokenLabel] replaces the style word in the screen reader text, for example "Best move"
 * for an arrow whose meaning the caller knows. When it is null the style word is used.
 */
data class BoardArrow(
    val from: Square,
    val to: Square,
    val style: ArrowStyle = ArrowStyle.HINT,
    val label: String? = null,
    val spokenLabel: String? = null,
)

/** A text for the screen reader, for example "Hint: knight from g1 to f3". */
fun BoardArrow.describe(pieceType: PieceType? = null): String {
    val piece = pieceType?.name?.lowercase() ?: "piece"
    val extra = label?.let { " ($it)" } ?: ""
    val first = spokenLabel ?: style.label
    return "$first: $piece from ${from.name} to ${to.name}$extra"
}

/** A point on the board in cells: x to the right, y down, 0 to 8 at the board edge. */
data class ArrowPoint(val x: Float, val y: Float)

/** The line of an arrow and its head. [line] has two points, or three for a knight. */
data class ArrowShape(val line: List<ArrowPoint>, val head: List<ArrowPoint>) {

    /** The first point of the line. */
    val start: ArrowPoint get() = line.first()

    /** The last point of the line, where the head sits. */
    val end: ArrowPoint get() = line.last()

    /** The point of the head. */
    val tip: ArrowPoint get() = head.first()
}

/**
 * Turns arrows into points on the board. There is no Compose code here, so the geometry is
 * easy to test.
 *
 * Points are in board cells with the origin at the top left of the screen, so a flipped board
 * mirrors them. A straight arrow runs from the edge of the start square to the edge of the
 * target square. A knight arrow runs in an L: along the longer leg first, then the shorter one.
 */
object ArrowGeometry {

    /** Cells from the square center to the start of the line, and to the head. */
    const val GAP = 0.34f

    /** Length of the arrow head, in cells. */
    const val HEAD_LENGTH = 0.30f

    /** Width of the arrow head, in cells. */
    const val HEAD_WIDTH = 0.32f

    /** The center of [square] on a board turned for [orientation]. */
    fun center(square: Square, orientation: Color): ArrowPoint =
        if (orientation == Color.WHITE) {
            ArrowPoint(square.file + 0.5f, 7 - square.rank + 0.5f)
        } else {
            ArrowPoint(7 - square.file + 0.5f, square.rank + 0.5f)
        }

    /** True when the move from [from] to [to] is a knight move. */
    fun isKnightMove(from: Square, to: Square): Boolean {
        val fileStep = abs(from.file - to.file)
        val rankStep = abs(from.rank - to.rank)
        return (fileStep == 1 && rankStep == 2) || (fileStep == 2 && rankStep == 1)
    }

    /** The line and the head of [arrow] for a board turned for [orientation]. */
    fun shape(arrow: BoardArrow, orientation: Color): ArrowShape {
        val start = center(arrow.from, orientation)
        val target = center(arrow.to, orientation)
        if (abs(start.x - target.x) < EPSILON && abs(start.y - target.y) < EPSILON) {
            return ArrowShape(emptyList(), emptyList())
        }

        val corner = if (isKnightMove(arrow.from, arrow.to)) {
            if (abs(target.x - start.x) > abs(target.y - start.y)) {
                ArrowPoint(target.x, start.y)
            } else {
                ArrowPoint(start.x, target.y)
            }
        } else {
            null
        }

        val firstLeg = direction(start, corner ?: target)
        val lastLeg = if (corner == null) firstLeg else direction(corner, target)
        val lineStart = ArrowPoint(
            start.x + firstLeg.x * GAP,
            start.y + firstLeg.y * GAP,
        )
        val lineEnd = ArrowPoint(
            target.x - lastLeg.x * GAP,
            target.y - lastLeg.y * GAP,
        )
        val line = if (corner == null) listOf(lineStart, lineEnd) else listOf(lineStart, corner, lineEnd)
        return ArrowShape(line, head(lineEnd, lastLeg))
    }

    /** The three points of the head: the tip, then the two corners of its base. */
    private fun head(tip: ArrowPoint, direction: ArrowPoint): List<ArrowPoint> {
        val base = ArrowPoint(
            tip.x - direction.x * HEAD_LENGTH,
            tip.y - direction.y * HEAD_LENGTH,
        )
        val across = ArrowPoint(-direction.y, direction.x)
        val half = HEAD_WIDTH / 2f
        return listOf(
            tip,
            ArrowPoint(base.x + across.x * half, base.y + across.y * half),
            ArrowPoint(base.x - across.x * half, base.y - across.y * half),
        )
    }

    /** A unit vector from [from] to [to]. */
    private fun direction(from: ArrowPoint, to: ArrowPoint): ArrowPoint {
        val dx = to.x - from.x
        val dy = to.y - from.y
        val length = hypot(dx, dy)
        if (length < EPSILON) return ArrowPoint(0f, 0f)
        return ArrowPoint(dx / length, dy / length)
    }

    private const val EPSILON = 0.0001f
}
