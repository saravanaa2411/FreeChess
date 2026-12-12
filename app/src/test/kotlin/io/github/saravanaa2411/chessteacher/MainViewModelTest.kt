package io.github.saravanaa2411.chessteacher

import io.github.saravanaa2411.chessteacher.core.chess.Color
import io.github.saravanaa2411.chessteacher.core.chess.Square
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MainViewModelTest {

    private fun square(name: String) = Square.of(name)!!

    /** The factory throws, so a test that starts the engine fails loudly instead of silently. */
    private fun viewModel() = MainViewModel(
        createEngine = { error("The test has no engine.") },
    )

    @Test
    fun theAppStartsOnThePlayScreen() {
        assertEquals(AppScreen.PLAY, viewModel().screen)
    }

    @Test
    fun backOnThePlayScreenIsNotHandled() {
        val vm = viewModel()

        assertFalse(vm.onBack())
        assertEquals(AppScreen.PLAY, vm.screen)
    }

    @Test
    fun backOnTheEngineTestScreenReturnsToPlay() {
        val vm = viewModel()
        vm.openEngineTest()
        assertEquals(AppScreen.ENGINE_TEST, vm.screen)

        assertTrue(vm.onBack())
        assertEquals(AppScreen.PLAY, vm.screen)
    }

    @Test
    fun theBackToPlayButtonReturnsToPlay() {
        val vm = viewModel()
        vm.openEngineTest()

        vm.showPlay()

        assertEquals(AppScreen.PLAY, vm.screen)
    }

    @Test
    fun theGameSurvivesAnEngineTestVisit() {
        val vm = viewModel()
        vm.play.startGame()
        vm.play.onDrop(square("e2"), square("e4"))
        vm.play.flip()

        vm.openEngineTest()
        vm.onBack()

        val state = vm.play.uiState.value
        assertEquals(listOf("e4"), state.moveHistory)
        assertEquals(Color.BLACK, state.board.orientation)
        assertEquals(Color.WHITE, state.board.pieces[square("e4")]?.color)
    }
}
