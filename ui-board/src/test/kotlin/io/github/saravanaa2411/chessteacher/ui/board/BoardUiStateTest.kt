package io.github.saravanaa2411.chessteacher.ui.board

import io.github.saravanaa2411.chessteacher.core.chess.Color
import io.github.saravanaa2411.chessteacher.core.chess.GameState
import io.github.saravanaa2411.chessteacher.core.chess.PieceType
import io.github.saravanaa2411.chessteacher.core.chess.Square
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BoardUiStateTest {

    private fun start() = BoardUiState.fromGame(GameState.startPosition())

    private fun square(name: String) = Square.of(name)!!

    @Test
    fun startPositionHasAllPieces() {
        val state = start()

        assertEquals(32, state.pieces.size)
        assertEquals(Color.WHITE, state.pieces[square("e1")]?.color)
        assertEquals(PieceType.KING, state.pieces[square("e1")]?.type)
        assertEquals(20, state.legalMoves.size)
        assertEquals(Color.WHITE, state.sideToMove)
    }

    @Test
    fun whiteOrientationPutsA1AtBottomLeft() {
        val state = start()

        assertEquals(7, state.rowOf(square("a1")))
        assertEquals(0, state.colOf(square("a1")))
        assertEquals(0, state.rowOf(square("a8")))
        assertEquals(7, state.colOf(square("h1")))
        assertEquals(square("a1"), state.squareAt(7, 0))
        assertEquals(square("h8"), state.squareAt(0, 7))
    }

    @Test
    fun blackOrientationTurnsTheBoardAround() {
        val state = start().copy(orientation = Color.BLACK)

        assertEquals(0, state.rowOf(square("a1")))
        assertEquals(7, state.colOf(square("a1")))
        assertEquals(square("a1"), state.squareAt(0, 7))
        assertEquals(square("h8"), state.squareAt(7, 0))
    }

    @Test
    fun selectedPawnShowsItsTargets() {
        val state = start().copy(selected = square("e2"))

        assertEquals(setOf(square("e3"), square("e4")), state.targets())
    }

    @Test
    fun captureIsDetectedOnAnOccupiedSquare() {
        val game = GameState.startPosition()
        game.makeMoveSan("e4")
        game.makeMoveSan("d5")
        val state = BoardUiState.fromGame(game, selected = square("e4"))

        val move = state.selectedMoves().first { it.to == square("d5") }

        assertTrue(state.isCapture(move))
    }

    @Test
    fun enPassantCountsAsACapture() {
        val game = GameState.startPosition()
        game.makeMoveSan("e4")
        game.makeMoveSan("a6")
        game.makeMoveSan("e5")
        game.makeMoveSan("d5")
        val state = BoardUiState.fromGame(game, selected = square("e5"))

        val move = state.selectedMoves().firstOrNull { it.to == square("d6") }

        assertNotNull(move)
        assertTrue(state.isCapture(move!!))
        assertNull(state.pieces[square("d6")])
    }

    @Test
    fun checkHighlightsTheKing() {
        val game = GameState.startPosition()
        game.makeMoveSan("e4")
        game.makeMoveSan("f6")
        game.makeMoveSan("Qh5+")
        val state = BoardUiState.fromGame(game)

        assertEquals(square("e8"), state.checkSquare)
    }

    @Test
    fun descriptionNamesThePieceAndTheHighlights() {
        val game = GameState.startPosition()
        val state = BoardUiState.fromGame(game, selected = square("e2"))

        assertEquals("white pawn on e2, selected", state.describe(square("e2")))
        assertEquals("Empty square e4, legal move", state.describe(square("e4")))
        assertEquals("black pawn on e7", state.describe(square("e7")))
    }
}
