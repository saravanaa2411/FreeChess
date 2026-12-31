package io.github.saravanaa2411.kuttyknight.feature.play

import io.github.saravanaa2411.kuttyknight.core.chess.Color
import io.github.saravanaa2411.kuttyknight.core.chess.GameState
import io.github.saravanaa2411.kuttyknight.core.chess.MoveResult
import io.github.saravanaa2411.kuttyknight.core.chess.Square
import io.github.saravanaa2411.kuttyknight.core.data.game.FakeGameRepository
import io.github.saravanaa2411.kuttyknight.core.data.opening.Opening
import io.github.saravanaa2411.kuttyknight.core.data.opening.OpeningBook
import io.github.saravanaa2411.kuttyknight.core.engine.EngineManager
import io.github.saravanaa2411.kuttyknight.core.engine.FakeEngineProcess
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** Opening names on the play screen: several openings, leaving theory, undo. */
class OpeningNameTest {

    private fun square(name: String) = Square.of(name)!!

    private fun key(vararg ucis: String): String {
        val state = GameState.startPosition()
        for (uci in ucis) {
            assertTrue("Illegal setup move $uci", state.makeMoveUci(uci) is MoveResult.Played)
        }
        return state.positionKey()
    }

    private class FakeBook(private val entries: Map<String, Opening>) : OpeningBook {
        override suspend fun lookup(positionKey: String): Opening? = entries[positionKey]
    }

    private inner class Harness {
        val fake = FakeEngineProcess()
        private val manager = EngineManager(
            createProcess = { fake },
            handshakeTimeoutMillis = 2_000,
            searchTimeoutMillis = 5_000,
        )
        private val book = FakeBook(
            mapOf(
                key("e2e4") to Opening("B00", "King's Pawn Opening"),
                key("e2e4", "e7e5") to Opening("C20", "King's Pawn Game"),
                key("e2e4", "e7e5", "g1f3", "b8c6", "f1b5") to Opening("C60", "Ruy Lopez"),
                key(
                    "e2e4", "e7e5", "g1f3", "b8c6", "f1b5", "a7a6",
                ) to Opening("C70", "Ruy Lopez: Morphy Defense"),
            ),
        )
        val viewModel = PlayViewModel(
            createEngine = { manager },
            repository = FakeGameRepository(),
            settingsRepository = FakeSettings(),
            dispatcher = Dispatchers.Default,
            openingBook = book,
        )

        init {
            replyWith("e7e5")
        }

        fun replyWith(move: String) {
            fake.bestMoveLine = "bestmove $move"
            fake.infoLines = listOf(
                "info depth 1 seldepth 1 multipv 1 score cp 20 nodes 10 nps 1000 " +
                    "hashfull 0 tbhits 0 time 1 pv $move",
            )
        }

        fun startEngine() {
            viewModel.startSession()
            await("the engine is ready") { viewModel.uiState.value.engineReady }
        }

        fun startGame() {
            viewModel.onLevelChange(10)
            viewModel.onColorChoice(ColorChoice.WHITE)
            viewModel.startGame()
        }

        fun humanMove(from: String, to: String) {
            viewModel.onDrop(square(from), square(to))
        }

        /** Waits until the bot search is held, so the test can check the opening name first. */
        fun answerReply() {
            await("the bot search starts") { fake.isWaitingForAnswer }
            fake.answerNow()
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
    fun openingNameFollowsPlayAndStaysAfterLeavingTheory() {
        val h = Harness()
        h.startEngine()
        h.startGame()
        assertNull("A new game has no opening name yet", h.viewModel.uiState.value.opening)
        // Hold each bot reply until the test has seen the name after my move.
        h.fake.waitForStop = true

        // 1. e4: the first opening shows at once, before the engine reply.
        h.humanMove("e2", "e4")
        h.await("the first opening shows") {
            h.viewModel.uiState.value.opening?.name == "King's Pawn Opening"
        }
        h.answerReply()
        h.await("the engine replied e5") {
            val state = h.viewModel.uiState.value
            state.moveHistory.size == 2 && !state.thinking
        }
        h.await("the opening updates after e5") {
            h.viewModel.uiState.value.opening?.name == "King's Pawn Game"
        }

        // 2. Nf3 Nc6: still the latest known name.
        h.replyWith("b8c6")
        h.humanMove("g1", "f3")
        h.answerReply()
        h.await("the engine replied Nc6") {
            val state = h.viewModel.uiState.value
            state.moveHistory.size == 4 && !state.thinking
        }
        h.await("King's Pawn Game stays after Nf3 Nc6") {
            h.viewModel.uiState.value.opening?.name == "King's Pawn Game"
        }

        // 3. Bb5: Ruy Lopez, then a6: the deeper Morphy Defense name.
        h.replyWith("a7a6")
        h.humanMove("f1", "b5")
        h.await("Ruy Lopez shows") {
            h.viewModel.uiState.value.opening?.name == "Ruy Lopez"
        }
        h.answerReply()
        h.await("the engine replied a6") {
            val state = h.viewModel.uiState.value
            state.moveHistory.size == 6 && !state.thinking
        }
        h.await("Morphy Defense shows") {
            h.viewModel.uiState.value.opening?.name == "Ruy Lopez: Morphy Defense"
        }

        // 4. h3 leaves the opening data. The latest known name stays.
        h.replyWith("g8f6")
        h.humanMove("h2", "h3")
        h.answerReply()
        h.await("the engine replied Nf6") {
            val state = h.viewModel.uiState.value
            state.moveHistory.size == 8 && !state.thinking
        }
        h.await("the last known name stays") {
            h.viewModel.uiState.value.opening?.name == "Ruy Lopez: Morphy Defense"
        }
        h.viewModel.close()
    }

    @Test
    fun undoShowsTheOpeningNameOfTheEarlierPosition() {
        val h = Harness()
        h.startEngine()
        h.startGame()

        h.replyWith("e7e5")
        h.humanMove("e2", "e4")
        h.await("the engine replied e5") {
            val state = h.viewModel.uiState.value
            state.moveHistory.size == 2 && !state.thinking
        }
        h.replyWith("b8c6")
        h.humanMove("g1", "f3")
        h.await("the engine replied Nc6") {
            val state = h.viewModel.uiState.value
            state.moveHistory.size == 4 && !state.thinking
        }
        h.replyWith("a7a6")
        h.humanMove("f1", "b5")
        h.await("the engine replied a6") {
            val state = h.viewModel.uiState.value
            state.moveHistory.size == 6 && !state.thinking
        }
        h.await("Morphy Defense shows") {
            h.viewModel.uiState.value.opening?.name == "Ruy Lopez: Morphy Defense"
        }

        // Undo takes back a6 and Bb5: back to the position after Nf3 Nc6.
        h.viewModel.undo()
        h.await("undo removed two moves") {
            h.viewModel.uiState.value.moveHistory.size == 4
        }
        h.await("the earlier opening name comes back") {
            h.viewModel.uiState.value.opening?.name == "King's Pawn Game"
        }

        // Undo again takes back Nc6 and Nf3: the name after e4 e5 stays.
        h.viewModel.undo()
        h.await("undo removed two more moves") {
            h.viewModel.uiState.value.moveHistory.size == 2
        }
        h.await("the e4 e5 name stays") {
            h.viewModel.uiState.value.opening?.name == "King's Pawn Game"
        }

        // Undo to the start position: no opening name.
        h.viewModel.undo()
        h.await("undo returned to the start") {
            h.viewModel.uiState.value.moveHistory.isEmpty()
        }
        h.await("the opening name is cleared") {
            h.viewModel.uiState.value.opening == null
        }
        assertEquals(Color.WHITE, h.viewModel.uiState.value.board.sideToMove)
        h.viewModel.close()
    }
}
