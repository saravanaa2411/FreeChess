package io.github.saravanaa2411.chessteacher.feature.play

import io.github.saravanaa2411.chessteacher.core.chess.Color
import io.github.saravanaa2411.chessteacher.core.chess.GameState
import io.github.saravanaa2411.chessteacher.core.data.game.FakeGameRepository
import io.github.saravanaa2411.chessteacher.core.data.game.GameOutcome
import io.github.saravanaa2411.chessteacher.core.data.game.GameRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class GamesViewModelTest {

    private val repository = FakeGameRepository()

    private fun viewModel() = GamesViewModel(repository, Dispatchers.Default)

    private fun saveGame(
        moves: List<String> = listOf("e2e4", "e7e5"),
        level: Int = 5,
        startedAt: Long = 100L,
        outcome: GameOutcome = GameOutcome.WHITE_WINS,
        pgn: String? = null,
    ): Long = runBlocking {
        val game = GameState.startPosition()
        for (move in moves) game.makeMoveUci(move)
        repository.save(
            null,
            GameRecord(
                startedAt = startedAt,
                pgn = pgn ?: game.toPgn(),
                fen = game.toFen(),
                humanColor = Color.WHITE,
                level = level,
                outcome = outcome,
            ),
        )
    }

    private fun await(what: String, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 5_000
        while (System.currentTimeMillis() < deadline) {
            if (condition()) return
            Thread.sleep(10)
        }
        fail("Timed out waiting until $what")
    }

    @Test
    fun theListShowsTheGamesNewestFirst() {
        saveGame(startedAt = 100L)
        saveGame(startedAt = 300L, level = 9)
        val viewModel = viewModel()

        viewModel.start()

        await("the list is loaded") { !viewModel.uiState.value.loading }
        val games = viewModel.uiState.value.games
        assertEquals(2, games.size)
        assertEquals(300L, games[0].startedAt)
        assertEquals(9, games[0].level)
        viewModel.close()
    }

    @Test
    fun aGameOpensOnItsLastPosition() {
        val id = saveGame(moves = listOf("e2e4", "e7e5", "g1f3"))
        val viewModel = viewModel()

        viewModel.open(id)

        await("the game is open") { viewModel.uiState.value.review != null }
        val review = viewModel.uiState.value.review!!
        assertEquals(3, review.moveCount)
        assertEquals(3, review.index)
        assertEquals("Move 3 of 3", review.moveLabel)
        assertEquals("White wins", review.resultText)
        assertFalse(review.canGoNext)
        assertTrue(review.canGoPrevious)
        assertEquals(listOf("e4", "e5", "Nf3"), review.moves)
        viewModel.close()
    }

    @Test
    fun previousAndNextStepThroughTheMoves() {
        val id = saveGame(moves = listOf("e2e4", "e7e5", "g1f3"))
        val viewModel = viewModel()
        viewModel.open(id)
        await("the game is open") { viewModel.uiState.value.review != null }

        viewModel.previousMove()
        assertEquals(2, viewModel.uiState.value.review!!.index)

        viewModel.previousMove()
        viewModel.previousMove()
        val start = viewModel.uiState.value.review!!
        assertEquals(0, start.index)
        assertEquals("Start position", start.moveLabel)
        assertEquals(32, start.board.pieces.size)
        assertFalse(start.canGoPrevious)

        viewModel.nextMove()
        assertEquals(1, viewModel.uiState.value.review!!.index)
        viewModel.close()
    }

    @Test
    fun closingTheReviewShowsTheListAgain() {
        val id = saveGame()
        val viewModel = viewModel()
        viewModel.open(id)
        await("the game is open") { viewModel.uiState.value.review != null }

        viewModel.closeReview()

        assertNull(viewModel.uiState.value.review)
        viewModel.close()
    }

    @Test
    fun deleteNeedsAConfirmation() {
        val id = saveGame()
        val viewModel = viewModel()
        viewModel.start()
        await("the list is loaded") { viewModel.uiState.value.games.size == 1 }

        viewModel.askDelete(viewModel.uiState.value.games[0])
        assertNotNull(viewModel.uiState.value.deleteTarget)
        assertEquals(1, viewModel.uiState.value.games.size)

        viewModel.cancelDelete()
        assertNull(viewModel.uiState.value.deleteTarget)
        assertEquals(1, runBlocking { repository.games() }.size)

        viewModel.askDelete(viewModel.uiState.value.games[0])
        viewModel.confirmDelete()
        await("the game is gone") { viewModel.uiState.value.games.isEmpty() }
        assertTrue(runBlocking { repository.games() }.none { it.id == id })
        viewModel.close()
    }

    @Test
    fun aCorruptGameShowsAMessageInsteadOfACrash() {
        val id = saveGame(pgn = "this is not a pgn")
        val viewModel = viewModel()

        viewModel.open(id)

        await("the error is shown") { viewModel.uiState.value.error != null }
        assertTrue(viewModel.uiState.value.error!!.contains("cannot be read"))
        assertNull(viewModel.uiState.value.review)
        viewModel.close()
    }

    @Test
    fun aBrokenSaveDoesNotCrashTheList() {
        saveGame()
        repository.readFails = true
        val viewModel = viewModel()

        viewModel.start()

        await("the error is shown") { viewModel.uiState.value.error != null }
        assertFalse(viewModel.uiState.value.loading)
        assertTrue(viewModel.uiState.value.games.isEmpty())
        viewModel.close()
    }
}
