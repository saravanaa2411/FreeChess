package io.github.saravanaa2411.chessteacher

import io.github.saravanaa2411.chessteacher.core.chess.Color
import io.github.saravanaa2411.chessteacher.core.chess.Square
import io.github.saravanaa2411.chessteacher.core.data.game.GameRecord
import io.github.saravanaa2411.chessteacher.core.data.game.GameRepository
import io.github.saravanaa2411.chessteacher.core.data.game.SavedGame
import io.github.saravanaa2411.chessteacher.core.data.settings.SettingsRepository
import io.github.saravanaa2411.chessteacher.core.engine.EngineManager
import io.github.saravanaa2411.chessteacher.core.engine.FakeEngineProcess
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class MainViewModelTest {

    private fun square(name: String) = Square.of(name)!!

    /** A repository with no games. The app tests never save anything they read back. */
    private class EmptyRepository : GameRepository {
        override suspend fun save(id: Long?, record: GameRecord): Long = id ?: 1L

        override suspend fun discard(id: Long) = Unit

        override suspend fun unfinished(): SavedGame? = null

        override fun observeGames(): Flow<List<SavedGame>> = flowOf(emptyList())

        override suspend fun game(id: Long): SavedGame? = null

        override suspend fun delete(id: Long) = Unit

        override suspend fun abandonUnfinished() = Unit
    }

    /** Settings with the defaults, for the tests. */
    private class EmptySettings : SettingsRepository {
        override val hintsEnabled: Flow<Boolean> = flowOf(true)

        override val soundEnabled: Flow<Boolean> = flowOf(true)

        override val hapticsEnabled: Flow<Boolean> = flowOf(false)

        override suspend fun setHintsEnabled(enabled: Boolean) = Unit

        override suspend fun setSoundEnabled(enabled: Boolean) = Unit

        override suspend fun setHapticsEnabled(enabled: Boolean) = Unit
    }

    private class Harness {
        val fake = FakeEngineProcess()
        val viewModel = MainViewModel(
            createEngine = {
                EngineManager(createProcess = { fake }, handshakeTimeoutMillis = 2_000)
            },
            repository = EmptyRepository(),
            settings = EmptySettings(),
        )

        fun await(what: String, timeoutMillis: Long = 5_000, condition: () -> Boolean) {
            val deadline = System.currentTimeMillis() + timeoutMillis
            while (System.currentTimeMillis() < deadline) {
                if (condition()) return
                Thread.sleep(10)
            }
            fail("Timed out waiting until $what")
        }
    }

    @Test
    fun theAppStartsOnThePlayScreen() {
        assertEquals(AppScreen.PLAY, Harness().viewModel.screen)
    }

    @Test
    fun backOnThePlayScreenIsNotHandled() {
        val vm = Harness().viewModel

        assertFalse(vm.onBack())
        assertEquals(AppScreen.PLAY, vm.screen)
    }

    @Test
    fun backOnTheEngineTestScreenReturnsToPlay() {
        val harness = Harness()
        harness.viewModel.openEngineTest()
        harness.await("the test screen opens") { harness.viewModel.screen == AppScreen.ENGINE_TEST }

        assertTrue(harness.viewModel.onBack())

        harness.await("the play screen is back") { harness.viewModel.screen == AppScreen.PLAY }
    }

    @Test
    fun backOnTheGamesScreenReturnsToPlay() {
        val harness = Harness()
        harness.viewModel.openGames()
        assertEquals(AppScreen.GAMES, harness.viewModel.screen)

        assertTrue(harness.viewModel.onBack())

        harness.await("the play screen is back") { harness.viewModel.screen == AppScreen.PLAY }
    }

    @Test
    fun theBackToPlayButtonReturnsToPlay() {
        val harness = Harness()
        harness.viewModel.openEngineTest()
        harness.await("the test screen opens") { harness.viewModel.screen == AppScreen.ENGINE_TEST }

        harness.viewModel.showPlay()

        harness.await("the play screen is back") { harness.viewModel.screen == AppScreen.PLAY }
    }

    @Test
    fun theGameSurvivesAnEngineTestVisit() {
        val harness = Harness()
        val vm = harness.viewModel
        vm.play.startGame()
        vm.play.onDrop(square("e2"), square("e4"))
        vm.play.flip()

        vm.openEngineTest()
        harness.await("the test screen opens") { vm.screen == AppScreen.ENGINE_TEST }
        vm.onBack()
        harness.await("the play screen is back") { vm.screen == AppScreen.PLAY }

        val state = vm.play.uiState.value
        assertEquals(listOf("e4"), state.moveHistory)
        assertEquals(Color.BLACK, state.board.orientation)
        assertEquals(Color.WHITE, state.board.pieces[square("e4")]?.color)
    }

    @Test
    fun theGameListIsSeparateFromTheGame() {
        val vm = Harness().viewModel

        vm.openGames()

        assertNotNull(vm.games)
        assertEquals(AppScreen.GAMES, vm.screen)
        assertEquals(0, vm.play.uiState.value.moveHistory.size)
    }

    @Test
    fun theEngineTestScreenStopsThePlayEngineFirst() {
        val harness = Harness()
        val vm = harness.viewModel
        vm.play.startSession()
        harness.await("the play engine is ready") { vm.play.uiState.value.engineReady }

        vm.openEngineTest()

        harness.await("the test screen opens") { vm.screen == AppScreen.ENGINE_TEST }
        assertFalse("The play engine must be stopped", vm.play.uiState.value.engineReady)
        assertTrue("The play engine must get quit", harness.fake.commands("quit").isNotEmpty())
        assertNotNull("The test screen gets its own engine", vm.engineTestManager)
        vm.play.close()
    }
}
