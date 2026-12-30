package io.github.saravanaa2411.kuttyknight.core.data.puzzle

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.saravanaa2411.kuttyknight.core.data.ChessDatabase
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.TimeZone
import kotlin.random.Random

/** Trainer picks from the rating pool and never repeats a puzzle before the pool is used up. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PuzzleTrainerTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private lateinit var database: ChessDatabase
    private lateinit var progress: RoomPuzzleProgressRepository
    private var now = 100L

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(context, ChessDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        progress = RoomPuzzleProgressRepository(
            dao = database.puzzleProgressDao(),
            clock = {
                now += 10
                now
            },
            timeZone = TimeZone.getTimeZone("UTC"),
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun nextPuzzleUsesOnlyThePoolAndDoesNotRepeatUntilUsedUp() = runBlocking {
        val pool = (1..5).map { puzzle("p$it", 790 + it * 10) }
        val far = puzzle("far", 1500)
        val repository = FakePuzzleRepository(pool + far)
        val trainer = PuzzleTrainer(repository, progress, Random(7))
        val seen = mutableListOf<String>()

        repeat(5) {
            val chosen = trainer.nextPuzzle()!!
            assertTrue("Puzzle ${chosen.id} is outside the pool", chosen in pool)
            assertEquals("Puzzle ${chosen.id} repeated before the pool was used up", false, chosen.id in seen)
            seen += chosen.id
            // A hinted solve stores the attempt but keeps the rating at 800, so the pool stays.
            trainer.markHinted(chosen)
            trainer.recordSolve(chosen)
        }

        assertEquals(pool.map { it.id }.toSet(), seen.toSet())
        assertEquals(PuzzlePlayer(rating = 800, ratedAttempts = 0), progress.player())

        // All puzzles were attempted: a new pass starts with the puzzle played longest ago.
        assertEquals(seen.first(), trainer.nextPuzzle()!!.id)
    }

    @Test
    fun nextPuzzleResumesAnUnfinishedAttemptAfterARestart() = runBlocking {
        val pool = (1..3).map { puzzle("p$it", 800 + it * 10) }
        val repository = FakePuzzleRepository(pool)
        val trainer = PuzzleTrainer(repository, progress, Random(1))

        val chosen = trainer.nextPuzzle()!!
        trainer.markHinted(chosen)

        // A new trainer on the same data is like an app restart in the middle of a puzzle.
        val restarted = PuzzleTrainer(repository, progress, Random(2))
        assertEquals(chosen.id, restarted.nextPuzzle()!!.id)
    }

    @Test
    fun ratedAttemptMovesTheRatingAndThePoolFollowsIt() = runBlocking {
        val easy = puzzle("easy", 600)
        val around = (1..3).map { puzzle("around$it", 780 + it * 10) }
        val hard = puzzle("hard", 1200)
        val trainer = PuzzleTrainer(FakePuzzleRepository(listOf(easy, hard) + around), progress, Random(3))

        val chosen = trainer.nextPuzzle()!!
        val outcome = trainer.recordSolve(chosen)!!

        val expected = PuzzleRating.newRating(800, chosen.rating, solved = true, ratedAttemptsBefore = 0)
        assertEquals(expected, outcome.ratingAfter)
        assertEquals(expected, progress.player().rating)
        assertTrue(outcome.ratingAfter > 800)
        assertEquals(1, outcome.progress.solved)
        assertEquals(1, progress.player().streak)
    }

    @Test
    fun themePracticeUsesTheThemePoolAndTheRatedRules() = runBlocking {
        val fork = puzzle("f1", 800, themes = listOf("fork"))
        val pin = puzzle("p1", 800, themes = listOf("pin"))
        val trainer = PuzzleTrainer(FakePuzzleRepository(listOf(fork, pin)), progress, Random(1))

        val chosen = trainer.nextPuzzle(PuzzleMode.THEME, PuzzleTheme.FORK)!!
        assertEquals("f1", chosen.id)
        assertEquals("fork", progress.session(PuzzleMode.THEME)!!.theme)

        // A wrong move records a rated fail, the same as the normal trainer.
        val fail = trainer.recordWrongMove(chosen, PuzzleMode.THEME)!!
        assertTrue(fail.ratingCounted)
        assertEquals(760, progress.player().rating)
        assertEquals(760, fail.ratingAfter)

        // Coming back to the same theme resumes the failed attempt.
        assertEquals("f1", trainer.nextPuzzle(PuzzleMode.THEME, PuzzleTheme.FORK)!!.id)
        assertEquals(760, trainer.recordSolve(chosen, PuzzleMode.THEME)!!.ratingAfter)
    }

    @Test
    fun themeSummariesCountSolvedPuzzlesPerTheme() = runBlocking {
        val forkAndEndgame = puzzle("fe", 800, themes = listOf("fork", "endgame"))
        val pin = puzzle("p", 800, themes = listOf("pin"))
        val trainer = PuzzleTrainer(FakePuzzleRepository(listOf(forkAndEndgame, pin)), progress, Random(1))

        progress.startSession("fe", PuzzleMode.NORMAL)
        progress.recordSolve("fe", 800, PuzzleMode.NORMAL)

        val counts = trainer.themeSummaries().associate { it.theme to it.solved }
        assertEquals(PuzzleTheme.entries.toSet(), counts.keys)
        assertEquals(1, counts[PuzzleTheme.FORK])
        assertEquals(1, counts[PuzzleTheme.ENDGAME])
        assertEquals(0, counts[PuzzleTheme.PIN])
        assertEquals(0, counts[PuzzleTheme.SKEWER])
        assertEquals(0, counts[PuzzleTheme.MATE_IN_1])
        assertEquals(0, counts[PuzzleTheme.MATE_IN_2])
        assertEquals(0, counts[PuzzleTheme.BACK_RANK])
    }

    @Test
    fun dailyPuzzleStaysTheSameAllDayAndChangesNextDay() = runBlocking {
        val day = DailyPuzzle.MILLIS_PER_DAY
        val pool = listOf(puzzle("a", 800), puzzle("b", 810), puzzle("c", 820))
        val trainer = PuzzleTrainer(FakePuzzleRepository(pool), progress, Random(1))

        now = 5 * day
        val first = trainer.nextPuzzle(PuzzleMode.DAILY)!!
        assertEquals(first.id, trainer.nextPuzzle(PuzzleMode.DAILY)!!.id)
        assertEquals("The daily puzzle must not change the rating", 800, trainer.recordSolve(first, PuzzleMode.DAILY)!!.ratingAfter)

        now = 6 * day
        val nextDay = trainer.nextPuzzle(PuzzleMode.DAILY)!!
        assertTrue("The next day must pick another puzzle", nextDay.id != first.id)
    }

    private fun puzzle(id: String, rating: Int, themes: List<String> = listOf("fork")): Puzzle = Puzzle(
        id = id,
        fen = "fen",
        moves = listOf("e2e4"),
        rating = rating,
        ratingDeviation = 80,
        popularity = 90,
        plays = 500,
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
