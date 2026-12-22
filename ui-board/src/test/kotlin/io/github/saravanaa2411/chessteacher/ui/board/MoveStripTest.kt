package io.github.saravanaa2411.chessteacher.ui.board

import org.junit.Assert.assertEquals
import org.junit.Test

class MoveStripTest {

    @Test
    fun emptyListHasNoTarget() {
        assertEquals(-1, moveScrollTarget(moveCount = 0, currentIndex = 0, review = false))
        assertEquals(-1, moveScrollTarget(moveCount = 0, currentIndex = 0, review = true))
        assertEquals(-1, moveHighlightIndex(moveCount = 0, currentIndex = 0, review = false))
        assertEquals(-1, moveHighlightIndex(moveCount = 0, currentIndex = 0, review = true))
    }

    @Test
    fun firstMoveIsTheTarget() {
        assertEquals(0, moveScrollTarget(moveCount = 1, currentIndex = 1, review = false))
        assertEquals(1, moveScrollTarget(moveCount = 2, currentIndex = 2, review = false))
        assertEquals(0, moveHighlightIndex(moveCount = 1, currentIndex = 1, review = false))
    }

    @Test
    fun manyMovesTargetTheLastMove() {
        assertEquals(19, moveScrollTarget(moveCount = 20, currentIndex = 20, review = false))
        assertEquals(6, moveScrollTarget(moveCount = 7, currentIndex = 7, review = false))
        assertEquals(6, moveHighlightIndex(moveCount = 7, currentIndex = 7, review = false))
    }

    @Test
    fun undoToFewerMovesTargetsTheNewLastMove() {
        assertEquals(8, moveScrollTarget(moveCount = 9, currentIndex = 9, review = false))
        assertEquals(7, moveScrollTarget(moveCount = 8, currentIndex = 8, review = false))
        assertEquals(7, moveHighlightIndex(moveCount = 8, currentIndex = 8, review = false))
    }

    @Test
    fun newGameWithNoMovesClearsTheTarget() {
        assertEquals(-1, moveScrollTarget(moveCount = 0, currentIndex = 0, review = false))
        assertEquals(-1, moveHighlightIndex(moveCount = 0, currentIndex = 0, review = false))
    }

    @Test
    fun reviewSteppingKeepsTheCurrentMoveInView() {
        val count = 10
        assertEquals(9, moveScrollTarget(count, currentIndex = 10, review = true))
        assertEquals(8, moveScrollTarget(count, currentIndex = 9, review = true))
        assertEquals(3, moveScrollTarget(count, currentIndex = 4, review = true))
        assertEquals(0, moveScrollTarget(count, currentIndex = 1, review = true))
        assertEquals(9, moveHighlightIndex(count, currentIndex = 10, review = true))
        assertEquals(8, moveHighlightIndex(count, currentIndex = 9, review = true))
        assertEquals(3, moveHighlightIndex(count, currentIndex = 4, review = true))
    }

    @Test
    fun reviewStepBackDoesNotJumpToTheEnd() {
        val count = 20
        val atEnd = moveScrollTarget(count, currentIndex = 20, review = true)
        val oneBack = moveScrollTarget(count, currentIndex = 19, review = true)
        assertEquals(19, atEnd)
        assertEquals(18, oneBack)
    }

    @Test
    fun reviewAtStartShowsTheFirstMove() {
        assertEquals(0, moveScrollTarget(moveCount = 10, currentIndex = 0, review = true))
        assertEquals(-1, moveHighlightIndex(moveCount = 10, currentIndex = 0, review = true))
    }

    @Test
    fun tappingAnyMoveHighlightsItAndScrollsToIt() {
        val count = 12
        // Tap the 5th move: currentIndex is the number of moves shown, so 5.
        assertEquals(4, moveHighlightIndex(count, currentIndex = 5, review = true))
        assertEquals(4, moveScrollTarget(count, currentIndex = 5, review = true))
        // Tap the first move.
        assertEquals(0, moveHighlightIndex(count, currentIndex = 1, review = true))
        assertEquals(0, moveScrollTarget(count, currentIndex = 1, review = true))
        // Tap a move near the end.
        assertEquals(10, moveHighlightIndex(count, currentIndex = 11, review = true))
        assertEquals(10, moveScrollTarget(count, currentIndex = 11, review = true))
    }

    @Test
    fun outOfRangeIndexIsClamped() {
        assertEquals(9, moveScrollTarget(moveCount = 10, currentIndex = 99, review = true))
        assertEquals(0, moveScrollTarget(moveCount = 10, currentIndex = -5, review = true))
        assertEquals(-1, moveHighlightIndex(moveCount = 10, currentIndex = -5, review = true))
    }
}
