package io.github.saravanaa2411.kuttyknight.ui.board

import io.github.saravanaa2411.kuttyknight.core.chess.Color
import io.github.saravanaa2411.kuttyknight.core.chess.Square
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArrowGeometryTest {

    private fun square(name: String) = Square.of(name)!!

    private fun arrow(from: String, to: String) = BoardArrow(square(from), square(to))

    private fun ArrowPoint.closeTo(x: Float, y: Float) {
        assertEquals("x", x, this.x, 0.001f)
        assertEquals("y", y, this.y, 0.001f)
    }

    @Test
    fun theCenterOfASquareDependsOnTheOrientation() {
        ArrowGeometry.center(square("a1"), Color.WHITE).closeTo(0.5f, 7.5f)
        ArrowGeometry.center(square("e4"), Color.WHITE).closeTo(4.5f, 4.5f)
        ArrowGeometry.center(square("a1"), Color.BLACK).closeTo(7.5f, 0.5f)
        ArrowGeometry.center(square("e4"), Color.BLACK).closeTo(3.5f, 3.5f)
    }

    @Test
    fun aStraightArrowRunsFromNearTheStartToNearTheTarget() {
        val shape = ArrowGeometry.shape(arrow("e2", "e4"), Color.WHITE)

        assertEquals(2, shape.line.size)
        shape.start.closeTo(4.5f, 6.5f - ArrowGeometry.GAP)
        shape.end.closeTo(4.5f, 4.5f + ArrowGeometry.GAP)
        assertTrue("The arrow goes up the board", shape.start.y > shape.end.y)
    }

    @Test
    fun theHeadSitsOnTheEndAndPointsForward() {
        val shape = ArrowGeometry.shape(arrow("e2", "e4"), Color.WHITE)

        assertEquals(3, shape.head.size)
        shape.tip.closeTo(shape.end.x, shape.end.y)
        // The base of the head is behind the tip, toward the start, and symmetric.
        assertTrue(shape.head[1].y > shape.tip.y)
        assertTrue(shape.head[2].y > shape.tip.y)
        assertEquals(2f * shape.tip.x, shape.head[1].x + shape.head[2].x, 0.001f)
        assertEquals(ArrowGeometry.HEAD_WIDTH, shape.head[1].x - shape.head[2].x, 0.001f)
    }

    @Test
    fun aFlippedBoardMirrorsTheArrow() {
        val normal = ArrowGeometry.shape(arrow("g1", "f3"), Color.WHITE)
        val flipped = ArrowGeometry.shape(arrow("g1", "f3"), Color.BLACK)

        normal.start.closeTo(6.5f, 7.5f - ArrowGeometry.GAP)
        flipped.start.closeTo(1.5f, 0.5f + ArrowGeometry.GAP)
        flipped.tip.closeTo(8f - normal.tip.x, 8f - normal.tip.y)
    }

    @Test
    fun aKnightMoveIsDrawnAsAnL() {
        val shape = ArrowGeometry.shape(arrow("g1", "f3"), Color.WHITE)

        assertEquals(3, shape.line.size)
        // g1 = (6.5, 7.5), f3 = (5.5, 5.5). The long leg comes first, so the corner is
        // straight above the start.
        assertEquals(6.5f, shape.line[1].x, 0.001f)
        assertEquals(5.5f, shape.line[1].y, 0.001f)
        assertTrue(shape.start.y > shape.line[1].y)
        assertTrue(shape.line[1].x > shape.end.x)
        assertTrue(ArrowGeometry.isKnightMove(square("g1"), square("f3")))
    }

    @Test
    fun aKnightMoveWithTwoFilesFirstTurnsTheOtherWay() {
        val shape = ArrowGeometry.shape(arrow("b1", "c3"), Color.WHITE)

        // b1 = (1.5, 7.5), c3 = (2.5, 5.5). Two ranks, so the corner is beside the start.
        assertEquals(3, shape.line.size)
        assertEquals(1.5f, shape.line[1].x, 0.001f)
        assertEquals(5.5f, shape.line[1].y, 0.001f)
    }

    @Test
    fun aStraightMoveIsNotAnL() {
        assertFalse(ArrowGeometry.isKnightMove(square("e2"), square("e4")))
        assertFalse(ArrowGeometry.isKnightMove(square("g1"), square("g3")))
        assertEquals(2, ArrowGeometry.shape(arrow("e2", "e4"), Color.WHITE).line.size)
    }

    @Test
    fun theStyleAndLabelDoNotChangeTheLine() {
        val plain = ArrowGeometry.shape(arrow("e2", "e4"), Color.WHITE)
        val styled = ArrowGeometry.shape(
            BoardArrow(square("e2"), square("e4"), ArrowStyle.ALTERNATIVE, "French Defence"),
            Color.WHITE,
        )

        assertEquals(plain.line, styled.line)
        assertEquals(plain.head, styled.head)
    }

    @Test
    fun anArrowToTheSameSquareHasNoLine() {
        val shape = ArrowGeometry.shape(arrow("e4", "e4"), Color.WHITE)

        assertTrue(shape.line.isEmpty())
        assertTrue(shape.head.isEmpty())
    }

    @Test
    fun anArrowIsReadOutWithItsStyleAndSquares() {
        val text = arrow("g1", "f3").describe(io.github.saravanaa2411.kuttyknight.core.chess.PieceType.KNIGHT)
        assertEquals("Hint: knight from g1 to f3", text)

        val alternative = BoardArrow(
            square("e2"),
            square("e4"),
            ArrowStyle.ALTERNATIVE,
        ).describe(io.github.saravanaa2411.kuttyknight.core.chess.PieceType.PAWN)
        assertEquals("Alternative: pawn from e2 to e4", alternative)
    }

    @Test
    fun aSpokenLabelReplacesTheStyleWord() {
        val best = BoardArrow(
            square("d2"),
            square("d4"),
            ArrowStyle.HINT,
            spokenLabel = "Best move",
        ).describe(io.github.saravanaa2411.kuttyknight.core.chess.PieceType.PAWN)
        assertEquals("Best move: pawn from d2 to d4", best)

        val withBoth = BoardArrow(
            square("g1"),
            square("f3"),
            ArrowStyle.ALTERNATIVE,
            label = "Opening",
            spokenLabel = "Best move",
        ).describe(io.github.saravanaa2411.kuttyknight.core.chess.PieceType.KNIGHT)
        assertEquals("Best move: knight from g1 to f3 (Opening)", withBoth)
    }
}
