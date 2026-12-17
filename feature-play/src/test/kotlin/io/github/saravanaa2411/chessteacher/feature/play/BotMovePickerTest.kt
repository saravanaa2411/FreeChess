package io.github.saravanaa2411.chessteacher.feature.play

import io.github.saravanaa2411.chessteacher.core.chess.GameState
import io.github.saravanaa2411.chessteacher.core.data.bot.Bot
import io.github.saravanaa2411.chessteacher.core.data.bot.BotStyle
import io.github.saravanaa2411.chessteacher.core.engine.BestMoveResult
import io.github.saravanaa2411.chessteacher.core.engine.CandidateMove
import io.github.saravanaa2411.chessteacher.core.engine.EngineException
import io.github.saravanaa2411.chessteacher.core.engine.LevelMapping
import io.github.saravanaa2411.chessteacher.core.engine.LevelSettings
import io.github.saravanaa2411.chessteacher.core.engine.SearchLimits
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
        assertEquals(PickedMove("d7d5", MoveSource.STYLE), picked)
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
        assertEquals(PickedMove("d7d5", MoveSource.STYLE), atLimit)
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
        val access = FakeAccess(candidates = listOf(CandidateMove("b8c6", scoreCp = 20)))

        val picked = BotMovePicker.pick(
            game = stateAfter("e2e4", "e7e5"),
            bot = bot,
            history = listOf("e2e4", "e7e5"),
            engine = access,
            rng = Random(1),
            bookChance = 1.0,
        )
        assertEquals(PickedMove("b8c6", MoveSource.STYLE), picked)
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

        assertEquals(PickedMove("c4f7", MoveSource.STYLE), aggressivePick)
        assertEquals(PickedMove("e1g1", MoveSource.STYLE), defensivePick)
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
        val bot = bot(level = 10)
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
        val bot = bot(level = 10)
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
}
