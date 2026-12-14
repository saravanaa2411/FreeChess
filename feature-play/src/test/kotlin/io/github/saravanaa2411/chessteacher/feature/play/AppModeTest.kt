package io.github.saravanaa2411.chessteacher.feature.play

import io.github.saravanaa2411.chessteacher.core.data.game.FakeGameRepository
import io.github.saravanaa2411.chessteacher.core.data.settings.AppMode
import io.github.saravanaa2411.chessteacher.core.engine.EngineManager
import io.github.saravanaa2411.chessteacher.core.engine.FakeEngineProcess
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** The Kids and Adult mode: the piece size and the values the play screen reads. */
class AppModeTest {

    private fun await(what: String, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 5_000
        while (System.currentTimeMillis() < deadline) {
            if (condition()) return
            Thread.sleep(10)
        }
        fail("Timed out waiting until $what")
    }

    @Test
    fun theKidsBoardHasBiggerPieces() {
        assertTrue(
            "Kids mode needs bigger pieces",
            pieceScaleOf(AppMode.KIDS) > pieceScaleOf(AppMode.ADULT),
        )
        assertEquals(1f, pieceScaleOf(AppMode.ADULT), 0.0001f)
    }

    @Test
    fun thePlayScreenFollowsTheStoredMode() {
        val fake = FakeEngineProcess()
        val viewModel = PlayViewModel(
            createEngine = { EngineManager(createProcess = { fake }, handshakeTimeoutMillis = 2_000) },
            repository = FakeGameRepository(),
            settingsRepository = FakeSettings(initialMode = AppMode.KIDS),
            dispatcher = Dispatchers.Default,
        )

        await("the mode is read") { viewModel.uiState.value.mode == AppMode.KIDS }
        viewModel.close()
    }
}
