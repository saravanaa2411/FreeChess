package io.github.saravanaa2411.chessteacher.feature.play

import io.github.saravanaa2411.chessteacher.core.chess.Color
import io.github.saravanaa2411.chessteacher.core.chess.GameState
import io.github.saravanaa2411.chessteacher.core.chess.Square
import io.github.saravanaa2411.chessteacher.core.data.bot.Bot
import io.github.saravanaa2411.chessteacher.core.data.bot.BotStyle
import io.github.saravanaa2411.chessteacher.core.data.game.FakeGameRepository
import io.github.saravanaa2411.chessteacher.core.data.game.GameOutcome
import io.github.saravanaa2411.chessteacher.core.data.game.GameRecord
import io.github.saravanaa2411.chessteacher.core.engine.EngineManager
import io.github.saravanaa2411.chessteacher.core.engine.FakeEngineProcess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** The bot of a game is saved with it and comes back on resume and in "My games". */
class SavedBotTest {

    private val pip = Bot("pip", "Pip", "🐣", "Learns the rules.", BotStyle.AGGRESSIVE, 400, 1)
    private val nora = Bot("nora", "Nora", "🐰", "Plays safe.", BotStyle.DEFENSIVE, 700, 2)
    private val toby = Bot("toby", "Toby", "🐢", "Waits for a slip.", BotStyle.DEFENSIVE, 1100, 5)
    private val bots = listOf(pip, nora, toby)

    private fun viewModel(
        repository: FakeGameRepository,
        createEngine: () -> EngineManager = { error("The test has no engine.") },
    ): PlayViewModel = PlayViewModel(
        createEngine = createEngine,
        repository = repository,
        settingsRepository = FakeSettings(),
        dispatcher = Dispatchers.Default,
        bots = bots,
    )

    private fun await(what: String, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 5_000
        while (System.currentTimeMillis() < deadline) {
            if (condition()) return
            Thread.sleep(10)
        }
        fail("Timed out waiting until $what")
    }

    /** Makes the fake engine answer every search with [move]. */
    private fun reply(fake: FakeEngineProcess, move: String) {
        fake.bestMoveLine = "bestmove $move"
        fake.infoLines = listOf(
            "info depth 1 seldepth 1 multipv 1 score cp 20 nodes 10 " +
                "nps 1000 hashfull 0 tbhits 0 time 1 pv $move",
        )
    }

    private fun seed(
        repository: FakeGameRepository,
        moves: List<String>,
        level: Int,
        botId: String?,
    ): Long = runBlocking {
        val game = GameState.startPosition()
        for (move in moves) game.makeMoveUci(move)
        repository.save(
            null,
            GameRecord(
                startedAt = 500L,
                pgn = game.toPgn(),
                fen = game.toFen(),
                humanColor = Color.WHITE,
                level = level,
                outcome = GameOutcome.ONGOING,
                botId = botId,
            ),
        )
    }

    @Test
    fun aGameIsSavedWithTheChosenBotId() {
        val repository = FakeGameRepository()
        val fake = FakeEngineProcess().also { reply(it, "e7e5") }
        val manager = EngineManager(createProcess = { fake }, handshakeTimeoutMillis = 2_000)
        val vm = viewModel(repository) { manager }
        vm.startSession()
        await("the engine is ready") { vm.uiState.value.engineReady }

        vm.onBotChoice(nora)
        vm.startGame()
        vm.onSquareTap(Square.of("e2")!!)
        vm.onSquareTap(Square.of("e4")!!)

        await("the game is saved with both moves") {
            runBlocking { repository.games() }.singleOrNull()?.moveCount == 2
        }
        val saved = runBlocking { repository.games() }.single()
        assertEquals("nora", saved.botId)
        assertEquals(2, saved.level)
        vm.close()
    }

    @Test
    fun theResumePromptShowsTheBotOfTheSavedGame() {
        val repository = FakeGameRepository()
        seed(repository, moves = listOf("e2e4", "e7e5"), level = 2, botId = "nora")
        val vm = viewModel(repository)

        vm.loadSavedGame()

        await("the resume prompt shows") { vm.uiState.value.resumeGame != null }
        assertEquals(nora, vm.uiState.value.resumeBot)
        vm.close()
    }

    @Test
    fun resumeRestoresTheBotAndItsLevel() {
        val repository = FakeGameRepository()
        // One human move: the engine is Black and answers after the resume.
        seed(repository, moves = listOf("e2e4"), level = 2, botId = "nora")
        val fake = FakeEngineProcess().also { reply(it, "e7e5") }
        val manager = EngineManager(createProcess = { fake }, handshakeTimeoutMillis = 2_000)
        val vm = viewModel(repository) { manager }
        vm.loadSavedGame()
        await("the resume prompt shows") { vm.uiState.value.resumeGame != null }

        vm.startSession()
        vm.resumeSavedGame()

        await("the engine answered") { vm.uiState.value.moveHistory.size == 2 }
        val state = vm.uiState.value
        assertEquals(nora, state.setup.bot)
        assertEquals(2, state.level)
        await("the resumed game is saved") {
            runBlocking { repository.games() }.singleOrNull()?.moveCount == 2
        }
        assertEquals("nora", runBlocking { repository.games() }.single().botId)
        vm.close()
    }

    @Test
    fun anOldGameWithoutABotIdResumesWithTheBotOfItsLevel() {
        val repository = FakeGameRepository()
        seed(repository, moves = listOf("e2e4"), level = 5, botId = null)
        val fake = FakeEngineProcess().also { reply(it, "e7e5") }
        val manager = EngineManager(createProcess = { fake }, handshakeTimeoutMillis = 2_000)
        val vm = viewModel(repository) { manager }
        vm.loadSavedGame()
        await("the resume prompt shows") { vm.uiState.value.resumeGame != null }
        assertNull(vm.uiState.value.resumeGame?.botId)
        assertEquals(toby, vm.uiState.value.resumeBot)

        vm.startSession()
        vm.resumeSavedGame()

        await("the engine answered") { vm.uiState.value.moveHistory.size == 2 }
        assertEquals(toby, vm.uiState.value.setup.bot)
        assertEquals(5, vm.uiState.value.level)
        await("the resumed game is saved with the bot") {
            runBlocking { repository.games() }.singleOrNull()?.botId == "toby"
        }
        vm.close()
    }

    @Test
    fun theGamesScreenCarriesTheBotAndTheBotList() {
        val repository = FakeGameRepository()
        seed(repository, moves = listOf("e2e4", "e7e5"), level = 2, botId = "nora")
        val vm = GamesViewModel(repository, Dispatchers.Default, bots)

        vm.start()

        await("the list is loaded") { vm.uiState.value.games.size == 1 }
        assertEquals(bots, vm.uiState.value.bots)
        assertEquals("nora", vm.uiState.value.games[0].botId)

        vm.open(vm.uiState.value.games[0].id)
        await("the game is open") { vm.uiState.value.review != null }
        assertEquals("nora", vm.uiState.value.review!!.botId)
        assertTrue(vm.uiState.value.bots.any { it.id == vm.uiState.value.review!!.botId })
        vm.close()
    }
}
