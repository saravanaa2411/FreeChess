package io.github.saravanaa2411.kuttyknight.core.data.puzzle

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.saravanaa2411.kuttyknight.core.chess.GameState
import io.github.saravanaa2411.kuttyknight.core.chess.MoveResult
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** Loads the real bundled puzzle database from the assets and checks the data. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BundledPuzzleRepositoryTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private lateinit var repository: BundledPuzzleRepository

    @Before
    fun setUp() {
        repository = BundledPuzzleRepository(context)
    }

    @Test
    fun assetIsUnderFiveMegabytesAndHoldsAboutTwentyThousandPuzzles() = runBlocking {
        val bytes = context.assets.open(BundledPuzzleRepository.ASSET_NAME).use { input ->
            var total = 0L
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                total += read
            }
            total
        }
        assertTrue("Asset is $bytes bytes, expected under 5,000,000", bytes < 5_000_000)
        val count = repository.count()
        assertTrue("Expected about 20,000 puzzles, found $count", count in 19_000..21_000)
    }

    @Test
    fun everyBundledPuzzleHasLegalMovesFromItsFen() = runBlocking {
        val total = repository.count()
        val puzzles = repository.puzzlesByRating(limit = total)
        assertEquals(total, puzzles.size)
        for (puzzle in puzzles) {
            assertTrue("Blank id", puzzle.id.isNotBlank())
            assertTrue("No moves on ${puzzle.id}", puzzle.moves.isNotEmpty())
            assertTrue("No themes on ${puzzle.id}", puzzle.themes.isNotEmpty())
            val start = GameState.fromFen(puzzle.fen)
            assertNotNull("Bad FEN on ${puzzle.id}: ${puzzle.fen}", start)
            assertTrue("No legal moves on ${puzzle.id}", start!!.legalMoves().isNotEmpty())
            var state = start
            for (uci in puzzle.moves) {
                val result = state.makeMoveUci(uci)
                assertTrue(
                    "Illegal move $uci on ${puzzle.id} from ${puzzle.fen}: $result",
                    result is MoveResult.Played,
                )
            }
        }
    }

    @Test
    fun oldPrivateCopyIsReplacedWhenTheBundledVersionDiffers() = runBlocking {
        val version = context.assets.open(BundledPuzzleRepository.VERSION_ASSET_NAME)
            .bufferedReader().use { it.readText().trim() }
        val databaseFile = context.getDatabasePath(BundledPuzzleRepository.DATABASE_NAME)
        val folder = databaseFile.parentFile!!
        folder.mkdirs()
        databaseFile.writeText("old puzzle data")
        val marker = File(folder, "${BundledPuzzleRepository.DATABASE_NAME}.version")
        marker.writeText("old-version")

        val count = BundledPuzzleRepository(context).count()

        assertTrue("Expected about 20,000 puzzles, found $count", count in 19_000..21_000)
        assertEquals(version, marker.readText().trim())
        assertFalse(File(folder, "${BundledPuzzleRepository.DATABASE_NAME}.tmp").exists())
    }

    @Test
    fun storedPuzzlesKeepTheOpponentSetupMove() = runBlocking {
        val puzzles = repository.puzzlesByRating(limit = 50)

        assertTrue("Expected setup moves in the bundled data", puzzles.any { it.setupMove != null })
        for (puzzle in puzzles) {
            val setup = puzzle.setupMove ?: continue
            assertTrue("Bad setup move $setup on ${puzzle.id}", Regex("[a-h][1-8][a-h][1-8][qrbn]?").matches(setup))
        }
    }

    @Test
    fun puzzleByIdReturnsTheStoredPuzzleAndNullForUnknownIds() = runBlocking {
        val first = repository.puzzlesByRating(limit = 1).single()
        assertEquals(first, repository.puzzle(first.id))
        assertEquals(first, repository.puzzleAt(0))
        assertNull(repository.puzzleAt(repository.count()))
        assertNull(repository.puzzleAt(-1))
        assertNull(repository.puzzle("not-a-puzzle"))
    }

    @Test
    fun ratingQueriesUseTheRangeAndPageWithoutDuplicates() = runBlocking {
        val page = repository.puzzlesByRating(minRating = 1200, maxRating = 1300, limit = 50)
        assertEquals(50, page.size)
        assertTrue(page.all { it.rating in 1200..1300 })
        assertEquals(page.map { it.rating }.sorted(), page.map { it.rating })
        val next = repository.puzzlesByRating(minRating = 1200, maxRating = 1300, limit = 50, offset = 50)
        assertEquals(50, next.size)
        assertTrue((page.map { it.id }.toSet() intersect next.map { it.id }.toSet()).isEmpty())
        assertEquals(page + next, repository.puzzlesByRating(1200, 1300, limit = 100))
    }

    @Test
    fun ratingsAreSpreadEvenlyOverTheRange() = runBlocking {
        for (low in 400 until 2500 step 100) {
            val high = if (low == 2400) 2500 else low + 99
            val band = repository.puzzlesByRating(low, high, limit = 2000)
            assertTrue("Band $low-$high has ${band.size} puzzles", band.size in 900..1000)
            assertTrue("Rating outside $low-$high in band", band.all { it.rating in low..high })
        }
    }

    @Test
    fun themeQueriesReturnPuzzlesWithThatThemeInRatingOrder() = runBlocking {
        val themes = repository.themeNames()
        assertEquals(themes.sorted(), themes)
        assertTrue("Expected fork in themes", "fork" in themes)
        assertTrue("Expected mateIn2 in themes", "mateIn2" in themes)
        assertTrue("Expected endgame in themes", "endgame" in themes)

        for (theme in listOf("fork", "pin", "mateIn2", "endgame")) {
            val list = repository.puzzlesByTheme(theme, limit = 20)
            assertEquals("Theme $theme has ${list.size} puzzles in the first page", 20, list.size)
            assertTrue("Theme $theme missing on a returned puzzle", list.all { theme in it.themes })
            assertEquals(list.map { it.rating }.sorted(), list.map { it.rating })
        }

        val ranged = repository.puzzlesByTheme(
            theme = "fork",
            minRating = 1200,
            maxRating = 1400,
            limit = 30,
        )
        assertEquals(30, ranged.size)
        assertTrue(ranged.all { it.rating in 1200..1400 && "fork" in it.themes })

        val paged = repository.puzzlesByTheme("fork", limit = 10, offset = 10)
        val firstPage = repository.puzzlesByTheme("fork", limit = 10)
        assertTrue((paged.map { it.id }.toSet() intersect firstPage.map { it.id }.toSet()).isEmpty())

        assertTrue(repository.puzzlesByTheme("noSuchTheme", limit = 10).isEmpty())
    }
}
