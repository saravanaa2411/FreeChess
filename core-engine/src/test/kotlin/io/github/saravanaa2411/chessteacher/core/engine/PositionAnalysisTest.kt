package io.github.saravanaa2411.chessteacher.core.engine

import io.github.saravanaa2411.chessteacher.core.chess.GameState
import io.github.saravanaa2411.chessteacher.core.engine.uci.UciScore
import io.github.saravanaa2411.chessteacher.core.engine.uci.UciScores
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class PositionAnalysisTest {

    private val startFen = GameState.START_FEN
    private val afterE4Fen = "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq - 0 1"

    /** A manager on test dispatchers with a fake clock that moves forward on each call. */
    private fun managerFor(
        engine: EngineProcess,
        scheduler: TestCoroutineScheduler,
        searchTimeoutMillis: Long = 60_000,
        clock: (() -> Long)? = null,
    ): EngineManager {
        var tick = 0L
        return EngineManager(
            createProcess = { engine },
            ioDispatcher = StandardTestDispatcher(scheduler),
            handshakeTimeoutMillis = 10_000,
            searchTimeoutMillis = searchTimeoutMillis,
            clock = clock ?: { tick += 200; tick },
        )
    }

    private fun request(fen: String, lines: Int = 3, depth: Int = 6) =
        AnalysisRequest(fen = fen, limits = SearchLimits(depth = depth), lines = lines)

    /** The last value sent for one engine option. */
    private fun lastOption(fake: FakeEngineProcess, name: String): String? {
        val prefix = "setoption name $name value "
        return fake.written.lastOrNull { it.startsWith(prefix) }?.removePrefix(prefix)
    }

    @Test
    fun topThreeLinesComeBackInRankOrder() = runTest {
        val fake = FakeEngineProcess()
        fake.infoLines = listOf(
            "info depth 6 seldepth 6 multipv 3 score cp 15 nodes 30 nps 1000 time 1 pv g1f3 g8f6",
            "info depth 6 seldepth 6 multipv 1 score cp 35 nodes 30 nps 1000 time 1 pv e2e4 e7e5",
            "info depth 6 seldepth 6 multipv 2 score cp 25 nodes 30 nps 1000 time 1 pv d2d4 d7d5",
        )
        fake.bestMoveLine = "bestmove e2e4 ponder e7e5"
        val manager = managerFor(fake, testScheduler)
        manager.start()

        val updates = manager.analyzePosition(request(startFen, lines = 3)).toList()

        val done = assertIs<AnalysisUpdate.Done>(updates.last())
        assertEquals(PositionFlag.NONE, done.flag)
        assertEquals("e2e4", done.bestMove)
        assertEquals(listOf(1, 2, 3), done.lines.map { it.rank })
        assertEquals(listOf("e2e4", "d2d4", "g1f3"), done.lines.map { it.firstMove })
        assertEquals(
            listOf(
                AnalysisScore.Centipawns(35),
                AnalysisScore.Centipawns(25),
                AnalysisScore.Centipawns(15),
            ),
            done.lines.map { it.score },
        )
        assertEquals(listOf("e2e4", "e7e5"), done.lines[0].pv)
        assertEquals(6, done.lines[0].depth)

        val goIndex = fake.written.indexOf("go depth 6")
        assertTrue(goIndex > 0)
        assertTrue(fake.written.indexOf("setoption name UCI_LimitStrength value false") in 0 until goIndex)
        assertTrue(fake.written.indexOf("setoption name Skill Level value 20") in 0 until goIndex)
        assertTrue(fake.written.indexOf("setoption name MultiPV value 3") in 0 until goIndex)
        manager.stop()
    }

    @Test
    fun fewerLinesThanRequestedReturnWhatExists() = runTest {
        val fake = FakeEngineProcess()
        fake.infoLines = listOf(
            "info depth 4 multipv 1 score cp 20 nodes 10 nps 1000 time 1 pv e2e4",
            "info depth 4 multipv 2 score cp 10 nodes 10 nps 1000 time 1 pv d2d4",
        )
        val manager = managerFor(fake, testScheduler)
        manager.start()

        val updates = manager.analyzePosition(request(startFen, lines = 3)).toList()

        val done = assertIs<AnalysisUpdate.Done>(updates.last())
        assertEquals(listOf(1, 2), done.lines.map { it.rank })
        assertEquals(listOf("e2e4", "d2d4"), done.lines.map { it.firstMove })
        assertTrue(fake.written.contains("setoption name MultiPV value 3"))
        manager.stop()
    }

    @Test
    fun scoresAreFlippedToWhitesPointOfViewWhenBlackMoves() = runTest {
        val fake = FakeEngineProcess()
        fake.infoLines = listOf(
            "info depth 5 multipv 1 score cp 40 nodes 100 nps 1000 time 1 pv e7e5 g1f3",
            "info depth 5 multipv 2 score cp -20 nodes 100 nps 1000 time 1 pv c7c5 g1f3",
        )
        fake.bestMoveLine = "bestmove e7e5"
        val manager = managerFor(fake, testScheduler)
        manager.start()

        val done = assertIs<AnalysisUpdate.Done>(
            manager.analyzePosition(request(afterE4Fen, lines = 2)).toList().last(),
        )

        assertEquals(AnalysisScore.Centipawns(-40), done.lines[0].score)
        assertEquals(AnalysisScore.Centipawns(20), done.lines[1].score)
        assertEquals(-40, (done.lines[0].score as AnalysisScore.Centipawns).cp)
        assertEquals(
            UciScores.winProbabilityForWhite(-40),
            done.lines[0].winProbabilityForWhite!!,
            1e-12,
        )
        assertEquals(
            UciScores.winProbabilityForWhite(20),
            done.lines[1].winProbabilityForWhite!!,
            1e-12,
        )
        manager.stop()
    }

    @Test
    fun mateScoreStaysAsMateForWhiteAndFlipsForBlack() = runTest {
        val whiteFake = FakeEngineProcess()
        whiteFake.infoLines = listOf(
            "info depth 8 multipv 1 score mate 3 nodes 10 nps 1000 time 1 pv e2e4 e7e5 d1h5",
        )
        whiteFake.bestMoveLine = "bestmove e2e4"
        val whiteManager = managerFor(whiteFake, testScheduler)
        whiteManager.start()

        val whiteLine = assertIs<AnalysisUpdate.Done>(
            whiteManager.analyzePosition(request(startFen, lines = 1)).toList().last(),
        ).lines.single()
        assertEquals(AnalysisScore.Mate(3), whiteLine.score)
        assertEquals(
            UciScores.winProbabilityForWhite(UciScore.Mate(3), whiteToMove = true)!!,
            whiteLine.winProbabilityForWhite!!,
            1e-12,
        )
        whiteManager.stop()

        val blackFake = FakeEngineProcess()
        blackFake.infoLines = listOf(
            "info depth 8 multipv 1 score mate 2 nodes 10 nps 1000 time 1 pv e7e5 d1h5",
        )
        blackFake.bestMoveLine = "bestmove e7e5"
        val blackManager = managerFor(blackFake, testScheduler)
        blackManager.start()

        val blackLine = assertIs<AnalysisUpdate.Done>(
            blackManager.analyzePosition(request(afterE4Fen, lines = 1)).toList().last(),
        ).lines.single()
        assertEquals(AnalysisScore.Mate(-2), blackLine.score)
        assertEquals(
            UciScores.winProbabilityForWhite(UciScore.Mate(2), whiteToMove = false)!!,
            blackLine.winProbabilityForWhite!!,
            1e-12,
        )
        blackManager.stop()
    }

    @Test
    fun progressDepthsIncreaseAndStartAtDepthOne() = runTest {
        val fake = FakeEngineProcess()
        fake.infoLines = listOf(
            "info depth 1 multipv 1 score cp 20 nodes 10 nps 1000 time 1 pv e2e4",
            "info depth 2 multipv 1 score cp 25 nodes 50 nps 1000 time 2 pv e2e4 e7e5",
            "info depth 3 multipv 1 score cp 30 nodes 200 nps 1000 time 3 pv e2e4 e7e5 g1f3",
        )
        fake.bestMoveLine = "bestmove e2e4"
        val manager = managerFor(fake, testScheduler)
        manager.start()

        val updates = manager.analyzePosition(request(startFen, lines = 1)).toList()

        val progress = updates.filterIsInstance<AnalysisUpdate.Progress>()
        assertEquals(listOf(1, 2, 3), progress.map { it.depth })
        val first = assertIs<AnalysisUpdate.Progress>(updates.first())
        assertEquals(1, first.depth)
        assertEquals(10L, first.nodes)
        assertEquals(1000L, first.nodesPerSecond)
        assertEquals("e2e4", first.lines.single().firstMove)
        assertEquals(2, progress[1].lines.single().depth)

        val done = assertIs<AnalysisUpdate.Done>(updates.last())
        assertEquals(3, done.lines.single().depth)
        assertEquals(AnalysisScore.Centipawns(30), done.lines.single().score)
        manager.stop()
    }

    @Test
    fun repeatedProgressIsThrottledWhileTheFirstUpdateArrivesAtOnce() = runTest {
        val fake = FakeEngineProcess()
        fake.infoLines = listOf(
            "info depth 1 multipv 1 score cp 20 nodes 10 nps 1000 time 1 pv e2e4",
            "info depth 2 multipv 1 score cp 25 nodes 50 nps 1000 time 2 pv e2e4 e7e5",
            "info depth 3 multipv 1 score cp 30 nodes 200 nps 1000 time 3 pv e2e4 e7e5 g1f3",
        )
        fake.bestMoveLine = "bestmove e2e4"
        // The clock does not move, so only the first progress update can pass.
        val manager = managerFor(fake, testScheduler, clock = { 0L })
        manager.start()

        val updates = manager.analyzePosition(request(startFen, lines = 1)).toList()

        assertEquals(2, updates.size, "Updates: $updates")
        val progress = assertIs<AnalysisUpdate.Progress>(updates.first())
        assertEquals(1, progress.depth)
        val done = assertIs<AnalysisUpdate.Done>(updates.last())
        assertEquals(3, done.lines.single().depth)
        manager.stop()
    }

    @Test
    fun staleInfoLinesBeforeReadyOkAreIgnored() = runTest {
        val fake = FakeEngineProcess()
        val manager = managerFor(fake, testScheduler)
        manager.start()
        fake.staleLinesBeforeReady = listOf(
            "info depth 9 multipv 1 score cp 900 nodes 1 nps 1 time 1 pv a2a3",
            "info depth 9 multipv 2 score cp 800 nodes 1 nps 1 time 1 pv h2h3",
        )
        fake.infoLines = listOf(
            "info depth 2 multipv 1 score cp 20 nodes 10 nps 1000 time 1 pv e2e4",
        )
        fake.bestMoveLine = "bestmove e2e4"

        val updates = manager.analyzePosition(request(startFen, lines = 2)).toList()

        val done = assertIs<AnalysisUpdate.Done>(updates.last())
        assertEquals(1, done.lines.size)
        assertEquals("e2e4", done.lines.single().firstMove)
        assertEquals(AnalysisScore.Centipawns(20), done.lines.single().score)
        assertEquals(2, done.lines.single().depth)
        val seenMoves = updates.filterIsInstance<AnalysisUpdate.Progress>()
            .flatMap { it.lines }
            .map { it.firstMove }
        assertFalse("a2a3" in seenMoves, "Stale moves seen: $seenMoves")
        assertFalse("h2h3" in seenMoves, "Stale moves seen: $seenMoves")
        manager.stop()
    }

    @Test
    fun botStrengthAndMultiPvAreRestoredAfterSuccess() = runTest {
        val fake = FakeEngineProcess()
        fake.infoLines = listOf("info depth 4 multipv 1 score cp 12 nodes 10 nps 1000 time 1 pv e2e4")
        fake.bestMoveLine = "bestmove e2e4"
        val manager = managerFor(fake, testScheduler)
        manager.start()
        manager.setStrength(1500)
        manager.setOption("Skill Level", "20")

        manager.analyzePosition(request(startFen, lines = 3)).toList()

        val goIndex = fake.written.indexOf("go depth 6")
        assertTrue(fake.written.indexOf("setoption name UCI_LimitStrength value false") in 0 until goIndex)
        assertTrue(fake.written.indexOf("setoption name Skill Level value 20") in 0 until goIndex)
        assertTrue(fake.written.indexOf("setoption name MultiPV value 3") in 0 until goIndex)
        assertEquals("true", lastOption(fake, "UCI_LimitStrength"))
        assertEquals("1500", lastOption(fake, "UCI_Elo"))
        assertEquals("20", lastOption(fake, "Skill Level"))
        assertEquals("1", lastOption(fake, "MultiPV"))
        manager.stop()
    }

    @Test
    fun twoAnalysesInARow() = runTest {
        val fake = FakeEngineProcess()
        fake.infoLines = listOf("info depth 3 multipv 1 score cp 10 nodes 5 nps 1000 time 1 pv e2e4")
        fake.bestMoveLine = "bestmove e2e4"
        val manager = managerFor(fake, testScheduler)
        manager.start()

        val first = assertIs<AnalysisUpdate.Done>(
            manager.analyzePosition(request(startFen, lines = 1, depth = 6)).toList().last(),
        )
        fake.infoLines = listOf("info depth 4 multipv 1 score cp -5 nodes 5 nps 1000 time 1 pv d2d4")
        fake.bestMoveLine = "bestmove d2d4"
        val second = assertIs<AnalysisUpdate.Done>(
            manager.analyzePosition(
                AnalysisRequest(startFen, SearchLimits(moveTimeMs = 250), lines = 2),
            ).toList().last(),
        )

        assertEquals("e2e4", first.bestMove)
        assertEquals("d2d4", second.bestMove)
        assertEquals(listOf("go depth 6", "go movetime 250"), fake.commands("go"))
        assertEquals("1", lastOption(fake, "MultiPV"))
        assertEquals("false", lastOption(fake, "UCI_LimitStrength"))
        manager.stop()
    }

    @Test
    fun cancelSendsStopRestoresSkillAndLeavesTheEngineReady() = runTest {
        val fake = FakeEngineProcess()
        fake.waitForStop = true
        val manager = managerFor(fake, testScheduler)
        manager.start()
        manager.setStrength(null)
        manager.setOption("Skill Level", "3")
        val updates = mutableListOf<AnalysisUpdate>()

        val collector = launch {
            manager.analyzePosition(request(startFen, lines = 3, depth = 20)).collect { updates += it }
        }
        launch {
            while (fake.commands("go").isEmpty()) yield()
            collector.cancel()
        }
        advanceUntilIdle()

        assertTrue(collector.isCancelled)
        assertTrue(updates.isEmpty(), "Updates after cancel: $updates")
        assertTrue(fake.written.contains("go depth 20"))
        assertEquals(1, fake.written.count { it == "stop" })
        assertTrue(
            fake.written.indexOf("setoption name Skill Level value 20") in 0 until
                fake.written.indexOf("go depth 20"),
        )
        assertEquals("false", lastOption(fake, "UCI_LimitStrength"))
        assertEquals("3", lastOption(fake, "Skill Level"))
        assertEquals("1", lastOption(fake, "MultiPV"))

        // The engine must be free for the next search.
        fake.waitForStop = false
        fake.infoLines = listOf("info depth 2 multipv 1 score cp 15 nodes 10 nps 1000 time 1 pv e2e4")
        fake.bestMoveLine = "bestmove e2e4"
        val next = assertIs<AnalysisUpdate.Done>(
            manager.analyzePosition(request(startFen, lines = 1)).toList().last(),
        )
        assertEquals("e2e4", next.bestMove)
        assertEquals(AnalysisScore.Centipawns(15), next.lines.single().score)
        manager.stop()
    }

    @Test
    fun searchTimeoutGivesFailedAndRestoresStrength() = runTest {
        val fake = FakeEngineProcess()
        fake.waitForStop = true
        val manager = managerFor(fake, testScheduler, searchTimeoutMillis = 100)
        manager.start()
        manager.setStrength(1500)
        manager.setOption("Skill Level", "20")
        fake.written.clear()

        val updates = manager.analyzePosition(request(startFen, lines = 3, depth = 20)).toList()

        val failed = assertIs<AnalysisUpdate.Failed>(updates.last())
        assertTrue(failed.message.contains("bestmove"), failed.message)
        assertTrue(updates.none { it is AnalysisUpdate.Done })
        assertTrue(fake.written.contains("stop"))
        assertEquals("true", lastOption(fake, "UCI_LimitStrength"))
        assertEquals("1500", lastOption(fake, "UCI_Elo"))
        assertEquals("20", lastOption(fake, "Skill Level"))
        assertEquals("1", lastOption(fake, "MultiPV"))
        manager.stop()
    }

    @Test
    fun engineDeathMidSearchGivesFailed() = runTest {
        val fake = FakeEngineProcess()
        fake.waitForStop = true
        val manager = managerFor(fake, testScheduler)
        manager.start()
        val updates = mutableListOf<AnalysisUpdate>()

        launch {
            manager.analyzePosition(request(startFen, lines = 1, depth = 20)).collect { updates += it }
        }
        launch {
            while (fake.commands("go").isEmpty()) yield()
            fake.die()
        }
        advanceUntilIdle()

        val failed = assertIs<AnalysisUpdate.Failed>(updates.last())
        assertTrue(failed.message.contains("stopped"), failed.message)
        assertFalse(manager.isRunning)
    }
}
