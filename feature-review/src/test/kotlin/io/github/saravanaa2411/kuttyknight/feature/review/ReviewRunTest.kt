package io.github.saravanaa2411.kuttyknight.feature.review

import io.github.saravanaa2411.kuttyknight.core.chess.Color
import io.github.saravanaa2411.kuttyknight.core.chess.GameState
import io.github.saravanaa2411.kuttyknight.core.data.game.GameOutcome
import io.github.saravanaa2411.kuttyknight.core.data.game.GameRecord
import io.github.saravanaa2411.kuttyknight.core.data.game.GameRepository
import io.github.saravanaa2411.kuttyknight.core.data.game.SavedGame
import io.github.saravanaa2411.kuttyknight.core.data.review.ReviewPly
import io.github.saravanaa2411.kuttyknight.core.data.review.ReviewScore
import io.github.saravanaa2411.kuttyknight.core.engine.EngineManager
import io.github.saravanaa2411.kuttyknight.core.engine.FakeEngineProcess
import io.github.saravanaa2411.kuttyknight.core.engine.uci.UciScores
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
class ReviewRunTest {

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

    private fun pgnOf(vararg ucis: String): String {
        val state = GameState.startPosition()
        ucis.forEach { state.makeMoveUci(it) }
        return state.toPgn()
    }

    /** A view model with a fake engine that answers at once. */
    /** The stored calibration result in memory, for the speed choice tests. */
    private class FakeCalibrationStore(var nps: Long? = null) : ReviewCalibrationStore {
        var writes = 0

        override suspend fun readNps(): Long? = nps

        override suspend fun writeNps(nps: Long) {
            writes++
            this.nps = nps
        }
    }

    private class Harness(
        private val games: List<SavedGame>,
        val reviewRepository: InMemoryReviewRepository = InMemoryReviewRepository(),
        val fake: FakeEngineProcess = FakeEngineProcess(),
        dispatcher: kotlinx.coroutines.CoroutineDispatcher = UnconfinedTestDispatcher(),
        private val cores: Int = 8,
        private val logger: (String) -> Unit = {},
        private val calibration: ReviewCalibrationStore? = null,
    ) {
        var enginesCreated = 0
            private set
        private val manager = EngineManager(
            createProcess = { fake },
            ioDispatcher = dispatcher,
            handshakeTimeoutMillis = 2_000,
            searchTimeoutMillis = 5_000,
        )
        val viewModel = ReviewViewModel(
            repository = FakeGameRepository(games.associateBy { it.id }),
            reviewRepository = reviewRepository,
            createEngine = {
                enginesCreated++
                manager
            },
            dispatcher = dispatcher,
            cores = cores,
            logger = logger,
            calibration = calibration,
        )
    }

    private fun await(what: String, timeoutMillis: Long = 5_000, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMillis
        while (System.currentTimeMillis() < deadline) {
            if (condition()) return
            Thread.sleep(20)
        }
        fail("Timed out waiting until $what")
    }

    @Test
    fun reviewRunSearchesNPlusOnePositionsWithMultiPvOne() {
        val harness = Harness(listOf(savedGame(1L, "1. e4 e5 2. Nf3 *")))
        val vm = harness.viewModel
        vm.open(1L)
        // Open runs one position search with MultiPV 3 for the analysis board.
        val beforeReview = harness.fake.commands("go").size

        vm.startReview()

        val state = vm.uiState.value
        // 4 review searches (N+1) plus one analysis search when the review ends.
        assertEquals("N+1 searches for 3 plies", 5, harness.fake.commands("go").size - beforeReview)
        assertTrue(harness.fake.written.contains("setoption name MultiPV value 1"))
        assertFalse(state.reviewRunning)
        assertFalse(state.reviewFailed)
        assertTrue(state.reviewCompleted)
        assertEquals(3, state.reviewDone)
        assertEquals(3, state.reviewTotal)

        val saved = runBlocking { harness.reviewRepository.load(1L, "normal") }!!
        assertTrue(saved.completed)
        assertEquals("normal", saved.speed)
        assertEquals(3, saved.moveCount)
        assertEquals(3, saved.pliesDone)
        assertEquals(listOf(1, 2, 3), saved.plies.map { it.ply })
        val first = saved.plies[0]
        assertEquals(GameState.START_FEN, first.fen)
        assertEquals("e2e4", first.playedMove)
        assertEquals("e2e4", first.bestMove)
        assertEquals(ReviewScore(isMate = false, value = 10), first.scoreBefore)
        // Position after e4 has Black to move; +10 for Black is -10 for White.
        assertEquals(ReviewScore(isMate = false, value = -10), first.scoreAfter)
        assertEquals("best", first.label)
        assertEquals("normal", first.speed)
        assertEquals(listOf("e2e4", "e7e5", "g1f3"), saved.plies.map { it.playedMove })
    }

    @Test
    fun reviewUsesTheFlippedSideForEachScoreAfter() {
        val start = GameState.startPosition()
        val f0 = start.toFen()
        start.makeMoveUci("e2e4")
        val f1 = start.toFen()
        start.makeMoveUci("e7e5")
        val f2 = start.toFen()
        start.makeMoveUci("g1f3")
        val f3 = start.toFen()

        val fake = FakeEngineProcess()
        fake.infoLinesForPosition = { fen ->
            val cp = when (fen) {
                f0 -> 50
                f1 -> 20
                f2 -> 80
                f3 -> 30
                else -> 0
            }
            listOf("info depth 4 multipv 1 score cp $cp nodes 100 nps 1000 time 1 pv e2e4")
        }
        val harness = Harness(listOf(savedGame(1L, "1. e4 e5 2. Nf3 *")), fake = fake)

        harness.viewModel.open(1L)
        harness.viewModel.startReview()

        val plies = runBlocking { harness.reviewRepository.load(1L, "normal") }!!.plies
        // White to move at f0: +50. Black to move after e4: +20 for Black is -20 for White.
        assertEquals(ReviewScore(isMate = false, value = 50), plies[0].scoreBefore)
        assertEquals(ReviewScore(isMate = false, value = -20), plies[0].scoreAfter)
        // Ply 2 starts from the search of f1 (-20) and ends with the White-to-move search of f2 (+80).
        assertEquals(ReviewScore(isMate = false, value = -20), plies[1].scoreBefore)
        assertEquals(ReviewScore(isMate = false, value = 80), plies[1].scoreAfter)
        // Ply 3 starts at +80 and ends after Nf3, where Black is to move: +30 for Black is -30 for White.
        assertEquals(ReviewScore(isMate = false, value = 80), plies[2].scoreBefore)
        assertEquals(ReviewScore(isMate = false, value = -30), plies[2].scoreAfter)
    }

    @Test
    fun aForcedMoveIsLabelledBestAndStored() {
        // 1. e4 f6 2. Qh5+ leaves Black only one legal move: 2...g6.
        val harness = Harness(listOf(savedGame(1L, pgnOf("e2e4", "f7f6", "d1h5", "g7g6"))))
        harness.viewModel.open(1L)

        harness.viewModel.startReview()

        val saved = runBlocking { harness.reviewRepository.load(1L, "normal") }!!
        assertTrue(saved.completed)
        assertEquals(4, saved.plies.size)
        val forced = saved.plies.single { it.ply == 4 }
        assertEquals("g7g6", forced.playedMove)
        assertEquals("g7g6", forced.bestMove)
        assertNull("A forced position has no score before", forced.scoreBefore)
        assertNotNull(forced.scoreAfter)
        assertEquals("best", forced.label)
    }

    @Test
    fun reviewGivesAccuracyKeyMomentsAndEvalGraphFromTheSameWinProbability() {
        val state = GameState.startPosition()
        val f0 = state.toFen()
        state.makeMoveUci("e2e4")
        val f1 = state.toFen()
        state.makeMoveUci("e7e5")
        val f2 = state.toFen()
        state.makeMoveUci("g1f3")
        val f3 = state.toFen()

        val fake = FakeEngineProcess()
        fake.infoLinesForPosition = { fen ->
            // Scores are from the side to move: Black is +600 after 1. e4, else even.
            val cp = if (fen == f1) 600 else 0
            listOf("info depth 4 multipv 1 score cp $cp nodes 100 nps 1000 time 1 pv e2e4")
        }
        fake.bestMoveLineForPosition = { fen ->
            when (fen) {
                f0 -> "bestmove d2d4"
                f1 -> "bestmove e7e5"
                f2 -> "bestmove g1f3"
                else -> "bestmove b8c6"
            }
        }
        val harness = Harness(listOf(savedGame(1L, pgnOf("e2e4", "e7e5", "g1f3"))), fake = fake)
        val vm = harness.viewModel
        vm.open(1L)

        vm.startReview()

        val reviewed = vm.uiState.value
        assertTrue(reviewed.reviewCompleted)
        val saved = runBlocking { harness.reviewRepository.load(1L, "normal") }!!.plies
        assertEquals(listOf("blunder", "best", "best"), saved.map { it.label })

        // 1. e4 lost White 40 points of win probability: the Lichess curve gives that move about
        // 16%, and the side accuracy is the combined average with White's Best move (100%) -> 23.
        // The fake scores also drop 40 points for Black's Best move e7e5 (-600 to 0), so the same
        // curve scores Black 16%: a Best move is not forced to 100%, only its win% change counts.
        assertEquals(ReviewAccuracy(white = 23, black = 16), reviewed.accuracy)

        val moment = KeyMoment(1, Color.WHITE, MoveLabel.BLUNDER, 40)
        assertEquals(listOf(moment), reviewed.keyMoments)

        val graph = reviewed.evalGraph!!
        assertEquals(4, graph.points.size)
        assertEquals(0.5, graph.points[0].whiteWin, 1e-12)
        assertEquals(UciScores.winProbabilityForWhite(-600), graph.points[1].whiteWin, 1e-12)
        assertEquals(0.5, graph.points[2].whiteWin, 1e-12)
        assertEquals(0.5, graph.points[3].whiteWin, 1e-12)
        assertEquals(3, graph.summary.moves)
        assertEquals(50, graph.summary.startPercent)
        assertEquals(50, graph.summary.endPercent)
        assertEquals(50, graph.summary.highPercent)
        assertEquals(10, graph.summary.lowPercent)
        assertEquals(moment, graph.summary.biggestSwing)
    }

    @Test
    fun reviewRestoresTheBotStrengthAfterTheRun() {
        val fake = FakeEngineProcess()
        val repository = InMemoryReviewRepository()
        val manager = EngineManager(
            createProcess = { fake },
            ioDispatcher = UnconfinedTestDispatcher(),
            handshakeTimeoutMillis = 2_000,
            searchTimeoutMillis = 5_000,
        )
        val progress = mutableListOf<Pair<Int, Int>>()
        runBlocking {
            manager.start()
            manager.setStrength(1500)
            ReviewRunner(manager, repository).run(7L, pgnOf("e2e4", "e7e5", "g1f3"), ReviewSpeed.NORMAL) { done, total, _ ->
                progress += done to total
            }
            manager.stop()
        }

        val written = fake.written.toList()
        assertTrue(written.contains("setoption name MultiPV value 1"))
        // Full strength during the searches.
        assertTrue(written.contains("setoption name UCI_LimitStrength value false"))
        assertTrue(written.contains("setoption name Skill Level value 20"))
        // The manager put the bot settings back after the last search.
        val lastGo = written.indexOfLast { it.startsWith("go") }
        val lastLimit = written.indexOfLast { it.startsWith("setoption name UCI_LimitStrength") }
        assertTrue("Strength is restored after the last search", lastLimit > lastGo)
        assertEquals("setoption name UCI_LimitStrength value true", written[lastLimit])
        assertEquals(
            "setoption name UCI_Elo value 1500",
            written.last { it.startsWith("setoption name UCI_Elo") },
        )
        assertEquals("MultiPV 1 is put back", "setoption name MultiPV value 1", written.last { it.startsWith("setoption name MultiPV") })
        assertEquals(listOf(0 to 3, 1 to 3, 2 to 3, 3 to 3), progress)
    }

    @Test
    fun reviewResumesFromSavedPartialResults() {
        val repository = InMemoryReviewRepository()
        val afterE4 = GameState.startPosition().apply { makeMoveUci("e2e4") }.toFen()
        runBlocking {
            repository.saveMeta(
                gameId = 7L,
                speed = "normal",
                moveCount = 3,
                pliesDone = 1,
                nodesPerSecond = 1_000L,
                completed = false,
            )
            repository.savePly(
                ReviewPly(7L, "normal", 1, GameState.START_FEN, "e2e4", "e2e4", ReviewScore(false, 10), ReviewScore(false, -10), null),
            )
            repository.savePly(
                ReviewPly(7L, "normal", 2, afterE4, "e7e5", "e7e5", ReviewScore(false, -10), null, null),
            )
        }
        val harness = Harness(listOf(savedGame(7L, "1. e4 e5 2. Nf3 *")), reviewRepository = repository)
        val vm = harness.viewModel

        vm.open(7L)
        val loadedState = vm.uiState.value
        assertEquals(1, loadedState.reviewDone)
        assertEquals(3, loadedState.reviewTotal)
        assertFalse(loadedState.reviewCompleted)
        val beforeReview = harness.fake.commands("go").size

        vm.startReview()

        // Only positions 2 and 3 are searched, plus one analysis search when the review ends.
        assertEquals("Only positions 2 and 3 are searched", 3, harness.fake.commands("go").size - beforeReview)
        val saved = runBlocking { repository.load(7L, "normal") }!!
        assertTrue(saved.completed)
        assertEquals(3, saved.pliesDone)
        assertEquals(3, saved.plies.size)
        assertEquals(ReviewScore(false, 10), saved.plies[0].scoreBefore)
        assertEquals(ReviewScore(false, -10), saved.plies[0].scoreAfter)
        assertEquals(ReviewScore(false, -10), saved.plies[1].scoreBefore)
        assertNotNull(saved.plies[1].scoreAfter)
        assertNotNull(saved.plies[2].scoreBefore)
        assertNotNull(saved.plies[2].scoreAfter)
    }

    @Test
    fun mainSpeedIsNormalExceptQuickOnASlowPhoneAndNeverDeep() {
        // The rule: Normal, or Quick only from a slow calibration result. Deep is never picked.
        assertEquals(ReviewSpeed.NORMAL, mainReviewSpeed(null))
        assertEquals(ReviewSpeed.NORMAL, mainReviewSpeed(0))
        assertEquals(ReviewSpeed.QUICK, mainReviewSpeed(50_000))
        assertEquals(ReviewSpeed.QUICK, mainReviewSpeed(149_999))
        assertEquals(ReviewSpeed.NORMAL, mainReviewSpeed(150_000))
        assertEquals(ReviewSpeed.NORMAL, mainReviewSpeed(900_000))
        assertEquals(ReviewSpeed.NORMAL, mainReviewSpeed(10_000_000))
        for (nps in listOf(null, 0L, 1_000L, 100_000L, 200_000L, 5_000_000L)) {
            assertTrue("Deep is never the main speed", mainReviewSpeed(nps) != ReviewSpeed.DEEP)
        }
    }

    @Test
    fun oneStoredCalibrationSearchDecidesQuickOrNormalAndNeverUsesTheLastReview() {
        val store = FakeCalibrationStore()
        val slowFake = FakeEngineProcess().apply {
            infoLines = listOf("info depth 1 multipv 1 score cp 10 nodes 10000 nps 50000 time 1 pv e2e4")
        }
        val first = Harness(listOf(savedGame(1L, "1. e4 e5 *")), fake = slowFake, calibration = store)
        first.viewModel.open(1L)

        val opened = first.viewModel.uiState.value
        assertEquals(ReviewSpeed.QUICK, opened.mainSpeed)
        assertEquals(ReviewSpeed.QUICK, opened.reviewSpeed)
        assertEquals(50_000L, store.nps)
        assertEquals(1, store.writes)
        // One fixed short calibration search, then the analysis search of the shown position.
        assertEquals(
            1,
            first.fake.commands("go depth $CALIBRATION_DEPTH movetime $CALIBRATION_TIME_MS").size,
        )
        assertEquals(2, first.fake.commands("go").size)

        // The stored result is reused: no new calibration search on the next review screen.
        val second = Harness(listOf(savedGame(1L, "1. e4 e5 *")), calibration = store)
        second.viewModel.open(1L)
        assertEquals(ReviewSpeed.QUICK, second.viewModel.uiState.value.mainSpeed)
        assertTrue(second.fake.commands("go depth $CALIBRATION_DEPTH movetime $CALIBRATION_TIME_MS").isEmpty())
        assertEquals(1, second.fake.commands("go").size)

        // The main button on the slow phone runs Quick, and Quick is what is saved.
        second.viewModel.reviewMain()
        assertTrue(second.viewModel.uiState.value.reviewCompleted)
        assertEquals(ReviewSpeed.QUICK, second.viewModel.uiState.value.reviewSpeed)
        assertTrue(runBlocking { second.reviewRepository.load(1L, "quick") }!!.completed)
        assertNull(runBlocking { second.reviewRepository.load(1L, "normal") })
        assertNull(runBlocking { second.reviewRepository.load(1L, "deep") })

        // A fast phone gets Normal, even when its reviews measure a different speed.
        val fastStore = FakeCalibrationStore(nps = 900_000L)
        val fast = Harness(listOf(savedGame(1L, "1. e4 e5 *")), calibration = fastStore)
        fast.viewModel.open(1L)
        assertEquals(ReviewSpeed.NORMAL, fast.viewModel.uiState.value.mainSpeed)
        fast.viewModel.reviewMain()
        assertTrue(runBlocking { fast.reviewRepository.load(1L, "normal") }!!.completed)
        assertEquals("A stored result runs no calibration search", 0, fastStore.writes)
        assertTrue(fast.fake.commands("go depth $CALIBRATION_DEPTH movetime $CALIBRATION_TIME_MS").isEmpty())
        // The last review's measured speed never changes the main speed.
        assertEquals(ReviewSpeed.NORMAL, fast.viewModel.uiState.value.mainSpeed)
    }

    @Test
    fun anySavedSpeedOpensAndTheDeepestSavedSpeedIsShown() {
        val repository = InMemoryReviewRepository()
        val game = savedGame(1L, "1. e4 e5 *")
        runBlocking {
            repository.saveMeta(1L, "quick", 2, 2, 100_000L, completed = true)
            repository.saveMeta(1L, "normal", 2, 2, 100_000L, completed = true)
        }

        // Quick and Normal saved: Normal is the deepest saved review, so it opens.
        val both = Harness(listOf(game), reviewRepository = repository)
        both.viewModel.open(1L)
        val normalShown = both.viewModel.uiState.value
        assertEquals(ReviewSpeed.NORMAL, normalShown.reviewSpeed)
        assertTrue(normalShown.reviewCompleted)
        assertEquals(setOf(ReviewSpeed.QUICK, ReviewSpeed.NORMAL), normalShown.reviewCompletedSpeeds)

        // Deep saved too: Deep is the deepest, so it opens.
        runBlocking { repository.saveMeta(1L, "deep", 2, 2, 100_000L, completed = true) }
        val withDeep = Harness(listOf(game), reviewRepository = repository)
        withDeep.viewModel.open(1L)
        assertEquals(ReviewSpeed.DEEP, withDeep.viewModel.uiState.value.reviewSpeed)
        assertTrue(withDeep.viewModel.uiState.value.reviewCompleted)

        // Only Quick saved (an old review): it still opens.
        runBlocking {
            repository.delete(1L, "normal")
            repository.delete(1L, "deep")
        }
        val onlyQuick = Harness(listOf(game), reviewRepository = repository)
        onlyQuick.viewModel.open(1L)
        assertEquals(ReviewSpeed.QUICK, onlyQuick.viewModel.uiState.value.reviewSpeed)
        assertTrue(onlyQuick.viewModel.uiState.value.reviewCompleted)
    }

    @Test
    fun reviewMainRunsNormalAndDeepCheckRunsDeepAndAFinishedReviewDoesNotRunAgain() {
        val harness = Harness(listOf(savedGame(1L, "1. e4 e5 *")))
        val vm = harness.viewModel
        vm.open(1L)
        assertEquals(ReviewSpeed.NORMAL, vm.uiState.value.mainSpeed)

        vm.reviewMain()

        val afterNormal = vm.uiState.value
        assertTrue(afterNormal.reviewCompleted)
        assertEquals(ReviewSpeed.NORMAL, afterNormal.reviewSpeed)
        assertEquals(setOf(ReviewSpeed.NORMAL), afterNormal.reviewCompletedSpeeds)
        assertTrue(runBlocking { harness.reviewRepository.load(1L, "normal") }!!.completed)
        val searchesAfterNormal = harness.fake.commands("go").size

        // A finished review does not run again: the main button just shows it.
        vm.reviewMain()
        assertEquals(searchesAfterNormal, harness.fake.commands("go").size)

        // Deep check runs Deep and keeps the Normal review.
        vm.deepCheck()
        val afterDeep = vm.uiState.value
        assertTrue(afterDeep.reviewCompleted)
        assertEquals(ReviewSpeed.DEEP, afterDeep.reviewSpeed)
        assertEquals(setOf(ReviewSpeed.NORMAL, ReviewSpeed.DEEP), afterDeep.reviewCompletedSpeeds)
        assertTrue(runBlocking { harness.reviewRepository.load(1L, "normal") }!!.completed)
        assertTrue(runBlocking { harness.reviewRepository.load(1L, "deep") }!!.completed)
        assertNull("Deep check never saves a Quick review", runBlocking { harness.reviewRepository.load(1L, "quick") })

        // A finished Deep check does not run again either.
        val searchesAfterDeep = harness.fake.commands("go").size
        vm.deepCheck()
        assertEquals(searchesAfterDeep, harness.fake.commands("go").size)
    }

    @Test
    fun eachSpeedIsStoredSeparatelyAndTheUserChoosesWhichToView() {
        val harness = Harness(listOf(savedGame(1L, "1. e4 e5 2. Nf3 *")))
        val vm = harness.viewModel
        vm.open(1L)

        // Quick first, then Normal, then Deep on the same game.
        vm.selectSpeed(ReviewSpeed.QUICK)
        vm.startReview()
        assertEquals(ReviewSpeed.QUICK, vm.uiState.value.reviewSpeed)
        assertEquals(setOf(ReviewSpeed.QUICK), vm.uiState.value.reviewCompletedSpeeds)
        assertEquals("The board goes to the first move", 1, vm.uiState.value.currentIndex)

        vm.selectSpeed(ReviewSpeed.NORMAL)
        assertFalse("Normal has no review yet", vm.uiState.value.reviewCompleted)
        vm.startReview()
        assertEquals(setOf(ReviewSpeed.QUICK, ReviewSpeed.NORMAL), vm.uiState.value.reviewCompletedSpeeds)

        vm.selectSpeed(ReviewSpeed.DEEP)
        vm.startReview()
        val allDone = vm.uiState.value
        assertTrue(allDone.reviewCompleted)
        assertEquals(ReviewSpeed.DEEP, allDone.reviewSpeed)
        assertEquals(ReviewSpeed.entries.toSet(), allDone.reviewCompletedSpeeds)
        assertEquals(1, allDone.currentIndex)

        val saved = runBlocking { harness.reviewRepository.list(1L) }.associateBy { it.speed }
        assertEquals(setOf("quick", "normal", "deep"), saved.keys)
        for ((speed, review) in saved) {
            assertTrue("$speed is complete", review.completed)
            assertEquals(3, review.moveCount)
            assertEquals(3, review.pliesDone)
            assertEquals(listOf(1, 2, 3), review.plies.map { it.ply })
            assertTrue("Every ply belongs to $speed", review.plies.all { it.speed == speed })
        }
        // Each run used the depth of its speed.
        val searches = harness.fake.commands("go")
        assertTrue(searches.contains("go depth ${ReviewSpeed.QUICK.depth} movetime ${ReviewSpeed.QUICK.moveTimeMs}"))
        assertTrue(searches.contains("go depth ${ReviewSpeed.NORMAL.depth} movetime ${ReviewSpeed.NORMAL.moveTimeMs}"))
        assertTrue(searches.contains("go depth ${ReviewSpeed.DEEP.depth} movetime ${ReviewSpeed.DEEP.moveTimeMs}"))

        // The user picks which review to view. Every view starts at the first move.
        vm.jumpToMove(3)
        assertEquals(3, vm.uiState.value.currentIndex)
        vm.selectSpeed(ReviewSpeed.QUICK)
        val quickView = vm.uiState.value
        assertEquals(ReviewSpeed.QUICK, quickView.reviewSpeed)
        assertTrue(quickView.reviewCompleted)
        assertEquals(1, quickView.currentIndex)
        val quickLabels = saved.getValue("quick").plies.map { it.label }
        assertEquals(quickLabels, quickView.moveVerdicts.map { it?.label?.stored })

        vm.selectSpeed(ReviewSpeed.DEEP)
        assertEquals(ReviewSpeed.DEEP, vm.uiState.value.reviewSpeed)
        assertEquals(1, vm.uiState.value.currentIndex)
        val deepLabels = saved.getValue("deep").plies.map { it.label }
        assertEquals(deepLabels, vm.uiState.value.moveVerdicts.map { it?.label?.stored })
    }

    @Test
    fun reviewUsesHalfTheCoresAndLogsNodesPerSecondAndTime() {
        val logs = mutableListOf<String>()
        val harness = Harness(listOf(savedGame(1L, "1. e4 e5 2. Nf3 *")), cores = 4, logger = { logs += it })
        val vm = harness.viewModel
        vm.open(1L)

        vm.startReview()

        // Four threads are not used: 4 cores give 2 threads for the review, then play gets 1 back.
        val written = harness.fake.written.toList()
        val reviewThreads = written.indexOf("setoption name Threads value 2")
        val firstReviewGo = written.indexOf("go depth ${ReviewSpeed.NORMAL.depth} movetime ${ReviewSpeed.NORMAL.moveTimeMs}")
        assertTrue("The review sets 2 threads before its searches", reviewThreads >= 0 && reviewThreads < firstReviewGo)
        assertEquals(
            "Play gets its one thread back after the review",
            "setoption name Threads value 1",
            written.last { it.startsWith("setoption name Threads") },
        )

        // Every search logs its nodes per second and time, and the run logs a total.
        val searches = logs.filter { it.startsWith("review search") }
        assertEquals(4, searches.size)
        for (line in searches) {
            assertTrue("Search log has nodes per second: $line", line.contains("nps=1000"))
            assertTrue("Search log has a time: $line", Regex("timeMs=\\d+").containsMatchIn(line))
        }
        val total = logs.single { it.startsWith("review run") }
        assertTrue("Run log has the search count: $total", total.contains("searches=4"))
        assertTrue("Run log has nodes per second: $total", total.contains("nps=1000"))
        assertTrue("Run log has a time: $total", Regex("timeMs=\\d+").containsMatchIn(total))
    }

    @Test
    fun onlyOneEngineRunsDuringTheReview() {
        val harness = Harness(listOf(savedGame(1L, "1. e4 e5 *")))
        val vm = harness.viewModel

        vm.open(1L)
        vm.startReview()

        assertTrue(vm.uiState.value.reviewCompleted)
        assertEquals("One engine process for the analysis and the review", 1, harness.enginesCreated)
        assertEquals(1, harness.fake.commands("uci").size)
        assertTrue("The review engine finished its handshake", harness.fake.commands("isready").isNotEmpty())
        assertTrue(harness.fake.isAliveNow)
    }

    @Test
    fun backgroundCancelKeepsPartialResultsAndForegroundResumes() {
        val fake = FakeEngineProcess()
        val repository = InMemoryReviewRepository()
        val game = savedGame(1L, "1. e4 e5 *")
        val vm = ReviewViewModel(
            repository = FakeGameRepository(mapOf(1L to game)),
            reviewRepository = repository,
            createEngine = {
                EngineManager(
                    createProcess = { fake },
                    handshakeTimeoutMillis = 2_000,
                    searchTimeoutMillis = 5_000,
                )
            },
            dispatcher = Dispatchers.IO,
        )
        try {
            vm.open(1L)
            await("the open position search is done") {
                vm.uiState.value.game != null && fake.commands("go").size >= 1 && !vm.uiState.value.busy
            }
            // The first review search (position 0) finishes; the next one (position 1) waits for "stop".
            fake.searchesBeforeHanging = fake.commands("go").size + 1

            vm.startReview()

            await("the review reaches the second search") {
                fake.commands("go").size >= 3 &&
                    runBlocking { repository.load(1L, "normal") }?.plies?.any { it.ply == 1 } == true
            }
            vm.onAppBackgrounded()
            await("the review stops") { !vm.uiState.value.reviewRunning }
            await("the engine stops") { fake.commands("quit").isNotEmpty() && !fake.isAliveNow }

            val partial = runBlocking { repository.load(1L, "normal") }!!
            assertFalse(partial.completed)
            assertEquals(0, partial.pliesDone)
            val pending = partial.plies.single { it.ply == 1 }
            assertNotNull("The best move of ply 1 is saved", pending.bestMove)
            assertNotNull(pending.scoreBefore)
            assertNull(pending.scoreAfter)
            assertFalse(vm.uiState.value.reviewCompleted)

            fake.searchesBeforeHanging = Int.MAX_VALUE
            vm.onAppForegrounded()

            await("the review finishes after the resume") { vm.uiState.value.reviewCompleted }
            val done = runBlocking { repository.load(1L, "normal") }!!
            assertTrue(done.completed)
            assertEquals(2, done.pliesDone)
            assertEquals(2, done.plies.size)
            assertTrue(done.plies.all { it.scoreAfter != null })
            // Open analysis once, review position 0 once, position 1 cancelled once, then 1 and 2
            // again, and one analysis search when the review ends.
            assertEquals(6, fake.commands("go").size)
        } finally {
            vm.closeAll()
        }
    }
}
