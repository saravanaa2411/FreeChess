package io.github.saravanaa2411.kuttyknight.core.data.puzzle

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.saravanaa2411.kuttyknight.core.data.ChessDatabase
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.TimeZone

/** Puzzle rating rules, session state and progress storage in the main Room database. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RoomPuzzleProgressRepositoryTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private lateinit var database: ChessDatabase
    private lateinit var repository: RoomPuzzleProgressRepository
    private var now = 1_000L

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(context, ChessDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = RoomPuzzleProgressRepository(
            dao = database.puzzleProgressDao(),
            clock = { now },
            timeZone = TimeZone.getTimeZone("UTC"),
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun playerStartsAt800WithNoAttemptsAndZeroStreaks() = runBlocking {
        assertEquals(PuzzlePlayer(800, 0, 0, 0), repository.player())
        assertNull(repository.progress("p1"))
        assertNull(repository.session())
        assertTrue(repository.allProgress().isEmpty())
    }

    @Test
    fun firstCleanSolveGainsRatingAndStoresProgress() = runBlocking {
        repository.startSession("p1")
        val outcome = repository.recordSolve("p1", puzzleRating = 800)!!

        assertTrue(outcome.ratingCounted)
        assertEquals(800, outcome.ratingBefore)
        assertEquals(840, outcome.ratingAfter)
        assertEquals(PuzzlePlayer(840, 1, 1, 1), outcome.player)
        assertEquals(
            PuzzleProgress(
                puzzleId = "p1",
                attempts = 1,
                solved = 1,
                failed = 0,
                streak = 1,
                lastAttemptAt = 1_000L,
            ),
            outcome.progress,
        )
        assertEquals(outcome.progress, repository.progress("p1"))
        assertEquals(PuzzlePlayer(840, 1, 1, 1), repository.player())
        assertEquals(
            PuzzleSession(puzzleId = "p1", failed = false, hinted = false, finished = true, solved = true),
            repository.session(),
        )
    }

    @Test
    fun aPuzzleIsRatedOnlyOnce() = runBlocking {
        repository.startSession("p1")
        val solve = repository.recordSolve("p1", 800)!!

        assertNull("A second solve must not be recorded", repository.recordSolve("p1", 800))
        assertNull("A fail after the solve must not be recorded", repository.recordFail("p1", 800))
        assertEquals(PuzzlePlayer(840, 1, 1, 1), repository.player())
        assertEquals(1, repository.progress("p1")!!.attempts)
        assertEquals(840, solve.player.rating)
    }

    @Test
    fun firstWrongMoveRecordsARatedFailAtOnceAndRetrySolveIsNotRated() = runBlocking {
        repository.startSession("p1")

        val fail = repository.recordFail("p1", puzzleRating = 800)!!
        assertTrue(fail.ratingCounted)
        assertEquals(760, fail.ratingAfter)
        assertEquals(PuzzlePlayer(760, 1, 0, 0), repository.player())
        assertEquals(1, fail.progress.failed)
        assertEquals(0, fail.progress.solved)
        assertEquals(
            PuzzleSession(puzzleId = "p1", failed = true, hinted = false, finished = false, solved = false),
            repository.session(),
        )
        assertEquals(760, repository.player().rating)

        // A second wrong move is not rated again.
        assertNull(repository.recordFail("p1", 800))
        assertEquals(760, repository.player().rating)

        // Solving on retry is stored but does not change the rating.
        val retry = repository.recordSolve("p1", 800)!!
        assertFalse(retry.ratingCounted)
        assertEquals(760, retry.ratingAfter)
        assertEquals(2, retry.progress.attempts)
        assertEquals(1, retry.progress.solved)
        assertEquals(1, retry.progress.failed)
        assertEquals(PuzzlePlayer(760, 1, 0, 0), repository.player())
        assertTrue(repository.session()!!.finished)
    }

    @Test
    fun showingTheSolutionBeforeAnyMoveRecordsARatedFail() = runBlocking {
        repository.startSession("p1")

        val fail = repository.recordFail("p1", puzzleRating = 800)!!
        repository.finishSession("p1")

        assertTrue(fail.ratingCounted)
        assertEquals(760, fail.ratingAfter)
        assertEquals(1, repository.progress("p1")!!.failed)
        assertTrue(repository.session()!!.finished)
        // No rating change after the solution is shown.
        assertNull(repository.recordSolve("p1", 800))
        assertEquals(760, repository.player().rating)
    }

    @Test
    fun aHintBeforeAnyMoveMakesTheAttemptUnrated() = runBlocking {
        repository.startSession("p1")

        val hinted = repository.markHinted("p1")!!
        assertTrue(hinted.hinted)

        val outcome = repository.recordSolve("p1", 800)!!
        assertFalse(outcome.ratingCounted)
        assertEquals(800, outcome.ratingAfter)
        assertEquals(PuzzlePlayer(800, 0, 0, 0), repository.player())
        assertEquals(1, outcome.progress.solved)
    }

    @Test
    fun hintedOrFailedAttemptsNeverLowerTheRatingOnWrongMove() = runBlocking {
        repository.startSession("p1")
        repository.markHinted("p1")

        assertNull("A hinted puzzle has no rating change", repository.recordFail("p1", 800))
        assertEquals(PuzzlePlayer(800, 0, 0, 0), repository.player())
        assertNull(repository.progress("p1"))
    }

    @Test
    fun aFailedPuzzleStaysFailedAcrossARestart() = runBlocking {
        repository.startSession("p1")
        repository.recordFail("p1", 800)

        // A new repository on the same database is like an app restart.
        val restarted = RoomPuzzleProgressRepository(
            dao = database.puzzleProgressDao(),
            clock = { now },
            timeZone = TimeZone.getTimeZone("UTC"),
        )
        val session = restarted.session()!!
        assertEquals("p1", session.puzzleId)
        assertTrue(session.failed)
        assertFalse(session.finished)

        assertNull(restarted.recordFail("p1", 800))
        val retry = restarted.recordSolve("p1", 800)!!
        assertFalse(retry.ratingCounted)
        assertEquals(760, restarted.player().rating)
        assertEquals(1, restarted.player().ratedAttempts)
    }

    @Test
    fun aHintedPuzzleStaysUnratedAcrossARestart() = runBlocking {
        repository.startSession("p1")
        repository.markHinted("p1")

        val restarted = RoomPuzzleProgressRepository(
            dao = database.puzzleProgressDao(),
            clock = { now },
            timeZone = TimeZone.getTimeZone("UTC"),
        )
        assertTrue(restarted.session()!!.hinted)
        val outcome = restarted.recordSolve("p1", 800)!!
        assertFalse(outcome.ratingCounted)
        assertEquals(800, restarted.player().rating)
    }

    @Test
    fun startSessionKeepsAnUnfinishedAttemptOfTheSamePuzzle() = runBlocking {
        repository.startSession("p1")
        repository.markHinted("p1")

        val resumed = repository.startSession("p1")

        assertTrue("A rotation must keep the hinted state", resumed.hinted)
        assertFalse(resumed.finished)
    }

    @Test
    fun globalStreakCountsCleanFirstTrySolvesAndKeepsTheBest() = runBlocking {
        for (id in listOf("p1", "p2", "p3")) {
            repository.startSession(id)
            repository.recordSolve(id, 800)
        }
        assertEquals(3, repository.player().streak)
        assertEquals(3, repository.player().bestStreak)

        // A hint breaks the streak but keeps the best.
        repository.startSession("p4")
        repository.markHinted("p4")
        assertEquals(0, repository.player().streak)
        assertEquals(3, repository.player().bestStreak)
        repository.recordSolve("p4", 800)
        assertEquals(0, repository.player().streak)
        assertEquals(3, repository.player().bestStreak)

        // A failed puzzle breaks the streak too.
        repository.startSession("p5")
        repository.recordFail("p5", 800)
        assertEquals(0, repository.player().streak)
        repository.recordSolve("p5", 800)
        assertEquals(0, repository.player().streak)
        assertEquals(3, repository.player().bestStreak)

        // A clean solve starts a new streak, and the best stays the highest.
        repository.startSession("p6")
        repository.recordSolve("p6", 800)
        assertEquals(1, repository.player().streak)
        assertEquals(3, repository.player().bestStreak)
    }

    @Test
    fun ratingMovesFasterForTheFirst30RatedPuzzles() = runBlocking {
        val changes = (1..31).map { index ->
            val before = repository.player().rating
            repository.startSession("p$index")
            val outcome = repository.recordSolve("p$index", puzzleRating = before)!!
            outcome.ratingAfter - before
        }

        assertEquals(40, changes[0])
        assertEquals(40, changes[9])
        assertEquals(24, changes[10])
        assertEquals(24, changes[29])
        assertEquals(16, changes[30])
        assertEquals(31, repository.player().ratedAttempts)
        assertEquals(31, repository.player().streak)
        assertEquals(31, repository.player().bestStreak)
    }

    @Test
    fun dailyPuzzleDoesNotChangeRatingAndKeepsADailyStreak() = runBlocking {
        val day = DailyPuzzle.MILLIS_PER_DAY
        now = 3 * day
        repository.startSession("d1", PuzzleMode.DAILY)
        val first = repository.recordSolve("d1", 800, PuzzleMode.DAILY)!!
        assertFalse(first.ratingCounted)
        assertEquals(800, first.ratingAfter)
        assertEquals(PuzzlePlayer(800, 0, 0, 0, dailyStreak = 1, dailyBestStreak = 1, dailyLastDay = 3), repository.player())
        assertEquals(1, repository.player().dailyStreakOn(3))

        // The same day keeps the streak and the puzzle stays finished.
        repository.startSession("d1", PuzzleMode.DAILY)
        assertNull("A finished daily puzzle is not rated again", repository.recordSolve("d1", 800, PuzzleMode.DAILY))
        assertEquals(1, repository.player().dailyStreak)

        // The next day adds one.
        now = 4 * day
        repository.startSession("d2", PuzzleMode.DAILY)
        repository.recordSolve("d2", 800, PuzzleMode.DAILY)
        assertEquals(2, repository.player().dailyStreak)
        assertEquals(2, repository.player().dailyBestStreak)
        assertEquals(800, repository.player().rating)
        assertEquals(0, repository.player().ratedAttempts)
        assertEquals(0, repository.player().streak)

        // A missed day shows 0 and the next solve starts a new streak, keeping the best.
        now = 6 * day
        assertEquals(0, repository.player().dailyStreakOn(6))
        repository.startSession("d3", PuzzleMode.DAILY)
        repository.recordSolve("d3", 800, PuzzleMode.DAILY)
        assertEquals(1, repository.player().dailyStreak)
        assertEquals(2, repository.player().dailyBestStreak)
        assertEquals(800, repository.player().rating)
    }

    @Test
    fun normalThemeAndDailyKeepSeparateUnfinishedAttempts() = runBlocking {
        repository.startSession("n1", PuzzleMode.NORMAL)
        repository.recordFail("n1", 800, PuzzleMode.NORMAL)
        assertEquals(760, repository.player().rating)

        repository.startSession("t1", PuzzleMode.THEME, theme = "fork")
        repository.markHinted("t1", PuzzleMode.THEME)

        repository.startSession("d1", PuzzleMode.DAILY)
        repository.recordSolve("d1", 800, PuzzleMode.DAILY)
        assertEquals("The daily puzzle must not change the rating", 760, repository.player().rating)
        assertEquals(1, repository.player().ratedAttempts)

        val normal = repository.session(PuzzleMode.NORMAL)!!
        assertEquals("n1", normal.puzzleId)
        assertTrue(normal.failed)
        assertFalse(normal.finished)
        val theme = repository.session(PuzzleMode.THEME)!!
        assertEquals("t1", theme.puzzleId)
        assertEquals("fork", theme.theme)
        assertTrue(theme.hinted)
        assertFalse(theme.finished)
        val daily = repository.session(PuzzleMode.DAILY)!!
        assertEquals("d1", daily.puzzleId)
        assertTrue(daily.finished)
        assertTrue(daily.solved)

        // Solving the resumed normal puzzle is not rated a second time.
        val retry = repository.recordSolve("n1", 800, PuzzleMode.NORMAL)!!
        assertFalse(retry.ratingCounted)
        assertEquals(760, repository.player().rating)
        assertEquals(1, repository.player().ratedAttempts)
        // The hinted theme attempt also stays unrated.
        val themeSolve = repository.recordSolve("t1", 800, PuzzleMode.THEME)!!
        assertFalse(themeSolve.ratingCounted)
        assertEquals(760, repository.player().rating)
    }

    @Test
    fun progressOfSeveralPuzzlesIsStoredSeparately() = runBlocking {
        repository.startSession("p1")
        repository.recordSolve("p1", 800)
        repository.startSession("p2")
        repository.recordFail("p2", 1200)

        val all = repository.allProgress().associateBy { it.puzzleId }
        assertEquals(setOf("p1", "p2"), all.keys)
        assertEquals(1, all.getValue("p1").solved)
        assertEquals(0, all.getValue("p1").failed)
        assertEquals(0, all.getValue("p2").solved)
        assertEquals(1, all.getValue("p2").failed)
    }
}
