package io.github.saravanaa2411.chessteacher.ui.board

import io.github.saravanaa2411.chessteacher.core.chess.Color
import io.github.saravanaa2411.chessteacher.core.chess.GameResult
import io.github.saravanaa2411.chessteacher.core.chess.GameState
import io.github.saravanaa2411.chessteacher.core.chess.Move
import io.github.saravanaa2411.chessteacher.core.chess.MoveResult
import io.github.saravanaa2411.chessteacher.core.chess.Piece
import io.github.saravanaa2411.chessteacher.core.chess.PieceType
import io.github.saravanaa2411.chessteacher.core.chess.Square
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BoardControllerTest {

    private fun square(name: String) = Square.of(name)!!

    @Test
    fun tapAPieceThenTargetPlaysTheMove() {
        val controller = BoardController()

        controller.tap(square("e2"))
        assertEquals(square("e2"), controller.uiState().selected)

        controller.tap(square("e4"))

        assertEquals(listOf("e4"), controller.game.moveHistory)
        assertNull(controller.uiState().selected)
        assertNotNull(controller.uiState().pieces[square("e4")])
        assertEquals(Color.BLACK, controller.game.sideToMove)
    }

    @Test
    fun tapAnIllegalTargetClearsTheSelection() {
        val controller = BoardController()

        controller.tap(square("e2"))
        controller.tap(square("e5"))

        assertEquals(0, controller.game.moveHistory.size)
        assertNull(controller.uiState().selected)
    }

    @Test
    fun tapOnAnOwnPieceSwitchesTheSelection() {
        val controller = BoardController()

        controller.tap(square("e2"))
        controller.tap(square("d2"))

        assertEquals(square("d2"), controller.uiState().selected)
    }

    @Test
    fun pawnPromotionWaitsForTheChoice() {
        val game = GameState.fromFen("4k3/P7/8/8/8/8/8/4K3 w - - 0 1")!!
        val controller = BoardController(game)

        controller.tap(square("a7"))
        controller.tap(square("a8"))

        val request = controller.uiState().pendingPromotion
        assertNotNull("The board must ask for the piece", request)
        assertEquals(0, controller.game.moveHistory.size)

        controller.choosePromotion(PieceType.QUEEN)

        assertNull(controller.uiState().pendingPromotion)
        assertEquals(Piece(Color.WHITE, PieceType.QUEEN), controller.uiState().pieces[square("a8")])
        assertEquals(1, controller.game.moveHistory.size)
    }

    @Test
    fun cancelPromotionLeavesThePawnInPlace() {
        val game = GameState.fromFen("4k3/P7/8/8/8/8/8/4K3 w - - 0 1")!!
        val controller = BoardController(game)
        controller.tap(square("a7"))
        controller.tap(square("a8"))

        controller.cancelPromotion()

        assertNull(controller.uiState().pendingPromotion)
        assertEquals(Piece(Color.WHITE, PieceType.PAWN), controller.uiState().pieces[square("a7")])
        assertEquals(0, controller.game.moveHistory.size)
    }

    @Test
    fun flipTurnsTheBoardAround() {
        val controller = BoardController()

        controller.flip()
        assertEquals(Color.BLACK, controller.uiState().orientation)

        controller.flip()
        assertEquals(Color.WHITE, controller.uiState().orientation)
    }

    @Test
    fun setOrientationPutsTheGivenSideAtTheBottom() {
        val controller = BoardController()

        controller.setOrientation(Color.BLACK)

        assertEquals(Color.BLACK, controller.uiState().orientation)
    }

    @Test
    fun aMoveFromOutsideIsPlayedAsItComes() {
        val game = GameState.fromFen("4k3/P7/8/8/8/8/8/4K3 w - - 0 1")!!
        val controller = BoardController(game)

        val result = controller.playMove(Move(square("a7"), square("a8"), PieceType.QUEEN))

        assertTrue(result.isPlayed)
        assertEquals(Piece(Color.WHITE, PieceType.QUEEN), controller.uiState().pieces[square("a8")])
        assertEquals(1, controller.game.moveHistory.size)
        assertTrue(controller.canUndo)
    }

    @Test
    fun anIllegalMoveFromOutsideChangesNothing() {
        val controller = BoardController()

        val result = controller.playMove(Move(square("a1"), square("a3")))

        assertTrue(result is MoveResult.Illegal)
        assertEquals(0, controller.game.moveHistory.size)
        assertEquals(32, controller.uiState().pieces.size)
        assertFalse(controller.canUndo)
    }

    @Test
    fun undoRestoresThePosition() {
        val controller = BoardController()
        controller.tap(square("e2"))
        controller.tap(square("e4"))

        val undone = controller.undo()

        assertEquals(square("e2"), undone?.from)
        assertEquals(0, controller.game.moveHistory.size)
        assertNull(controller.uiState().pieces[square("e4")])
        assertFalse(controller.canUndo)
    }

    @Test
    fun dragPlaysTheMove() {
        val controller = BoardController()

        controller.drop(square("e2"), square("e4"))

        assertEquals(listOf("e4"), controller.game.moveHistory)
    }

    @Test
    fun aDropOnTheStartSquareKeepsThePieceSelected() {
        val controller = BoardController()

        controller.drop(square("e2"), square("e2"))

        assertEquals(0, controller.game.moveHistory.size)
        assertEquals(square("e2"), controller.uiState().selected)
    }

    @Test
    fun dragFromTheWrongSideDoesNothing() {
        val controller = BoardController()

        controller.drop(square("e7"), square("e5"))

        assertEquals(0, controller.game.moveHistory.size)
        assertNull(controller.uiState().selected)
    }

    @Test
    fun noMoveIsAcceptedAfterTheGameIsOver() {
        val game = GameState.startPosition()
        listOf("f3", "e5", "g4", "Qh4#").forEach { game.makeMoveSan(it) }
        val controller = BoardController(game)
        assertEquals(GameResult.BlackWins, controller.uiState().result)

        controller.tap(square("e2"))
        controller.drop(square("e2"), square("e4"))

        assertEquals(4, controller.game.moveHistory.size)
        assertNull(controller.uiState().selected)
    }

    @Test
    fun restoreShowsASavedGame() {
        val saved = GameState.startPosition()
        listOf("e2e4", "e7e5", "g1f3").forEach { saved.makeMoveUci(it) }
        val controller = BoardController()

        controller.restore(saved)

        assertEquals(listOf("e4", "e5", "Nf3"), controller.game.moveHistory)
        assertEquals(Color.BLACK, controller.game.sideToMove)
        assertNotNull(controller.uiState().pieces[square("f3")])
        assertNull(controller.uiState().selected)
    }

    @Test
    fun undoWorksAfterRestore() {
        val saved = GameState.startPosition()
        saved.makeMoveUci("e2e4")
        val controller = BoardController()
        controller.restore(saved)

        val undone = controller.undo()

        assertEquals("e2e4", undone?.toUci())
        assertEquals(0, controller.game.moveHistory.size)
        assertNull(controller.uiState().pieces[square("e4")])
    }

    @Test
    fun newGameClearsEverything() {
        val controller = BoardController()
        controller.tap(square("e2"))
        controller.tap(square("e4"))
        controller.flip()

        controller.newGame()

        assertEquals(0, controller.game.moveHistory.size)
        assertFalse(controller.canUndo)
        assertNull(controller.uiState().selected)
        assertEquals(32, controller.uiState().pieces.size)
        // The flip is a viewing choice, so a new game keeps it.
        assertEquals(Color.BLACK, controller.uiState().orientation)
    }
}
