package io.github.saravanaa2411.kuttyknight.feature.openings

import io.github.saravanaa2411.kuttyknight.core.chess.Color
import io.github.saravanaa2411.kuttyknight.core.chess.GameState
import io.github.saravanaa2411.kuttyknight.core.chess.MoveResult
import io.github.saravanaa2411.kuttyknight.core.data.opening.Opening
import io.github.saravanaa2411.kuttyknight.core.data.opening.OpeningBook
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** The opening explorer flow with a fake opening book in memory. */
class OpeningExplorerViewModelTest {

    private class FakeBook(private val entries: Map<String, Opening>) : OpeningBook {
        override suspend fun lookup(positionKey: String): Opening? = entries[positionKey]
    }

    private fun key(vararg ucis: String): String {
        val state = GameState.startPosition()
        for (uci in ucis) {
            assertTrue("Illegal setup move $uci", state.makeMoveUci(uci) is MoveResult.Played)
        }
        return state.positionKey()
    }

    private val e4 = Opening("B00", "King's Pawn Game")
    private val d4 = Opening("A40", "Queen's Pawn Game")
    private val nf3 = Opening("A04", "Zukertort Opening")
    private val e5 = Opening("C20", "King's Pawn Game")

    private val book = FakeBook(
        mapOf(
            key("e2e4") to e4,
            key("d2d4") to d4,
            key("g1f3") to nf3,
            key("e2e4", "e7e5") to e5,
        ),
    )

    private fun viewModel(entries: OpeningBook = book): OpeningExplorerViewModel =
        OpeningExplorerViewModel(book = entries, dispatcher = Dispatchers.Default)

    private fun await(what: String, timeoutMillis: Long = 5_000, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMillis
        while (System.currentTimeMillis() < deadline) {
            if (condition()) return
            Thread.sleep(10)
        }
        fail("Timed out waiting until $what")
    }

    private fun OpeningExplorerViewModel.awaitState(
        what: String,
        condition: (OpeningExplorerUiState) -> Boolean,
    ) {
        await(what) { condition(uiState.value) }
    }

    @Test
    fun startShowsOnlyKnownOpeningMovesSortedBySan() {
        val vm = viewModel()
        vm.start()
        vm.awaitState("the explorer loads") { !it.loading && it.board != null }
        val state = vm.uiState.value

        assertNull("The start position is not an opening itself", state.opening)
        assertEquals(listOf("d4", "e4", "Nf3"), state.moves.map { it.san })
        assertEquals(listOf("d2d4", "e2e4", "g1f3"), state.moves.map { it.uci })
        assertEquals("Queen's Pawn Game", state.moves[0].opening.name)
        assertEquals("A40", state.moves[0].opening.eco)
        assertTrue(state.atStart)
        assertFalse(state.canGoBack)
        assertTrue(state.path.isEmpty())
        assertEquals(Color.WHITE, state.board!!.orientation)
        vm.closeAll()
    }

    @Test
    fun tappingAMovePlaysItShowsTheOpeningAndListsTheNextMoves() {
        val vm = viewModel()
        vm.start()
        vm.awaitState("the explorer loads") { !it.loading }

        vm.onMoveClick("e2e4")
        vm.awaitState("e4 is played") { it.path == listOf("e4") && it.opening == e4 }
        var state = vm.uiState.value

        assertEquals("e2e4", state.board!!.lastMove?.toUci())
        assertEquals(listOf("e5"), state.moves.map { it.san })
        assertEquals("C20", state.moves.single().opening.eco)
        assertFalse(state.atStart)
        assertTrue(state.canGoBack)

        vm.onMoveClick("e7e5")
        vm.awaitState("e5 is played") { it.path == listOf("e4", "e5") && it.opening == e5 }
        state = vm.uiState.value
        assertTrue("The fake book has no moves after 1. e4 e5", state.moves.isEmpty())
        assertEquals("e7e5", state.board!!.lastMove?.toUci())
        vm.closeAll()
    }

    @Test
    fun aLegalMoveOutsideTheBookDoesNothing() {
        val vm = viewModel()
        vm.start()
        vm.awaitState("the explorer loads") { !it.loading }

        vm.onMoveClick("a2a3")
        vm.onMoveClick("not-a-move")
        // A second call after a known move makes sure the calls above ran first.
        vm.onMoveClick("d2d4")
        vm.awaitState("d4 is the only played move") { it.path.isNotEmpty() }
        assertEquals(listOf("d4"), vm.uiState.value.path)
        assertEquals("d2d4", vm.uiState.value.board!!.lastMove?.toUci())
        vm.closeAll()
    }

    @Test
    fun backOneMoveAndStartAgainReplayTheShownPosition() {
        val vm = viewModel()
        vm.start()
        vm.awaitState("the explorer loads") { !it.loading }

        vm.onMoveClick("e2e4")
        vm.awaitState("e4 is played") { it.path == listOf("e4") }
        vm.onMoveClick("e7e5")
        vm.awaitState("e5 is played") { it.path == listOf("e4", "e5") }

        vm.onBackMove()
        vm.awaitState("back to e4") { it.path == listOf("e4") }
        assertEquals(e4, vm.uiState.value.opening)
        assertEquals("e2e4", vm.uiState.value.board!!.lastMove?.toUci())
        assertEquals(listOf("e5"), vm.uiState.value.moves.map { it.san })
        assertTrue(vm.uiState.value.canGoBack)

        vm.onBackMove()
        vm.awaitState("back to the start") { it.atStart }
        var state = vm.uiState.value
        assertNull(state.opening)
        assertNull(state.board!!.lastMove)
        assertFalse(state.canGoBack)
        assertEquals(listOf("d4", "e4", "Nf3"), state.moves.map { it.san })

        vm.onMoveClick("g1f3")
        vm.awaitState("Nf3 is played") { it.path == listOf("Nf3") }
        vm.onStartAgain()
        vm.awaitState("back at the start again") { it.atStart && it.opening == null }
        state = vm.uiState.value
        assertNull(state.board!!.lastMove)
        assertEquals(3, state.moves.size)
        // Back at the start does nothing.
        vm.onBackMove()
        Thread.sleep(50)
        assertTrue(vm.uiState.value.atStart)
        vm.closeAll()
    }

    @Test
    fun startAgainAtTheStartAndAnEmptyBookAreQuiet() {
        val empty = viewModel(entries = FakeBook(emptyMap()))
        empty.start()
        empty.awaitState("the empty book loads") { !it.loading }
        assertTrue(empty.uiState.value.moves.isEmpty())
        assertNull(empty.uiState.value.opening)
        assertTrue(empty.uiState.value.atStart)
        assertFalse(empty.uiState.value.canGoBack)
        empty.onStartAgain()
        empty.onBackMove()
        Thread.sleep(50)
        assertTrue(empty.uiState.value.moves.isEmpty())
        empty.closeAll()
    }
}
