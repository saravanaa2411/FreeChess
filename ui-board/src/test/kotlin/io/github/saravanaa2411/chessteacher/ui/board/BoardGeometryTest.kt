package io.github.saravanaa2411.chessteacher.ui.board

import io.github.saravanaa2411.chessteacher.core.chess.Square
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BoardGeometryTest {

    private val side = 800f // 100 px per square

    private fun square(name: String) = Square.of(name)!!

    @Test
    fun cornersOfTheWhiteBoard() {
        assertEquals(square("a8"), squareAtOffset(side, 0f, 0f, flipped = false))
        assertEquals(square("h8"), squareAtOffset(side, 799f, 0f, flipped = false))
        assertEquals(square("a1"), squareAtOffset(side, 0f, 799f, flipped = false))
        assertEquals(square("h1"), squareAtOffset(side, 799f, 799f, flipped = false))
    }

    @Test
    fun cornersOfTheFlippedBoard() {
        assertEquals(square("h1"), squareAtOffset(side, 0f, 0f, flipped = true))
        assertEquals(square("a1"), squareAtOffset(side, 799f, 0f, flipped = true))
        assertEquals(square("h8"), squareAtOffset(side, 0f, 799f, flipped = true))
        assertEquals(square("a8"), squareAtOffset(side, 799f, 799f, flipped = true))
    }

    @Test
    fun squareCenters() {
        assertEquals(square("e4"), squareAtOffset(side, 450f, 450f, flipped = false))
        assertEquals(square("d5"), squareAtOffset(side, 350f, 350f, flipped = false))
        assertEquals(square("e5"), squareAtOffset(side, 350f, 450f, flipped = true))
        assertEquals(square("d4"), squareAtOffset(side, 450f, 350f, flipped = true))
    }

    @Test
    fun squareEdgesBelongToTheNextSquare() {
        assertEquals(square("b8"), squareAtOffset(side, 100f, 0f, flipped = false))
        assertEquals(square("b7"), squareAtOffset(side, 100f, 100f, flipped = false))
        assertEquals(square("h1"), squareAtOffset(side, 700f, 700f, flipped = false))
        assertEquals(square("g2"), squareAtOffset(side, 600f, 600f, flipped = false))
    }

    @Test
    fun outsideTheBoardIsNull() {
        assertNull(squareAtOffset(side, -0.5f, 100f, flipped = false))
        assertNull(squareAtOffset(side, 100f, -0.5f, flipped = false))
        assertNull(squareAtOffset(side, 800f, 100f, flipped = false))
        assertNull(squareAtOffset(side, 100f, 800f, flipped = false))
        assertNull(squareAtOffset(side, 900f, 900f, flipped = true))
    }

    @Test
    fun aBoardWithoutSizeHasNoSquares() {
        assertNull(squareAtOffset(0f, 0f, 0f, flipped = false))
        assertNull(squareAtOffset(-10f, 0f, 0f, flipped = false))
    }

    @Test
    fun theBoardSideIsTheSmallerSide() {
        assertEquals(600f, boardSidePx(1000f, 600f), 0f)
        assertEquals(600f, boardSidePx(600f, 1000f), 0f)
        assertEquals(400f, boardSidePx(400f, 400f), 0f)
    }

    @Test
    fun anUnlimitedSideIsIgnored() {
        assertEquals(700f, boardSidePx(Float.POSITIVE_INFINITY, 700f), 0f)
        assertEquals(500f, boardSidePx(500f, Float.POSITIVE_INFINITY), 0f)
        assertEquals(0f, boardSidePx(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY), 0f)
    }

    @Test
    fun aNegativeSideGivesNoBoard() {
        assertEquals(0f, boardSidePx(-20f, 300f), 0f)
    }
}
