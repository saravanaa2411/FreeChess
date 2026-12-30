package io.github.saravanaa2411.kuttyknight.core.data.opening

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.saravanaa2411.kuttyknight.core.chess.GameState
import io.github.saravanaa2411.kuttyknight.core.chess.MoveResult
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The bundled opening names: several openings, transposition, leaving theory, custom FEN. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OpeningBookTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private lateinit var book: BundledOpeningBook

    @Before
    fun setUp() {
        book = BundledOpeningBook(context)
    }

    private suspend fun latest(vararg ucis: String): Opening? =
        OpeningMatcher.latest(book, GameState.START_FEN, ucis.toList())

    private suspend fun nameAfter(vararg ucis: String): String? = latest(*ucis)?.name

    @Test
    fun assetIsCompactValidAndHoldsTheDataset() = runBlocking {
        val bytes = context.assets.open(BundledOpeningBook.ASSET_NAME).use { input ->
            var total = 0L
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                total += read
            }
            total
        }
        assertTrue("Opening asset is $bytes bytes, expected under 600,000", bytes < 600_000)

        val entries = BundledOpeningBook.parse(
            context.assets.open(BundledOpeningBook.ASSET_NAME).bufferedReader(Charsets.UTF_8)
                .use { it.lineSequence().toList().asSequence() },
        )
        assertTrue("Expected about 3,800 openings, found ${entries.size}", entries.size in 3_700..4_000)
        for ((key, opening) in entries) {
            val parts = key.split(' ')
            assertEquals("Bad key: $key", 4, parts.size)
            assertTrue("Bad side to move in $key", parts[1] == "w" || parts[1] == "b")
            assertTrue("Bad ECO ${opening.eco}", Regex("[A-E]\\d\\d").matches(opening.eco))
            assertTrue("Empty name for $key", opening.name.isNotBlank())
        }
        assertNull(book.lookup("not-a-position"))
    }

    @Test
    fun severalOpeningsHaveTheirNames() = runBlocking {
        assertEquals("Ruy Lopez", nameAfter("e2e4", "e7e5", "g1f3", "b8c6", "f1b5"))
        assertEquals(
            "Ruy Lopez: Morphy Defense",
            nameAfter("e2e4", "e7e5", "g1f3", "b8c6", "f1b5", "a7a6"),
        )
        assertEquals("Italian Game", nameAfter("e2e4", "e7e5", "g1f3", "b8c6", "f1c4"))
        assertEquals("Sicilian Defense", nameAfter("e2e4", "c7c5"))
        assertEquals("Queen's Gambit", nameAfter("d2d4", "d7d5", "c2c4"))
        assertEquals("English Opening", nameAfter("c2c4"))
    }

    @Test
    fun transpositionsFindTheSameOpeningByPosition() = runBlocking {
        // Nimzo-Indian Defense: the same position in two move orders.
        val nimzoA = OpeningMatcher.byPly(
            book,
            GameState.START_FEN,
            listOf("d2d4", "g8f6", "c2c4", "e7e6", "b1c3", "f8b4"),
        )
        val nimzoB = OpeningMatcher.byPly(
            book,
            GameState.START_FEN,
            listOf("c2c4", "e7e6", "b1c3", "g8f6", "d2d4", "f8b4"),
        )
        assertEquals("Nimzo-Indian Defense", nimzoA!!.last()!!.name)
        assertEquals("Nimzo-Indian Defense", nimzoB!!.last()!!.name)
        assertEquals("E20", nimzoA.last()!!.eco)

        // Queen's Gambit Declined: d4 first or c4 first.
        assertEquals(
            "Queen's Gambit Declined",
            nameAfter("d2d4", "d7d5", "c2c4", "e7e6"),
        )
        assertEquals(
            "Queen's Gambit Declined",
            nameAfter("c2c4", "e7e6", "d2d4", "d7d5"),
        )
    }

    @Test
    fun theNameFollowsTheLatestKnownOpeningAndStaysAfterLeavingTheory() = runBlocking {
        val moves = mutableListOf(
            "e2e4", "e7e5", "g1f3", "b8c6", "f1b5",
        )
        assertEquals("Ruy Lopez", OpeningMatcher.latest(book, GameState.START_FEN, moves)!!.name)
        // Known theory continues to a deeper name.
        moves += listOf("a7a6")
        assertEquals(
            "Ruy Lopez: Morphy Defense",
            OpeningMatcher.latest(book, GameState.START_FEN, moves)!!.name,
        )
        // A move outside the data leaves theory. The latest known name stays.
        moves += listOf("h2h3")
        val state = GameState.startPosition()
        moves.forEach { state.makeMoveUci(it) }
        assertNull("The position after h3 must not be in the opening data", book.lookup(state.positionKey()))
        assertEquals(
            "Ruy Lopez: Morphy Defense",
            OpeningMatcher.latest(book, GameState.START_FEN, moves)!!.name,
        )
        // The per-ply list keeps the name for every later position too.
        val byPly = OpeningMatcher.byPly(book, GameState.START_FEN, moves)!!
        assertEquals(moves.size + 1, byPly.size)
        assertEquals("Ruy Lopez: Morphy Defense", byPly.last()!!.name)
    }

    @Test
    fun aGameFromACustomFenHasNoOpeningName() = runBlocking {
        // The position after 1. e4, with the moves of the Ruy Lopez after it.
        val customFen = "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq - 0 1"
        assertNull(OpeningMatcher.byPly(book, customFen, listOf("e7e5", "g1f3", "b8c6", "f1b5")))
        assertNull(OpeningMatcher.latest(book, customFen, listOf("e7e5", "g1f3", "b8c6", "f1b5")))
    }

    @Test
    fun enPassantIsPartOfTheKeyOnlyWhenACaptureIsPossible() = runBlocking {
        // After 1. e4 the FEN has e3 as the en passant square, but no black pawn can capture.
        val noCapture = GameState.fromFen(
            "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e3 0 1",
        )!!
        assertTrue("No ep capture is possible: ${noCapture.positionKey()}", noCapture.positionKey().endsWith(" -"))

        // A position with a real en passant capture keeps the square and matches the data.
        val withCapture = GameState.startPosition()
        listOf(
            "e2e4", "e7e5", "g1f3", "b8c6", "f1c4", "f8c5", "c2c3", "g8f6",
            "d2d4", "e5d4", "e4e5", "d7d5",
        ).forEach { assertTrue(withCapture.makeMoveUci(it) is MoveResult.Played) }
        assertTrue("A real ep capture must keep d6: ${withCapture.positionKey()}", withCapture.positionKey().endsWith(" d6"))
        val opening = book.lookup(withCapture.positionKey())
        assertNotNull("The ep position must match the opening data", opening)
        assertEquals("C54", opening!!.eco)
        assertEquals("Italian Game: Classical Variation, Greco Gambit, Modern Line", opening.name)
    }

    @Test
    fun everyDatasetLineReplaysLegallyAndMapsToItsEcoAndName() = runBlocking {
        val entries = BundledOpeningBook.parse(
            context.assets.open(BundledOpeningBook.ASSET_NAME).bufferedReader(Charsets.UTF_8)
                .use { it.lineSequence().toList().asSequence() },
        )
        val stream = javaClass.classLoader!!.getResourceAsStream("openings_lines.tsv")
        assertNotNull("Test fixture openings_lines.tsv is missing", stream)
        var lines = 0
        stream!!.bufferedReader(Charsets.UTF_8).useLines { rows ->
            for (row in rows) {
                if (row.isBlank()) continue
                val parts = row.split('\t')
                assertEquals("Bad fixture row: $row", 3, parts.size)
                val (eco, name, movesText) = parts
                val state = GameState.startPosition()
                for (uci in movesText.split(' ')) {
                    val result = state.makeMoveUci(uci)
                    assertTrue("Illegal dataset move $uci in $name ($row): $result", result is MoveResult.Played)
                }
                val mapped = entries[state.positionKey()]
                assertEquals("Position of $name must map to its ECO and name", Opening(eco, name), mapped)
                lines++
            }
        }
        assertEquals("Expected every dataset line in the fixture", entries.size, lines)
    }
}
