package io.github.saravanaa2411.chessteacher.core.engine

import io.github.saravanaa2411.chessteacher.core.engine.uci.UciScore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class EngineManagerTest {

    private val startFen = "startpos"

    private class Harness(
        searchTimeoutMillis: Long = 5_000,
        handshakeTimeoutMillis: Long = 1_000,
    ) {
        var fake = FakeEngineProcess()
        val manager = EngineManager(
            createProcess = { fake },
            handshakeTimeoutMillis = handshakeTimeoutMillis,
            searchTimeoutMillis = searchTimeoutMillis,
        )
    }

    @Test
    fun normalSearchReturnsTheMove() = runBlocking {
        val harness = Harness()
        harness.manager.start()
        assertTrue(harness.manager.isRunning)

        val result = withTimeout(2_000) {
            harness.manager.bestMove(startFen, SearchLimits(depth = 10))
        }
        assertEquals(BestMoveResult.Move("e2e4", "c7c5"), result)
        assertEquals(
            listOf("uci", "isready", "position startpos", "go depth 10"),
            harness.fake.written,
        )

        harness.manager.stop()
        assertFalse(harness.manager.isRunning)
        assertEquals("quit", harness.fake.written.last())
    }

    @Test
    fun bestMoveBeforeStartFails() = runBlocking {
        val harness = Harness()
        val result = harness.manager.bestMove(startFen, SearchLimits(depth = 1))
        val failure = assertIs<BestMoveResult.Failure>(result)
        assertTrue(failure.message.contains("not started"), failure.message)
    }

    @Test
    fun bestMoveResultForNoMove() = runBlocking {
        val harness = Harness()
        harness.fake.bestMoveLine = "bestmove (none)"
        harness.manager.start()
        val result = withTimeout(2_000) {
            harness.manager.bestMove(startFen, SearchLimits(depth = 4))
        }
        assertEquals(BestMoveResult.NoMove, result)
        harness.manager.stop()
    }

    @Test
    fun twoSearchesInARow() = runBlocking {
        val harness = Harness()
        harness.manager.start()

        val first = withTimeout(2_000) {
            harness.manager.bestMove(startFen, SearchLimits(depth = 8))
        }
        val second = withTimeout(2_000) {
            harness.manager.bestMove("8/8/8/8/8/8/8/K6k w - - 0 1", SearchLimits(moveTimeMs = 100))
        }

        assertEquals(BestMoveResult.Move("e2e4", "c7c5"), first)
        assertEquals(BestMoveResult.Move("e2e4", "c7c5"), second)
        assertEquals(2, harness.fake.commands("go").size)
        assertEquals("go movetime 100", harness.fake.commands("go").last())
        assertTrue(harness.fake.written.contains("position fen 8/8/8/8/8/8/8/K6k w - - 0 1"))
        harness.manager.stop()
    }

    @Test
    fun cancelMidSearchSendsStopAndLeavesTheEngineReady() = runBlocking {
        val harness = Harness()
        harness.fake.waitForStop = true
        harness.manager.start()

        val job = launch(Dispatchers.Default) {
            harness.manager.bestMove(startFen, SearchLimits(moveTimeMs = 30_000))
        }
        withTimeout(2_000) {
            while (harness.fake.commands("go").isEmpty()) delay(10)
        }
        job.cancelAndJoin()

        assertEquals(1, harness.fake.written.count { it == "stop" })

        // The engine must be free for the next search.
        harness.fake.waitForStop = false
        val next = withTimeout(2_000) {
            harness.manager.bestMove(startFen, SearchLimits(depth = 5))
        }
        assertEquals(BestMoveResult.Move("e2e4", "c7c5"), next)
        harness.manager.stop()
    }

    @Test
    fun processDeathMidSearchReportsErrorAndAllowsRestart() = runBlocking {
        val harness = Harness(searchTimeoutMillis = 10_000)
        harness.fake.waitForStop = true
        harness.manager.start()

        val pending = async(Dispatchers.Default) {
            harness.manager.bestMove(startFen, SearchLimits(depth = 20))
        }
        withTimeout(2_000) {
            while (harness.fake.commands("go").isEmpty()) delay(10)
        }
        harness.fake.die()

        val result = withTimeout(5_000) { pending.await() }
        val failure = assertIs<BestMoveResult.Failure>(result)
        assertTrue(failure.message.contains("stopped"), failure.message)
        assertFalse(harness.manager.isRunning)

        // A new start must work, with a fresh process.
        harness.fake = FakeEngineProcess()
        harness.manager.start()
        assertTrue(harness.manager.isRunning)
        val next = withTimeout(2_000) {
            harness.manager.bestMove(startFen, SearchLimits(depth = 3))
        }
        assertEquals(BestMoveResult.Move("e2e4", "c7c5"), next)
        harness.manager.stop()
    }

    @Test
    fun setStrengthClampsTheElo() = runBlocking {
        val harness = Harness()
        harness.manager.start()

        harness.fake.written.clear()
        harness.manager.setStrength(500)
        assertEquals(
            listOf(
                "setoption name UCI_LimitStrength value true",
                "isready",
                "setoption name UCI_Elo value 1320",
                "isready",
            ),
            harness.fake.written,
        )

        harness.fake.written.clear()
        harness.manager.setStrength(9_999)
        assertTrue(harness.fake.written.contains("setoption name UCI_Elo value 3190"))

        harness.fake.written.clear()
        harness.manager.setStrength(2_000)
        assertTrue(harness.fake.written.contains("setoption name UCI_Elo value 2000"))

        harness.fake.written.clear()
        harness.manager.setStrength(null)
        assertEquals(
            listOf("setoption name UCI_LimitStrength value false", "isready"),
            harness.fake.written,
        )
        harness.manager.stop()
    }

    @Test
    fun analyzeEmitsInfoLinesInOrder() = runBlocking {
        val harness = Harness()
        harness.fake.infoLines = listOf(
            "info depth 1 seldepth 1 multipv 1 score cp 30 nodes 20 nps 20000 hashfull 0 tbhits 0 time 1 pv d2d4",
            "info depth 2 seldepth 3 multipv 1 score cp 29 nodes 148 nps 148000 hashfull 0 tbhits 0 time 1 pv e2e4",
            "info depth 3 seldepth 5 multipv 1 score cp 22 nodes 1128 nps 225600 hashfull 0 tbhits 0 time 5 pv e2e4 g8f6 b1c3",
        )
        harness.manager.start()

        val infos = withTimeout(2_000) {
            harness.manager.analyze(startFen, depth = 3, multiPv = 1).toList()
        }

        assertEquals(listOf(1, 2, 3), infos.map { it.depth })
        assertEquals(
            listOf(UciScore.Centipawns(30), UciScore.Centipawns(29), UciScore.Centipawns(22)),
            infos.map { it.score },
        )
        assertEquals(listOf("e2e4", "g8f6", "b1c3"), infos[2].pv)
        assertTrue(harness.fake.written.contains("setoption name MultiPV value 1"))
        assertTrue(harness.fake.written.contains("go depth 3"))
        harness.manager.stop()
    }

    @Test
    fun cancelAnalyzeSendsStop() = runBlocking {
        val harness = Harness()
        harness.fake.waitForStop = true
        harness.manager.start()

        val collector = launch(Dispatchers.Default) {
            harness.manager.analyze(startFen, depth = 20, multiPv = 2).collect { }
        }
        withTimeout(2_000) {
            while (harness.fake.commands("go").isEmpty()) delay(10)
        }
        collector.cancelAndJoin()

        assertTrue(harness.fake.written.contains("setoption name MultiPV value 2"))
        assertTrue(harness.fake.written.contains("go depth 20"))
        assertEquals(1, harness.fake.written.count { it == "stop" })
        harness.manager.stop()
    }

    @Test
    fun searchLimitsBuildTheGoCommand() {
        assertEquals("go depth 12", SearchLimits(depth = 12).toGoCommand())
        assertEquals("go movetime 250", SearchLimits(moveTimeMs = 250).toGoCommand())
        assertEquals("go nodes 1000", SearchLimits(nodes = 1000).toGoCommand())
        assertEquals(
            "go depth 5 movetime 100 nodes 1000",
            SearchLimits(depth = 5, moveTimeMs = 100, nodes = 1000).toGoCommand(),
        )
    }

    @Test
    fun searchLimitsNeedOneValue() {
        val error = runCatching { SearchLimits() }.exceptionOrNull()
        assertIs<IllegalArgumentException>(error)
        assertTrue(error.message!!.contains("at least one"))
    }

    @Test
    fun candidateMovesReturnsSortedTopLinesAndRestoresMultiPv() = runBlocking {
        val harness = Harness()
        harness.fake.infoLines = listOf(
            "info depth 5 seldepth 5 multipv 1 score cp 20 nodes 10 nps 1000 hashfull 0 tbhits 0 time 1 pv d2d4 d7d5",
            "info depth 5 seldepth 5 multipv 2 score cp 10 nodes 10 nps 1000 hashfull 0 tbhits 0 time 1 pv g1f3 g8f6",
            "info depth 5 seldepth 5 multipv 3 score mate 2 nodes 10 nps 1000 hashfull 0 tbhits 0 time 1 pv h5f7 e8f7",
            "info depth 6 seldepth 6 multipv 1 score cp 25 nodes 10 nps 1000 hashfull 0 tbhits 0 time 1 pv e2e4 e7e5",
            "info depth 6 seldepth 6 multipv 2 score cp 20 nodes 10 nps 1000 hashfull 0 tbhits 0 time 1 pv d2d4 d7d5",
        )
        harness.fake.bestMoveLine = "bestmove e2e4"
        harness.manager.start()

        val moves = withTimeout(2_000) {
            harness.manager.candidateMoves(startFen, SearchLimits(depth = 6), multiPv = 3)
        }

        assertEquals(listOf("h5f7", "e2e4", "d2d4"), moves.map { it.uci })
        val best = moves[0]
        assertEquals(2, best.mateIn)
        assertEquals(null, best.scoreCp)
        assertEquals(5, best.depth)
        assertEquals(listOf("h5f7", "e8f7"), best.pv)
        assertEquals(25, moves[1].scoreCp)
        assertEquals(6, moves[1].depth)
        assertEquals(20, moves[2].scoreCp)
        assertEquals(
            listOf("d2d4", "d7d5"),
            moves[2].pv,
        )

        val multiLines = harness.fake.written.filter { it.startsWith("setoption name MultiPV") }
        assertEquals(
            listOf(
                "setoption name MultiPV value 3",
                "setoption name MultiPV value 1",
            ),
            multiLines,
        )
        val goIndex = harness.fake.written.indexOf("go depth 6")
        val restoreIndex = harness.fake.written.indexOfLast { it == "setoption name MultiPV value 1" }
        assertTrue(goIndex in 0 until restoreIndex)
        harness.manager.stop()
    }

    @Test
    fun cancelCandidateMovesRestoresMultiPv() = runBlocking {
        val harness = Harness()
        harness.fake.waitForStop = true
        harness.manager.start()

        val job = launch(Dispatchers.Default) {
            runCatching { harness.manager.candidateMoves(startFen, SearchLimits(depth = 20), multiPv = 4) }
        }
        withTimeout(2_000) {
            while (harness.fake.commands("go").isEmpty()) delay(10)
        }
        job.cancelAndJoin()

        assertTrue(harness.fake.written.contains("setoption name MultiPV value 4"))
        assertEquals(
            "setoption name MultiPV value 1",
            harness.fake.written.last { it.startsWith("setoption name MultiPV") },
        )
        harness.manager.stop()
    }

    @Test
    fun failedCandidateMovesRestoresMultiPv() = runBlocking {
        val harness = Harness(searchTimeoutMillis = 200)
        harness.fake.waitForStop = true
        harness.manager.start()

        val error = runCatching {
            harness.manager.candidateMoves(startFen, SearchLimits(depth = 20), multiPv = 3)
        }.exceptionOrNull()
        assertIs<EngineException>(error)
        assertTrue(harness.fake.written.contains("setoption name MultiPV value 3"))
        assertEquals(
            "setoption name MultiPV value 1",
            harness.fake.written.last { it.startsWith("setoption name MultiPV") },
        )
        harness.manager.stop()
    }
}
