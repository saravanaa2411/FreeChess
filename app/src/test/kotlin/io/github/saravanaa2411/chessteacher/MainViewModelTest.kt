package io.github.saravanaa2411.chessteacher

import io.github.saravanaa2411.chessteacher.core.chess.Color
import io.github.saravanaa2411.chessteacher.core.chess.Square
import io.github.saravanaa2411.chessteacher.core.data.game.GameRecord
import io.github.saravanaa2411.chessteacher.core.data.game.GameRepository
import io.github.saravanaa2411.chessteacher.core.data.game.SavedGame
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MainViewModelTest {

    private fun square(name: String) = Square.of(name)!!

    /** A repository with no games. The app tests never save anything. */
    private class EmptyRepository : GameRepository {
        override suspend fun save(id: Long?, record: GameRecord): Long = id ?: 1L

        override suspend fun discard(id: Long) = Unit

        override suspend fun unfinished(): SavedGame? = null

        override fun observeGames(): Flow<List<SavedGame>> = flowOf(emptyList())

        override suspend fun game(id: Long): SavedGame? = null

        override suspend fun delete(id: Long) = Unit

        override suspend fun abandonUnfinished() = Unit
    }

    /** The factory throws, so a test that starts the engine fails loudly instead of silently. */
    private fun viewModel() = MainViewModel(
        createEngine = { error("The test has no engine.") },
        repository = EmptyRepository(),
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
    fun backOnTheGamesScreenReturnsToPlay() {
        val vm = viewModel()
        vm.openGames()
        assertEquals(AppScreen.GAMES, vm.screen)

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

    @Test
    fun theGameListIsSeparateFromTheGame() {
        val vm = viewModel()

        vm.openGames()

        assertNotNull(vm.games)
        assertEquals(AppScreen.GAMES, vm.screen)
        assertEquals(0, vm.play.uiState.value.moveHistory.size)
    }
}
