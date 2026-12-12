package io.github.saravanaa2411.chessteacher.feature.play

import io.github.saravanaa2411.chessteacher.core.chess.Color
import io.github.saravanaa2411.chessteacher.core.chess.GameResult
import io.github.saravanaa2411.chessteacher.core.chess.GameState
import io.github.saravanaa2411.chessteacher.core.chess.Piece
import io.github.saravanaa2411.chessteacher.core.chess.PieceType
import io.github.saravanaa2411.chessteacher.core.chess.Square
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayViewModelTest {

    private fun square(name: String) = Square.of(name)!!

    @Test
    fun startsWithAFullBoardAndWhiteToMove() {
        val viewModel = PlayViewModel()

        val state = viewModel.uiState.value

        assertEquals(32, state.board.pieces.size)
        assertEquals("White to move", state.statusText)
        assertFalse(state.canUndo)
        assertTrue(state.moveHistory.isEmpty())
    }

    @Test
    fun tapsPlayAMoveAndUpdateTheHistory() {
        val viewModel = PlayViewModel()

        viewModel.onSquareTap(square("e2"))
        viewModel.onSquareTap(square("e4"))

        val state = viewModel.uiState.value
        assertEquals(listOf("e4"), state.moveHistory)
        assertEquals("Black to move", state.statusText)
        assertTrue(state.canUndo)
        assertEquals(Piece(Color.WHITE, PieceType.PAWN), state.board.pieces[square("e4")])
    }

    @Test
    fun dragPlaysAMove() {
        val viewModel = PlayViewModel()

        viewModel.onDrop(square("g1"), square("f3"))

        assertEquals(listOf("Nf3"), viewModel.uiState.value.moveHistory)
    }

    @Test
    fun undoGoesBackOneMove() {
        val viewModel = PlayViewModel()
        viewModel.onSquareTap(square("e2"))
        viewModel.onSquareTap(square("e4"))

        viewModel.undo()

        val state = viewModel.uiState.value
        assertTrue(state.moveHistory.isEmpty())
        assertFalse(state.canUndo)
        assertNull(state.board.pieces[square("e4")])
        assertEquals("White to move", state.statusText)
    }

    @Test
    fun flipChangesTheOrientation() {
        val viewModel = PlayViewModel()

        viewModel.flip()

        assertEquals(Color.BLACK, viewModel.uiState.value.board.orientation)
    }

    @Test
    fun newGameResetsTheBoard() {
        val viewModel = PlayViewModel()
        viewModel.onSquareTap(square("e2"))
        viewModel.onSquareTap(square("e4"))

        viewModel.newGame()

        val state = viewModel.uiState.value
        assertTrue(state.moveHistory.isEmpty())
        assertEquals(32, state.board.pieces.size)
        assertFalse(state.canUndo)
    }

    @Test
    fun promotionChoiceFinishesTheMove() {
        val game = GameState.fromFen("4k3/P7/8/8/8/8/8/4K3 w - - 0 1")!!
        val viewModel = PlayViewModel(game)

        viewModel.onSquareTap(square("a7"))
        viewModel.onSquareTap(square("a8"))
        assertNotNull(viewModel.uiState.value.board.pendingPromotion)

        viewModel.onPromotionChoice(PieceType.ROOK)

        val state = viewModel.uiState.value
        assertNull(state.board.pendingPromotion)
        assertEquals(Piece(Color.WHITE, PieceType.ROOK), state.board.pieces[square("a8")])
        assertEquals(1, state.moveHistory.size)
    }

    @Test
    fun checkIsShownInTheStatus() {
        val viewModel = PlayViewModel()
        viewModel.onDrop(square("e2"), square("e4"))
        viewModel.onDrop(square("f7"), square("f6"))
        viewModel.onDrop(square("d1"), square("h5"))

        val state = viewModel.uiState.value
        assertEquals(square("e8"), state.board.checkSquare)
        assertEquals("Black to move - check", state.statusText)
    }

    @Test
    fun finishedGameShowsTheResultAndBlocksMoves() {
        val game = GameState.startPosition()
        listOf("f3", "e5", "g4", "Qh4#").forEach { game.makeMoveSan(it) }
        val viewModel = PlayViewModel(game)

        viewModel.onSquareTap(square("e2"))
        viewModel.onSquareTap(square("e4"))

        val state = viewModel.uiState.value
        assertEquals(GameResult.BlackWins, state.result)
        assertEquals("Black wins", state.statusText)
        assertEquals(4, state.moveHistory.size)
    }
}
