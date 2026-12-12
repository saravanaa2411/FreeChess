package io.github.saravanaa2411.chessteacher

import io.github.saravanaa2411.chessteacher.core.chess.Color
import io.github.saravanaa2411.chessteacher.core.chess.Square
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MainViewModelTest {

    private fun square(name: String) = Square.of(name)!!

    @Test
    fun theAppStartsOnThePlayScreen() {
        assertEquals(AppScreen.PLAY, MainViewModel().screen)
    }

    @Test
    fun backOnThePlayScreenIsNotHandled() {
        val viewModel = MainViewModel()

        assertFalse(viewModel.onBack())
        assertEquals(AppScreen.PLAY, viewModel.screen)
    }

    @Test
    fun backOnTheEngineTestScreenReturnsToPlay() {
        val viewModel = MainViewModel()
        viewModel.openEngineTest()
        assertEquals(AppScreen.ENGINE_TEST, viewModel.screen)

        assertTrue(viewModel.onBack())
        assertEquals(AppScreen.PLAY, viewModel.screen)
    }

    @Test
    fun theBackToPlayButtonReturnsToPlay() {
        val viewModel = MainViewModel()
        viewModel.openEngineTest()

        viewModel.showPlay()

        assertEquals(AppScreen.PLAY, viewModel.screen)
    }

    @Test
    fun theGameSurvivesAnEngineTestVisit() {
        val viewModel = MainViewModel()
        viewModel.play.onDrop(square("e2"), square("e4"))
        viewModel.play.flip()
        viewModel.play.onSquareTap(square("e7"))

        viewModel.openEngineTest()
        viewModel.onBack()

        val state = viewModel.play.uiState.value
        assertEquals(listOf("e4"), state.moveHistory)
        assertEquals(Color.BLACK, state.board.orientation)
        assertEquals(square("e7"), state.board.selected)
        assertEquals(Color.WHITE, state.board.pieces[square("e4")]?.color)
    }
}
