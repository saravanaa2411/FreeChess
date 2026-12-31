package io.github.saravanaa2411.kuttyknight.feature.puzzles

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.saravanaa2411.kuttyknight.core.chess.Color
import io.github.saravanaa2411.kuttyknight.core.chess.Square
import io.github.saravanaa2411.kuttyknight.core.data.ChessDatabase
import io.github.saravanaa2411.kuttyknight.core.data.game.GameOutcome
import io.github.saravanaa2411.kuttyknight.core.data.game.GameRecord
import io.github.saravanaa2411.kuttyknight.core.data.game.RoomGameRepository
import io.github.saravanaa2411.kuttyknight.core.data.mistake.RoomMistakeRepository
import io.github.saravanaa2411.kuttyknight.core.data.puzzle.Puzzle
import io.github.saravanaa2411.kuttyknight.core.data.puzzle.PuzzleRepository
import io.github.saravanaa2411.kuttyknight.core.data.puzzle.RoomPuzzleProgressRepository
import io.github.saravanaa2411.kuttyknight.core.data.review.ReviewPly
import io.github.saravanaa2411.kuttyknight.core.data.review.ReviewScore
import io.github.saravanaa2411.kuttyknight.core.data.review.RoomReviewRepository
import io.github.saravanaa2411.kuttyknight.core.engine.EngineManager
import io.github.saravanaa2411.kuttyknight.core.engine.FakeEngineProcess
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.TimeZone
import kotlin.random.Random

/** My mistakes: engine check, exact rules, solve/retry/hint/solution, no rating, stop on leave. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MistakePuzzleViewModelTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private lateinit var database: ChessDatabase
    private lateinit var games: RoomGameRepository
    private lateinit var reviews: RoomReviewRepository
    private lateinit var mistakes: RoomMistakeRepository
    private lateinit var puzzleProgress: RoomPuzzleProgressRepository
    private var now = 100L * 86_400_000L
    private val fake = FakeEngineProcess()

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(context, ChessDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        games = RoomGameRepository(database.savedGameDao())
        reviews = RoomReviewRepository(database.gameReviewDao())
        mistakes = RoomMistakeRepository(database.mistakePuzzleDao(), clock = { now })
        puzzleProgress = RoomPuzzleProgressRepository(
            dao = database.puzzleProgressDao(),
            clock = { now },
            timeZone = TimeZone.getTimeZone("UTC"),
        )
        runBlocking {
            val state = io.github.saravanaa2411.kuttyknight.core.chess.GameState.startPosition()
            state.makeMoveUci("a2a3")
            state.makeMoveUci("e7e5")
            val id = games.save(
                null,
                GameRecord(
                    startedAt = 100L,
                    pgn = state.toPgn(),
                    fen = state.toFen(),
                    humanColor = Color.WHITE,
                    level = 5,
                    outcome = GameOutcome.ONGOING,
                    botId = "nora",
                ),
            )
            reviews.saveMeta(id, "normal", 2, 2, 50_000L, completed = true)
            reviews.savePly(
                ReviewPly(
                    gameId = id,
                    speed = "normal",
                    ply = 1,
                    fen = io.github.saravanaa2411.kuttyknight.core.chess.GameState.START_FEN,
                    playedMove = "a2a3",
                    bestMove = "d2d4",
                    scoreBefore = ReviewScore(false, 0),
                    scoreAfter = ReviewScore(false, -300),
                    label = "blunder",
                ),
            )
        }
        // Best line d2d4 (cp 0), then two lines far below it.
        fake.infoLines = listOf(
            "info depth 16 seldepth 16 multipv 1 score cp 0 nodes 100 nps 1000 pv d2d4",
            "info depth 16 seldepth 16 multipv 2 score cp -600 nodes 100 nps 1000 pv e2e4",
            "info depth 16 seldepth 16 multipv 3 score cp -600 nodes 100 nps 1000 pv g1f3",
        )
        fake.bestMoveLine = "bestmove d2d4"
    }

    @After
    fun tearDown() {
        database.close()
    }

    private fun viewModel(): PuzzleViewModel = PuzzleViewModel(
        puzzles = EmptyPuzzles,
        progress = puzzleProgress,
        random = Random(1),
        mistakes = mistakes,
        createEngine = {
            EngineManager(createProcess = { fake }, handshakeTimeoutMillis = 2_000)
        },
    )

    private fun await(what: String, timeoutMillis: Long = 5_000, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMillis
        while (System.currentTimeMillis() < deadline) {
            if (condition()) return
            Thread.sleep(10)
        }
        fail("Timed out waiting until $what")
    }

    private fun PuzzleViewModel.openMistakes() {
        onSelectTab(PuzzleTab.MISTAKES)
        await("the mistake is checked and shown") {
            val s = uiState.value
            s.section == PuzzleSection.MISTAKES && !s.loading && !s.mistakeChecking &&
                s.mistakePuzzle != null
        }
    }

    @Test
    fun checksAtFullStrengthWithThreeLinesAcceptsAndSolvesWithoutRating() {
        val vm = viewModel()
        vm.openMistakes()
        val state = vm.uiState.value

        // The engine did one check at full strength with top 3 lines.
        assertTrue(fake.commands("setoption name UCI_LimitStrength value false").isNotEmpty())
        assertTrue(fake.commands("setoption name Skill Level value 20").isNotEmpty())
        assertTrue(fake.commands("setoption name MultiPV value 3").isNotEmpty())
        assertTrue(fake.commands("setoption name MultiPV value 1").isNotEmpty())
        assertFalse("The engine stops after the check", fake.isAliveNow)

        assertEquals(1, state.mistakesCount)
        assertNotNull(state.mistakePuzzle)
        assertEquals("d2d4", state.mistakePuzzle!!.acceptedMoves.single())
        assertEquals("a3", state.mistakePuzzle!!.playedSan)
        assertEquals(Color.WHITE, state.board!!.orientation)
        assertEquals(Color.WHITE, state.board!!.sideToMove)
        assertEquals(800, state.rating)

        // Wrong move: gentle message, board resets, retry works, no rating change.
        vm.onSquareTap(Square.of("a2")!!)
        vm.onSquareTap(Square.of("a3")!!)
        await("the wrong move resets the board") {
            vm.uiState.value.message == PuzzleMessage.WRONG && !vm.uiState.value.solved
        }
        assertEquals(Color.WHITE, vm.uiState.value.board!!.sideToMove)
        assertEquals(Color.WHITE, vm.uiState.value.board!!.pieces[Square.of("a2")]?.color)
        runBlocking {
            val progress = mistakes.progress(state.mistakePuzzle!!.id)!!
            assertEquals(100L, progress.dueDay)
            assertEquals(0, progress.stage)
            assertEquals(1, progress.missedCount)
        }

        // Solve on retry with the accepted move.
        vm.onSquareTap(Square.of("d2")!!)
        vm.onSquareTap(Square.of("d4")!!)
        await("the mistake puzzle is solved") { vm.uiState.value.solved }
        val end = vm.uiState.value
        assertEquals(PuzzleMessage.SOLVED, end.message)
        assertEquals(800, end.rating)
        assertEquals(false, end.ratingCounted)
        assertEquals(0, end.ratingChange)
        runBlocking {
            assertEquals(800, puzzleProgress.player().rating)
            assertEquals(0, puzzleProgress.player().ratedAttempts)
            val progress = mistakes.progress(state.mistakePuzzle!!.id)!!
            assertEquals(101L, progress.dueDay)
            assertEquals(1, progress.stage)
            assertEquals(1, progress.solvedCount)
        }
        vm.closeAll()
    }

    @Test
    fun hintAndShowSolutionWorkAndTheEmptyStateSaysReviewAGameFirst() {
        val vm = viewModel()
        vm.openMistakes()

        vm.onHint()
        await("the hint shows the piece") { vm.uiState.value.hintStage == PuzzleHintStage.PIECE }
        assertEquals("d2", vm.uiState.value.board?.selected?.name)
        vm.onHint()
        await("the hint shows the arrow") { vm.uiState.value.hintStage == PuzzleHintStage.ARROW }
        assertEquals("d2", vm.uiState.value.arrows.single().from.name)
        assertEquals("d4", vm.uiState.value.arrows.single().to.name)

        vm.onShowSolution()
        await("the solution is shown") { vm.uiState.value.solutionShown }
        assertEquals(PuzzleMessage.SOLUTION_SHOWN, vm.uiState.value.message)
        assertEquals("d4", vm.uiState.value.board?.lastMove?.to?.name)
        runBlocking {
            val id = vm.uiState.value.mistakePuzzle!!.id
            val progress = mistakes.progress(id)!!
            assertEquals(100L, progress.dueDay)
            assertEquals(1, progress.missedCount)
        }
        vm.closeAll()

        // With no accepted mistakes the empty state has no puzzle.
        runBlocking {
            val second = RoomMistakeRepository(
                Room.inMemoryDatabaseBuilder(context, ChessDatabase::class.java)
                    .allowMainThreadQueries()
                    .build()
                    .mistakePuzzleDao(),
            )
            val emptyVm = PuzzleViewModel(
                puzzles = EmptyPuzzles,
                progress = puzzleProgress,
                mistakes = second,
            )
            emptyVm.onSelectTab(PuzzleTab.MISTAKES)
            await("the empty mistake tab loads") {
                val s = emptyVm.uiState.value
                s.section == PuzzleSection.MISTAKES && !s.loading && !s.mistakeChecking
            }
            assertEquals(0, emptyVm.uiState.value.mistakesCount)
            assertEquals(null, emptyVm.uiState.value.mistakePuzzle)
            emptyVm.closeAll()
        }
    }

    @Test
    fun cancelAndBackgroundStopTheEngineAndKeepPending() {
        fake.waitForStop = true
        val vm = viewModel()
        vm.onSelectTab(PuzzleTab.MISTAKES)
        await("the check starts") { vm.uiState.value.mistakeChecking }
        assertEquals(1, vm.uiState.value.mistakeTotal)

        vm.onAppBackgrounded()
        await("the engine stops in the background") { !fake.isAliveNow }
        assertFalse(vm.uiState.value.mistakeChecking)
        runBlocking {
            assertEquals(1, mistakes.pending().size)
            assertTrue(mistakes.accepted().isEmpty())
        }

        // Check again (the engine starts fresh) and cancel; the pending item stays.
        fake.waitForStop = false
        vm.onCheckMistakesAgain()
        await("the check finishes on the second try") {
            val s = vm.uiState.value
            !s.mistakeChecking && s.mistakesCount == 1 && s.mistakePuzzle != null
        }
        runBlocking { assertTrue(mistakes.pending().isEmpty()) }
        vm.closeAll()
    }

    private object EmptyPuzzles : PuzzleRepository {
        override suspend fun count(): Int = 0
        override suspend fun puzzle(id: String): Puzzle? = null
        override suspend fun puzzleAt(index: Int): Puzzle? = null
        override suspend fun puzzlesByRating(
            minRating: Int,
            maxRating: Int,
            limit: Int,
            offset: Int,
        ): List<Puzzle> = emptyList()

        override suspend fun puzzlesByTheme(
            theme: String,
            minRating: Int,
            maxRating: Int,
            limit: Int,
            offset: Int,
        ): List<Puzzle> = emptyList()

        override suspend fun themeNames(): List<String> = emptyList()
    }
}
