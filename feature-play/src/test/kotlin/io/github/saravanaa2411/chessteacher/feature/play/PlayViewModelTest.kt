package io.github.saravanaa2411.chessteacher.feature.play

import io.github.saravanaa2411.chessteacher.core.chess.Color
import io.github.saravanaa2411.chessteacher.core.chess.GameResult
import io.github.saravanaa2411.chessteacher.core.chess.Square
import io.github.saravanaa2411.chessteacher.core.engine.EngineException
import io.github.saravanaa2411.chessteacher.core.engine.EngineManager
import io.github.saravanaa2411.chessteacher.core.engine.FakeEngineProcess
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class PlayViewModelTest {

    private fun square(name: String) = Square.of(name)!!

    /** The view model, its fake engine, and a way to wait for the background work. */
    private class Harness {
        val fake = FakeEngineProcess()
        private val manager = EngineManager(
            createProcess = { fake },
            handshakeTimeoutMillis = 2_000,
            searchTimeoutMillis = 5_000,
        )
        val viewModel = PlayViewModel(
            createEngine = { manager },
            dispatcher = Dispatchers.Default,
        )

        init {
            replyWith("e7e5")
        }

        /** Makes the fake answer every search with [move] as its best move. */
        fun replyWith(move: String, alternatives: List<String> = emptyList()) {
            fake.bestMoveLine = "bestmove $move"
            fake.infoLines = (listOf(move) + alternatives).mapIndexed { index, line ->
                "info depth 1 seldepth 1 multipv ${index + 1} score cp 20 nodes 10 " +
                    "nps 1000 hashfull 0 tbhits 0 time 1 pv $line"
            }
        }

        fun startEngine() {
            viewModel.startSession()
            await("the engine is ready") { viewModel.uiState.value.engineReady }
        }

        fun play(level: Int, color: ColorChoice = ColorChoice.WHITE) {
            viewModel.onLevelChange(level)
            viewModel.onColorChoice(color)
            viewModel.startGame()
        }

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
    fun theEngineRepliesAfterTheHumanMove() {
        val harness = Harness()
        harness.startEngine()
        harness.play(level = 10)
        assertFalse(harness.viewModel.uiState.value.showSetup)

        harness.viewModel.onSquareTap(square("e2"))
        harness.viewModel.onSquareTap(square("e4"))

        harness.await("the engine answered") {
            val state = harness.viewModel.uiState.value
            state.moveHistory.size == 2 && !state.thinking
        }
        val state = harness.viewModel.uiState.value
        assertEquals(listOf("e4", "e5"), state.moveHistory)
        assertEquals(Color.WHITE, state.board.sideToMove)
        assertTrue(state.canUndo)
        harness.viewModel.close()
    }

    @Test
    fun humanAsBlackMakesTheEngineMoveFirst() {
        val harness = Harness()
        harness.replyWith("e2e4")
        harness.startEngine()

        harness.play(level = 10, color = ColorChoice.BLACK)

        harness.await("the engine moved first") {
            harness.viewModel.uiState.value.moveHistory.size == 1
        }
        val state = harness.viewModel.uiState.value
        assertEquals(listOf("e4"), state.moveHistory)
        assertEquals(Color.BLACK, state.board.orientation)
        assertEquals(Color.BLACK, state.board.sideToMove)
        assertFalse(state.canUndo)
        harness.viewModel.close()
    }

    @Test
    fun undoTakesBackTheEngineMoveAndTheHumanMove() {
        val harness = Harness()
        harness.startEngine()
        harness.play(level = 10)
        harness.viewModel.onSquareTap(square("e2"))
        harness.viewModel.onSquareTap(square("e4"))
        harness.await("the engine answered") {
            harness.viewModel.uiState.value.moveHistory.size == 2
        }

        harness.viewModel.undo()

        val state = harness.viewModel.uiState.value
        assertTrue(state.moveHistory.isEmpty())
        assertFalse(state.canUndo)
        assertEquals(32, state.board.pieces.size)
        assertEquals(Color.WHITE, state.board.sideToMove)
        assertEquals("White to move", state.statusText)
        harness.viewModel.close()
    }

    @Test
    fun undoBeforeTheEngineRepliesTakesBackOnlyTheHumanMove() {
        val harness = Harness()
        harness.fake.waitForStop = true
        harness.startEngine()
        harness.play(level = 10)
        harness.viewModel.onSquareTap(square("e2"))
        harness.viewModel.onSquareTap(square("e4"))
        assertTrue(harness.viewModel.uiState.value.thinking)

        harness.viewModel.undo()

        val state = harness.viewModel.uiState.value
        assertTrue(state.moveHistory.isEmpty())
        assertFalse(state.thinking)
        assertNull(state.board.pieces[square("e4")])
        // The cancelled search must not play its move after the undo.
        Thread.sleep(100)
        assertTrue(harness.viewModel.uiState.value.moveHistory.isEmpty())
        harness.viewModel.close()
    }

    @Test
    fun movesAreIgnoredWhileTheEngineThinks() {
        val harness = Harness()
        harness.fake.waitForStop = true
        harness.startEngine()
        harness.play(level = 10)
        harness.viewModel.onSquareTap(square("e2"))
        harness.viewModel.onSquareTap(square("e4"))
        assertTrue(harness.viewModel.uiState.value.thinking)

        harness.viewModel.onSquareTap(square("d2"))
        harness.viewModel.onDrop(square("d2"), square("d4"))
        harness.viewModel.onSquareTap(square("g1"))

        val state = harness.viewModel.uiState.value
        assertEquals(listOf("e4"), state.moveHistory)
        assertNull(state.board.selected)
        harness.viewModel.close()
    }

    @Test
    fun resignEndsTheGame() {
        val harness = Harness()
        harness.startEngine()
        harness.play(level = 10)
        harness.viewModel.onSquareTap(square("e2"))
        harness.viewModel.onSquareTap(square("e4"))
        harness.await("the engine answered") {
            harness.viewModel.uiState.value.moveHistory.size == 2
        }

        harness.viewModel.resign()

        val state = harness.viewModel.uiState.value
        assertEquals(GameResult.BlackWins, state.result)
        assertNotNull(state.resultText)
        assertTrue(state.resultText!!.contains("resigned"))
        assertFalse(state.canResign)

        harness.viewModel.onSquareTap(square("g1"))
        assertNull(harness.viewModel.uiState.value.board.selected)
        assertEquals(2, harness.viewModel.uiState.value.moveHistory.size)
        harness.viewModel.close()
    }

    @Test
    fun newGameAsksForTheColorAndTheLevelAgain() {
        val harness = Harness()
        harness.startEngine()
        harness.play(level = 10)
        harness.viewModel.onSquareTap(square("e2"))
        harness.viewModel.onSquareTap(square("e4"))
        harness.await("the engine answered") {
            harness.viewModel.uiState.value.moveHistory.size == 2
        }

        harness.viewModel.newGame()

        val state = harness.viewModel.uiState.value
        assertTrue(state.showSetup)
        assertEquals(10, state.setup.level)
        assertTrue(state.moveHistory.isEmpty())
        harness.viewModel.close()
    }

    @Test
    fun theStartDialogShowsTheLevelAndAnApproximateElo() {
        val harness = Harness()

        harness.viewModel.onLevelChange(5)
        assertEquals("Level 5 (about 1100)", harness.viewModel.uiState.value.setup.levelLabel)

        harness.viewModel.onLevelChange(99)
        assertEquals(20, harness.viewModel.uiState.value.setup.level)
        harness.viewModel.onLevelChange(0)
        assertEquals(1, harness.viewModel.uiState.value.setup.level)
        harness.viewModel.close()
    }

    @Test
    fun aWeakLevelUsesSkillLevelAndTheTopLines() {
        val harness = Harness()
        harness.replyWith("e7e5", alternatives = listOf("c7c5", "d7d5"))
        harness.startEngine()
        harness.play(level = 1)

        harness.viewModel.onSquareTap(square("e2"))
        harness.viewModel.onSquareTap(square("e4"))

        harness.await("the engine answered") {
            harness.viewModel.uiState.value.moveHistory.size == 2
        }
        val played = harness.viewModel.uiState.value.moveHistory[1]
        assertTrue("The move $played must come from the top lines", played in listOf("e5", "c5", "d5"))
        assertTrue(harness.fake.written.contains("setoption name Skill Level value 0"))
        assertTrue(harness.fake.written.contains("setoption name MultiPV value 5"))
        assertFalse(harness.fake.written.any { it.contains("UCI_LimitStrength value true") })
        harness.viewModel.close()
    }

    @Test
    fun aStrongLevelLimitsTheEloAndPlaysTheBestMove() {
        val harness = Harness()
        harness.replyWith("e7e5", alternatives = listOf("c7c5", "d7d5"))
        harness.startEngine()
        harness.play(level = 12)

        harness.viewModel.onSquareTap(square("e2"))
        harness.viewModel.onSquareTap(square("e4"))

        harness.await("the engine answered") {
            harness.viewModel.uiState.value.moveHistory.size == 2
        }
        assertEquals("e5", harness.viewModel.uiState.value.moveHistory[1])
        assertTrue(harness.fake.written.contains("setoption name UCI_LimitStrength value true"))
        assertTrue(harness.fake.written.contains("setoption name UCI_Elo value 1700"))
        harness.viewModel.close()
    }

    @Test
    fun theEngineIsStartedOnceAndStoppedOnClose() {
        val harness = Harness()
        harness.startEngine()
        harness.viewModel.startSession()

        assertEquals(1, harness.fake.commands("uci").size)

        harness.viewModel.close()
        harness.await("the engine got quit") { harness.fake.commands("quit").isNotEmpty() }
        assertFalse(harness.viewModel.uiState.value.engineReady)
    }

    @Test
    fun anEngineFailureShowsAMessageAndRetryWorks() {
        var attempts = 0
        val fake = FakeEngineProcess()
        val viewModel = PlayViewModel(
            createEngine = {
                attempts++
                if (attempts == 1) throw EngineException("No engine binary on this phone.")
                EngineManager(createProcess = { fake }, handshakeTimeoutMillis = 2_000)
            },
            dispatcher = Dispatchers.Default,
        )

        viewModel.startSession()

        val failed = viewModel.uiState.value
        assertEquals("No engine binary on this phone.", failed.engineError)
        assertFalse(failed.engineReady)
        assertTrue(failed.statusText.contains("problem"))

        viewModel.retryEngine()

        val harnessDeadline = System.currentTimeMillis() + 5_000
        while (System.currentTimeMillis() < harnessDeadline && !viewModel.uiState.value.engineReady) {
            Thread.sleep(10)
        }
        assertNull(viewModel.uiState.value.engineError)
        assertTrue(viewModel.uiState.value.engineReady)
        viewModel.close()
    }

    @Test
    fun aFailedSearchShowsTheEngineMessage() {
        val fake = FakeEngineProcess()
        val viewModel = PlayViewModel(
            createEngine = { EngineManager(createProcess = { fake }, handshakeTimeoutMillis = 2_000) },
            dispatcher = Dispatchers.Default,
        )
        viewModel.startSession()
        val deadline = System.currentTimeMillis() + 5_000
        while (System.currentTimeMillis() < deadline && !viewModel.uiState.value.engineReady) {
            Thread.sleep(10)
        }
        viewModel.onLevelChange(10)
        viewModel.startGame()

        fake.die()
        viewModel.onSquareTap(square("e2"))
        viewModel.onSquareTap(square("e4"))

        val deadline2 = System.currentTimeMillis() + 5_000
        while (System.currentTimeMillis() < deadline2 && viewModel.uiState.value.engineError == null) {
            Thread.sleep(10)
        }
        val state = viewModel.uiState.value
        assertNotNull("A dead engine must show a message", state.engineError)
        assertFalse(state.thinking)
        assertEquals(1, state.moveHistory.size)
        viewModel.close()
    }
}
