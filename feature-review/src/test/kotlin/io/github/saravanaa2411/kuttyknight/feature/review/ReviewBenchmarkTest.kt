package io.github.saravanaa2411.kuttyknight.feature.review

import io.github.saravanaa2411.kuttyknight.core.data.game.GameOutcome
import io.github.saravanaa2411.kuttyknight.core.data.game.SavedGame
import io.github.saravanaa2411.kuttyknight.core.data.review.ReviewRepository
import io.github.saravanaa2411.kuttyknight.core.data.review.GameReview
import io.github.saravanaa2411.kuttyknight.core.data.review.ReviewPly
import io.github.saravanaa2411.kuttyknight.core.engine.EngineManager
import io.github.saravanaa2411.kuttyknight.core.engine.EngineMemory
import io.github.saravanaa2411.kuttyknight.core.engine.FakeEngineProcess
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

@OptIn(ExperimentalCoroutinesApi::class)
class ReviewBenchmarkTest {

    private class FakeClock {
        @Volatile
        var nowNanos: Long = 0L

        fun advance(millis: Long) {
            nowNanos += millis * 1_000_000L
        }

        fun read(): Long = nowNanos
    }

    private class FakeStallMonitor(private val summary: StallSummary) : StallMonitor {
        var started = false
        var stopped = false
        override fun start() {
            started = true
        }

        override fun stop(): StallSummary {
            stopped = true
            return summary
        }
    }

    /** A repository that must never be touched by the benchmark. It is only here to check that. */
    private class RecordingReviewRepository : ReviewRepository {
        var calls = 0
        override suspend fun list(gameId: Long): List<GameReview> {
            calls++
            return emptyList()
        }

        override suspend fun load(gameId: Long, speed: String): GameReview? {
            calls++
            return null
        }

        override suspend fun saveMeta(
            gameId: Long,
            speed: String,
            moveCount: Int,
            pliesDone: Int,
            nodesPerSecond: Long?,
            completed: Boolean,
        ) {
            calls++
        }

        override suspend fun savePly(ply: ReviewPly) {
            calls++
        }

        override suspend fun delete(gameId: Long, speed: String) {
            calls++
        }

        override suspend fun latestNodesPerSecond(): Long? {
            calls++
            return null
        }
    }

    private fun environment() = ReviewReportEnvironment(
        appVersion = "0.1.0",
        gitCommit = "abc1234",
        phoneModel = "Pixel Test",
        androidVersion = "Android 14 (API 34)",
        cores = 8,
        ramBytes = 6L * 1024 * 1024 * 1024,
    )

    private fun fakeClockEngine(clock: FakeClock): FakeEngineProcess {
        val fake = FakeEngineProcess()
        fake.infoLinesForPosition = {
            clock.advance(50)
            listOf("info depth 6 multipv 1 score cp 10 nodes 100 nps 1000 time 1 pv e2e4")
        }
        return fake
    }

    private fun await(what: String, timeoutMillis: Long = 5_000, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMillis
        while (System.currentTimeMillis() < deadline) {
            if (condition()) return
            Thread.sleep(10)
        }
        fail("Timed out waiting until $what")
    }

    @Test
    fun benchmarkGameIsFortyMovesOrEightyPlies() {
        val positions = reviewPositions(BENCHMARK_GAME_PGN)
        assertNotNull(positions)
        assertEquals(80, positions!!.moveCount)
        assertEquals(81, positions.fens.size)
    }

    @Test
    fun benchmarkRunsEightyOneSearchesRestoresSettingsAndShowsTheReport() {
        val clock = FakeClock()
        val fake = fakeClockEngine(clock)
        val stall = FakeStallMonitor(StallSummary(count = 1, longestMs = 800))
        val dispatcher = UnconfinedTestDispatcher()
        val manager = EngineManager(
            createProcess = { fake },
            ioDispatcher = dispatcher,
            handshakeTimeoutMillis = 2_000,
            searchTimeoutMillis = 5_000,
        )
        val controller = ReviewBenchmarkController(
            manager = manager,
            environment = environment(),
            dispatcher = dispatcher,
            clockNanos = clock::read,
            newStallMonitor = { stall },
            engineMemoryReader = { 64L * 1024 * 1024 },
        )
        controller.selectSpeed(ReviewSpeed.QUICK)

        controller.start()

        val state = controller.uiState.value
        assertFalse(state.running)
        assertFalse(state.failed)
        assertFalse("The screen-on flag is released after success", state.keepScreenOn)
        assertEquals(80, state.total)
        assertEquals(80, state.done)
        assertTrue("The stall monitor ran", stall.started && stall.stopped)
        val text = state.report!!
        assertTrue(text, text.contains("Mode: benchmark, built-in 40-move game"))
        assertTrue(text, text.contains("Status: done"))
        assertTrue(text, text.contains("App: 0.1.0 (commit abc1234)"))
        assertTrue(text, text.contains("Phone: Pixel Test"))
        assertTrue(text, text.contains("Android: Android 14 (API 34)"))
        assertTrue(text, text.contains("CPU cores: 8"))
        assertTrue(text, text.contains("RAM: 6.0 GB"))
        assertTrue(text, text.contains("Engine: threads 4, hash 16 MB"))
        assertTrue(text, text.contains("Speed: quick (depth 8, time cap 250 ms)"))
        assertTrue(text, text.contains("Positions: 81 total, 81 searched, 0 resumed from saved"))
        assertTrue(text, text.contains("Interruptions: 0 background, 0 resume"))
        assertTrue(text, text.contains("Main-thread stalls over 700 ms: 1 (longest 800 ms)"))
        assertTrue(text, text.contains("Engine memory: 64.0 MB"))
        assertTrue(text, text.contains("Engine programs alive: 0"))

        val searches = fake.commands("go")
        // Two of the 81 positions are forced, so the engine searches 79 of them.
        assertEquals(79, searches.size)
        assertTrue(searches.all { it == "go depth 8 movetime 250" })
        // The benchmark used the review threads, then put the play settings back.
        val written = fake.written.toList()
        assertTrue(written.contains("setoption name Threads value 4"))
        assertEquals(
            "setoption name Threads value 1",
            written.last { it.startsWith("setoption name Threads") },
        )
        assertEquals(
            "setoption name Hash value 16",
            written.last { it.startsWith("setoption name Hash") },
        )
        assertTrue("The engine is stopped afterwards", fake.commands("quit").isNotEmpty())
        assertFalse(fake.isAliveNow)
    }

    @Test
    fun oneThreadBenchmarkUsesOneThreadAndStillRestoresSettings() {
        val clock = FakeClock()
        val fake = fakeClockEngine(clock)
        val dispatcher = UnconfinedTestDispatcher()
        val manager = EngineManager(
            createProcess = { fake },
            ioDispatcher = dispatcher,
            handshakeTimeoutMillis = 2_000,
            searchTimeoutMillis = 5_000,
        )
        val controller = ReviewBenchmarkController(
            manager = manager,
            environment = environment(),
            dispatcher = dispatcher,
            clockNanos = clock::read,
        )
        controller.selectSpeed(ReviewSpeed.NORMAL)
        controller.setSingleThread(true)

        controller.start()

        val state = controller.uiState.value
        assertFalse(state.running)
        val text = state.report!!
        assertTrue(text, text.contains("Engine: threads 1, hash 16 MB"))
        assertTrue(text, text.contains("Speed: normal (depth 12, time cap 600 ms)"))
        val written = fake.written.toList()
        assertFalse("No 4-thread option in a 1-thread run", written.contains("setoption name Threads value 4"))
        assertEquals(
            "setoption name Threads value 1",
            written.last { it.startsWith("setoption name Threads") },
        )
        assertEquals(
            "setoption name Hash value 16",
            written.last { it.startsWith("setoption name Hash") },
        )
    }

    @Test
    fun cancelledBenchmarkReportsThePartialRunRestoresSettingsAndReleasesScreenOn() {
        val clock = FakeClock()
        val fake = fakeClockEngine(clock)
        val fakeManager = EngineManager(
            createProcess = { fake },
            ioDispatcher = Dispatchers.IO,
            handshakeTimeoutMillis = 2_000,
            searchTimeoutMillis = 5_000,
        )
        val controller = ReviewBenchmarkController(
            manager = fakeManager,
            environment = environment(),
            dispatcher = Dispatchers.IO,
            clockNanos = clock::read,
        )
        fake.searchesBeforeHanging = 2

        controller.start()
        await("the benchmark hangs on the third search") {
            controller.uiState.value.running && fake.commands("go").size >= 3
        }
        assertTrue(controller.uiState.value.keepScreenOn)

        controller.cancel()

        await("the cancelled benchmark stops") { !controller.uiState.value.running }
        val state = controller.uiState.value
        assertFalse("The screen-on flag is released after cancel", state.keepScreenOn)
        assertFalse(state.failed)
        val text = state.report!!
        assertTrue(text, text.contains("Status: cancelled"))
        assertTrue(text, text.contains("Positions: 81 total, 2 searched, 0 resumed from saved"))
        // Two finished searches and the cancelled third one, 50 ms each.
        assertTrue(text, text.contains("Total time: 0.15 s"))
        val written = fake.written.toList()
        assertEquals(
            "Threads are restored after a cancel",
            "setoption name Threads value 1",
            written.last { it.startsWith("setoption name Threads") },
        )
        assertEquals(
            "Hash is restored after a cancel",
            "setoption name Hash value 16",
            written.last { it.startsWith("setoption name Hash") },
        )
        assertTrue("The engine is stopped after a cancel", fake.commands("quit").isNotEmpty())
        assertFalse(fake.isAliveNow)
    }

    @Test
    fun failedBenchmarkReportsFailureRestoresSettingsAndReleasesScreenOn() {
        val fake = FakeEngineProcess()
        // The engine stays alive and never answers: the search times out and fails.
        fake.waitForStop = true
        val manager = EngineManager(
            createProcess = { fake },
            ioDispatcher = Dispatchers.IO,
            handshakeTimeoutMillis = 2_000,
            searchTimeoutMillis = 80,
        )
        val controller = ReviewBenchmarkController(
            manager = manager,
            environment = environment(),
            dispatcher = Dispatchers.IO,
        )

        controller.start()

        await("the benchmark fails") { !controller.uiState.value.running && controller.uiState.value.report != null }
        val state = controller.uiState.value
        assertTrue(state.failed)
        assertFalse("The screen-on flag is released after a failure", state.keepScreenOn)
        val text = state.report!!
        assertTrue(text, text.contains("Status: failed"))
        val written = fake.written.toList()
        assertEquals(
            "Threads are restored after a failure",
            "setoption name Threads value 1",
            written.last { it.startsWith("setoption name Threads") },
        )
        assertEquals(
            "Hash is restored after a failure",
            "setoption name Hash value 16",
            written.last { it.startsWith("setoption name Hash") },
        )
        assertTrue("The engine is stopped after a failure", fake.commands("quit").isNotEmpty())
        assertFalse(fake.isAliveNow)
    }

    @Test
    fun benchmarkNeverTouchesSavedReviewsOrGames() {
        val clock = FakeClock()
        val fake = fakeClockEngine(clock)
        val dispatcher = UnconfinedTestDispatcher()
        val manager = EngineManager(
            createProcess = { fake },
            ioDispatcher = dispatcher,
            handshakeTimeoutMillis = 2_000,
            searchTimeoutMillis = 5_000,
        )
        val repository = RecordingReviewRepository()
        val controller = ReviewBenchmarkController(
            manager = manager,
            environment = environment(),
            dispatcher = dispatcher,
            clockNanos = clock::read,
        )

        controller.start()

        assertTrue(controller.uiState.value.report != null)
        // The benchmark only takes the engine; it has no repository, so nothing is saved or read.
        assertEquals(0, repository.calls)
        // The built-in game is not one of the saved games and no review row was written.
        val savedGame = SavedGame(
            id = 1L,
            startedAt = 0L,
            updatedAt = 0L,
            pgn = BENCHMARK_GAME_PGN,
            fen = "",
            humanColor = null,
            level = null,
            outcome = GameOutcome.NO_RESULT,
            title = null,
            moveCount = 80,
        )
        runBlocking { repository.load(savedGame.id, "normal") }
        assertEquals("Only the test's own probe call touched the repository", 1, repository.calls)
        assertEquals(EngineMemory.hashMbFor(environment().ramBytes), 16)
        assertEquals(EngineMemory.PLAY_THREADS, 1)
    }
}
