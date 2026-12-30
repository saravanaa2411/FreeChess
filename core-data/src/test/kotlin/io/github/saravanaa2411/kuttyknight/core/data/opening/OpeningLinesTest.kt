package io.github.saravanaa2411.kuttyknight.core.data.opening

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.saravanaa2411.kuttyknight.core.chess.Color
import io.github.saravanaa2411.kuttyknight.core.chess.GameState
import io.github.saravanaa2411.kuttyknight.core.chess.MoveResult
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The bundled opening lines: format, sides, legal moves and bundled opening names. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OpeningLinesTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun loadLines(): List<OpeningLine> = runBlocking {
        BundledOpeningLineRepository(context).lines()
    }

    private fun openingBook(): Map<String, Opening> {
        val text = context.assets.open(BundledOpeningBook.ASSET_NAME)
            .bufferedReader(Charsets.UTF_8)
            .use { it.readText() }
        return BundledOpeningBook.parse(text.lineSequence())
    }

    @Test
    fun thereAreEightLinesWithMixedSidesSixToEightMovesAndOneShortSentence() {
        val lines = loadLines()

        assertEquals(8, lines.size)
        assertEquals("Line ids must be unique", 8, lines.map { it.id }.toSet().size)
        assertTrue("White lines are missing", lines.any { it.learnerColor == Color.WHITE })
        assertTrue("Black lines are missing", lines.any { it.learnerColor == Color.BLACK })
        for (line in lines) {
            assertTrue("${line.id}: full moves ${line.fullMoves} not in 6..8", line.fullMoves in 6..8)
            assertTrue("${line.id}: name is blank", line.name.isNotBlank())
            val sentence = line.sentence
            assertTrue("${line.id}: sentence is blank", sentence.isNotBlank())
            assertTrue("${line.id}: sentence must end with a full stop", sentence.endsWith("."))
            assertTrue("${line.id}: sentence has a tab or newline", !sentence.contains('\t') && !sentence.contains('\n'))
            val terminators = sentence.count { it == '.' || it == '!' || it == '?' }
            assertEquals("${line.id}: sentence must be one sentence", 1, terminators)
            assertTrue("${line.id}: sentence is too long", sentence.split(' ').size <= 16)
        }
    }

    @Test
    fun everyLineReplaysLegallyAndMatchesTheBundledOpeningName() {
        val lines = loadLines()
        val book = openingBook()

        for (line in lines) {
            val state = GameState.startPosition()
            var latest: Opening? = book[state.positionKey()]
            for ((index, uci) in line.moves.withIndex()) {
                val result = state.makeMoveUci(uci)
                assertTrue("${line.id}: illegal move $uci at ply $index: $result", result is MoveResult.Played)
                val found = book[state.positionKey()]
                if (found != null) latest = found
            }
            assertNotNull("${line.id}: no bundled opening name was found in the line", latest)
            val matches = latest!!.name.startsWith(line.name) ||
                latest.name.endsWith(": ${line.name}")
            assertTrue(
                "${line.id}: bundled name '${latest.name}' does not match line name '${line.name}'",
                matches,
            )
            assertTrue("${line.id}: ECO code is blank", latest.eco.isNotBlank())

            // The learner has at least three moves in every line.
            val firstLearnerPly = if (line.learnerColor == Color.WHITE) 0 else 1
            val learnerMoves = line.moves.indices.count { it % 2 == firstLearnerPly }
            assertTrue("${line.id}: too few learner moves", learnerMoves >= 3)
        }
    }
}
