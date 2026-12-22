package io.github.saravanaa2411.chessteacher.core.engine

import io.github.saravanaa2411.chessteacher.core.chess.GameState
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Positions that need no search: mate, stalemate, a forced move, and bad FEN text. */
class PositionAnalysisTermsTest {

    private val startFen = GameState.START_FEN
    private val mateFen = "7k/6Q1/6K1/8/8/8/8/8 b - - 0 1"
    private val stalemateFen = "7k/8/6Q1/8/8/8/8/K7 b - - 0 1"
    private val forcedFen = "7k/8/8/8/8/8/6q1/7K w - - 0 1"

    private fun managerFor(engine: EngineProcess, scheduler: TestCoroutineScheduler): EngineManager {
        var tick = 0L
        return EngineManager(
            createProcess = { engine },
            ioDispatcher = StandardTestDispatcher(scheduler),
            handshakeTimeoutMillis = 10_000,
            searchTimeoutMillis = 60_000,
            clock = { tick += 200; tick },
        )
    }

    private fun request(fen: String) =
        AnalysisRequest(fen = fen, limits = SearchLimits(depth = 6), lines = 3)

    @Test
    fun matedPositionReturnsDoneWithMatedFlagAndNoSearch() = runTest {
        val fake = FakeEngineProcess()
        val manager = managerFor(fake, testScheduler)
        manager.start()

        val update = manager.analyzePosition(request(mateFen)).toList().single()

        val done = assertIs<AnalysisUpdate.Done>(update)
        assertEquals(PositionFlag.MATED, done.flag)
        assertTrue(done.lines.isEmpty())
        assertNull(done.bestMove)
        assertTrue(fake.commands("go").isEmpty())
        assertTrue(fake.commands("setoption").isEmpty())
        manager.stop()
    }

    @Test
    fun stalematePositionReturnsDoneWithStalemateFlagAndNoSearch() = runTest {
        val fake = FakeEngineProcess()
        val manager = managerFor(fake, testScheduler)
        manager.start()

        val update = manager.analyzePosition(request(stalemateFen)).toList().single()

        val done = assertIs<AnalysisUpdate.Done>(update)
        assertEquals(PositionFlag.STALEMATE, done.flag)
        assertTrue(done.lines.isEmpty())
        assertNull(done.bestMove)
        assertTrue(fake.commands("go").isEmpty())
        assertTrue(fake.commands("setoption").isEmpty())
        manager.stop()
    }

    @Test
    fun forcedMoveReturnsTheMoveFlaggedAsForcedWithoutSearch() = runTest {
        val fake = FakeEngineProcess()
        val manager = managerFor(fake, testScheduler)
        manager.start()

        val update = manager.analyzePosition(request(forcedFen)).toList().single()

        val done = assertIs<AnalysisUpdate.Done>(update)
        assertEquals(PositionFlag.FORCED, done.flag)
        assertEquals("h1g2", done.bestMove)
        val line = done.lines.single()
        assertEquals(1, line.rank)
        assertEquals("h1g2", line.firstMove)
        assertEquals(listOf("h1g2"), line.pv)
        assertNull(line.score)
        assertNull(line.winProbabilityForWhite)
        assertTrue(fake.commands("go").isEmpty())
        assertTrue(fake.commands("setoption").isEmpty())
        manager.stop()
    }

    @Test
    fun badFenGivesFailedWithoutSearch() = runTest {
        val fake = FakeEngineProcess()
        val manager = managerFor(fake, testScheduler)
        manager.start()

        val update = manager.analyzePosition(request("not a fen")).toList().single()

        val failed = assertIs<AnalysisUpdate.Failed>(update)
        assertTrue(failed.message.contains("Bad FEN"), failed.message)
        assertTrue(fake.commands("go").isEmpty())
        assertTrue(fake.commands("setoption").isEmpty())
        manager.stop()
    }

    @Test
    fun notStartedGivesFailed() = runTest {
        val fake = FakeEngineProcess()
        val manager = managerFor(fake, testScheduler)

        val update = manager.analyzePosition(request(startFen)).toList().single()

        val failed = assertIs<AnalysisUpdate.Failed>(update)
        assertTrue(failed.message.contains("not started"), failed.message)
        assertTrue(fake.written.isEmpty())
    }

    @Test
    fun requestNeedsDepthOrTimeAndOneToThreeLines() {
        assertFailsWith<IllegalArgumentException> {
            AnalysisRequest(startFen, SearchLimits(), lines = 3)
        }
        assertFailsWith<IllegalArgumentException> {
            AnalysisRequest(startFen, SearchLimits(nodes = 100), lines = 3)
        }
        assertFailsWith<IllegalArgumentException> {
            AnalysisRequest(startFen, SearchLimits(depth = 5), lines = 0)
        }
        assertFailsWith<IllegalArgumentException> {
            AnalysisRequest(startFen, SearchLimits(depth = 5), lines = 4)
        }
        val ok = AnalysisRequest(startFen, SearchLimits(depth = 5, moveTimeMs = 100), lines = 3)
        assertEquals(3, ok.lines)
    }
}
