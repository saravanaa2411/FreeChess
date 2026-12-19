package io.github.saravanaa2411.chessteacher.feature.play

import io.github.saravanaa2411.chessteacher.core.chess.GameState
import io.github.saravanaa2411.chessteacher.core.data.bot.Bot
import io.github.saravanaa2411.chessteacher.core.data.bot.BotStyle
import io.github.saravanaa2411.chessteacher.core.engine.BestMoveResult
import io.github.saravanaa2411.chessteacher.core.engine.CandidateMove
import io.github.saravanaa2411.chessteacher.core.engine.EngineException
import io.github.saravanaa2411.chessteacher.core.engine.LevelMapping
import io.github.saravanaa2411.chessteacher.core.engine.LevelSettings
import io.github.saravanaa2411.chessteacher.core.engine.MercyTracker
import io.github.saravanaa2411.chessteacher.core.engine.MistakeKind
import io.github.saravanaa2411.chessteacher.core.engine.MistakeProfiles
import io.github.saravanaa2411.chessteacher.core.engine.SearchLimits
import kotlin.math.abs
import kotlin.random.Random
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class BotMovePickerTest {

    private fun stateAfter(vararg moves: String): GameState {
        val game = GameState.startPosition()
        for (move in moves) {
            val result = game.makeMoveUci(move)
            if (!result.isPlayed) fail("Bad test move $move")
        }
        return game
    }

    private fun bot(
        style: BotStyle = BotStyle.BALANCED,
        level: Int = 5,
        openings: List<List<String>> = emptyList(),
    ): Bot = Bot("bot", "Bot", "?", "Test bot", style, 1000, level, openings)

    private class FakeAccess(
        private val candidates: List<CandidateMove> = emptyList(),
        private val plain: BestMoveResult = BestMoveResult.Move("e7e5", null),
        private val failCandidates: Boolean = false,
    ) : BotEngineAccess {
        var candidateCalls = 0
        var plainCalls = 0
        var lastLimits: SearchLimits? = null
        var lastMultiPv: Int? = null

        override suspend fun candidateMoves(
            fen: String,
            limits: SearchLimits,
            multiPv: Int,
        ): List<CandidateMove> {
            candidateCalls++
            lastLimits = limits
            lastMultiPv = multiPv
            if (failCandidates) throw EngineException("Candidate search failed")
            return candidates
        }

        override suspend fun plainMove(fen: String, settings: LevelSettings): BestMoveResult {
            plainCalls++
            return plain
        }
    }

    @Test
    fun theBotFollowsItsPreferredOpeningLineUntilTheLineEnds() = runBlocking {
        val line = listOf("e2e4", "e7e5", "g1f3", "b8c6")
        val bot = bot(openings = listOf(line))
        val access = FakeAccess(candidates = listOf(CandidateMove("d7d5", scoreCp = 20)))

        val first = BotMovePicker.pick(
            game = stateAfter("e2e4"),
            bot = bot,
            history = listOf("e2e4"),
            engine = access,
            rng = Random(1),
            bookChance = 1.0,
        )
        assertEquals(PickedMove("e7e5", MoveSource.BOOK), first)

        val second = BotMovePicker.pick(
            game = stateAfter("e2e4", "e7e5", "g1f3"),
            bot = bot,
            history = listOf("e2e4", "e7e5", "g1f3"),
            engine = access,
            rng = Random(1),
            bookChance = 1.0,
        )
        assertEquals(PickedMove("b8c6", MoveSource.BOOK), second)
        assertEquals("No engine search for a book move", 0, access.candidateCalls)
        assertEquals(0, access.plainCalls)
    }

    @Test
    fun theBotLeavesTheBookWhenTheHumanDeviates() = runBlocking {
        val bot = bot(openings = listOf(listOf("e2e4", "e7e5", "g1f3", "b8c6")))
        val access = FakeAccess(candidates = listOf(CandidateMove("d7d5", scoreCp = 20)))

        val picked = BotMovePicker.pick(
            game = stateAfter("e2e4", "e7e5", "d2d4"),
            bot = bot,
            history = listOf("e2e4", "e7e5", "d2d4"),
            engine = access,
            rng = Random(1),
            bookChance = 1.0,
        )
        assertEquals(PickedMove("d7d5", MoveSource.STYLE, scoreLossCp = 0, botScoreCp = 20), picked)
        assertTrue("The engine must be asked after the deviation", access.candidateCalls == 1)

        val later = BotMovePicker.pick(
            game = stateAfter("e2e4", "e7e5", "d2d4", "d7d5", "b1c3"),
            bot = bot,
            history = listOf("e2e4", "e7e5", "d2d4", "d7d5", "b1c3"),
            engine = access,
            rng = Random(1),
            bookChance = 1.0,
        )
        assertNotEquals(MoveSource.BOOK, later?.source)
    }

    @Test
    fun theBotLeavesTheBookWhenTheMaxPliesIsReached() = runBlocking {
        val bot = bot(openings = listOf(listOf("e2e4", "e7e5", "g1f3", "b8c6")))
        val access = FakeAccess(candidates = listOf(CandidateMove("d7d5", scoreCp = 20)))

        val atLimit = BotMovePicker.pick(
            game = stateAfter("e2e4", "e7e5", "g1f3"),
            bot = bot,
            history = listOf("e2e4", "e7e5", "g1f3"),
            engine = access,
            rng = Random(1),
            bookChance = 1.0,
            maxBookPlies = 3,
        )
        assertEquals(PickedMove("d7d5", MoveSource.STYLE, scoreLossCp = 0, botScoreCp = 20), atLimit)
        assertEquals(1, access.candidateCalls)

        val beforeLimit = BotMovePicker.pick(
            game = stateAfter("e2e4", "e7e5", "g1f3"),
            bot = bot,
            history = listOf("e2e4", "e7e5", "g1f3"),
            engine = FakeAccess(),
            rng = Random(1),
            bookChance = 1.0,
            maxBookPlies = 4,
        )
        assertEquals(PickedMove("b8c6", MoveSource.BOOK), beforeLimit)
    }

    @Test
    fun anIllegalBookMoveIsNeverPlayed() = runBlocking {
        // The second e2e4 is in the line but is not legal after e7e5.
        val bot = bot(openings = listOf(listOf("e2e4", "e7e5", "e2e4")))
        val access = FakeAccess(candidates = listOf(CandidateMove("g1f3", scoreCp = 20)))

        val picked = BotMovePicker.pick(
            game = stateAfter("e2e4", "e7e5"),
            bot = bot,
            history = listOf("e2e4", "e7e5"),
            engine = access,
            rng = Random(1),
            bookChance = 1.0,
        )
        assertEquals(PickedMove("g1f3", MoveSource.STYLE, scoreLossCp = 0, botScoreCp = 20), picked)
        assertNotEquals("e2e4", picked?.move)
    }

    @Test
    fun theWeightedLineChoiceIsRepeatableWithAFixedSeed() = runBlocking {
        val bot = bot(openings = listOf(listOf("e2e4", "e7e5"), listOf("e2e4", "c7c5")))
        val lines = listOf(
            BookLine(listOf("e2e4", "e7e5"), weight = 3.0),
            BookLine(listOf("e2e4", "c7c5"), weight = 1.0),
        )
        val game = stateAfter("e2e4")

        fun pickWith(seed: Int) = runBlocking {
            BotMovePicker.pick(
                game = game,
                bot = bot,
                history = listOf("e2e4"),
                engine = FakeAccess(),
                rng = Random(seed),
                bookLines = lines,
                bookChance = 1.0,
            )?.move
        }

        val first = pickWith(42)
        assertEquals(first, pickWith(42))
        val withSeeds = (0..20).map(::pickWith).toSet()
        assertEquals("Two seeds must be able to choose both lines", 2, withSeeds.size)

        val counts = (0..99).map(::pickWith).groupingBy { it }.eachCount()
        val heavy = counts["e7e5"] ?: 0
        val light = counts["c7c5"] ?: 0
        assertTrue("The 3.0 weight line must win most seeds: $counts", heavy > light * 2)
    }

    @Test
    fun theStyleChoosesDifferentMovesOnTheSameCandidates() = runBlocking {
        val moves = listOf("e2e4", "e7e5", "g1f3", "b8c6", "f1c4", "g8f6")
        val game = stateAfter(*moves.toTypedArray())
        val candidates = listOf(
            CandidateMove("e1g1", scoreCp = 30),
            CandidateMove("c4f7", scoreCp = 25),
        )
        val aggressive = bot(style = BotStyle.AGGRESSIVE, level = 10)
        val defensive = bot(style = BotStyle.DEFENSIVE, level = 10)
        val access = FakeAccess(candidates = candidates)

        val aggressivePick = BotMovePicker.pick(
            game = game,
            bot = aggressive,
            history = moves,
            engine = access,
            rng = Random(1),
        )
        val defensivePick = BotMovePicker.pick(
            game = game,
            bot = defensive,
            history = moves,
            engine = access,
            rng = Random(1),
        )

        assertEquals(PickedMove("c4f7", MoveSource.STYLE, scoreLossCp = 5, botScoreCp = 30), aggressivePick)
        assertEquals(PickedMove("e1g1", MoveSource.STYLE, scoreLossCp = 0, botScoreCp = 30), defensivePick)
        assertNotEquals(aggressivePick, defensivePick)
        val settings = LevelMapping.settingsFor(10)
        assertEquals(BotMovePicker.STYLE_MULTI_PV, access.lastMultiPv)
        assertEquals(
            settings.moveTimeMs + BotMovePicker.SEARCH_EXTRA_MS,
            access.lastLimits?.moveTimeMs,
        )
    }

    @Test
    fun aCandidateSearchFailureFallsBackToThePlainMove() = runBlocking {
        val bot = bot(style = BotStyle.AGGRESSIVE, level = 10)
        val access = FakeAccess(
            failCandidates = true,
            plain = BestMoveResult.Move("e7e5", null),
        )

        val picked = BotMovePicker.pick(
            game = stateAfter("e2e4"),
            bot = bot,
            history = listOf("e2e4"),
            engine = access,
            rng = Random(1),
        )

        assertEquals(PickedMove("e7e5", MoveSource.ENGINE), picked)
        assertEquals(1, access.candidateCalls)
        assertEquals(1, access.plainCalls)
    }

    @Test
    fun emptyCandidatesFallBackToThePlainMove() = runBlocking {
        val bot = bot(style = BotStyle.AGGRESSIVE, level = 10)
        val access = FakeAccess(
            candidates = emptyList(),
            plain = BestMoveResult.Move("e7e5", null),
        )

        val picked = BotMovePicker.pick(
            game = stateAfter("e2e4"),
            bot = bot,
            history = listOf("e2e4"),
            engine = access,
            rng = Random(1),
        )

        assertEquals(PickedMove("e7e5", MoveSource.ENGINE), picked)
        assertEquals(1, access.plainCalls)
    }

    // P2.7: beginner mistakes.

    private val mistakesGame = stateAfter("e2e4", "e7e5")
    private val mistakesHistory = listOf("e2e4", "e7e5")

    // `a2a3` loses 200 cp against the best line: inside the level 1 band 150 to 400.
    private val weakCandidates = listOf(
        CandidateMove("g1f3", scoreCp = 30),
        CandidateMove("b1c3", scoreCp = 0),
        CandidateMove("a2a3", scoreCp = -170),
    )

    @Test
    fun aWeakBotAsksForManyLinesAndReturnsMistakesWithKind() = runBlocking {
        val bot = bot(level = 1)
        val access = FakeAccess(candidates = weakCandidates)
        val rng = Random(3)
        var mistakes = 0
        var styles = 0
        repeat(200) {
            val picked = BotMovePicker.pick(
                game = mistakesGame,
                bot = bot,
                history = mistakesHistory,
                engine = access,
                rng = rng,
            )!!
            if (picked.wasMistake) {
                mistakes++
                assertEquals(MoveSource.MISTAKE, picked.source)
                assertTrue("A mistake needs a kind", picked.kind != null)
                assertTrue("Bad log text: ${picked.sourceText}", picked.sourceText.startsWith("Mistake("))
                assertNotEquals("The best move is not a mistake", "g1f3", picked.move)
                assertEquals("a2a3", picked.move)
                assertEquals(200, picked.scoreLossCp)
            } else {
                styles++
                assertEquals(MoveSource.STYLE, picked.source)
                assertEquals(null, picked.kind)
            }
        }
        assertTrue("Level 1 must make mistakes", mistakes > 0)
        assertTrue("Level 1 must also play normal style moves", styles > 0)
        assertEquals(BotMovePicker.MISTAKE_MULTI_PV, access.lastMultiPv)
        assertEquals(MistakeProfiles.MISTAKE_SEARCH_DEPTH, access.lastLimits?.depth)
        assertEquals(
            LevelMapping.settingsFor(1).moveTimeMs + BotMovePicker.SEARCH_EXTRA_MS,
            access.lastLimits?.moveTimeMs,
        )
    }

    @Test
    fun theMistakeSearchAsksForAtMostTheLegalMoveCount() = runBlocking {
        // Six legal moves: four king moves and two pawn moves. MultiPV must be 6, not 20.
        val fen = "7k/8/8/8/8/8/7P/6K1 w - - 0 1"
        val game = GameState.fromFen(fen)!!
        assertEquals(6, game.legalMoves().size)
        val access = FakeAccess(candidates = listOf(CandidateMove("g1f2", scoreCp = 0)))
        BotMovePicker.pick(
            game = game,
            bot = bot(level = 1),
            history = emptyList(),
            engine = access,
            rng = Random(1),
        )
        assertEquals(6, access.lastMultiPv)
    }

    @Test
    fun aStrongBotNeverMakesAMistakeAndUsesTheStylePathAsBefore() = runBlocking {
        val bot = bot(style = BotStyle.AGGRESSIVE, level = 10)
        val access = FakeAccess(candidates = weakCandidates)
        val rng = Random(5)
        repeat(100) {
            val picked = BotMovePicker.pick(
                game = mistakesGame,
                bot = bot,
                history = mistakesHistory,
                engine = access,
                rng = rng,
            )!!
            assertEquals(MoveSource.STYLE, picked.source)
            assertTrue(!picked.wasMistake)
            assertEquals(null, picked.kind)
            assertEquals("g1f3", picked.move)
        }
        assertEquals(BotMovePicker.STYLE_MULTI_PV, access.lastMultiPv)
    }

    @Test
    fun aBalancedStrongBotUsesPlainBestMoveWithoutMultiLineSearch() = runBlocking {
        val bot = bot(style = BotStyle.BALANCED, level = 10)
        val access = FakeAccess(candidates = weakCandidates, plain = BestMoveResult.Move("g1f3", null))
        val picked = BotMovePicker.pick(
            game = mistakesGame,
            bot = bot,
            history = mistakesHistory,
            engine = access,
            rng = Random(1),
        )
        assertEquals(PickedMove("g1f3", MoveSource.ENGINE), picked)
        assertEquals(0, access.candidateCalls)
        assertEquals(1, access.plainCalls)
    }

    @Test
    fun aWeakBotMakesNoMistakeInTheBookPhase() = runBlocking {
        val bot = bot(level = 1, openings = listOf(listOf("e2e4", "e7e5", "g1f3")))
        val access = FakeAccess(candidates = weakCandidates)
        val game = stateAfter("e2e4")
        val rng = Random(9)
        repeat(100) {
            val picked = BotMovePicker.pick(
                game = game,
                bot = bot,
                history = listOf("e2e4"),
                engine = access,
                rng = rng,
                bookChance = 1.0,
            )
            assertEquals(PickedMove("e7e5", MoveSource.BOOK), picked)
        }
        assertEquals(0, access.candidateCalls)
    }

    @Test
    fun mercyRaisesTheMistakeRateOnlyWhenTheBotIsFarAheadAndEnabled() = runBlocking {
        val bot = bot(level = 5)
        val aheadCandidates = listOf(
            CandidateMove("g1f3", scoreCp = 900),
            CandidateMove("b1c3", scoreCp = 780),
            CandidateMove("a2a3", scoreCp = 760),
            CandidateMove("h2h3", scoreCp = 750),
        )
        val nearCandidates = listOf(
            CandidateMove("g1f3", scoreCp = 100),
            CandidateMove("b1c3", scoreCp = 0),
            CandidateMove("a2a3", scoreCp = -20),
            CandidateMove("h2h3", scoreCp = -30),
        )

        suspend fun count(candidates: List<CandidateMove>, mercyEnabled: Boolean): Double {
            val access = FakeAccess(candidates = candidates)
            val tracker = MercyTracker()
            val rng = Random(17)
            var mistakes = 0
            repeat(800) {
                val picked = BotMovePicker.pick(
                    game = mistakesGame,
                    bot = bot,
                    history = mistakesHistory,
                    engine = access,
                    rng = rng,
                    mercyEnabled = mercyEnabled,
                    mercyTracker = tracker,
                )
                if (picked?.wasMistake == true) mistakes++
            }
            return mistakes / 800.0
        }

        val base = MistakeProfiles.forLevel(5)!!.mistakeChance
        val aheadOff = count(aheadCandidates, mercyEnabled = false)
        val aheadOn = count(aheadCandidates, mercyEnabled = true)
        val nearOn = count(nearCandidates, mercyEnabled = true)

        assertTrue("Mercy off must keep the base rate: $aheadOff", abs(aheadOff - base) <= 0.06)
        assertTrue(
            "Mercy on must raise the rate: off=$aheadOff on=$aheadOn",
            aheadOn > aheadOff + 0.05,
        )
        assertTrue(
            "Mercy on rate $aheadOn must be near ${MistakeProfiles.mercyChance(base)}",
            abs(aheadOn - MistakeProfiles.mercyChance(base)) <= 0.07,
        )
        assertTrue("Mercy must not raise the rate when not ahead: $nearOn", abs(nearOn - base) <= 0.06)
    }

    @Test
    fun theDebugSourceTextShowsTheMistakeKind() {
        val picked = PickedMove("d2d4", MoveSource.MISTAKE, wasMistake = true, kind = MistakeKind.HUNG_A_PIECE)
        assertEquals("Mistake(Hung a piece)", picked.sourceText)
        assertEquals("Book", PickedMove("e2e4", MoveSource.BOOK).sourceText)
        assertEquals("Style", PickedMove("e2e4", MoveSource.STYLE).sourceText)
        assertEquals("Engine", PickedMove("e2e4", MoveSource.ENGINE).sourceText)
    }
}
