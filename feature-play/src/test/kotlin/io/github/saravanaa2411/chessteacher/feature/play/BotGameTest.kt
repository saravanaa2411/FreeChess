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
import io.github.saravanaa2411.chessteacher.core.engine.EngineProcess
import io.github.saravanaa2411.chessteacher.core.engine.FakeEngineProcess
import io.github.saravanaa2411.chessteacher.core.engine.LevelMapping
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import kotlin.random.Random
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A bot game with a fake engine: book moves, style moves and the engine fallback. */
class BotGameTest {

    private fun square(name: String) = Square.of(name)!!

    /** A fake engine that also lets a test wait for a written command without sleeping. */
    private class ObservedEngine : EngineProcess {
        private class Waiter(val match: (String) -> Boolean, val future: CompletableFuture<Unit>)

        val fake = FakeEngineProcess()
        private val lock = Any()
        private val waiters = mutableListOf<Waiter>()

        val written: List<String> get() = fake.written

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

        /** Waits until a command that matches [match] was written. */
        fun awaitWritten(match: (String) -> Boolean): String {
            val future = CompletableFuture<Unit>()
            synchronized(lock) {
                val existing = fake.written.firstOrNull(match)
                if (existing != null) return existing
                waiters += Waiter(match, future)
            }
            try {
                future.get(5, TimeUnit.SECONDS)
            } catch (error: Exception) {
                throw AssertionError("Timed out waiting for an engine command", error)
            }
            return synchronized(lock) { fake.written.last(match) }
        }
    }

    private class Harness(
        private val bots: List<Bot>,
        seed: Int = 1,
        searchTimeoutMillis: Long = 5_000,
        debug: Boolean = true,
    ) {
        val engine = ObservedEngine()
        val repository = FakeGameRepository()
        val settings = FakeSettings()
        val logs = CopyOnWriteArrayList<String>()
        private val manager = EngineManager(
            createProcess = { engine },
            handshakeTimeoutMillis = 2_000,
            searchTimeoutMillis = searchTimeoutMillis,
        )
        val viewModel = PlayViewModel(
            createEngine = { manager },
            repository = repository,
            settingsRepository = settings,
            dispatcher = kotlinx.coroutines.Dispatchers.Default,
            random = Random(seed),
            debugLog = if (debug) { { logs += it } } else null,
            bots = bots,
        )

        fun reply(moves: List<String>, scores: List<Int> = moves.indices.map { 20 }, best: String = moves.first()) {
            engine.fake.infoLines = moves.mapIndexed { index, move ->
                val score = scores.getOrElse(index) { 20 }
                "info depth 1 seldepth 1 multipv ${index + 1} score cp $score nodes 10 " +
                    "nps 1000 hashfull 0 tbhits 0 time 1 pv $move"
            }
            engine.fake.bestMoveLine = "bestmove $best"
        }

        fun startEngine() {
            viewModel.startSession()
            await("the engine is ready") { it.engineReady }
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

        fun seedGame(moves: List<String>, level: Int, botId: String?): Long = runBlocking {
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
    }

    private val bookBot = Bot(
        "booky",
        "Booky",
        "📘",
        "Likes one opening line.",
        BotStyle.DEFENSIVE,
        1100,
        5,
        listOf(listOf("e2e4", "e7e5", "g1f3", "b8c6")),
    )

    @Test
    fun humanAsBlackGetsTheBookFirstMove() {
        val harness = Harness(bots = listOf(bookBot))
        harness.reply(listOf("d2d4"))
        harness.startEngine()

        harness.viewModel.onBotChoice(bookBot)
        harness.viewModel.onColorChoice(ColorChoice.BLACK)
        harness.viewModel.startGame()

        harness.await("the bot opened from the book") {
            it.moveHistory.size == 1 && !it.thinking
        }
        assertEquals(listOf("e2e4"), uciHistoryOf(harness))
        assertTrue(harness.logs.any { it == "Bot Booky: e2e4 from Book" })
        assertFalse("A book move needs no engine search", harness.engine.written.any { it.startsWith("go") })
        harness.viewModel.close()
    }

    @Test
    fun resumeMidOpeningRebuildsTheBookFromTheMoves() {
        val harness = Harness(bots = listOf(bookBot))
        harness.reply(listOf("d7d5"))
        harness.seedGame(listOf("e2e4", "e7e5", "g1f3"), level = 5, botId = "booky")
        harness.viewModel.loadSavedGame()
        harness.await("the resume prompt shows") { it.resumeGame != null }

        harness.startEngine()
        harness.viewModel.resumeSavedGame()

        harness.await("the bot answered from the book after resume") {
            it.moveHistory.size == 4 && !it.thinking
        }
        assertEquals(listOf("e2e4", "e7e5", "g1f3", "b8c6"), uciHistoryOf(harness))
        assertTrue(harness.logs.any { it == "Bot Booky: b8c6 from Book" })
        harness.viewModel.close()
    }

    @Test
    fun undoBackIntoTheOpeningUsesTheBookAgain() {
        // Seed 6 keeps all three book rolls inside the default book chance after undo.
        val harness = Harness(bots = listOf(bookBot), seed = 6)
        // The bot's style move after the human leaves the line.
        harness.reply(listOf("d7d5"))
        harness.startEngine()
        harness.viewModel.onBotChoice(bookBot)
        harness.viewModel.onColorChoice(ColorChoice.WHITE)
        harness.viewModel.startGame()

        harness.viewModel.onSquareTap(square("e2"))
        harness.viewModel.onSquareTap(square("e4"))
        harness.await("the bot follows the book") {
            it.moveHistory.size == 2 && !it.thinking
        }
        assertEquals(listOf("e2e4", "e7e5"), uciHistoryOf(harness))
        assertTrue(harness.logs.any { it == "Bot Booky: e7e5 from Book" })

        harness.viewModel.onSquareTap(square("d2"))
        harness.viewModel.onSquareTap(square("d4"))
        harness.await("the bot leaves the book") {
            it.moveHistory.size == 4 && !it.thinking
        }
        assertEquals(listOf("e2e4", "e7e5", "d2d4", "d7d5"), uciHistoryOf(harness))
        assertTrue(harness.logs.any { it == "Bot Booky: d7d5 from Style" })

        harness.viewModel.undo()
        assertEquals(listOf("e2e4", "e7e5"), uciHistoryOf(harness))

        harness.viewModel.onSquareTap(square("g1"))
        harness.viewModel.onSquareTap(square("f3"))
        harness.await("the bot is back in the book after undo") {
            it.moveHistory.size == 4 && !it.thinking
        }
        assertEquals(listOf("e2e4", "e7e5", "g1f3", "b8c6"), uciHistoryOf(harness))
        assertEquals("Bot Booky: b8c6 from Book", harness.logs.last { it.startsWith("Bot ") })
        harness.viewModel.close()
    }

    @Test
    fun aStyleMoveRestoresMultiPvAfterSuccess() {
        val bot = Bot("aggro", "Aggro", "⚔️", "Attacks.", BotStyle.AGGRESSIVE, 1000, 10)
        val harness = Harness(bots = listOf(bot))
        harness.reply(listOf("e2e4"))
        harness.startEngine()
        harness.viewModel.onBotChoice(bot)
        harness.viewModel.onColorChoice(ColorChoice.BLACK)
        harness.viewModel.startGame()

        harness.await("the bot moved first") { it.moveHistory.size == 1 && !it.thinking }

        assertEquals(listOf("e2e4"), uciHistoryOf(harness))
        assertTrue(harness.logs.any { it == "Bot Aggro: e2e4 from Style" })
        val multiPv = harness.engine.written.filter { it.startsWith("setoption name MultiPV") }
        assertEquals(
            listOf("setoption name MultiPV value ${BotMovePicker.STYLE_MULTI_PV}", "setoption name MultiPV value 1"),
            multiPv,
        )
        val expectedTime = LevelMapping.settingsFor(10).moveTimeMs + BotMovePicker.SEARCH_EXTRA_MS
        assertTrue(
            "The search must stay inside the level time plus the extra",
            harness.engine.written.contains("go movetime $expectedTime"),
        )
        harness.viewModel.close()
    }

    @Test
    fun aCancelledBotSearchRestoresMultiPv() {
        val bot = Bot("aggro", "Aggro", "⚔️", "Attacks.", BotStyle.AGGRESSIVE, 1000, 10)
        val harness = Harness(bots = listOf(bot))
        harness.engine.fake.waitForStop = true
        harness.reply(listOf("e2e4"))
        harness.startEngine()
        harness.viewModel.onBotChoice(bot)
        harness.viewModel.onColorChoice(ColorChoice.BLACK)
        harness.viewModel.startGame()
        harness.await("the bot thinks") { it.thinking }
        harness.engine.awaitWritten { it.startsWith("go ") }

        harness.viewModel.newGame()
        harness.engine.awaitWritten { it == "setoption name MultiPV value 1" }

        assertTrue("The cancelled search must not move", uciHistoryOf(harness).isEmpty())
        assertFalse(harness.viewModel.uiState.value.thinking)
        assertEquals(
            "setoption name MultiPV value 1",
            harness.engine.written.last { it.startsWith("setoption name MultiPV") },
        )
        harness.viewModel.close()
    }

    @Test
    fun aFailedBotSearchRestoresMultiPv() {
        val bot = Bot("aggro", "Aggro", "⚔️", "Attacks.", BotStyle.AGGRESSIVE, 1000, 10)
        val harness = Harness(bots = listOf(bot), searchTimeoutMillis = 150)
        harness.engine.fake.waitForStop = true
        harness.reply(listOf("e2e4"))
        harness.startEngine()
        harness.viewModel.onBotChoice(bot)
        harness.viewModel.onColorChoice(ColorChoice.BLACK)
        harness.viewModel.startGame()

        harness.await("the engine failure is shown") {
            it.engineError != null && !it.thinking
        }
        harness.engine.awaitWritten { it == "setoption name MultiPV value 1" }

        assertNotNull(harness.viewModel.uiState.value.engineError)
        assertEquals(
            "setoption name MultiPV value 1",
            harness.engine.written.last { it.startsWith("setoption name MultiPV") },
        )
        harness.viewModel.close()
    }

    @Test
    fun aPlainLevelGameWithoutABotUsesTheOldPath() {
        val harness = Harness(bots = emptyList())
        harness.reply(listOf("e7e5"))
        harness.startEngine()
        harness.viewModel.onLevelChange(10)
        harness.viewModel.onColorChoice(ColorChoice.WHITE)
        harness.viewModel.startGame()
        harness.viewModel.onSquareTap(square("e2"))
        harness.viewModel.onSquareTap(square("e4"))

        harness.await("the engine answered") { it.moveHistory.size == 2 && !it.thinking }

        assertEquals(listOf("e2e4", "e7e5"), uciHistoryOf(harness))
        assertFalse(harness.engine.written.contains("setoption name MultiPV value ${BotMovePicker.STYLE_MULTI_PV}"))
        assertFalse(harness.logs.any { it.startsWith("Bot ") })
        assertTrue(harness.engine.written.contains("go movetime ${LevelMapping.settingsFor(10).moveTimeMs}"))
        harness.viewModel.close()
    }

    @Test
    fun aWeakBotAsksFiveLinesLogsTheSourceAndRestoresMultiPv() {
        val bot = Bot("pip", "Pip", "🐣", "Just learned the rules.", BotStyle.BALANCED, 400, 1)
        val harness = Harness(bots = listOf(bot), seed = 4)
        harness.reply(listOf("e2e4", "d2d4", "g1f3", "b1c3", "a2a3"), scores = listOf(20, 10, 0, -10, -20))
        harness.startEngine()
        harness.viewModel.onBotChoice(bot)
        harness.viewModel.onColorChoice(ColorChoice.BLACK)
        harness.viewModel.startGame()

        harness.await("the weak bot moved first") { it.moveHistory.size == 1 && !it.thinking }

        val multiPv = harness.engine.written.filter { it.startsWith("setoption name MultiPV") }
        assertEquals(
            listOf(
                "setoption name MultiPV value ${BotMovePicker.MISTAKE_MULTI_PV}",
                "setoption name MultiPV value 1",
            ),
            multiPv,
        )
        val log = harness.logs.last { it.startsWith("Bot Pip: ") }
        assertTrue(
            "A weak bot logs Style or Mistake, not random moves: $log",
            Regex("^Bot Pip: [a-h][1-8][a-h][1-8][qrbn]? from (Style|Mistake\\(.+\\))$").matches(log),
        )
        harness.viewModel.close()
    }

    @Test
    fun aBalancedStrongBotUsesPlainBestMoveWithoutMultiPv() {
        val bot = Bot("sofia", "Sofia", "🦢", "Steady play.", BotStyle.BALANCED, 1950, 14)
        val harness = Harness(bots = listOf(bot), seed = 4)
        harness.reply(listOf("e2e4"))
        harness.startEngine()
        harness.viewModel.onBotChoice(bot)
        harness.viewModel.onColorChoice(ColorChoice.BLACK)
        harness.viewModel.startGame()

        harness.await("the balanced bot moved first") { it.moveHistory.size == 1 && !it.thinking }

        assertEquals(listOf("e2e4"), uciHistoryOf(harness))
        assertTrue(harness.logs.any { it == "Bot Sofia: e2e4 from Engine" })
        assertFalse(
            "A balanced strong bot needs no multi-line search",
            harness.engine.written.any { it.startsWith("setoption name MultiPV") },
        )
        assertTrue(harness.engine.written.contains("go movetime ${LevelMapping.settingsFor(14).moveTimeMs}"))
        harness.viewModel.close()
    }

    @Test
    fun botDebugShowsTheBookMoveAndIsHiddenWithoutDebugLog() {
        val harness = Harness(bots = listOf(bookBot))
        harness.reply(listOf("d2d4"))
        harness.startEngine()
        harness.viewModel.onBotChoice(bookBot)
        harness.viewModel.onColorChoice(ColorChoice.BLACK)
        harness.viewModel.startGame()
        harness.await("the bot opened from the book") { it.moveHistory.size == 1 && !it.thinking }
        assertEquals(BotDebugInfo("Book", null, 0, 1), harness.viewModel.uiState.value.botDebug)
        harness.viewModel.close()

        val plainHarness = Harness(bots = listOf(bookBot), debug = false)
        plainHarness.reply(listOf("d2d4"))
        plainHarness.startEngine()
        plainHarness.viewModel.onBotChoice(bookBot)
        plainHarness.viewModel.onColorChoice(ColorChoice.BLACK)
        plainHarness.viewModel.startGame()
        plainHarness.await("the bot opened from the book") { it.moveHistory.size == 1 && !it.thinking }
        assertEquals(null, plainHarness.viewModel.uiState.value.botDebug)
        plainHarness.viewModel.close()
    }

    @Test
    fun botDebugShowsTheMistakeCountAndTheBandLoss() {
        val bot = Bot("pip", "Pip", "🐣", "Just learned the rules.", BotStyle.BALANCED, 400, 1)
        var found = false
        for (seed in 1..80) {
            val harness = Harness(bots = listOf(bot), seed = seed)
            harness.reply(
                listOf("e2e4", "d2d4", "g1f3", "b1c3", "a2a3"),
                scores = listOf(20, -150, -200, -250, -300),
            )
            harness.startEngine()
            harness.viewModel.onBotChoice(bot)
            harness.viewModel.onColorChoice(ColorChoice.BLACK)
            harness.viewModel.startGame()
            harness.await("the weak bot moved first") { it.moveHistory.size == 1 && !it.thinking }
            val debug = harness.viewModel.uiState.value.botDebug
            assertNotNull(debug)
            if (debug!!.mistakes == 1) {
                assertEquals(1, debug.botMoves)
                assertTrue("Source must show the kind: ${debug.sourceText}", debug.sourceText.startsWith("Mistake("))
                val loss = debug.scoreLossCp
                assertTrue("Loss must be in the band: $loss", loss != null && loss in 150..400)
                found = true
                harness.viewModel.close()
                break
            }
            harness.viewModel.close()
        }
        assertTrue("Need a seed that makes a visible mistake", found)
    }

    @Test
    fun botDebugLossTextShowsCpOrTheReasonForNoScore() {
        assertEquals("n/a (book)", botDebugLossText(BotDebugInfo("Book", null, 0, 1)))
        assertEquals("120 cp", botDebugLossText(BotDebugInfo("Style", 120, 0, 1)))
        assertEquals("0 cp", botDebugLossText(BotDebugInfo("Mistake(Hung a piece)", 0, 1, 1)))
        assertEquals("n/a (no score)", botDebugLossText(BotDebugInfo("Engine", null, 0, 1)))
    }

    private fun uciHistoryOf(harness: Harness): List<String> {
        // Read the moves from the saved record of the game, or from the game state on the board.
        return harness.viewModel.uiState.value.moveHistory.map { san ->
            // The state shows SAN; convert with a fresh game replay below.
            san
        }.let { sans ->
            val game = GameState.startPosition()
            for (san in sans) game.makeMoveSan(san)
            game.uciHistory
        }
    }
}
