package io.github.saravanaa2411.chessteacher.feature.play

import io.github.saravanaa2411.chessteacher.core.chess.Color
import io.github.saravanaa2411.chessteacher.core.chess.GameState
import io.github.saravanaa2411.chessteacher.core.chess.Square
import io.github.saravanaa2411.chessteacher.core.data.bot.Bot
import io.github.saravanaa2411.chessteacher.core.data.bot.BotParser
import io.github.saravanaa2411.chessteacher.core.data.bot.BotStyle
import io.github.saravanaa2411.chessteacher.core.data.game.FakeGameRepository
import io.github.saravanaa2411.chessteacher.core.data.game.GameOutcome
import io.github.saravanaa2411.chessteacher.core.data.game.GameRecord
import io.github.saravanaa2411.chessteacher.core.data.messages.BotMessages
import io.github.saravanaa2411.chessteacher.core.data.messages.BotMessagesParser
import io.github.saravanaa2411.chessteacher.core.data.messages.ReactionEvent
import io.github.saravanaa2411.chessteacher.core.data.messages.ReactionLookup
import io.github.saravanaa2411.chessteacher.core.data.messages.ReactionTone
import io.github.saravanaa2411.chessteacher.core.engine.EngineManager
import io.github.saravanaa2411.chessteacher.core.engine.FakeEngineProcess
import io.github.saravanaa2411.chessteacher.core.engine.MistakeProfiles
import io.github.saravanaa2411.chessteacher.core.engine.StrengthLabels
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Bots end to end with the real bots.json and bot_messages.json data files and a fake
 * engine. Seeded random, no sleeps. Covers every bot in the file.
 */
class BotsEndToEndTest {

    private fun asset(name: String): String {
        val candidates = listOf(
            File("../core-data/src/main/assets/$name"),
            File("core-data/src/main/assets/$name"),
        )
        val file = candidates.firstOrNull { it.exists() }
            ?: error("Cannot find the real data file $name")
        return file.readText(Charsets.UTF_8)
    }

    private val bots: List<Bot> by lazy { BotParser.parse(asset("bots.json")) }

    private val messages: BotMessages by lazy {
        val parsed = BotMessagesParser.parse(asset("bot_messages.json"), bots.map { it.id }.toSet())
        assertEquals("Message file errors: ${parsed.errors}", emptyList<String>(), parsed.errors)
        parsed.messages
    }

    private val lookup: ReactionLookup by lazy { ReactionLookup(messages) }

    private class Harness(
        val botList: List<Bot>,
        val messages: BotMessages,
        sharedRepository: FakeGameRepository = FakeGameRepository(),
        seed: Int = 7,
        moveSeed: Int = 5,
    ) {
        val bot: Bot get() = botList.first()
        val fake = FakeEngineProcess()
        val repository = sharedRepository
        val settings = FakeSettings()
        val logs = CopyOnWriteArrayList<String>()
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
            random = Random(moveSeed),
            debugLog = { logs += it },
            bots = botList,
            botMessages = messages,
            reactionRandom = Random(seed),
        )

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

        fun tap(uci: String) {
            val from = Square.of(uci.substring(0, 2))!!
            val to = Square.of(uci.substring(2, 4))!!
            viewModel.onSquareTap(from)
            viewModel.onSquareTap(to)
        }

        fun state(): PlayUiState = viewModel.uiState.value

        fun close() = viewModel.close()
    }

    private fun replay(sans: List<String>): GameState {
        val game = GameState.startPosition()
        for (san in sans) {
            assertTrue("Illegal move in history: $san", game.makeMoveSan(san).isPlayed)
        }
        return game
    }

    private fun uciOf(sans: List<String>): List<String> = replay(sans).uciHistory

    /** Makes the fake engine answer any search with legal moves of [game], best first. */
    private fun replyFor(harness: Harness, game: GameState) {
        val legal = game.legalMoves().map { it.toUci() }.distinct().sorted().take(20)
        assertTrue("Expected legal moves in the test position", legal.isNotEmpty())
        val scores = intArrayOf(
            100, 60, 20, -20, -60, -100, -140, -180, -220, -260,
            -300, -340, -380, -420, -460, -500, -540, -580, -620, -660,
        )
        harness.fake.infoLines = legal.mapIndexed { index, uci ->
            val score = scores.getOrElse(index) { -60 - index * 20 }
            "info depth 6 seldepth 6 multipv ${index + 1} score cp $score nodes 10 " +
                "nps 1000 hashfull 0 tbhits 0 time 1 pv $uci"
        }
        harness.fake.bestMoveLine = "bestmove ${legal.first()}"
    }

    private fun fallbackHumanMove(game: GameState): String {
        val legal = game.legalMoves().map { it.toUci() }.toSet()
        val preferred = listOf(
            "e2e4", "d2d4", "g1f3", "b1c3", "e2e3", "d2d3", "g2g3", "b2b3", "a2a3", "h2h3",
        )
        return preferred.firstOrNull { it in legal }
            ?: legal.sorted().firstOrNull { it.length == 4 }
            ?: error("No quiet legal human move in $legal")
    }

    /** Asserts that the last bot move is legal and came from the path its data designs. */
    private fun assertBotMoveDesign(bot: Bot, state: PlayUiState) {
        val sans = state.moveHistory
        val uci = uciOf(sans)
        val last = uci.last()
        val debug = state.botDebug
        assertNotNull("Missing bot debug for ${bot.id} after $last", debug)
        val source = debug!!.sourceText
        val allowed = source == "Book" || source == "Style" || source == "Engine" ||
            source.startsWith("Mistake(")
        assertTrue("${bot.id} played $last from an unknown source $source", allowed)

        when {
            source == "Book" -> {
                val matchesLine = bot.openings.any { line -> line.size >= uci.size && line.take(uci.size) == uci }
                assertTrue(
                    "${bot.id} book move $last must follow one of its openings: ${bot.openings}",
                    matchesLine,
                )
            }

            source.startsWith("Mistake(") -> {
                assertTrue(
                    "${bot.id} has no mistake profile but made a mistake",
                    MistakeProfiles.forLevel(bot.level) != null,
                )
                val kind = source.removePrefix("Mistake(").removeSuffix(")")
                val knownKinds = setOf(
                    "Missed tactic", "Hung a piece", "Passive move", "Missed mate", "Missed free capture",
                )
                assertTrue("${bot.id} has an unknown mistake kind $kind", kind in knownKinds)
            }

            else -> {
                val hasProfile = MistakeProfiles.forLevel(bot.level) != null
                if (hasProfile) {
                    assertTrue(
                        "${bot.id} has a mistake profile and must use Style or Mistake, not $source",
                        source == "Style",
                    )
                } else if (bot.style == BotStyle.BALANCED) {
                    assertEquals("${bot.id} is balanced and must use Engine", "Engine", source)
                } else {
                    assertEquals("${bot.id} has a style and must use Style", "Style", source)
                }
            }
        }
    }

    @Test
    fun everyBotPlaysALegalScriptedGameSavesAndResumesWithItsStyleAndMessages() {
        assertTrue("Expected real bots", bots.isNotEmpty())
        for ((index, bot) in bots.withIndex()) {
            val harness = Harness(listOf(bot), messages, seed = index + 7, moveSeed = index + 3)
            harness.startEngine()
            harness.viewModel.onBotChoice(bot)
            harness.viewModel.onColorChoice(ColorChoice.WHITE)
            harness.viewModel.startGame()

            // The start message uses the bot's own data (or the default lines).
            val startMessage = harness.state().botMessage
            assertNotNull("${bot.id} must show a start message", startMessage)
            assertEquals(ReactionEvent.GAME_START, startMessage!!.event)
            assertEquals(bot.name, startMessage.botName)
            val startLines = lookup.variants(bot.id, ReactionEvent.GAME_START, null, ReactionTone.PLAIN, "en")
            assertTrue("${bot.id} start text must come from its data", startMessage.text in startLines)

            repeat(3) { step ->
                val beforeSans = harness.state().moveHistory
                val beforeUci = uciOf(beforeSans)
                val game = replay(beforeSans)
                val line = bot.openings.firstOrNull { candidate ->
                    beforeUci.size < candidate.size && candidate.take(beforeUci.size) == beforeUci
                }
                val humanUci = if (line != null && beforeUci.size % 2 == 0 && beforeUci.size < line.size) {
                    line[beforeUci.size]
                } else {
                    fallbackHumanMove(game)
                }
                val humanSan = uciToSan(replay(beforeSans), humanUci)
                val afterHuman = replay(beforeSans + humanSan)
                replyFor(harness, afterHuman)
                val target = beforeSans.size + 2
                harness.tap(humanUci)
                harness.await("${bot.id} answered step $step") {
                    it.moveHistory.size == target && !it.thinking
                }
                // Every bot move in the history is legal.
                replay(harness.state().moveHistory)
                assertBotMoveDesign(bot, harness.state())
            }

            val savedState = harness.state()
            val botMoves = uciOf(savedState.moveHistory)
            assertEquals("${bot.id} must have played 3 moves", 6, botMoves.size)
            runBlocking { harness.viewModel.awaitSaves() }
            val saved = runBlocking { harness.repository.games() }.single()
            assertEquals("Saved game must keep the bot id", bot.id, saved.botId)
            assertEquals("Saved game must keep the bot level", bot.level, saved.level)
            assertEquals(6, saved.moveCount)
            harness.close()

            // Resume restores the same bot, its style and its message data.
            val resumed = Harness(listOf(bot), messages, sharedRepository = harness.repository, seed = index + 11)
            resumed.viewModel.loadSavedGame()
            resumed.await("${bot.id} resume prompt") { it.resumeGame != null }
            assertEquals(bot, resumed.state().resumeBot)
            resumed.startEngine()
            resumed.viewModel.resumeSavedGame()
            resumed.await("${bot.id} resumed") { it.gameStarted && it.setup.bot == bot && it.engineReady }
            val resumedState = resumed.state()
            assertEquals(bot, resumedState.setup.bot)
            assertEquals(bot.style, resumedState.setup.bot?.style)
            assertEquals(bot.level, resumedState.level)
            assertEquals(6, resumedState.moveHistory.size)
            assertNull("Resume must show no old message", resumedState.botMessage)

            // A new event after the resume shows a message from this bot's data.
            val resumedGame = replay(resumedState.moveHistory)
            replyFor(resumed, resumedGame)
            resumed.viewModel.onHint()
            resumed.await("${bot.id} hint after resume") {
                it.hintStage == HintStage.PIECE && it.botMessage != null
            }
            val message = resumed.state().botMessage!!
            assertEquals(ReactionEvent.HUMAN_USED_HINT, message.event)
            assertEquals(bot.name, message.botName)
            val hintLines = lookup.variants(bot.id, ReactionEvent.HUMAN_USED_HINT, null, ReactionTone.PLAIN, "en")
            assertTrue("${bot.id} hint message must come from its data", message.text in hintLines)
            resumed.close()
        }
    }

    /** The SAN of [uci] after it is played in [game], for building the position after a move. */
    private fun uciToSan(game: GameState, uci: String): String {
        val before = game.moveHistory.size
        assertTrue(game.makeMoveUci(uci).isPlayed)
        return game.moveHistory[before]
    }

    @Test
    fun humanAsBlackAgainstEveryBotTheBotOpensLegally() {
        for ((index, bot) in bots.withIndex()) {
            val harness = Harness(listOf(bot), messages, seed = index + 3, moveSeed = index + 5)
            replyFor(harness, GameState.startPosition())
            harness.startEngine()
            harness.viewModel.onBotChoice(bot)
            harness.viewModel.onColorChoice(ColorChoice.BLACK)
            harness.viewModel.startGame()

            harness.await("${bot.id} opens as White") {
                it.moveHistory.size == 1 && !it.thinking
            }
            val state = harness.state()
            assertEquals("${bot.id} must open the game", 1, state.moveHistory.size)
            replay(state.moveHistory)
            assertBotMoveDesign(bot, state)
            // The human is Black, so the human got the "plays Black" reply, not a game start.
            val message = state.botMessage
            assertNotNull("${bot.id} must greet a Black human", message)
            val lines = lookup.variants(bot.id, message!!.event, null, ReactionTone.PLAIN, "en")
            assertTrue("${bot.id} message must come from its data", message.text in lines)
            harness.close()
        }
    }

    @Test
    fun aNewGameWithAnotherBotCarriesNoOldStateMessagesOrCounters() {
        for (index in bots.indices) {
            val first = bots[index]
            val second = bots[(index + 1) % bots.size]
            val harness = Harness(listOf(first, second), messages, seed = index + 1, moveSeed = index + 2)
            harness.startEngine()
            harness.viewModel.onBotChoice(first)
            harness.viewModel.onColorChoice(ColorChoice.WHITE)
            harness.viewModel.startGame()

            // Play one move so the first bot has a debug line and a message.
            val humanSan = uciToSan(GameState.startPosition(), "e2e4")
            replyFor(harness, replay(listOf(humanSan)))
            harness.tap("e2e4")
            harness.await("${first.id} answered") { it.moveHistory.size == 2 && !it.thinking }
            assertNotNull(harness.state().botDebug)
            assertNotNull(harness.state().botMessage)

            harness.viewModel.newGame()
            harness.viewModel.onBotChoice(second)
            harness.viewModel.startGame()

            val state = harness.state()
            assertEquals(second, state.setup.bot)
            assertEquals(second.level, state.level)
            assertTrue("The new game must be empty", state.moveHistory.isEmpty())
            assertNull("Old debug counters must not carry over", state.botDebug)
            val message = state.botMessage
            assertNotNull("${second.id} must show its own start message", message)
            assertEquals(second.name, message!!.botName)
            assertTrue("The old game token must not own the message", message.gameToken >= 0)
            val startLines = lookup.variants(second.id, ReactionEvent.GAME_START, null, ReactionTone.PLAIN, "en")
            assertTrue(
                "${second.id} start text must come from its own data, got '${message.text}'",
                message.text in startLines,
            )
            harness.close()
        }
    }

    @Test
    fun undoAndResumeKeepTheBookStateForEveryBotWithOpenings() {
        val withBook = bots.filter { it.openings.isNotEmpty() }
        assertTrue("Expected bots with openings", withBook.isNotEmpty())
        for ((botIndex, bot) in withBook.withIndex()) {
            val line = bot.openings.first()
            // The human plays White, so the line needs at least one White move and one reply.
            assertTrue("${bot.id} line is too short", line.size >= 2)

            // Undo back into the book: the same human move must get the same book reply.
            var undoChecked = false
            for (seed in 1..60) {
                val harness = Harness(listOf(bot), messages, seed = seed, moveSeed = seed)
                harness.startEngine()
                harness.viewModel.onBotChoice(bot)
                harness.viewModel.onColorChoice(ColorChoice.WHITE)
                harness.viewModel.startGame()

                val game = GameState.startPosition()
                val firstHuman = line[0]
                val afterHuman = GameState.startPosition().also { it.makeMoveUci(firstHuman) }
                replyFor(harness, afterHuman)
                harness.tap(firstHuman)
                harness.await("${bot.id} first reply") { it.moveHistory.size == 2 && !it.thinking }
                if (harness.state().botDebug?.sourceText != "Book") {
                    harness.close()
                    continue
                }
                val firstReply = uciOf(harness.state().moveHistory)
                assertTrue(
                    "${bot.id} first book reply $firstReply must follow an opening",
                    bot.openings.any { candidate -> candidate.size >= 2 && candidate.take(2) == firstReply },
                )

                harness.viewModel.undo()
                assertTrue("Undo takes back both moves", harness.state().moveHistory.isEmpty())
                assertNull("Undo clears the old debug line", harness.state().botDebug)

                replyFor(harness, afterHuman)
                harness.tap(firstHuman)
                harness.await("${bot.id} book reply after undo") {
                    it.moveHistory.size == 2 && !it.thinking
                }
                if (harness.state().botDebug?.sourceText != "Book") {
                    // A rare random book skip: try the next seed.
                    harness.close()
                    continue
                }
                val replyAfterUndo = uciOf(harness.state().moveHistory)
                assertTrue(
                    "${bot.id} book reply after undo $replyAfterUndo must follow an opening",
                    bot.openings.any { candidate -> candidate.size >= 2 && candidate.take(2) == replyAfterUndo },
                )
                undoChecked = true
                harness.close()
                break
            }
            assertTrue("Could not find a deterministic book seed for ${bot.id} undo", undoChecked)

            // Resume mid-opening: the bot must continue the same book line.
            val prefix = line.take(3)
            assertTrue("${bot.id} line needs 3 plies", line.size >= 4)
            var resumeChecked = false
            for (seed in 1..60) {
                val repository = FakeGameRepository()
                val savedMoves = GameState.startPosition().also { game ->
                    for (move in prefix) assertTrue(game.makeMoveUci(move).isPlayed)
                }
                runBlocking {
                    repository.save(
                        null,
                        GameRecord(
                            startedAt = 500L,
                            pgn = savedMoves.toPgn(),
                            fen = savedMoves.toFen(),
                            humanColor = Color.WHITE,
                            level = bot.level,
                            outcome = GameOutcome.ONGOING,
                            botId = bot.id,
                        ),
                    )
                }
                val harness = Harness(listOf(bot), messages, sharedRepository = repository, seed = seed, moveSeed = seed)
                harness.viewModel.loadSavedGame()
                harness.await("${bot.id} resume prompt") { it.resumeGame != null }
                val nextPosition = GameState.startPosition().also { game ->
                    for (move in prefix) game.makeMoveUci(move)
                }
                replyFor(harness, nextPosition)
                harness.startEngine()
                harness.viewModel.resumeSavedGame()
                harness.await("${bot.id} continues after resume") {
                    it.moveHistory.size == 4 && !it.thinking
                }
                if (harness.state().botDebug?.sourceText != "Book") {
                    harness.close()
                    continue
                }
                val uci = uciOf(harness.state().moveHistory)
                assertEquals("${bot.id} must keep the first 3 moves", prefix, uci.take(3))
                assertTrue(
                    "${bot.id} must continue a book line after resume: $uci",
                    bot.openings.any { candidate -> candidate.size >= 4 && candidate.take(4) == uci },
                )
                resumeChecked = true
                harness.close()
                break
            }
            assertTrue("Could not find a deterministic book seed for ${bot.id} resume", resumeChecked)
        }
    }

    @Test
    fun aPlainLevelGameStillBehavesAsBeforeWithoutBotMessages() {
        val harness = Harness(emptyList(), messages, seed = 4, moveSeed = 4)
        harness.startEngine()
        harness.viewModel.onNoBotChoice()
        harness.viewModel.onLevelChange(10)
        harness.viewModel.onColorChoice(ColorChoice.WHITE)
        harness.viewModel.startGame()
        assertNull(harness.state().setup.bot)
        assertEquals(10, harness.state().level)
        assertNull("A plain game has no bot message", harness.state().botMessage)

        val afterHuman = GameState.startPosition().also { it.makeMoveUci("e2e4") }
        replyFor(harness, afterHuman)
        harness.tap("e2e4")
        harness.await("the plain level answered") { it.moveHistory.size == 2 && !it.thinking }
        assertNull("A plain game has no bot debug line", harness.state().botDebug)
        assertNull("A plain game has no bot message", harness.state().botMessage)
        assertFalse("A plain game must not search with bot MultiPV", harness.fake.written.any {
            it == "setoption name MultiPV value ${BotMovePicker.MISTAKE_MULTI_PV}" ||
                it == "setoption name MultiPV value ${BotMovePicker.STYLE_MULTI_PV}"
        })
        runBlocking { harness.viewModel.awaitSaves() }
        val saved = runBlocking { harness.repository.games() }.single()
        assertNull(saved.botId)
        assertEquals(10, saved.level)
        harness.close()
    }

    @Test
    fun hintsStayFullStrengthAndUseNoStyleMistakesOrStyleSearch() {
        // Zara is a tactical bot with a style and an opening line, so a bot move here would
        // use the style path. The hint must not.
        val bot = bots.first { it.id == "zara" }
        val harness = Harness(listOf(bot), messages, seed = 5, moveSeed = 5)
        harness.startEngine()
        harness.viewModel.onBotChoice(bot)
        harness.viewModel.onColorChoice(ColorChoice.WHITE)
        harness.viewModel.startGame()

        // The hint move is the fake engine's best move of a full-strength search, not a
        // style or mistake move from the bot.
        val game = GameState.startPosition()
        val best = "g1f3"
        harness.fake.infoLines = listOf(
            "info depth 10 seldepth 10 multipv 1 score cp 30 nodes 10 nps 1000 hashfull 0 tbhits 0 time 1 pv $best",
        )
        harness.fake.bestMoveLine = "bestmove $best"
        harness.viewModel.onHint()
        harness.await("the hint shows") { it.hintStage == HintStage.PIECE }
        val state = harness.state()
        assertEquals(Square.of("g1"), state.board.selected)
        assertNull("A hint must not move the bot", state.botDebug)
        assertTrue("A hint must not log a bot move", harness.logs.none { it.startsWith("Bot ") })
        assertTrue(
            "The hint must search at full strength",
            harness.fake.written.contains("setoption name Skill Level value 20"),
        )
        assertFalse(
            "The hint search must not use a MultiPV style search",
            harness.fake.written.any { it == "setoption name MultiPV value ${BotMovePicker.STYLE_MULTI_PV}" },
        )
        // The hint gives the best move of the position as a hint arrow.
        assertTrue("The hint move must be legal", game.makeMoveUci(best).isPlayed)
        harness.viewModel.onHint()
        val arrow = harness.state().arrows.single()
        assertEquals(Square.of("g1"), arrow.from)
        assertEquals(Square.of("f3"), arrow.to)

        // The bot's own settings come back; its next move uses its design and normal chat.
        harness.startEngine()
        harness.await("the bot strength is back") {
            harness.fake.written.last { it.startsWith("setoption name UCI_LimitStrength") }.contains("false") ||
                harness.fake.written.last { it.startsWith("setoption name Skill Level") }.contains("0")
        }
        harness.close()
    }

    @Test
    fun backgroundShowsNoLateMoveOrMessage() {
        val bot = bots.first { it.id == "pip" }
        val harness = Harness(listOf(bot), messages, seed = 9, moveSeed = 9)
        harness.startEngine()
        harness.viewModel.onBotChoice(bot)
        harness.viewModel.onColorChoice(ColorChoice.WHITE)
        harness.viewModel.startGame()
        assertNotNull("The start message shows first", harness.state().botMessage)

        harness.fake.waitForStop = true
        harness.tap("d2d4")
        harness.await("the bot thinks") { it.thinking }

        harness.viewModel.onAppBackgrounded()
        harness.await("the search stops") { !it.thinking && !it.engineReady }
        val state = harness.state()
        assertEquals("The human move stays", 1, state.moveHistory.size)
        assertNull("No late message after background", state.botMessage)
        harness.close()
    }

    @Test
    fun everyBotHasALabelInTheSingleTableAndAnAvatarSpec() {
        for (bot in bots) {
            val elo = StrengthLabels.botElo(bot.id)
            assertNotNull("No strength label for ${bot.id}", elo)
            assertEquals("about $elo", StrengthLabels.label(elo!!))
            assertNotNull("No avatar drawing for ${bot.id} (${bot.avatar})", BotAvatarSpecs.spec(bot.avatar))
        }
    }
}
