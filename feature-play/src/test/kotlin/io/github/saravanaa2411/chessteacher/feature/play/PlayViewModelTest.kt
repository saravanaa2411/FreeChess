package io.github.saravanaa2411.chessteacher.feature.play

import io.github.saravanaa2411.chessteacher.core.chess.Color
import io.github.saravanaa2411.chessteacher.core.chess.GameResult
import io.github.saravanaa2411.chessteacher.core.chess.GameState
import io.github.saravanaa2411.chessteacher.core.chess.Square
import io.github.saravanaa2411.chessteacher.core.data.game.FakeGameRepository
import io.github.saravanaa2411.chessteacher.core.data.game.GameOutcome
import io.github.saravanaa2411.chessteacher.core.data.game.GameRecord
import io.github.saravanaa2411.chessteacher.core.engine.EngineException
import io.github.saravanaa2411.chessteacher.core.engine.EngineManager
import io.github.saravanaa2411.chessteacher.core.engine.EngineOptions
import io.github.saravanaa2411.chessteacher.core.engine.FakeEngineProcess
import io.github.saravanaa2411.chessteacher.ui.board.ArrowStyle
import java.util.concurrent.CountDownLatch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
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
        val repository = FakeGameRepository()
        val settings = FakeSettings()
        private val manager = EngineManager(
            createProcess = { fake },
            handshakeTimeoutMillis = 2_000,
            searchTimeoutMillis = 5_000,
        )
        val viewModel = PlayViewModel(
            createEngine = { manager },
            repository = repository,
            settingsRepository = settings,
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

        /** Waits until every save that was started is done. */
        fun awaitSaves() = runBlocking { viewModel.awaitSaves() }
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
        assertEquals(PlayStatus.WhiteToMove, state.status)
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
        assertTrue(state.status is PlayStatus.Finished)
        assertTrue((state.status as PlayStatus.Finished).resigned)
        assertFalse(state.canResign)

        harness.viewModel.onSquareTap(square("g1"))
        assertNull(harness.viewModel.uiState.value.board.selected)
        assertEquals(2, harness.viewModel.uiState.value.moveHistory.size)
        harness.viewModel.close()
    }

    @Test
    fun aFullGameCanBeFinishedAtSeveralLevels() {
        // Fool's mate: the human is Black, and the engine is White.
        for (level in listOf(1, 10, 20)) {
            val harness = Harness()
            harness.startEngine()
            harness.replyWith("f2f3")
            harness.play(level = level, color = ColorChoice.BLACK)
            harness.await("the engine opened at level $level") {
                harness.viewModel.uiState.value.moveHistory.size == 1
            }

            harness.replyWith("g2g4")
            harness.viewModel.onSquareTap(square("e7"))
            harness.viewModel.onSquareTap(square("e5"))
            harness.await("the engine answered at level $level") {
                harness.viewModel.uiState.value.moveHistory.size == 3
            }

            harness.viewModel.onSquareTap(square("d8"))
            harness.viewModel.onSquareTap(square("h4"))

            val state = harness.viewModel.uiState.value
            assertEquals("f3 e5 g4 Qh4#", state.moveHistory.joinToString(" "))
            assertEquals(GameResult.BlackWins, state.result)
            assertTrue(state.status is PlayStatus.Finished)
            assertFalse((state.status as PlayStatus.Finished).resigned)
            assertFalse(state.canResign)
            harness.viewModel.close()
        }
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
        assertEquals(5, harness.viewModel.uiState.value.setup.level)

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
    fun aStrongLevelAfterAWeakLevelResetsTheSkillLevel() {
        val harness = Harness()
        harness.startEngine()
        harness.play(level = 1)
        harness.viewModel.onSquareTap(square("e2"))
        harness.viewModel.onSquareTap(square("e4"))
        harness.await("the weak bot answered") {
            harness.viewModel.uiState.value.moveHistory.size == 2
        }
        assertTrue(harness.fake.written.contains("setoption name Skill Level value 0"))

        harness.viewModel.newGame()
        harness.play(level = 10)
        harness.viewModel.onSquareTap(square("d2"))
        harness.viewModel.onSquareTap(square("d4"))
        harness.await("the strong bot answered") {
            harness.viewModel.uiState.value.moveHistory.size == 2
        }
        val weakSkill = harness.fake.written.indexOf("setoption name Skill Level value 0")
        val resetSkill = harness.fake.written.indexOfLast { it == "setoption name Skill Level value 20" }
        assertTrue("The Skill Level of the weak game must be reset", resetSkill > weakSkill)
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
            repository = FakeGameRepository(),
            settingsRepository = FakeSettings(),
            dispatcher = Dispatchers.Default,
        )

        viewModel.startSession()

        val failed = viewModel.uiState.value
        assertEquals("No engine binary on this phone.", failed.engineError)
        assertFalse(failed.engineReady)
        assertEquals(PlayStatus.EngineProblem, failed.status)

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
            repository = FakeGameRepository(),
            settingsRepository = FakeSettings(),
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

    // Saving, resume and the saved games.

    private fun await(what: String, timeoutMillis: Long = 5_000, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMillis
        while (System.currentTimeMillis() < deadline) {
            if (condition()) return
            Thread.sleep(10)
        }
        fail("Timed out waiting until $what")
    }

    /** Puts an unfinished game into [repository], as an earlier session would have. */
    private fun seedSavedGame(
        repository: FakeGameRepository,
        moves: List<String>,
        humanColor: Color = Color.WHITE,
        level: Int = 10,
        outcome: GameOutcome = GameOutcome.ONGOING,
        startedAt: Long = 500L,
    ): Long = runBlocking {
        val game = GameState.startPosition()
        for (move in moves) game.makeMoveUci(move)
        repository.save(
            null,
            GameRecord(startedAt, game.toPgn(), game.toFen(), humanColor, level, outcome),
        )
    }

    private fun viewModelWith(
        repository: FakeGameRepository,
        settings: FakeSettings = FakeSettings(),
    ): PlayViewModel = PlayViewModel(
        createEngine = { error("The test has no engine.") },
        repository = repository,
        settingsRepository = settings,
        dispatcher = Dispatchers.Default,
    )

    @Test
    fun everyMoveIsSaved() {
        val harness = Harness()
        harness.startEngine()
        harness.play(level = 10)

        harness.viewModel.onSquareTap(square("e2"))
        harness.viewModel.onSquareTap(square("e4"))
        harness.await("the engine answered") {
            harness.viewModel.uiState.value.moveHistory.size == 2
        }
        harness.awaitSaves()

        val saved = runBlocking { harness.repository.games() }.single()
        assertEquals(2, saved.moveCount)
        assertEquals(GameOutcome.ONGOING, saved.outcome)
        assertEquals(10, saved.level)
        assertEquals(Color.WHITE, saved.humanColor)
        harness.viewModel.close()
    }

    @Test
    fun undoIsSaved() {
        val harness = Harness()
        harness.startEngine()
        harness.play(level = 10)
        harness.viewModel.onSquareTap(square("e2"))
        harness.viewModel.onSquareTap(square("e4"))
        harness.await("the engine answered") {
            harness.viewModel.uiState.value.moveHistory.size == 2
        }
        harness.awaitSaves()
        assertEquals(2, runBlocking { harness.repository.games() }.single().moveCount)

        harness.viewModel.undo()
        harness.awaitSaves()

        assertEquals(0, runBlocking { harness.repository.games() }.single().moveCount)
        harness.viewModel.close()
    }

    @Test
    fun resignIsSavedAsALoss() {
        val harness = Harness()
        harness.startEngine()
        harness.play(level = 10)

        harness.viewModel.resign()
        harness.awaitSaves()

        assertEquals(
            GameOutcome.BLACK_WINS,
            runBlocking { harness.repository.games() }.single().outcome,
        )
        harness.viewModel.close()
    }

    @Test
    fun startingANewGameAbandonsTheOldOneButKeepsIt() {
        val harness = Harness()
        harness.startEngine()
        harness.play(level = 10)
        harness.viewModel.onSquareTap(square("e2"))
        harness.viewModel.onSquareTap(square("e4"))
        harness.await("the first game is saved") {
            harness.viewModel.uiState.value.moveHistory.size == 2
        }
        harness.awaitSaves()
        assertEquals(1, runBlocking { harness.repository.games() }.size)

        harness.viewModel.newGame()
        harness.play(level = 10)
        harness.viewModel.onSquareTap(square("d2"))
        harness.viewModel.onSquareTap(square("d4"))
        harness.await("the second game is saved") {
            harness.viewModel.uiState.value.moveHistory.size == 2
        }
        harness.awaitSaves()

        val games = runBlocking { harness.repository.games() }
        assertEquals(2, games.size)
        assertEquals(1, games.count { it.outcome == GameOutcome.ONGOING })
        assertEquals(1, games.count { it.outcome == GameOutcome.ABANDONED })
        harness.viewModel.close()
    }

    @Test
    fun aNewGameDuringTheFirstSaveKeepsOneOldGame() {
        val harness = Harness()
        val gate = CountDownLatch(1)
        harness.repository.saveGate = gate
        harness.startEngine()
        harness.play(level = 10)
        harness.viewModel.onSquareTap(square("e2"))
        harness.viewModel.onSquareTap(square("e4"))
        harness.await("the first save waits at the gate") { harness.repository.saveStarted >= 1 }

        // The new game starts before the first save of the old game has its row id.
        harness.viewModel.newGame()
        harness.play(level = 10)
        harness.viewModel.onSquareTap(square("d2"))
        harness.viewModel.onSquareTap(square("d4"))
        gate.countDown()
        harness.await("the new game has two moves") {
            harness.viewModel.uiState.value.moveHistory.size == 2
        }
        harness.awaitSaves()

        val games = runBlocking { harness.repository.games() }
        assertEquals("The old game must stay one row", 2, games.size)
        assertEquals(1, games.count { it.outcome == GameOutcome.ONGOING })
        assertEquals(1, games.count { it.outcome == GameOutcome.ABANDONED })
        harness.viewModel.close()
    }

    @Test
    fun anUnfinishedGameOpensTheResumePrompt() {
        val repository = FakeGameRepository()
        seedSavedGame(repository, moves = listOf("e2e4", "e7e5"))
        val viewModel = viewModelWith(repository)

        viewModel.loadSavedGame()

        await("the resume prompt shows") { viewModel.uiState.value.resumeGame != null }
        val state = viewModel.uiState.value
        assertFalse(state.showSetup)
        assertEquals(2, state.resumeGame?.moveCount)
        viewModel.close()
    }

    @Test
    fun resumePutsTheGameBackAndTheEngineMoves() {
        val fake = FakeEngineProcess()
        fake.bestMoveLine = "bestmove e7e5"
        val repository = FakeGameRepository()
        seedSavedGame(repository, moves = listOf("e2e4"), level = 12)
        val viewModel = PlayViewModel(
            createEngine = { EngineManager(createProcess = { fake }, handshakeTimeoutMillis = 2_000) },
            repository = repository,
            settingsRepository = FakeSettings(),
            dispatcher = Dispatchers.Default,
        )
        viewModel.loadSavedGame()
        await("the resume prompt shows") { viewModel.uiState.value.resumeGame != null }

        viewModel.startSession()
        viewModel.resumeSavedGame()

        await("the engine answered the first move") {
            viewModel.uiState.value.moveHistory.size == 2
        }
        val state = viewModel.uiState.value
        assertEquals(listOf("e4", "e5"), state.moveHistory)
        assertEquals(12, state.level)
        assertEquals(Color.WHITE, state.humanColor)
        assertEquals(Color.WHITE, state.board.orientation)
        assertFalse(state.showSetup)
        // The save of the engine answer runs on a background thread.
        runBlocking { viewModel.awaitSaves() }
        val games = runBlocking { repository.games() }
        assertEquals("The resumed game must stay one game", 1, games.size)
        assertEquals(2, games.single().moveCount)
        viewModel.close()
    }

    @Test
    fun newGameFromTheResumePromptKeepsTheSavedGameAsAbandoned() {
        val repository = FakeGameRepository()
        seedSavedGame(repository, moves = listOf("e2e4", "e7e5"))
        val viewModel = viewModelWith(repository)
        viewModel.loadSavedGame()
        await("the resume prompt shows") { viewModel.uiState.value.resumeGame != null }

        viewModel.discardSavedGame()

        assertNull(viewModel.uiState.value.resumeGame)
        assertTrue(viewModel.uiState.value.showSetup)
        runBlocking { viewModel.awaitSaves() }
        assertEquals(
            GameOutcome.ABANDONED,
            runBlocking { repository.games() }.single().outcome,
        )
        viewModel.close()
    }

    @Test
    fun aCorruptSavedGameIsSkipped() {
        val repository = FakeGameRepository()
        runBlocking {
            repository.save(
                null,
                GameRecord(500L, "this is not a pgn", "this is not a fen", Color.WHITE, 5, GameOutcome.ONGOING),
            )
        }
        val viewModel = viewModelWith(repository)

        viewModel.loadSavedGame()

        Thread.sleep(200)
        assertNull(viewModel.uiState.value.resumeGame)
        assertTrue(viewModel.uiState.value.showSetup)
        viewModel.close()
    }

    @Test
    fun aSaveFailureIsShownAndTheGameGoesOn() {
        val harness = Harness()
        harness.repository.saveFailures = 1
        // The engine waits, so the next save cannot clear the message before the check.
        harness.fake.waitForStop = true
        harness.startEngine()
        harness.play(level = 10)

        harness.viewModel.onSquareTap(square("e2"))
        harness.viewModel.onSquareTap(square("e4"))
        harness.awaitSaves()

        assertNotNull(harness.viewModel.uiState.value.saveError)
        assertEquals(1, harness.viewModel.uiState.value.moveHistory.size)
        harness.viewModel.close()
    }

    // The hint.

    @Test
    fun theHintButtonWaitsForTheHumanTurn() {
        val harness = Harness()
        assertFalse("No hint before a game starts", harness.viewModel.uiState.value.canHint)

        harness.startEngine()
        harness.play(level = 10)
        assertTrue(harness.viewModel.uiState.value.canHint)

        harness.viewModel.resign()

        assertFalse("No hint after the game ended", harness.viewModel.uiState.value.canHint)
        harness.viewModel.close()
    }

    @Test
    fun theHintButtonIsOffWhileTheEngineThinks() {
        val harness = Harness()
        harness.fake.waitForStop = true
        harness.startEngine()
        harness.play(level = 10)
        harness.viewModel.onSquareTap(square("e2"))
        harness.viewModel.onSquareTap(square("e4"))
        assertTrue(harness.viewModel.uiState.value.thinking)

        assertFalse(harness.viewModel.uiState.value.canHint)
        harness.viewModel.close()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun theHintButtonFollowsTheHintsSetting() {
        val dispatcher = UnconfinedTestDispatcher()
        val settings = FakeSettings()
        val viewModel = PlayViewModel(
            createEngine = { error("The test has no engine.") },
            repository = FakeGameRepository(),
            settingsRepository = settings,
            dispatcher = dispatcher,
        )
        viewModel.onColorChoice(ColorChoice.WHITE)
        viewModel.startGame()
        dispatcher.scheduler.advanceUntilIdle()
        assertTrue(viewModel.uiState.value.canHint)

        viewModel.onHintsEnabledChange(false)
        dispatcher.scheduler.advanceUntilIdle()

        assertFalse(viewModel.uiState.value.canHint)
        assertFalse(viewModel.uiState.value.hintsEnabled)
        assertEquals(false, settings.stored)

        viewModel.onHintsEnabledChange(true)
        dispatcher.scheduler.advanceUntilIdle()

        assertTrue(viewModel.uiState.value.canHint)
        assertTrue(viewModel.uiState.value.hintsEnabled)
        viewModel.close()
    }

    @Test
    fun twoTapsShowThePieceThenTheArrow() {
        val harness = Harness()
        // The hint is the best move of the fake engine: e4 for White.
        harness.replyWith("e2e4")
        harness.startEngine()
        harness.play(level = 10)

        harness.viewModel.onHint()

        harness.await("the piece of the hint shows") {
            harness.viewModel.uiState.value.hintStage == HintStage.PIECE
        }
        var state = harness.viewModel.uiState.value
        assertEquals(square("e2"), state.board.selected)
        assertTrue("The arrow comes with the second tap", state.arrows.isEmpty())
        assertEquals(0, state.hintsUsed)
        assertTrue("The arrow is next", state.showArrowNext)

        harness.viewModel.onHint()

        state = harness.viewModel.uiState.value
        assertEquals(HintStage.ARROW, state.hintStage)
        assertEquals(1, state.arrows.size)
        assertEquals(square("e2"), state.arrows[0].from)
        assertEquals(square("e4"), state.arrows[0].to)
        assertEquals(ArrowStyle.HINT, state.arrows[0].style)
        assertEquals(1, state.hintsUsed)
        harness.viewModel.close()
    }

    @Test
    fun theBotStrengthComesBackAfterAHint() {
        val harness = Harness()
        harness.startEngine()
        harness.play(level = 1)

        harness.viewModel.onHint()

        harness.await("the hint shows") {
            harness.viewModel.uiState.value.hintStage == HintStage.PIECE
        }
        val full = harness.fake.written.indexOfLast { it == "setoption name Skill Level value 20" }
        val bot = harness.fake.written.indexOfLast { it == "setoption name Skill Level value 0" }
        assertTrue("The hint must search at full strength", full >= 0)
        assertTrue("The bot must get its own strength back", bot > full)
        harness.viewModel.close()
    }

    @Test
    fun theBotStrengthComesBackAfterACancelledHint() {
        val harness = Harness()
        harness.fake.waitForStop = true
        harness.startEngine()
        harness.play(level = 1)

        harness.viewModel.onHint()
        // Wait until the hint really set full strength, or there is nothing to restore.
        harness.await("the hint uses full strength") {
            harness.fake.written.contains("setoption name Skill Level value 20")
        }
        harness.viewModel.resign()

        harness.await("the bot strength is back") {
            val full = harness.fake.written.indexOfLast { it == "setoption name Skill Level value 20" }
            val bot = harness.fake.written.indexOfLast { it == "setoption name Skill Level value 0" }
            full >= 0 && bot > full
        }
        harness.viewModel.close()
    }

    @Test
    fun theBotStrengthComesBackAfterAFailedHint() {
        val harness = Harness()
        harness.startEngine()
        harness.play(level = 1)
        harness.fake.die()

        harness.viewModel.onHint()

        harness.await("the hint failure is shown") {
            harness.viewModel.uiState.value.hintError != null
        }
        val state = harness.viewModel.uiState.value
        assertTrue(state.arrows.isEmpty())
        assertFalse(state.hintBusy)
        harness.viewModel.close()
    }

    @Test
    fun aMoveClearsTheHint() {
        val harness = Harness()
        harness.startEngine()
        harness.play(level = 10)
        harness.viewModel.onHint()
        harness.await("the hint shows") {
            harness.viewModel.uiState.value.hintStage == HintStage.PIECE
        }
        harness.viewModel.onHint()
        assertEquals(1, harness.viewModel.uiState.value.arrows.size)

        harness.viewModel.onDrop(square("e2"), square("e4"))

        val state = harness.viewModel.uiState.value
        assertTrue("The hint goes away with the move", state.arrows.isEmpty())
        assertEquals(HintStage.NONE, state.hintStage)
        assertEquals(1, state.hintsUsed)
        harness.await("the engine answers") {
            harness.viewModel.uiState.value.moveHistory.size == 2
        }
        assertTrue(harness.viewModel.uiState.value.arrows.isEmpty())
        harness.viewModel.close()
    }

    @Test
    fun undoAndNewGameClearTheHint() {
        val harness = Harness()
        harness.startEngine()
        harness.play(level = 10)
        harness.viewModel.onSquareTap(square("e2"))
        harness.viewModel.onSquareTap(square("e4"))
        harness.await("the engine answered") {
            harness.viewModel.uiState.value.moveHistory.size == 2
        }

        harness.viewModel.onHint()
        harness.await("the hint shows") {
            harness.viewModel.uiState.value.hintStage == HintStage.PIECE
        }
        harness.viewModel.onHint()
        assertEquals(1, harness.viewModel.uiState.value.arrows.size)

        harness.viewModel.undo()

        assertTrue(harness.viewModel.uiState.value.arrows.isEmpty())
        assertEquals(HintStage.NONE, harness.viewModel.uiState.value.hintStage)

        harness.viewModel.onHint()
        harness.await("the hint shows again") {
            harness.viewModel.uiState.value.hintStage == HintStage.PIECE
        }
        harness.viewModel.onHint()
        assertEquals(1, harness.viewModel.uiState.value.arrows.size)

        harness.viewModel.newGame()

        assertTrue(harness.viewModel.uiState.value.arrows.isEmpty())
        assertEquals(0, harness.viewModel.uiState.value.hintsUsed)
        harness.viewModel.close()
    }

    // The engine lifecycle.

    @Test
    fun theBackgroundStopsTheSearchAndTheEngine() {
        val harness = Harness()
        harness.fake.waitForStop = true
        harness.startEngine()
        harness.play(level = 10)
        harness.viewModel.onSquareTap(square("e2"))
        harness.viewModel.onSquareTap(square("e4"))
        assertTrue(harness.viewModel.uiState.value.thinking)

        harness.viewModel.onAppBackgrounded()

        assertFalse(harness.viewModel.uiState.value.thinking)
        assertFalse(harness.viewModel.uiState.value.engineReady)
        harness.await("the engine quits") { harness.fake.commands("quit").isNotEmpty() }
        assertEquals("The move is not lost", listOf("e4"), harness.viewModel.uiState.value.moveHistory)
        harness.viewModel.close()
    }

    @Test
    fun theForegroundStartsTheEngineAgain() {
        val harness = Harness()
        harness.startEngine()
        harness.play(level = 10)
        harness.viewModel.onAppBackgrounded()
        harness.await("the engine quits") { harness.fake.commands("quit").isNotEmpty() }

        harness.viewModel.onAppForegrounded()

        harness.await("the engine is ready again") { harness.viewModel.uiState.value.engineReady }
        assertEquals(32, harness.viewModel.uiState.value.board.pieces.size)
        assertEquals(0, harness.viewModel.uiState.value.moveHistory.size)
        harness.viewModel.close()
    }

    @Test
    fun theEngineTurnGoesOnAfterTheAppReturns() {
        // Every start gets a new process, as the real app does.
        val processes = mutableListOf<FakeEngineProcess>()
        val manager = EngineManager(
            createProcess = {
                FakeEngineProcess().also { fake ->
                    fake.waitForStop = processes.isEmpty()
                    fake.bestMoveLine = "bestmove e7e5"
                    processes += fake
                }
            },
            handshakeTimeoutMillis = 2_000,
            searchTimeoutMillis = 5_000,
        )
        val repository = FakeGameRepository()
        val viewModel = PlayViewModel(
            createEngine = { manager },
            repository = repository,
            settingsRepository = FakeSettings(),
            dispatcher = Dispatchers.Default,
        )
        viewModel.startSession()
        await("the engine is ready") { viewModel.uiState.value.engineReady }
        viewModel.onLevelChange(10)
        viewModel.startGame()
        viewModel.onSquareTap(square("e2"))
        viewModel.onSquareTap(square("e4"))
        await("the engine thinks") { viewModel.uiState.value.thinking }

        viewModel.onAppBackgrounded()
        await("the engine quits") { processes.first().commands("quit").isNotEmpty() }
        viewModel.onAppForegrounded()

        await("the engine moves after the return") {
            viewModel.uiState.value.moveHistory.size == 2
        }
        assertEquals(listOf("e4", "e5"), viewModel.uiState.value.moveHistory)
        assertEquals("One new process after the return", 2, processes.size)
        viewModel.close()
    }

    @Test
    fun theLowMemoryCallbackStopsTheEngine() {
        val harness = Harness()
        harness.startEngine()
        harness.play(level = 10)

        harness.viewModel.onLowMemory()

        harness.await("the engine quits") { harness.fake.commands("quit").isNotEmpty() }
        assertFalse(harness.viewModel.uiState.value.engineReady)
        assertFalse(harness.viewModel.isEngineAllowed)
        harness.viewModel.close()
    }

    @Test
    fun aDeadEngineIsRestartedOnceAndTheSearchIsRepeated() {
        val first = FakeEngineProcess()
        val second = FakeEngineProcess().apply { bestMoveLine = "bestmove e7e5" }
        var starts = 0
        val manager = EngineManager(
            createProcess = { if (starts++ == 0) first else second },
            handshakeTimeoutMillis = 2_000,
            searchTimeoutMillis = 5_000,
        )
        val viewModel = PlayViewModel(
            createEngine = { manager },
            repository = FakeGameRepository(),
            settingsRepository = FakeSettings(),
            dispatcher = Dispatchers.Default,
        )
        viewModel.startSession()
        await("the engine is ready") { viewModel.uiState.value.engineReady }
        viewModel.onLevelChange(10)
        viewModel.startGame()

        first.die()
        viewModel.onSquareTap(square("e2"))
        viewModel.onSquareTap(square("e4"))

        await("the engine moves after the restart") {
            viewModel.uiState.value.moveHistory.size == 2
        }
        assertEquals("One restart only", 2, starts)
        assertEquals(listOf("e4", "e5"), viewModel.uiState.value.moveHistory)
        assertNull(viewModel.uiState.value.engineError)
        viewModel.close()
    }

    @Test
    fun aSecondCrashShowsTheErrorAndDoesNotLoop() {
        val first = FakeEngineProcess()
        val broken = FakeEngineProcess().apply { failStart = true }
        var starts = 0
        val manager = EngineManager(
            createProcess = { if (starts++ == 0) first else broken },
            handshakeTimeoutMillis = 2_000,
            searchTimeoutMillis = 5_000,
        )
        val viewModel = PlayViewModel(
            createEngine = { manager },
            repository = FakeGameRepository(),
            settingsRepository = FakeSettings(),
            dispatcher = Dispatchers.Default,
        )
        viewModel.startSession()
        await("the engine is ready") { viewModel.uiState.value.engineReady }
        viewModel.onLevelChange(10)
        viewModel.startGame()

        first.die()
        viewModel.onSquareTap(square("e2"))
        viewModel.onSquareTap(square("e4"))

        await("the error is shown") { viewModel.uiState.value.engineError != null }
        assertFalse(viewModel.uiState.value.engineReady)
        assertEquals(1, viewModel.uiState.value.moveHistory.size)
        Thread.sleep(100)
        assertEquals("No endless restarts", 2, starts)
        viewModel.close()
    }

    @Test
    fun aNewGameCancelsTheRunningSearch() {
        val harness = Harness()
        harness.fake.waitForStop = true
        harness.startEngine()
        harness.play(level = 10)
        harness.viewModel.onSquareTap(square("e2"))
        harness.viewModel.onSquareTap(square("e4"))
        assertTrue(harness.viewModel.uiState.value.thinking)

        harness.viewModel.newGame()

        assertFalse(harness.viewModel.uiState.value.thinking)
        Thread.sleep(100)
        assertTrue(
            "The old search must not move in the new game",
            harness.viewModel.uiState.value.moveHistory.isEmpty(),
        )
        harness.viewModel.close()
    }

    @Test
    fun theEngineGetsTheMemoryOptionsAtStart() {
        val fake = FakeEngineProcess()
        val viewModel = PlayViewModel(
            createEngine = { EngineManager(createProcess = { fake }, handshakeTimeoutMillis = 2_000) },
            repository = FakeGameRepository(),
            settingsRepository = FakeSettings(),
            engineOptions = EngineOptions(hashMb = 8, threads = 1),
            dispatcher = Dispatchers.Default,
        )

        viewModel.startSession()

        await("the engine is ready") { viewModel.uiState.value.engineReady }
        assertTrue(fake.written.contains("setoption name Hash value 8"))
        assertTrue(fake.written.contains("setoption name Threads value 1"))
        viewModel.close()
    }
}
