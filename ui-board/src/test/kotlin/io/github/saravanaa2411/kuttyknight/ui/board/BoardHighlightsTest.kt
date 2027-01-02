package io.github.saravanaa2411.kuttyknight.ui.board

import org.junit.Assert.assertEquals
import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertTrue
import org.junit.Test

/** The highlight shapes must differ by shape, not only by color. */
class BoardHighlightsTest {

    @Test
    fun theLastMoveShapeIsFourCornerBrackets() {
        val segments = lastMoveBrackets(cell = 100f)
        assertEquals(8, segments.size)
        // Two legs from each of the four corners.
        val corners = listOf(7f to 7f, 93f to 7f, 7f to 93f, 93f to 93f)
        for ((x, y) in corners) {
            val fromCorner = segments.count { it.first.x == x && it.first.y == y }
            assertEquals("legs at $x, $y", 2, fromCorner)
        }
        // One horizontal and one vertical leg per corner.
        assertEquals(4, segments.count { it.first.y == it.second.y })
        assertEquals(4, segments.count { it.first.x == it.second.x })
    }

    @Test
    fun theSelectedShapeIsAnInsetFrame() {
        val frame = selectedFrame(100f)
        assertEquals(7f, frame.left, 0f)
        assertEquals(7f, frame.top, 0f)
        assertEquals(93f, frame.right, 0f)
        assertEquals(93f, frame.bottom, 0f)
        // The frame is not a corner bracket: its corners are not on the square corners.
        assertTrue(frame.left > 0f && frame.right < 100f)
    }

    @Test
    fun theCheckShapeIsADiamond() {
        val points = checkDiamond(100f)
        assertEquals(4, points.size)
        // Top, right, bottom, left midpoints, not the square corners.
        assertEquals(50f, points[0].x, 0f)
        assertEquals(7f, points[0].y, 0f)
        assertEquals(93f, points[1].x, 0f)
        assertEquals(50f, points[1].y, 0f)
        assertEquals(50f, points[2].x, 0f)
        assertEquals(93f, points[2].y, 0f)
        assertEquals(7f, points[3].x, 0f)
        assertEquals(50f, points[3].y, 0f)
    }

    @Test
    fun theHighlightShapesAreNotTheSameGeometry() {
        val brackets = lastMoveBrackets(100f)
        val frame = selectedFrame(100f)
        val diamond = checkDiamond(100f)
        // Different number of parts and different positions.
        assertEquals(8, brackets.size)
        assertEquals(4, diamond.size)
        // The diamond points are edge midpoints, never the frame corners.
        val frameCorners = setOf(
            Offset(frame.left, frame.top),
            Offset(frame.right, frame.top),
            Offset(frame.left, frame.bottom),
            Offset(frame.right, frame.bottom),
        )
        for (point in diamond) assertTrue("diamond point $point is not a frame corner", point !in frameCorners)
        // No diamond point is a bracket point.
        val bracketEnds = brackets.flatMap { listOf(it.first, it.second) }.toSet()
        for (point in diamond) {
            assertTrue("diamond point $point is not a bracket end", point !in bracketEnds)
        }
    }
}
