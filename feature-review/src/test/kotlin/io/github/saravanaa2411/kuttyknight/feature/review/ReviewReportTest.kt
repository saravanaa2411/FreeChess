package io.github.saravanaa2411.kuttyknight.feature.review

import io.github.saravanaa2411.kuttyknight.core.chess.Color
import io.github.saravanaa2411.kuttyknight.core.chess.GameState
import io.github.saravanaa2411.kuttyknight.core.data.game.GameOutcome
import io.github.saravanaa2411.kuttyknight.core.data.game.GameRecord
import io.github.saravanaa2411.kuttyknight.core.data.game.GameRepository
import io.github.saravanaa2411.kuttyknight.core.data.game.SavedGame
import io.github.saravanaa2411.kuttyknight.core.data.review.ReviewPly
import io.github.saravanaa2411.kuttyknight.core.data.review.ReviewRepository
import io.github.saravanaa2411.kuttyknight.core.data.review.ReviewScore
import io.github.saravanaa2411.kuttyknight.core.engine.EngineManager
import io.github.saravanaa2411.kuttyknight.core.engine.FakeEngineProcess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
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
class ReviewReportTest {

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

    private class FakeGameRepository(private val games: Map<Long, SavedGame>) : GameRepository {
        override suspend fun save(id: Long?, record: GameRecord): Long = id ?: 1L
        override suspend fun importGame(record: GameRecord): Long = 1L
        override suspend fun discard(id: Long) = Unit
        override suspend fun unfinished(): SavedGame? = null
        override fun observeGames(): Flow<List<SavedGame>> = flowOf(games.values.toList())
        override suspend fun game(id: Long): SavedGame? = games[id]
        override suspend fun delete(id: Long) = Unit
        override suspend fun abandonUnfinished() = Unit
    }

    private fun savedGame(id: Long, pgn: String): SavedGame {
        val state = GameState.fromPgn(pgn)!!
        return SavedGame(
            id = id,
            startedAt = 1_000L,
            updatedAt = 2_000L,
            pgn = pgn,
            fen = state.toFen(),
            humanColor = Color.WHITE,
            level = 5,
            outcome = GameOutcome.WHITE_WINS,
            title = null,
            moveCount = state.uciHistory.size,
        )
    }

    private fun environment() = reportTestEnvironment()

    private class Harness(
        private val games: List<SavedGame>,
        val fake: FakeEngineProcess = FakeEngineProcess(),
        val reviewRepository: ReviewRepository = InMemoryReviewRepository(),
        val clock: FakeClock = FakeClock(),
        val stall: FakeStallMonitor = FakeStallMonitor(StallSummary(0)),
        dispatcher: kotlinx.coroutines.CoroutineDispatcher = UnconfinedTestDispatcher(),
        searchTimeoutMillis: Long = 5_000,
        private val memoryReader: (Long?) -> Long? = { 48L * 1024 * 1024 },
    ) {
        private val manager = EngineManager(
            createProcess = { fake },
            ioDispatcher = dispatcher,
            handshakeTimeoutMillis = 2_000,
            searchTimeoutMillis = searchTimeoutMillis,
        )
        val viewModel = ReviewViewModel(
            repository = FakeGameRepository(games.associateBy { it.id }),
            reviewRepository = reviewRepository,
            createEngine = { manager },
            dispatcher = dispatcher,
            cores = 8,
            reportEnvironment = reportTestEnvironment(),
            clockNanos = clock::read,
            newStallMonitor = { stall },
            engineMemoryReader = memoryReader,
        )
    }

    private fun await(what: String, timeoutMillis: Long = 5_000, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMillis
        while (System.currentTimeMillis() < deadline) {
            if (condition()) return
            Thread.sleep(10)
        }
        fail("Timed out waiting until $what")
    }

    private companion object {
        fun reportTestEnvironment() = ReviewReportEnvironment(
            appVersion = "0.1.0",
            gitCommit = "abc1234",
            phoneModel = "Pixel Test",
            androidVersion = "Android 14 (API 34)",
            cores = 8,
            ramBytes = 6L * 1024 * 1024 * 1024,
        )
    }

    @Test
    fun reviewRunReportHasTheMeasuredNumbersAndReleasesTheScreenOnFlag() {
        val clock = FakeClock()
        val stall = FakeStallMonitor(StallSummary(count = 1, longestMs = 800))
        val fake = FakeEngineProcess()
        var calls = 0
        val advances = listOf(600L, 100L, 100L, 100L)
        fake.infoLinesForPosition = {
            calls++
            // Call 1 is the analysis on open; calls 2..5 are the four review searches.
            if (calls in 2..5) clock.advance(advances[calls - 2])
            listOf("info depth 6 multipv 1 score cp 10 nodes 900 nps 1500 time 2 pv e2e4")
        }
        val harness = Harness(
            listOf(savedGame(1L, "1. e4 e5 2. Nf3 *")),
            fake = fake,
            clock = clock,
            stall = stall,
        )
        val vm = harness.viewModel
        vm.open(1L)
        assertNull("No report before a run", vm.uiState.value.reviewReport)

        vm.startReview()

        val state = vm.uiState.value
        assertTrue(state.reviewCompleted)
        assertFalse("The screen-on flag is released after the run", state.keepScreenOn)
        assertTrue("The stall monitor ran", stall.started && stall.stopped)
        val report = state.reviewReport
        assertNotNull(report)
        val text = report!!
        assertTrue(text, text.contains("Mode: review"))
        assertTrue(text, text.contains("Status: done"))
        assertTrue(text, text.contains("App: 0.1.0 (commit abc1234)"))
        assertTrue(text, text.contains("Phone: Pixel Test"))
        assertTrue(text, text.contains("Android: Android 14 (API 34)"))
        assertTrue(text, text.contains("CPU cores: 8"))
        assertTrue(text, text.contains("RAM: 6.0 GB"))
        assertTrue(text, text.contains("Engine: threads 4, hash 16 MB"))
        assertTrue(text, text.contains("Speed: normal (depth 12, time cap 600 ms)"))
        assertTrue(text, text.contains("Positions: 4 total, 4 searched, 0 resumed from saved"))
        assertTrue(text, text.contains("Total time: 0.90 s"))
        assertTrue(text, text.contains("Average position: 225 ms"))
        assertTrue(text, text.contains("Slowest position: 600 ms (search 1 of 4)"))
        assertTrue(text, text.contains("Hit time cap: 1 of 4"))
        assertTrue(text, text.contains("Average depth reached: 6"))
        assertTrue(text, text.contains("Nodes per second: 4000 (average per search 1500)"))
        assertTrue(text, text.contains("Engine memory: 48.0 MB"))
        assertTrue(text, text.contains("Interruptions: 0 background, 0 resume"))
        assertTrue(text, text.contains("Main-thread stalls over 700 ms: 1 (longest 800 ms)"))

        // The bot threads come back after the run.
        val written = fake.written.toList()
        assertEquals(
            "setoption name Threads value 1",
            written.last { it.startsWith("setoption name Threads") },
        )

        // Leaving the review screen stops the engine and clears the report.
        vm.close()
        assertTrue("The engine is stopped after leaving the review", fake.commands("quit").isNotEmpty())
        assertFalse("No engine program is alive", fake.isAliveNow)
        assertNull(vm.uiState.value.reviewReport)
        assertFalse(vm.uiState.value.keepScreenOn)
    }

    @Test
    fun reportCountsPositionsResumedFromSavedData() {
        val clock = FakeClock()
        val fake = FakeEngineProcess()
        var calls = 0
        fake.infoLinesForPosition = {
            calls++
            if (calls >= 2) clock.advance(100)
            listOf("info depth 4 multipv 1 score cp 10 nodes 100 nps 1000 time 1 pv e2e4")
        }
        val afterE4 = GameState.startPosition().apply { makeMoveUci("e2e4") }.toFen()
        val repository = InMemoryReviewRepository()
        runBlocking {
            repository.saveMeta(7L, "normal", 3, 1, 1_000L, false)
            repository.savePly(
                ReviewPly(7L, "normal", 1, GameState.START_FEN, "e2e4", "e2e4", ReviewScore(false, 10), ReviewScore(false, -10), null),
            )
            repository.savePly(
                ReviewPly(7L, "normal", 2, afterE4, "e7e5", "e7e5", ReviewScore(false, -10), null, null),
            )
        }
        val harness = Harness(
            listOf(savedGame(7L, "1. e4 e5 2. Nf3 *")),
            fake = fake,
            reviewRepository = repository,
            clock = clock,
            memoryReader = { null },
        )
        val vm = harness.viewModel
        vm.open(7L)

        vm.startReview()

        val text = vm.uiState.value.reviewReport!!
        assertTrue(text, text.contains("Positions: 4 total, 2 searched, 2 resumed from saved"))
        assertTrue(text, text.contains("Total time: 0.20 s"))
        assertTrue(text, text.contains("Average depth reached: 4"))
        assertTrue(text, text.contains("Engine memory: not available"))
    }

    @Test
    fun cancelledReviewReleasesTheScreenOnFlagAndRestoresThreads() {
        val clock = FakeClock()
        val fake = FakeEngineProcess()
        fake.infoLinesForPosition = {
            clock.advance(100)
            listOf("info depth 4 multipv 1 score cp 10 nodes 100 nps 1000 time 1 pv e2e4")
        }
        val repository = InMemoryReviewRepository()
        val harness = Harness(
            listOf(savedGame(1L, "1. e4 e5 2. Nf3 *")),
            fake = fake,
            reviewRepository = repository,
            clock = clock,
            dispatcher = Dispatchers.IO,
        )
        val vm = harness.viewModel
        try {
            vm.open(1L)
            await("the open analysis is done") {
                vm.uiState.value.game != null && fake.commands("go").size >= 1 && !vm.uiState.value.busy
            }
            fake.searchesBeforeHanging = fake.commands("go").size + 1

            vm.startReview()
            await("the review reaches the hanging search") {
                vm.uiState.value.reviewRunning && fake.commands("go").size >= 3
            }
            assertTrue(vm.uiState.value.keepScreenOn)

            vm.cancelReview()

            await("the cancelled run has a report") {
                !vm.uiState.value.reviewRunning && vm.uiState.value.reviewReport != null
            }
            val state = vm.uiState.value
            assertFalse("The screen-on flag is released after cancel", state.keepScreenOn)
            assertTrue(state.reviewReport!!.contains("Status: cancelled"))
            assertTrue(state.reviewReport!!.contains("Positions: 4 total, 1 searched, 0 resumed from saved"))
            // The cancelled job puts the bot threads back while the next analysis starts.
            await("the bot threads come back after a cancel") {
                fake.written.lastOrNull { it.startsWith("setoption name Threads") } ==
                    "setoption name Threads value 1"
            }
        } finally {
            vm.closeAll()
        }
    }

    @Test
    fun failedReviewReleasesTheScreenOnFlagAndRestoresThreads() {
        val fake = FakeEngineProcess()
        // The engine stays alive but never sends "bestmove": every search times out.
        fake.waitForStop = true
        val harness = Harness(
            listOf(savedGame(1L, "1. e4 e5 2. Nf3 *")),
            fake = fake,
            dispatcher = Dispatchers.IO,
            searchTimeoutMillis = 80,
        )
        val vm = harness.viewModel
        try {
            vm.open(1L)
            await("the open analysis fails") { vm.uiState.value.analysisFailed }

            vm.startReview()

            await("the failed run has a report") {
                !vm.uiState.value.reviewRunning && vm.uiState.value.reviewReport != null
            }
            val state = vm.uiState.value
            assertTrue(state.reviewFailed)
            assertFalse("The screen-on flag is released after a failure", state.keepScreenOn)
            val text = state.reviewReport!!
            assertTrue(text, text.contains("Status: failed"))
            assertTrue("The engine stays alive for the restore", fake.isAliveNow)
            assertEquals(
                "The bot threads come back after a failure",
                "setoption name Threads value 1",
                fake.written.last { it.startsWith("setoption name Threads") },
            )
        } finally {
            vm.closeAll()
        }
    }

    @Test
    fun backgroundStopPausesTheReportAndResumeCountsTheInterruption() {
        val clock = FakeClock()
        val fake = FakeEngineProcess()
        fake.infoLinesForPosition = {
            clock.advance(100)
            listOf("info depth 4 multipv 1 score cp 10 nodes 100 nps 1000 time 1 pv e2e4")
        }
        val repository = InMemoryReviewRepository()
        val harness = Harness(
            listOf(savedGame(1L, "1. e4 e5 2. Nf3 *")),
            fake = fake,
            reviewRepository = repository,
            clock = clock,
            dispatcher = Dispatchers.IO,
        )
        val vm = harness.viewModel
        try {
            vm.open(1L)
            await("the open analysis is done") {
                vm.uiState.value.game != null && fake.commands("go").size >= 1 && !vm.uiState.value.busy
            }
            fake.searchesBeforeHanging = fake.commands("go").size + 1
            vm.startReview()
            await("the review reaches the hanging search") {
                vm.uiState.value.reviewRunning && fake.commands("go").size >= 3
            }
            assertNull("A background stop makes no report yet", vm.uiState.value.reviewReport)

            vm.onAppBackgrounded()
            await("the review stops") { !vm.uiState.value.reviewRunning }
            await("the engine stops") { fake.commands("quit").isNotEmpty() && !fake.isAliveNow }
            assertNull(vm.uiState.value.reviewReport)
            // The phone stays in the background for 5 seconds.
            clock.advance(5_000)

            fake.searchesBeforeHanging = Int.MAX_VALUE
            vm.onAppForegrounded()
            vm.startReview()
            // onAppForegrounded already starts the review; a second start does nothing.
            await("the resumed review finishes") {
                vm.uiState.value.reviewCompleted && vm.uiState.value.reviewReport != null
            }
            val text = vm.uiState.value.reviewReport!!
            assertTrue(text, text.contains("Status: done"))
            assertTrue(text, text.contains("Interruptions: 1 background, 1 resume"))
            // 4 positions, all searched by this run: the position searched before the pause is not resumed.
            assertTrue(text, text.contains("Positions: 4 total, 4 searched, 0 resumed from saved"))
            // 4 searches of 100 ms each; the 5 s pause is not counted.
            assertTrue(text, text.contains("Total time: 0.40 s"))
        } finally {
            vm.closeAll()
        }
    }
}
