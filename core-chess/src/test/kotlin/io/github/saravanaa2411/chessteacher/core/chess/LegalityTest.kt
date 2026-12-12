package io.github.saravanaa2411.chessteacher.core.chess

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** A move is checked against the legal moves before it reaches the library. */
class LegalityTest {

    @Test
    fun illegalPawnCaptureIsRejected() {
        val game = GameState.startPosition()

        val result = game.makeMove(Move(Square.of("e2")!!, Square.of("d3")!!))

        assertTrue(result is MoveResult.Illegal)
        assertEquals(0, game.moveHistory.size)
        assertEquals(GameState.START_FEN, game.toFen())
    }

    @Test
    fun legalPawnPushIsPlayed() {
        val game = GameState.startPosition()

        val result = game.makeMove(Move(Square.of("e2")!!, Square.of("e4")!!))

        assertTrue(result is MoveResult.Played)
        assertEquals(listOf("e4"), game.moveHistory)
    }
}
