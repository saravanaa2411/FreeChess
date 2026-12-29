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

/** Puzzle rating and progress storage in the main Room database. */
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
        repository = RoomPuzzleProgressRepository(database.puzzleProgressDao()) { now }
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun playerStartsAt800WithNoAttempts() = runBlocking {
        assertEquals(PuzzlePlayer(rating = 800, ratedAttempts = 0), repository.player())
        assertNull(repository.progress("p1"))
        assertTrue(repository.allProgress().isEmpty())
    }

    @Test
    fun firstRatedSolveGainsRatingAndStoresProgress() = runBlocking {
        val outcome = repository.recordAttempt("p1", puzzleRating = 800, solved = true)

        assertTrue(outcome.ratingCounted)
        assertEquals(800, outcome.ratingBefore)
        assertEquals(840, outcome.ratingAfter)
        assertEquals(PuzzlePlayer(840, 1), outcome.player)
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
        assertEquals(PuzzlePlayer(840, 1), repository.player())
    }

    @Test
    fun failedAttemptLowersRatingResetsStreakAndCountsAFail() = runBlocking {
        repository.recordAttempt("p1", puzzleRating = 800, solved = true)
        now = 2_000L

        val outcome = repository.recordAttempt("p1", puzzleRating = 800, solved = false)

        assertEquals(PuzzleRating.newRating(840, 800, solved = false, ratedAttemptsBefore = 1), outcome.ratingAfter)
        assertTrue(outcome.ratingAfter < 840)
        assertEquals(PuzzlePlayer(outcome.ratingAfter, 2), outcome.player)
        assertEquals(2, outcome.progress.attempts)
        assertEquals(1, outcome.progress.solved)
        assertEquals(1, outcome.progress.failed)
        assertEquals(0, outcome.progress.streak)
        assertEquals(2_000L, outcome.progress.lastAttemptAt)
    }

    @Test
    fun streakCountsConsecutiveSolves() = runBlocking {
        repository.recordAttempt("p1", 800, solved = true)
        repository.recordAttempt("p1", 800, solved = true)
        assertEquals(2, repository.progress("p1")!!.streak)

        repository.recordAttempt("p1", 800, solved = false)
        assertEquals(0, repository.progress("p1")!!.streak)

        repository.recordAttempt("p1", 800, solved = true)
        assertEquals(1, repository.progress("p1")!!.streak)
    }

    @Test
    fun hintOrRetryGivesNoRatingGainOrLoss() = runBlocking {
        val hinted = repository.recordAttempt("p1", 800, solved = true, hinted = true)
        assertFalse(hinted.ratingCounted)
        assertEquals(800, hinted.ratingAfter)
        assertEquals(800, hinted.player.rating)
        assertEquals(0, hinted.player.ratedAttempts)
        assertEquals(1, hinted.progress.attempts)
        assertEquals(1, hinted.progress.solved)

        val retried = repository.recordAttempt("p1", 800, solved = true, retried = true)
        assertFalse(retried.ratingCounted)
        assertEquals(800, retried.ratingAfter)
        assertEquals(0, retried.player.ratedAttempts)
        assertEquals(2, retried.progress.attempts)
        assertEquals(2, retried.progress.solved)

        val hintedFail = repository.recordAttempt("p1", 800, solved = false, hinted = true)
        assertFalse(hintedFail.ratingCounted)
        assertEquals(800, hintedFail.ratingAfter)
        assertEquals(0, hintedFail.player.ratedAttempts)
        assertEquals(1, hintedFail.progress.failed)
        assertEquals(0, hintedFail.progress.streak)

        assertEquals(PuzzlePlayer(800, 0), repository.player())
    }

    @Test
    fun ratingMovesFasterForTheFirst30RatedPuzzles() = runBlocking {
        val changes = (1..31).map { index ->
            val before = repository.player().rating
            val outcome = repository.recordAttempt("p$index", puzzleRating = before, solved = true)
            outcome.ratingAfter - before
        }

        assertEquals(40, changes[0])
        assertEquals(40, changes[9])
        assertEquals(24, changes[10])
        assertEquals(24, changes[29])
        assertEquals(16, changes[30])
        assertEquals(31, repository.player().ratedAttempts)
    }

    @Test
    fun progressOfSeveralPuzzlesIsStoredSeparately() = runBlocking {
        repository.recordAttempt("p1", 800, solved = true)
        repository.recordAttempt("p2", 1200, solved = false)

        val all = repository.allProgress().associateBy { it.puzzleId }
        assertEquals(setOf("p1", "p2"), all.keys)
        assertEquals(1, all.getValue("p1").solved)
        assertEquals(0, all.getValue("p1").failed)
        assertEquals(0, all.getValue("p2").solved)
        assertEquals(1, all.getValue("p2").failed)
    }
}
