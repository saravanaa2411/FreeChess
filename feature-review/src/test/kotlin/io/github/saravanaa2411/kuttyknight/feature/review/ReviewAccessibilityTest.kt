package io.github.saravanaa2411.kuttyknight.feature.review

import io.github.saravanaa2411.kuttyknight.core.chess.PieceType
import io.github.saravanaa2411.kuttyknight.core.chess.Square
import io.github.saravanaa2411.kuttyknight.ui.board.ArrowStyle
import io.github.saravanaa2411.kuttyknight.ui.board.BoardArrow
import io.github.saravanaa2411.kuttyknight.ui.board.describe
import org.junit.Assert.assertEquals
import org.junit.Test

class ReviewAccessibilityTest {

    private fun square(name: String): Square = Square.of(name)!!

    @Test
    fun theBestMoveArrowIsReadAsBestMoveAndNotAsHint() {
        val best = BoardArrow(square("d2"), square("d4"), ArrowStyle.HINT)
        val line = BoardArrow(square("g1"), square("f3"), ArrowStyle.ALTERNATIVE)
        val spoken = spokenArrows(listOf(best, line), "Best move")

        assertEquals(
            "Best move: pawn from d2 to d4",
            spoken[0].describe(PieceType.PAWN),
        )
        assertEquals(
            "Alternative: knight from g1 to f3",
            spoken[1].describe(PieceType.KNIGHT),
        )
        // The board arrow itself is not changed, only the spoken text.
        assertEquals(ArrowStyle.HINT, spoken[0].style)
        assertEquals("d2", spoken[0].from.name)
        assertEquals("d4", spoken[0].to.name)
    }

    @Test
    fun noArrowsStayEmpty() {
        assertEquals(emptyList<BoardArrow>(), spokenArrows(emptyList(), "Best move"))
    }
}
