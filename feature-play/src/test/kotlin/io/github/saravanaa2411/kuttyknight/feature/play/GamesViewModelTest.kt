package io.github.saravanaa2411.kuttyknight.feature.play

import io.github.saravanaa2411.kuttyknight.core.chess.Color
import io.github.saravanaa2411.kuttyknight.core.chess.GameState
import io.github.saravanaa2411.kuttyknight.core.chess.PgnImport
import io.github.saravanaa2411.kuttyknight.core.data.game.FakeGameRepository
import io.github.saravanaa2411.kuttyknight.core.data.game.GameOutcome
import io.github.saravanaa2411.kuttyknight.core.data.game.GameRecord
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
        assertEquals(GamesError.OPEN, viewModel.uiState.value.error)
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

    private val realPgn = """
        [Event "Club night"]
        [Site "London"]
        [Date "2024.01.15"]
        [Round "1"]
        [White "Alice"]
        [Black "Bob"]
        [Result "1-0"]

        1. e4 {[%clk 0:03:00]} e5 2. Nf3! Nc6 1-0
    """.trimIndent()

    @Test
    fun importingTextSavesAnImportedGameWithPlayersAndNoInventedFields() {
        val viewModel = viewModel()

        viewModel.importText(realPgn)

        await("the import is done") {
            !viewModel.uiState.value.importBusy && runBlocking { repository.games().size == 1 }
        }
        val saved = runBlocking { repository.games() }.single()
        assertTrue(saved.imported)
        assertNull(saved.humanColor)
        assertNull(saved.level)
        assertEquals(GameOutcome.WHITE_WINS, saved.outcome)
        assertEquals(4, saved.moveCount)
        assertEquals("Alice", saved.whiteName)
        assertEquals("Bob", saved.blackName)
        assertEquals("2024.01.15", GameState.fromPgn(saved.pgn)!!.pgnHeaders["Date"])
        assertTrue("Headers are kept: ${saved.pgn}", saved.pgn.contains("[White \"Alice\"]"))
        assertFalse("Clock comments are dropped: ${saved.pgn}", saved.pgn.contains("clk"))
        assertNull(viewModel.uiState.value.importError)
        viewModel.close()
    }

    @Test
    fun bytesFromAFileAreImported() {
        val viewModel = viewModel()

        viewModel.importBytes(realPgn.toByteArray(Charsets.UTF_8))

        await("the import is done") {
            !viewModel.uiState.value.importBusy && runBlocking { repository.games().size == 1 }
        }
        val saved = runBlocking { repository.games() }.single()
        assertTrue(saved.imported)
        assertEquals("Alice", saved.whiteName)
        viewModel.close()
    }

    @Test
    fun anImportedGameOpensInMyGamesAndHasAnExportPgn() {
        val viewModel = viewModel()
        viewModel.importText(realPgn)
        await("the import is done") { runBlocking { repository.games().size == 1 } }
        val saved = runBlocking { repository.games() }.single()

        viewModel.open(saved.id)

        await("the game opens") { viewModel.uiState.value.review != null }
        val review = viewModel.uiState.value.review!!
        assertTrue(review.imported)
        assertNull(review.level)
        assertEquals(4, review.moveCount)
        assertNotNull(review.exportPgn)
        assertTrue("Export keeps the players: ${review.exportPgn}", review.exportPgn!!.contains("[White \"Alice\"]"))
        assertEquals(GameState.fromPgn(saved.pgn)!!.toFen(), review.fen)
        viewModel.close()
    }

    @Test
    fun importingDoesNotTouchTheUnfinishedGame() {
        val ongoingId = saveGame(outcome = GameOutcome.ONGOING, moves = listOf("e2e4", "e7e5"))
        val viewModel = viewModel()

        viewModel.importText("[White \"Alice\"]\n[Black \"Bob\"]\n\n1. d4 d5 *\n")

        await("the import is done") {
            !viewModel.uiState.value.importBusy && runBlocking { repository.games().size == 2 }
        }
        val ongoing = runBlocking { repository.game(ongoingId) }!!
        assertEquals(GameOutcome.ONGOING, ongoing.outcome)
        assertEquals(ongoingId, runBlocking { repository.unfinished() }?.id)
        val imported = runBlocking { repository.games() }.first { it.imported }
        assertEquals(GameOutcome.NO_RESULT, imported.outcome)
        assertEquals("*", imported.outcome.pgnToken)
        assertTrue(imported.outcome.isFinished)
        assertNull(viewModel.uiState.value.importError)
        viewModel.close()
    }

    @Test
    fun aFileLargerThanOneMegabyteIsRefusedWithAReason() {
        val viewModel = viewModel()

        viewModel.importBytes(ByteArray(PgnImport.MAX_BYTES + 1) { ' '.code.toByte() })
        assertEquals(GamesImportError.TooLarge, viewModel.uiState.value.importError)
        assertEquals(0, repository.saveCount)

        viewModel.importText(" ".repeat(PgnImport.MAX_BYTES + 1))
        await("the pasted text is refused") {
            viewModel.uiState.value.importError == GamesImportError.TooLarge && !viewModel.uiState.value.importBusy
        }
        assertEquals(0, repository.saveCount)
        assertTrue(runBlocking { repository.games() }.isEmpty())
        viewModel.close()
    }

    @Test
    fun aBadMoveIsNamedAndNoGameIsSaved() {
        val viewModel = viewModel()

        viewModel.importText("1. e4 e5 2. Nf3 Nc6 3. Bb5 Qxz9 1-0")

        await("the error is shown") {
            viewModel.uiState.value.importError != null && !viewModel.uiState.value.importBusy
        }
        val error = viewModel.uiState.value.importError
        assertTrue("A bad move names the move", error is GamesImportError.IllegalMove)
        val move = error as GamesImportError.IllegalMove
        assertEquals("Qxz9", move.move)
        assertEquals(3, move.moveNumber)
        assertTrue(move.black)
        assertTrue(runBlocking { repository.games() }.isEmpty())
        assertEquals(0, repository.saveCount)
        viewModel.close()
    }

    @Test
    fun textWithoutAGameShowsAClearError() {
        val viewModel = viewModel()

        viewModel.importText("   \n  ")

        await("the error is shown") {
            viewModel.uiState.value.importError == GamesImportError.NotPgn && !viewModel.uiState.value.importBusy
        }
        assertEquals(0, repository.saveCount)
        viewModel.close()
    }

    @Test
    fun aFileWithSeveralGamesLetsTheUserPickOne() {
        val pgn = """
            [White "Alice"]
            [Black "Bob"]
            [Date "2024.01.15"]
            [Result "1-0"]

            1. e4 e5 1-0

            [White "Carol"]
            [Black "Dave"]
            [Date "2024.02.20"]
            [Result "0-1"]

            1. d4 d5 2. c4 0-1
        """.trimIndent()
        val viewModel = viewModel()

        viewModel.importText(pgn)

        await("the list is shown") {
            viewModel.uiState.value.importChoices.size == 2 && !viewModel.uiState.value.importBusy
        }
        val choices = viewModel.uiState.value.importChoices
        assertEquals("Alice", choices[0].white)
        assertEquals("Bob", choices[0].black)
        assertEquals("2024.01.15", choices[0].date)
        assertEquals("1-0", choices[0].result)
        assertEquals("Carol", choices[1].white)
        assertEquals("0-1", choices[1].result)
        assertTrue(runBlocking { repository.games() }.isEmpty())

        viewModel.chooseImport(1)

        await("the chosen game is saved") {
            !viewModel.uiState.value.importBusy && runBlocking { repository.games().size == 1 }
        }
        val saved = runBlocking { repository.games() }.single()
        assertEquals("Carol", saved.whiteName)
        assertEquals("Dave", saved.blackName)
        assertEquals(GameOutcome.BLACK_WINS, saved.outcome)
        assertEquals(3, saved.moveCount)
        assertTrue(viewModel.uiState.value.importChoices.isEmpty())
        viewModel.close()
    }

    @Test
    fun pickingABadGameShowsItsErrorAndSavesNothing() {
        val pgn = """
            [White "Alice"]

            1. e4 e5 1-0

            [White "Carol"]

            1. d4 Qxz9 0-1
        """.trimIndent()
        val viewModel = viewModel()
        viewModel.importText(pgn)
        await("the list is shown") {
            viewModel.uiState.value.importChoices.size == 2 && !viewModel.uiState.value.importBusy
        }

        viewModel.chooseImport(1)

        await("the error is shown") { viewModel.uiState.value.importError is GamesImportError.IllegalMove }
        val error = viewModel.uiState.value.importError as GamesImportError.IllegalMove
        assertEquals("Qxz9", error.move)
        assertTrue(runBlocking { repository.games() }.isEmpty())
        assertEquals(0, repository.saveCount)
        viewModel.close()
    }
}
