package io.github.saravanaa2411.chessteacher.feature.review

import io.github.saravanaa2411.chessteacher.core.chess.Color
import io.github.saravanaa2411.chessteacher.core.chess.GameState
import io.github.saravanaa2411.chessteacher.core.data.game.GameOutcome
import io.github.saravanaa2411.chessteacher.core.data.game.GameRecord
import io.github.saravanaa2411.chessteacher.core.data.game.GameRepository
import io.github.saravanaa2411.chessteacher.core.data.game.SavedGame
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReviewViewModelTest {

    private class FakeRepository(private val games: Map<Long, SavedGame>) : GameRepository {
        override suspend fun save(id: Long?, record: GameRecord): Long = id ?: 1L

        override suspend fun discard(id: Long) = Unit

        override suspend fun unfinished(): SavedGame? = null

        override fun observeGames(): Flow<List<SavedGame>> = flowOf(games.values.toList())

        override suspend fun game(id: Long): SavedGame? = games[id]

        override suspend fun delete(id: Long) = Unit

        override suspend fun abandonUnfinished() = Unit
    }

    private fun savedGame(id: Long, pgn: String, outcome: GameOutcome = GameOutcome.WHITE_WINS): SavedGame {
        val state = GameState.fromPgn(pgn)!!
        return SavedGame(
            id = id,
            startedAt = 1_000L,
            updatedAt = 2_000L,
            pgn = pgn,
            fen = state.toFen(),
            humanColor = Color.WHITE,
            level = 5,
            outcome = outcome,
            title = null,
            moveCount = state.uciHistory.size,
        )
    }

    private fun viewModel(vararg games: SavedGame): ReviewViewModel =
        ReviewViewModel(FakeRepository(games.associateBy { it.id }), Dispatchers.Unconfined)

    @Test
    fun openLoadsTheFinalPositionWithMovesTurnAndResult() {
        val game = savedGame(7L, "1. e4 e5 2. Nf3 *")
        val vm = viewModel(game)

        vm.open(7L)
        val state = vm.uiState.value

        assertFalse(state.loading)
        assertFalse(state.failed)
        val loaded = state.game!!
        assertEquals(7L, loaded.gameId)
        assertEquals(listOf("e4", "e5", "Nf3"), loaded.moves)
        assertEquals(3, loaded.index)
        assertEquals(Color.BLACK, loaded.turn)
        assertEquals(GameOutcome.WHITE_WINS, loaded.outcome)
        assertEquals(Color.WHITE, loaded.board.orientation)
    }

    @Test
    fun aMissingOrBrokenGameShowsAnError() {
        val missing = viewModel()
        missing.open(9L)
        assertTrue(missing.uiState.value.failed)
        assertNull(missing.uiState.value.game)

        val broken = savedGame(3L, "1. e4 e5 *").copy(pgn = "not a pgn 1. Zz9 *")
        val vm = viewModel(broken)
        vm.open(3L)
        assertTrue(vm.uiState.value.failed)
        assertNull(vm.uiState.value.game)
    }

    @Test
    fun closeClearsTheGame() {
        val vm = viewModel(savedGame(1L, "1. d4 *"))
        vm.open(1L)
        assertEquals(1L, vm.uiState.value.game?.gameId)

        vm.close()

        assertNull(vm.uiState.value.game)
        assertFalse(vm.uiState.value.loading)
        assertFalse(vm.uiState.value.failed)
    }
}
