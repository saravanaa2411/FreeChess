package io.github.saravanaa2411.chessteacher.feature.review

import io.github.saravanaa2411.chessteacher.core.chess.GameState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class ReviewVariationTest {

    @Test
    fun variationTextNumbersMovesFromTheStartIndex() {
        assertEquals("1. e4 e5 2. Nf3", variationText(0, listOf("e4", "e5", "Nf3")))
        assertEquals("1... e5 2. Nf3 Nc6", variationText(1, listOf("e5", "Nf3", "Nc6")))
        assertEquals("2. Nf3", variationText(2, listOf("Nf3")))
        assertEquals("4... Nf6", variationText(7, listOf("Nf6")))
        assertEquals("", variationText(0, emptyList()))
    }

    @Test
    fun aLongLineStopsAtSixMovesAndShowsAnEllipsisOnlyThen() {
        val six = listOf("e4", "e5", "Nf3", "Nc6", "Bb5", "a6")
        val text = variationText(0, six, truncated = false)
        assertEquals("1. e4 e5 2. Nf3 Nc6 3. Bb5 a6", text)
        // The whole line stays in the text, so large text wraps it instead of cutting it off.
        assertFalse(text.contains("…"))
        assertEquals("$text …", variationText(0, six, truncated = true))
    }

    @Test
    fun variationSansStopsAtTheMoveCapOrAnIllegalMove() {
        val pv = listOf("e2e4", "e7e5", "g1f3", "b8c6", "f1b5", "a7a6", "b5a4")
        val start = GameState.START_FEN
        assertEquals(7, variationSans(start, pv, maxMoves = 7).size)
        assertEquals(listOf("e4", "e5", "Nf3", "Nc6", "Bb5", "a6"), variationSans(start, pv))
        // A line that cannot be played stops at the bad move.
        assertEquals(listOf("e4"), variationSans(start, listOf("e2e4", "e2e4", "g1f3")))
        assertEquals(emptyList<String>(), variationSans("not a fen", pv))
        assertEquals(emptyList<String>(), variationSans(start, emptyList()))
    }
}
