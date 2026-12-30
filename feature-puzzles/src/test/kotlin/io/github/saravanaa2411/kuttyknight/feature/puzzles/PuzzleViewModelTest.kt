package io.github.saravanaa2411.kuttyknight.feature.puzzles

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.saravanaa2411.kuttyknight.core.chess.Color
import io.github.saravanaa2411.kuttyknight.core.chess.PieceType
import io.github.saravanaa2411.kuttyknight.core.chess.Square
import io.github.saravanaa2411.kuttyknight.core.data.ChessDatabase
import io.github.saravanaa2411.kuttyknight.core.data.puzzle.Puzzle
import io.github.saravanaa2411.kuttyknight.core.data.puzzle.PuzzleMode
import io.github.saravanaa2411.kuttyknight.core.data.puzzle.PuzzleRepository
import io.github.saravanaa2411.kuttyknight.core.data.puzzle.PuzzleTheme
import io.github.saravanaa2411.kuttyknight.core.data.puzzle.RoomPuzzleProgressRepository
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.TimeZone
import kotlin.random.Random

/** Puzzle trainer: solve flow, promotion, alternate mate, rating rules and streak. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PuzzleViewModelTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private lateinit var database: ChessDatabase
    private lateinit var progress: RoomPuzzleProgressRepository
    private var now = 1_000L

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(context, ChessDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        progress = RoomPuzzleProgressRepository(
            dao = database.puzzleProgressDao(),
            clock = { now },
            timeZone = TimeZone.getTimeZone("UTC"),
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    private fun viewModel(puzzles: List<Puzzle>): PuzzleViewModel = PuzzleViewModel(
        puzzles = FakePuzzleRepository(puzzles),
        progress = progress,
        random = Random(1),
    )

    private fun await(what: String, timeoutMillis: Long = 5_000, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMillis
        while (System.currentTimeMillis() < deadline) {
            if (condition()) return
            Thread.sleep(10)
        }
        fail("Timed out waiting until $what")
    }

    private fun PuzzleViewModel.tap(name: String) {
        onSquareTap(Square.of(name)!!)
    }

    private fun PuzzleViewModel.tapMove(from: String, to: String) {
        tap(from)
        tap(to)
    }

    private fun PuzzleViewModel.awaitPuzzle() {
        start()
        await("the puzzle is loaded") {
            val state = uiState.value
            !state.loading && state.puzzle != null && state.board != null
        }
    }

    @Test
    fun rightMovesGetTheOpponentReplyAndSolveThePuzzle() {
        val vm = viewModel(listOf(solvePuzzle()))
        vm.awaitPuzzle()
        val start = vm.uiState.value

        // The board faces the solver and the setup move is shown as the last move.
        assertEquals(Color.WHITE, start.board!!.orientation)
        assertEquals("e2e4", start.board!!.lastMove?.toUci())
        assertEquals("e2e4", start.puzzle!!.setupMove)
        assertEquals(PuzzleMessage.YOUR_MOVE, start.message)
        assertEquals(800, start.rating)

        // The first right move: the opponent replies by itself.
        vm.tapMove("d1", "d4")
        await("the opponent replies") {
            val board = vm.uiState.value.board
            board != null && board.lastMove?.toUci() == "h7h6" && board.sideToMove == Color.WHITE
        }
        assertFalse(vm.uiState.value.solved)
        assertEquals("h7", vm.uiState.value.board!!.lastMove?.from?.name)

        // The second right move solves the puzzle and rates it.
        vm.tapMove("d4", "d8")
        await("the puzzle is solved") { vm.uiState.value.solved }
        val end = vm.uiState.value
        assertTrue(end.finished)
        assertTrue(end.canNext)
        assertFalse(end.canHint)
        assertEquals(PuzzleMessage.SOLVED, end.message)
        assertEquals(840, end.rating)
        assertEquals(40, end.ratingChange)
        assertEquals(true, end.ratingCounted)
        assertEquals(1, end.streak)
        assertEquals(1, end.bestStreak)

        runBlocking {
            assertEquals(1, progress.progress("solve")!!.solved)
            assertTrue(progress.session()!!.finished)
        }
        vm.closeAll()
    }

    @Test
    fun opponentSetupMoveIsShownAsTheLastMoveWhenAvailable() {
        val vm = viewModel(listOf(solvePuzzle().copy(setupMove = "e7e5")))
        vm.awaitPuzzle()

        val board = vm.uiState.value.board!!
        assertEquals("e7e5", board.lastMove?.toUci())
        vm.closeAll()
    }

    @Test
    fun promotionAsksForThePieceAndChecksTheMove() {
        val vm = viewModel(listOf(promotionPuzzle()))
        vm.awaitPuzzle()

        vm.tapMove("a7", "a8")
        val pending = vm.uiState.value.board?.pendingPromotion
        assertNotNull("Promotion must ask for the piece", pending)
        assertEquals("a7", pending!!.from.name)
        assertEquals("a8", pending.to.name)

        vm.onPromotionChoice(PieceType.QUEEN)
        await("the promotion solves the puzzle") { vm.uiState.value.solved }
        val state = vm.uiState.value
        assertEquals(PieceType.QUEEN, state.board!!.pieces[Square.of("a8")]?.type)
        assertEquals(Color.WHITE, state.board!!.pieces[Square.of("a8")]?.color)
        assertEquals(840, state.rating)
        assertNull(state.board!!.pendingPromotion)
        vm.closeAll()
    }

    @Test
    fun anyMatingMoveCountsInAMatePuzzle() {
        val vm = viewModel(listOf(matePuzzle(themes = listOf("mateIn1", "mate"))))
        vm.awaitPuzzle()

        // The stored line is Qd8#, but Ra8# is also mate.
        vm.tapMove("a1", "a8")

        await("the alternate mate solves the puzzle") { vm.uiState.value.solved }
        val state = vm.uiState.value
        assertEquals(PuzzleMessage.SOLVED, state.message)
        assertEquals(840, state.rating)
        assertEquals(true, state.ratingCounted)
        assertEquals(1, state.streak)
        runBlocking { assertEquals(1, progress.progress("mate")!!.solved) }
        vm.closeAll()
    }

    @Test
    fun aCheckmateSolvesEvenANonMatePuzzle() {
        val vm = viewModel(listOf(matePuzzle(themes = listOf("fork"))))
        vm.awaitPuzzle()

        // The stored line is Qd8#, but Ra8# is also mate. The puzzle is not tagged as a mate.
        vm.tapMove("a1", "a8")

        await("the checkmate solves the puzzle") { vm.uiState.value.solved }
        val state = vm.uiState.value
        assertFalse(state.failed)
        assertEquals(PuzzleMessage.SOLVED, state.message)
        assertEquals(840, state.rating)
        assertEquals(40, state.ratingChange)
        assertEquals(true, state.ratingCounted)
        assertEquals(1, state.streak)
        runBlocking {
            assertEquals(1, progress.progress("mate")!!.solved)
            assertEquals(0, progress.progress("mate")!!.failed)
        }
        vm.closeAll()
    }

    @Test
    fun firstWrongMoveRecordsARatedFailAtOnceAndTheRetryIsNotRated() {
        val vm = viewModel(listOf(matePuzzle(themes = listOf("fork"))))
        vm.awaitPuzzle()

        // First wrong move (not a checkmate): rated fail at once, even if the player leaves now.
        vm.tapMove("a1", "a7")
        await("the fail is stored") { vm.uiState.value.failed }
        assertEquals(760, vm.uiState.value.rating)
        runBlocking {
            val player = progress.player()
            assertEquals(760, player.rating)
            assertEquals(1, player.ratedAttempts)
            assertEquals(1, progress.progress("mate")!!.failed)
            assertTrue(progress.session()!!.failed)
        }

        // A second wrong move does not rate again.
        vm.tapMove("a1", "a7")
        await("the second wrong move is shown") {
            vm.uiState.value.message == PuzzleMessage.WRONG && vm.uiState.value.board?.sideToMove == Color.WHITE
        }
        Thread.sleep(100)
        assertEquals(760, vm.uiState.value.rating)
        runBlocking { assertEquals(1, progress.player().ratedAttempts) }

        // Solving on retry is stored but does not change the rating again.
        vm.tapMove("d1", "d8")
        await("the retry solve finishes") { vm.uiState.value.solved }
        val state = vm.uiState.value
        assertEquals(760, state.rating)
        assertEquals(false, state.ratingCounted)
        assertEquals(0, state.ratingChange)
        runBlocking {
            assertEquals(760, progress.player().rating)
            assertEquals(1, progress.player().ratedAttempts)
            assertEquals(1, progress.progress("mate")!!.solved)
            assertEquals(1, progress.progress("mate")!!.failed)
        }
        vm.closeAll()
    }

    @Test
    fun showingTheSolutionBeforeAnyWrongMoveRecordsARatedFail() {
        val vm = viewModel(listOf(solvePuzzle()))
        vm.awaitPuzzle()

        vm.onShowSolution()

        await("the solution is shown") { vm.uiState.value.solutionShown }
        val state = vm.uiState.value
        assertEquals(PuzzleMessage.SOLUTION_SHOWN, state.message)
        assertEquals(760, state.rating)
        assertEquals(-40, state.ratingChange)
        assertEquals(true, state.ratingCounted)
        assertTrue(state.canNext)
        assertFalse(state.canHint)
        assertFalse(state.canShowSolution)
        // The board shows the end of the solution line.
        assertEquals("d8", state.board?.lastMove?.to?.name)
        runBlocking {
            assertEquals(1, progress.progress("solve")!!.failed)
            assertTrue(progress.session()!!.finished)
        }
        vm.closeAll()
    }

    @Test
    fun aHintBeforeAnyMoveGivesNoRatingChange() {
        val vm = viewModel(listOf(solvePuzzle()))
        vm.awaitPuzzle()

        // First hint: show the piece to move.
        vm.onHint()
        await("the hint shows the piece") { vm.uiState.value.hintStage == PuzzleHintStage.PIECE }
        val pieceHint = vm.uiState.value
        assertEquals("d1", pieceHint.board?.selected?.name)
        assertTrue(pieceHint.arrows.isEmpty())
        assertEquals(PuzzleMessage.HINT_PIECE, pieceHint.message)
        assertEquals(800, pieceHint.rating)
        assertEquals(false, pieceHint.ratingCounted)
        runBlocking { assertTrue(progress.session()!!.hinted) }

        // Second hint: show the arrow.
        vm.onHint()
        await("the hint shows the arrow") { vm.uiState.value.hintStage == PuzzleHintStage.ARROW }
        val arrowHint = vm.uiState.value
        assertEquals(1, arrowHint.arrows.size)
        assertEquals("d1", arrowHint.arrows.single().from.name)
        assertEquals("d4", arrowHint.arrows.single().to.name)
        assertFalse(arrowHint.canHint)
        assertEquals(PuzzleMessage.HINT_ARROW, arrowHint.message)

        // Solving after the hint is stored but not rated. The hinted piece is already selected.
        vm.tap("d4")
        await("the opponent replies") {
            vm.uiState.value.board?.lastMove?.toUci() == "h7h6"
        }
        vm.tapMove("d4", "d8")
        await("the hinted puzzle is solved") { vm.uiState.value.solved }
        val end = vm.uiState.value
        assertEquals(800, end.rating)
        assertEquals(false, end.ratingCounted)
        assertEquals(0, end.streak)
        assertEquals(0, end.bestStreak)
        runBlocking {
            assertEquals(800, progress.player().rating)
            assertEquals(0, progress.player().ratedAttempts)
            assertEquals(1, progress.progress("solve")!!.solved)
        }
        vm.closeAll()
    }

    @Test
    fun aFailedPuzzleStaysFailedAfterAnAppRestart() {
        val puzzles = listOf(matePuzzle(themes = listOf("fork")))
        val first = viewModel(puzzles)
        first.awaitPuzzle()
        first.tapMove("a1", "a7")
        await("the first wrong move is rated") { first.uiState.value.failed }
        assertEquals(760, first.uiState.value.rating)
        first.closeAll()

        // A new view model on the same database is like an app restart.
        val second = viewModel(puzzles)
        second.awaitPuzzle()
        val resumed = second.uiState.value
        assertEquals("mate", resumed.puzzle!!.id)
        assertTrue("A failed puzzle must resume as failed", resumed.failed)
        assertEquals(760, resumed.rating)

        // No rating change for a wrong move or a solve after the restart.
        second.tapMove("a1", "a7")
        await("the wrong move is shown") { second.uiState.value.message == PuzzleMessage.WRONG }
        second.tapMove("d1", "d8")
        await("the retry solve finishes") { second.uiState.value.solved }
        assertEquals(760, second.uiState.value.rating)
        assertEquals(false, second.uiState.value.ratingCounted)
        runBlocking {
            assertEquals(760, progress.player().rating)
            assertEquals(1, progress.player().ratedAttempts)
        }
        second.closeAll()
    }

    @Test
    fun themeListShowsAllThemesWithSolvedCountsAndThemePracticeFollowsRatingRules() {
        val vm = viewModel(listOf(solvePuzzle(), promotionPuzzle()))
        vm.awaitPuzzle()

        // Open the theme list: all seven plain themes show, none solved yet.
        vm.onSelectTab(PuzzleTab.THEMES)
        await("the theme list loads") {
            val state = vm.uiState.value
            state.section == PuzzleSection.THEME_LIST && !state.loading
        }
        val list = vm.uiState.value.themes
        assertEquals(PuzzleTheme.entries.toList(), list.map { it.theme })
        assertTrue(list.all { it.solved == 0 })

        // Theme practice: solve an endgame puzzle, which rates the same as normal.
        vm.onSelectTheme("endgame")
        await("the endgame puzzle loads") {
            val state = vm.uiState.value
            state.section == PuzzleSection.TRAINER && state.mode == PuzzleMode.THEME &&
                !state.loading && state.puzzle?.id == "promo"
        }
        assertEquals("endgame", vm.uiState.value.selectedTheme)
        vm.tapMove("a7", "a8")
        vm.onPromotionChoice(PieceType.QUEEN)
        await("the theme puzzle is solved") { vm.uiState.value.solved }
        assertEquals(840, vm.uiState.value.rating)
        assertEquals(40, vm.uiState.value.ratingChange)
        assertEquals(true, vm.uiState.value.ratingCounted)
        assertEquals(1, vm.uiState.value.streak)

        // Back in the theme list, the endgame row shows one solved puzzle.
        vm.onSelectTab(PuzzleTab.THEMES)
        await("the theme list reloads") {
            val state = vm.uiState.value
            state.section == PuzzleSection.THEME_LIST && !state.loading && state.themes.any { it.solved > 0 }
        }
        val counts = vm.uiState.value.themes.associate { it.theme to it.solved }
        assertEquals(1, counts[PuzzleTheme.ENDGAME])
        assertEquals(0, counts[PuzzleTheme.FORK])
        vm.closeAll()
    }

    @Test
    fun themePracticeFirstWrongMoveRatesAndTheRetryDoesNot() {
        val vm = viewModel(listOf(solvePuzzle()))
        vm.awaitPuzzle()

        vm.onSelectTheme("fork")
        await("the fork puzzle loads") {
            val state = vm.uiState.value
            state.mode == PuzzleMode.THEME && !state.loading && state.puzzle?.id == "solve"
        }
        vm.tapMove("d1", "d2")
        await("the wrong move is rated") { vm.uiState.value.failed }
        assertEquals(760, vm.uiState.value.rating)
        assertEquals(-40, vm.uiState.value.ratingChange)
        assertEquals(true, vm.uiState.value.ratingCounted)

        vm.tapMove("d1", "d4")
        await("the opponent replies") { vm.uiState.value.board?.lastMove?.toUci() == "h7h6" }
        vm.tapMove("d4", "d8")
        await("the retry solve finishes") { vm.uiState.value.solved }
        assertEquals(760, vm.uiState.value.rating)
        assertEquals(false, vm.uiState.value.ratingCounted)
        runBlocking {
            assertEquals(760, progress.player().rating)
            assertEquals(1, progress.player().ratedAttempts)
        }
        vm.closeAll()
    }

    @Test
    fun dailyPuzzleStaysAllDayChangesNextDayAndBuildsADailyStreak() {
        val day = 86_400_000L
        now = 5 * day
        val vm = viewModel(listOf(solvePuzzle(), promotionPuzzle()))
        vm.awaitPuzzle()

        vm.onSelectTab(PuzzleTab.DAILY)
        await("the daily puzzle loads") {
            val state = vm.uiState.value
            state.mode == PuzzleMode.DAILY && !state.loading && state.puzzle?.id == "solve"
        }
        // Same puzzle all day.
        vm.onSelectTab(PuzzleTab.DAILY)
        await("the daily puzzle reloads") {
            val state = vm.uiState.value
            state.mode == PuzzleMode.DAILY && !state.loading && state.puzzle?.id == "solve"
        }
        // Solve it cleanly: the rating must not change, the daily streak becomes 1.
        vm.tapMove("d1", "d4")
        await("the opponent replies") { vm.uiState.value.board?.lastMove?.toUci() == "h7h6" }
        vm.tapMove("d4", "d8")
        await("the daily puzzle is solved") { vm.uiState.value.solved }
        val firstDay = vm.uiState.value
        assertEquals(800, firstDay.rating)
        assertEquals(false, firstDay.ratingCounted)
        assertEquals(1, firstDay.dailyStreak)
        assertEquals(1, firstDay.dailyBestStreak)
        assertEquals(0, firstDay.streak)
        runBlocking {
            assertEquals(800, progress.player().rating)
            assertEquals(0, progress.player().ratedAttempts)
        }

        // Next day: a new puzzle, and solving it adds one to the daily streak.
        now = 6 * day
        vm.onSelectTab(PuzzleTab.DAILY)
        await("the next daily puzzle loads") {
            val state = vm.uiState.value
            state.mode == PuzzleMode.DAILY && !state.loading && state.puzzle?.id == "promo"
        }
        assertEquals("The yesterday streak still shows today", 1, vm.uiState.value.dailyStreak)
        vm.tapMove("a7", "a8")
        vm.onPromotionChoice(PieceType.QUEEN)
        await("the next daily puzzle is solved") { vm.uiState.value.solved }
        assertEquals(2, vm.uiState.value.dailyStreak)
        assertEquals(2, vm.uiState.value.dailyBestStreak)
        assertEquals(800, vm.uiState.value.rating)
        runBlocking { assertEquals(800, progress.player().rating) }
        vm.closeAll()
    }

    @Test
    fun dailyStreakResetsAfterAMissedDayAndAfterADailyFail() {
        val day = 86_400_000L
        now = 5 * day
        val vm = viewModel(listOf(solvePuzzle(), promotionPuzzle()))
        vm.awaitPuzzle()

        vm.onSelectTab(PuzzleTab.DAILY)
        await("the daily puzzle loads") {
            val state = vm.uiState.value
            state.mode == PuzzleMode.DAILY && !state.loading && state.puzzle?.id == "solve"
        }
        vm.tapMove("d1", "d4")
        await("the opponent replies") { vm.uiState.value.board?.lastMove?.toUci() == "h7h6" }
        vm.tapMove("d4", "d8")
        await("the daily puzzle is solved") { vm.uiState.value.solved }
        assertEquals(1, vm.uiState.value.dailyStreak)

        // Show the solution on a later day after a missed day: no streak, no rating change.
        now = 8 * day
        vm.onSelectTab(PuzzleTab.DAILY)
        await("a fresh daily puzzle loads") {
            val state = vm.uiState.value
            state.mode == PuzzleMode.DAILY && !state.loading && state.puzzle?.id == "promo"
        }
        assertEquals("A missed day shows 0", 0, vm.uiState.value.dailyStreak)
        vm.onShowSolution()
        await("the daily solution is shown") { vm.uiState.value.solutionShown }
        assertEquals(0, vm.uiState.value.dailyStreak)
        assertEquals(1, vm.uiState.value.dailyBestStreak)
        assertEquals(800, vm.uiState.value.rating)
        assertEquals(false, vm.uiState.value.ratingCounted)
        vm.closeAll()
    }

    @Test
    fun switchingModesKeepsEachUnfinishedStateAndNeverRatesTwice() {
        val day = 86_400_000L
        now = day
        val promo = promotionPuzzle().copy(id = "a", themes = listOf("promotion", "endgame"))
        val solve = solvePuzzle().copy(id = "b")
        val vm = viewModel(listOf(promo, solve))
        vm.awaitPuzzle()
        val normalId = vm.uiState.value.puzzle!!.id

        // Normal: first wrong move records a rated fail at once.
        if (normalId == "b") vm.tapMove("d1", "d2") else vm.tapMove("e1", "e2")
        await("the normal fail is stored") { vm.uiState.value.failed }
        assertEquals(760, vm.uiState.value.rating)
        runBlocking { assertTrue(progress.session(PuzzleMode.NORMAL)!!.failed) }

        // Daily (day 1 picks "b"): solve cleanly. The normal state stays, rating stays.
        vm.onSelectTab(PuzzleTab.DAILY)
        await("the daily puzzle loads") {
            val state = vm.uiState.value
            state.mode == PuzzleMode.DAILY && !state.loading && state.puzzle?.id == "b"
        }
        vm.tapMove("d1", "d4")
        await("the opponent replies") { vm.uiState.value.board?.lastMove?.toUci() == "h7h6" }
        vm.tapMove("d4", "d8")
        await("the daily puzzle is solved") { vm.uiState.value.solved }
        assertEquals(760, vm.uiState.value.rating)
        assertEquals(1, vm.uiState.value.dailyStreak)
        runBlocking {
            assertEquals(760, progress.player().rating)
            assertEquals(1, progress.player().ratedAttempts)
            val normal = progress.session(PuzzleMode.NORMAL)!!
            assertEquals(normalId, normal.puzzleId)
            assertTrue(normal.failed)
            assertFalse(normal.finished)
        }

        // Theme endgame ("a"): a wrong move is rated like normal.
        vm.onSelectTheme("endgame")
        await("the endgame puzzle loads") {
            val state = vm.uiState.value
            state.mode == PuzzleMode.THEME && !state.loading && state.puzzle?.id == "a"
        }
        vm.tapMove("e1", "e2")
        await("the theme fail is stored") { vm.uiState.value.failed }
        // Second rated attempt: 760 against a 800 puzzle gives 725.
        assertEquals(725, vm.uiState.value.rating)
        assertEquals(-35, vm.uiState.value.ratingChange)

        // Re-entering the same theme resumes the failed attempt; the retry is unrated.
        vm.onSelectTab(PuzzleTab.THEMES)
        await("the theme list loads") {
            vm.uiState.value.section == PuzzleSection.THEME_LIST && !vm.uiState.value.loading
        }
        vm.onSelectTheme("endgame")
        await("the failed theme puzzle resumes") {
            val state = vm.uiState.value
            state.mode == PuzzleMode.THEME && !state.loading && state.puzzle?.id == "a"
        }
        assertTrue("The theme fail must resume", vm.uiState.value.failed)
        vm.tapMove("a7", "a8")
        vm.onPromotionChoice(PieceType.QUEEN)
        await("the theme retry finishes") { vm.uiState.value.solved }
        assertEquals(725, vm.uiState.value.rating)
        assertEquals(false, vm.uiState.value.ratingCounted)

        // Back to normal: the failed puzzle resumes and its retry is unrated.
        vm.onSelectTab(PuzzleTab.NORMAL)
        await("the normal puzzle resumes") {
            val state = vm.uiState.value
            state.mode == PuzzleMode.NORMAL && !state.loading && state.puzzle?.id == normalId
        }
        assertTrue("The normal fail must resume", vm.uiState.value.failed)
        if (normalId == "b") {
            vm.tapMove("d1", "d4")
            await("the opponent replies") { vm.uiState.value.board?.lastMove?.toUci() == "h7h6" }
            vm.tapMove("d4", "d8")
        } else {
            vm.tapMove("a7", "a8")
            vm.onPromotionChoice(PieceType.QUEEN)
        }
        await("the normal retry finishes") { vm.uiState.value.solved }
        assertEquals(725, vm.uiState.value.rating)
        assertEquals(false, vm.uiState.value.ratingCounted)
        runBlocking {
            assertEquals(725, progress.player().rating)
            assertEquals(2, progress.player().ratedAttempts)
        }
        vm.closeAll()
    }

    private fun solvePuzzle(): Puzzle = Puzzle(
        id = "solve",
        fen = "6k1/5ppp/8/8/3n4/8/5PPP/3R2K1 w - - 0 1",
        moves = listOf("d1d4", "h7h6", "d4d8"),
        rating = 800,
        ratingDeviation = 80,
        popularity = 95,
        plays = 1000,
        themes = listOf("fork"),
        setupMove = "e2e4",
    )

    private fun promotionPuzzle(): Puzzle = Puzzle(
        id = "promo",
        fen = "4k3/P7/8/8/8/8/8/4K3 w - - 0 1",
        moves = listOf("a7a8q"),
        rating = 800,
        ratingDeviation = 80,
        popularity = 95,
        plays = 1000,
        themes = listOf("promotion", "endgame"),
    )

    /** White Kg6, Qd1, Ra1 against Kh8: both Qd8# and Ra8# are mate. */
    private fun matePuzzle(themes: List<String>): Puzzle = Puzzle(
        id = "mate",
        fen = "7k/8/6K1/8/8/8/8/R2Q4 w - - 0 1",
        moves = listOf("d1d8"),
        rating = 800,
        ratingDeviation = 80,
        popularity = 95,
        plays = 1000,
        themes = themes,
    )

    private class FakePuzzleRepository(private val puzzles: List<Puzzle>) : PuzzleRepository {
        override suspend fun count(): Int = puzzles.size

        override suspend fun puzzle(id: String): Puzzle? = puzzles.firstOrNull { it.id == id }

        override suspend fun puzzleAt(index: Int): Puzzle? =
            puzzles.sortedWith(compareBy({ it.rating }, { it.id })).getOrNull(index)

        override suspend fun puzzlesByRating(
            minRating: Int,
            maxRating: Int,
            limit: Int,
            offset: Int,
        ): List<Puzzle> = puzzles
            .filter { it.rating in minRating..maxRating }
            .sortedWith(compareBy({ it.rating }, { it.id }))
            .drop(offset)
            .take(limit)

        override suspend fun puzzlesByTheme(
            theme: String,
            minRating: Int,
            maxRating: Int,
            limit: Int,
            offset: Int,
        ): List<Puzzle> = puzzles
            .filter { theme in it.themes && it.rating in minRating..maxRating }
            .sortedWith(compareBy({ it.rating }, { it.id }))
            .drop(offset)
            .take(limit)

        override suspend fun themeNames(): List<String> = emptyList()
    }
}
