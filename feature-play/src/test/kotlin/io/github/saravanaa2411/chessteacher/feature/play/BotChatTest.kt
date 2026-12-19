package io.github.saravanaa2411.chessteacher.feature.play

import io.github.saravanaa2411.chessteacher.core.chess.Color
import io.github.saravanaa2411.chessteacher.core.chess.GameResult
import io.github.saravanaa2411.chessteacher.core.chess.GameState
import io.github.saravanaa2411.chessteacher.core.chess.Square
import io.github.saravanaa2411.chessteacher.core.data.bot.Bot
import io.github.saravanaa2411.chessteacher.core.data.bot.BotStyle
import io.github.saravanaa2411.chessteacher.core.data.game.FakeGameRepository
import io.github.saravanaa2411.chessteacher.core.data.game.GameOutcome
import io.github.saravanaa2411.chessteacher.core.data.game.GameRecord
import io.github.saravanaa2411.chessteacher.core.data.messages.BotMessages
import io.github.saravanaa2411.chessteacher.core.data.messages.ReactionEvent
import io.github.saravanaa2411.chessteacher.core.data.settings.AppMode
import io.github.saravanaa2411.chessteacher.core.engine.EngineManager
import io.github.saravanaa2411.chessteacher.core.engine.EngineProcess
import io.github.saravanaa2411.chessteacher.core.engine.FakeEngineProcess
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Reaction messages in a real play view model with a fake engine. No sleeps. */
class BotChatTest {

    private fun square(name: String) = Square.of(name)!!

    private val pip = Bot("pip", "Pip", "🐣", "Just learned the rules.", BotStyle.BALANCED, 1950, 14)
    private val aggro = Bot("pip", "Pip", "🐣", "Attacks.", BotStyle.AGGRESSIVE, 1500, 10)

    /** A fake engine that wakes a waiting test when a command is written, without sleeps. */
    private class ObservedEngine : EngineProcess {
        private class Waiter(val match: (String) -> Boolean, val future: CompletableFuture<Unit>)

        val fake = FakeEngineProcess()
        private val lock = Any()
        private val waiters = mutableListOf<Waiter>()

        override val isAlive: Boolean get() = fake.isAlive

        override fun start() = fake.start()

        override fun writeLine(line: String) {
            synchronized(lock) {
                fake.writeLine(line)
                val matched = waiters.filter { it.match(line) }
                if (matched.isNotEmpty()) {
                    waiters.removeAll(matched)
                    matched.forEach { it.future.complete(Unit) }
                }
            }
        }

        override fun readLine(timeoutMillis: Long): String? = fake.readLine(timeoutMillis)

        override fun stop() = fake.stop()

        fun awaitWritten(match: (String) -> Boolean) {
            val future = CompletableFuture<Unit>()
            synchronized(lock) {
                if (fake.written.any(match)) return
                waiters += Waiter(match, future)
            }
            try {
                future.get(5, TimeUnit.SECONDS)
            } catch (error: Exception) {
                throw AssertionError("Timed out waiting for an engine command", error)
            }
        }
    }

    private class Harness(
        private val bot: Bot,
        private val messages: BotMessages = allEventMessages(),
        private val mode: AppMode = AppMode.ADULT,
        private val chatEnabled: Boolean = true,
        private val seed: Int = 7,
        private val moveSeed: Int = 5,
    ) {
        val engine = ObservedEngine()
        val fake: FakeEngineProcess get() = engine.fake
        val repository = FakeGameRepository()
        val settings = FakeSettings(initialMode = mode, initialBotChat = chatEnabled)
        private val manager = EngineManager(
            createProcess = { engine },
            handshakeTimeoutMillis = 2_000,
            searchTimeoutMillis = 5_000,
        )
        val viewModel = PlayViewModel(
            createEngine = { manager },
            repository = repository,
            settingsRepository = settings,
            dispatcher = Dispatchers.Default,
            random = Random(moveSeed),
            botMessages = messages,
            reactionRandom = Random(seed),
            bots = listOf(bot),
        )

        fun reply(moves: List<String>, scores: List<Int> = moves.indices.map { 20 }, best: String = moves.first()) {
            fake.infoLines = moves.mapIndexed { index, move ->
                val score = scores.getOrElse(index) { 20 }
                "info depth 1 seldepth 1 multipv ${index + 1} score cp $score nodes 10 " +
                    "nps 1000 hashfull 0 tbhits 0 time 1 pv $move"
            }
            fake.bestMoveLine = "bestmove $best"
        }

        fun startEngine() {
            viewModel.startSession()
            await("engine ready") { it.engineReady }
        }

        fun awaitSettings() {
            await("settings read") { it.botChatEnabled == chatEnabled && it.mode == mode }
        }

        fun playGame(color: ColorChoice = ColorChoice.WHITE) {
            viewModel.onBotChoice(bot)
            viewModel.onColorChoice(color)
            viewModel.startGame()
        }

        fun await(what: String, condition: (PlayUiState) -> Boolean) {
            try {
                runBlocking {
                    withTimeout(5_000) { viewModel.uiState.first(condition) }
                }
            } catch (error: Exception) {
                throw AssertionError("Timed out waiting until $what", error)
            }
        }

        fun tap(from: String, to: String) {
            viewModel.onSquareTap(Square.of(from)!!)
            viewModel.onSquareTap(Square.of(to)!!)
        }

        fun uciHistory(): List<String> {
            val game = GameState.startPosition()
            for (san in viewModel.uiState.value.moveHistory) game.makeMoveSan(san)
            return game.uciHistory
        }
    }

    @Test
    fun gameStartShowsThenAHumanCaptureReplacesItAndTapDismisses() {
        val harness = Harness(bot = pip, chatEnabled = true)
        harness.reply(listOf("d7d5"))
        harness.startEngine()
        harness.awaitSettings()
        harness.playGame()

        val start = harness.viewModel.uiState.value.botMessage
        assertNotNull("A new game must show the start message", start)
        assertEquals(ReactionEvent.GAME_START, start!!.event)

        harness.tap("e2", "e4")
        harness.await("the bot answered") { it.moveHistory.size == 2 && !it.thinking }
        assertEquals(ReactionEvent.GAME_START, harness.viewModel.uiState.value.botMessage?.event)

        // Black pawn d5 falls: the human capture shows after enough plies (ply 3 from ply 0).
        harness.reply(listOf("d8d5"))
        harness.tap("e4", "d5")
        harness.await("the bot recaptured") { it.moveHistory.size == 4 && !it.thinking }
        val capture = harness.viewModel.uiState.value.botMessage
        assertNotNull("A human capture must show a message", capture)
        assertEquals(ReactionEvent.HUMAN_CAPTURES, capture!!.event)
        assertNotEquals(start.id, capture.id)

        // A tap on the old message does not clear the new one.
        harness.viewModel.dismissBotMessage(start.id)
        assertNotNull(harness.viewModel.uiState.value.botMessage)
        // A tap on the current bubble clears it.
        harness.viewModel.dismissBotMessage(capture.id)
        assertNull(harness.viewModel.uiState.value.botMessage)
        harness.viewModel.close()
    }

    @Test
    fun kidsModePicksFriendlyLinesAndAdultPicksPlainLines() {
        val kidsHarness = Harness(bot = pip, mode = AppMode.KIDS)
        kidsHarness.reply(listOf("e7e5"))
        kidsHarness.startEngine()
        kidsHarness.awaitSettings()
        kidsHarness.playGame()
        val kidsText = kidsHarness.viewModel.uiState.value.botMessage?.text
        assertNotNull(kidsText)
        assertTrue("Kids must be friendly: $kidsText", kidsText!!.contains("-f"))
        kidsHarness.viewModel.close()

        val adultHarness = Harness(bot = pip, mode = AppMode.ADULT)
        adultHarness.reply(listOf("e7e5"))
        adultHarness.startEngine()
        adultHarness.awaitSettings()
        adultHarness.playGame()
        val adultText = adultHarness.viewModel.uiState.value.botMessage?.text
        assertNotNull(adultText)
        assertTrue("Adult must be plain: $adultText", adultText!!.contains("-p"))
        adultHarness.viewModel.close()
    }

    @Test
    fun botChatOffGivesNoMessagesAtAll() {
        val harness = Harness(bot = pip, chatEnabled = false)
        harness.reply(listOf("e7e5"))
        harness.startEngine()
        harness.awaitSettings()
        harness.playGame()
        assertNull("Bot chat off must stay silent", harness.viewModel.uiState.value.botMessage)
        harness.viewModel.close()
    }

    @Test
    fun aNewGameCancelsTheOldSearchAndShowsNoLateMessage() {
        val harness = Harness(bot = aggro)
        harness.reply(listOf("d7d5", "e7e5", "c7c5", "g8f6"), scores = listOf(20, 10, 0, -10))
        harness.startEngine()
        harness.awaitSettings()
        harness.playGame()
        assertNotNull(harness.viewModel.uiState.value.botMessage)

        harness.fake.waitForStop = true
        harness.tap("e2", "e4")
        harness.await("the bot thinks") { it.thinking }
        harness.awaitEngine { it.startsWith("go ") }

        harness.viewModel.newGame()
        harness.awaitEngine { it == "setoption name MultiPV value 1" }

        val state = harness.viewModel.uiState.value
        assertTrue("The old move must not land", state.moveHistory.isEmpty())
        assertNull("No late message of the old game", state.botMessage)
        harness.viewModel.close()
    }

    @Test
    fun undoCancelsTheOldSearchAndShowsNoLateMessage() {
        val harness = Harness(bot = aggro)
        harness.reply(listOf("d7d5", "e7e5", "c7c5", "g8f6"), scores = listOf(20, 10, 0, -10))
        harness.startEngine()
        harness.awaitSettings()
        harness.playGame()

        harness.fake.waitForStop = true
        harness.tap("e2", "e4")
        harness.await("the bot thinks") { it.thinking }
        harness.awaitEngine { it.startsWith("go ") }

        harness.viewModel.undo()
        harness.awaitEngine { it == "setoption name MultiPV value 1" }

        val state = harness.viewModel.uiState.value
        assertTrue("The human move was taken back", state.moveHistory.isEmpty())
        assertNull("No late message of the old game", state.botMessage)
        harness.viewModel.close()
    }

    @Test
    fun resumeShowsNothingUntilANewEventHappens() {
        val messages = onlyEventMessages(
            botId = "pip",
            events = setOf(
                ReactionEvent.GAME_START,
                ReactionEvent.HUMAN_PLAYS_BLACK,
                ReactionEvent.HUMAN_CAPTURES,
            ),
        )
        val harness = Harness(bot = pip, messages = messages)
        runBlocking {
            val game = GameState.startPosition()
            game.makeMoveUci("e2e4")
            harness.repository.save(
                null,
                GameRecord(
                    startedAt = 500L,
                    pgn = game.toPgn(),
                    fen = game.toFen(),
                    humanColor = Color.WHITE,
                    level = pip.level,
                    outcome = GameOutcome.ONGOING,
                    botId = pip.id,
                ),
            )
        }
        harness.reply(listOf("d7d5"))
        harness.viewModel.loadSavedGame()
        harness.await("the resume prompt") { it.resumeGame != null }
        harness.startEngine()
        harness.awaitSettings()
        harness.viewModel.resumeSavedGame()
        harness.await("the bot answered the resumed game") { it.moveHistory.size == 2 && !it.thinking }
        assertNull("Resume must show no old or start message", harness.viewModel.uiState.value.botMessage)

        // A new event after the resume shows a message.
        harness.reply(listOf("d8d5"))
        harness.tap("e4", "d5")
        harness.await("the bot recaptured") { it.moveHistory.size == 4 && !it.thinking }
        val message = harness.viewModel.uiState.value.botMessage
        assertNotNull("A new event after resume must show", message)
        assertEquals(ReactionEvent.HUMAN_CAPTURES, message!!.event)
        harness.viewModel.close()
    }

    @Test
    fun messagesDoNotChangeTheChosenMoveOrTheSavedGame() {
        val messages = allEventMessages()
        val withChat = Harness(bot = pip, messages = messages, chatEnabled = true, seed = 3, moveSeed = 42)
        withChat.reply(listOf("d7d5", "e7e5", "c7c5", "g8f6"), best = "d7d5")
        withChat.startEngine()
        withChat.awaitSettings()
        withChat.playGame()
        withChat.tap("e2", "e4")
        withChat.await("the bot moved with chat") { it.moveHistory.size == 2 && !it.thinking }
        runBlocking { withChat.viewModel.awaitSaves() }
        val savedWithChat = runBlocking { withChat.repository.games().single() }
        assertNotNull(withChat.viewModel.uiState.value.botMessage)
        withChat.viewModel.close()

        val withoutChat = Harness(bot = pip, messages = messages, chatEnabled = false, seed = 99, moveSeed = 42)
        withoutChat.reply(listOf("d7d5", "e7e5", "c7c5", "g8f6"), best = "d7d5")
        withoutChat.startEngine()
        withoutChat.awaitSettings()
        withoutChat.playGame()
        withoutChat.tap("e2", "e4")
        withoutChat.await("the bot moved without chat") { it.moveHistory.size == 2 && !it.thinking }
        runBlocking { withoutChat.viewModel.awaitSaves() }
        val savedWithoutChat = runBlocking { withoutChat.repository.games().single() }
        assertNull(withoutChat.viewModel.uiState.value.botMessage)

        assertEquals(withChat.uciHistory(), withoutChat.uciHistory())
        assertEquals(savedWithChat.pgn, savedWithoutChat.pgn)
        assertEquals(savedWithChat.fen, savedWithoutChat.fen)
        assertEquals(savedWithChat.moveCount, savedWithoutChat.moveCount)
        assertEquals(savedWithChat.level, savedWithoutChat.level)
        assertEquals(savedWithChat.botId, savedWithoutChat.botId)
        assertEquals(savedWithChat.outcome, savedWithoutChat.outcome)
        withChat.viewModel.close()
        withoutChat.viewModel.close()
    }

    @Test
    fun aFakeFullGameEndsWithTheGameEndMessage() {
        val harness = Harness(bot = pip, chatEnabled = true)
        harness.reply(listOf("e7e5"))
        harness.startEngine()
        harness.awaitSettings()
        harness.playGame()
        assertEquals(ReactionEvent.GAME_START, harness.viewModel.uiState.value.botMessage?.event)

        harness.tap("e2", "e4")
        harness.await("the bot replied e5") { it.moveHistory.size == 2 && !it.thinking }
        harness.reply(listOf("b8c6"))
        harness.tap("f1", "c4")
        harness.await("the bot replied Nc6") { it.moveHistory.size == 4 && !it.thinking }
        harness.reply(listOf("g8f6"))
        harness.tap("d1", "h5")
        harness.await("the bot replied Nf6") { it.moveHistory.size == 6 && !it.thinking }

        harness.tap("h5", "f7")
        harness.await("the game is over") { it.result.isOver && !it.thinking }

        val state = harness.viewModel.uiState.value
        assertEquals(GameResult.WhiteWins, state.result)
        assertEquals(7, state.moveHistory.size)
        assertEquals("Qxf7#", state.moveHistory.last())
        assertEquals(ReactionEvent.GAME_WON_BY_HUMAN, state.botMessage?.event)
        harness.viewModel.close()
    }

    private fun Harness.awaitEngine(match: (String) -> Boolean) {
        engine.awaitWritten(match)
    }
}
