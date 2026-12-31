package io.github.saravanaa2411.kuttyknight.feature.openings

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.saravanaa2411.kuttyknight.core.chess.Color
import io.github.saravanaa2411.kuttyknight.core.data.opening.BundledOpeningBook
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The opening explorer against the real bundled `openings.txt` asset. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OpeningExplorerBundledTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun viewModel(): OpeningExplorerViewModel = OpeningExplorerViewModel(
        book = BundledOpeningBook(context),
        dispatcher = Dispatchers.Default,
    )

    private fun await(what: String, timeoutMillis: Long = 10_000, condition: () -> Boolean) {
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
    fun startPositionListsTheTwentyKnownFirstMoves() {
        val vm = viewModel()
        vm.start()
        vm.awaitState("the bundled book loads") { !it.loading && it.board != null }
        val state = vm.uiState.value

        assertNull("The start position is not an opening itself", state.opening)
        assertEquals(
            listOf(
                "a3", "a4", "b3", "b4", "c3", "c4", "d3", "d4", "e3", "e4",
                "f3", "f4", "g3", "g4", "h3", "h4", "Na3", "Nc3", "Nf3", "Nh3",
            ),
            state.moves.map { it.san },
        )
        val byUci = state.moves.associateBy { it.uci }
        assertEquals("B00", byUci.getValue("e2e4").opening.eco)
        assertEquals("King's Pawn Game", byUci.getValue("e2e4").opening.name)
        assertEquals("A40", byUci.getValue("d2d4").opening.eco)
        assertEquals("Queen's Pawn Game", byUci.getValue("d2d4").opening.name)
        assertEquals("A10", byUci.getValue("c2c4").opening.eco)
        assertEquals("English Opening", byUci.getValue("c2c4").opening.name)
        assertEquals("A04", byUci.getValue("g1f3").opening.eco)
        assertEquals("Zukertort Opening", byUci.getValue("g1f3").opening.name)
        assertTrue(state.atStart)
        assertFalse(state.canGoBack)
        assertEquals(Color.WHITE, state.board!!.orientation)
        vm.closeAll()
    }

    @Test
    fun ruyLopezLineFromE4E5ShowsTheBundledNamesAndStepsBack() {
        val vm = viewModel()
        vm.start()
        vm.awaitState("the bundled book loads") { !it.loading }

        vm.onMoveClick("e2e4")
        vm.awaitState("1. e4 is played") { it.path == listOf("e4") }
        var state = vm.uiState.value
        assertEquals("B00", state.opening!!.eco)
        assertEquals("King's Pawn Game", state.opening!!.name)
        val e5 = state.moves.first { it.san == "e5" }
        assertEquals("C20", e5.opening.eco)
        assertEquals("King's Pawn Game", e5.opening.name)
        assertEquals("e2e4", state.board!!.lastMove?.toUci())
        assertEquals(Color.BLACK, state.board!!.sideToMove)

        vm.onMoveClick("e7e5")
        vm.awaitState("1... e5 is played") { it.path == listOf("e4", "e5") }
        state = vm.uiState.value
        assertEquals("C20", state.opening!!.eco)
        assertEquals("King's Pawn Game", state.opening!!.name)
        val nf3 = state.moves.first { it.san == "Nf3" }
        assertEquals("C40", nf3.opening.eco)
        assertEquals("King's Knight Opening", nf3.opening.name)
        assertEquals("e7e5", state.board!!.lastMove?.toUci())
        assertEquals(Color.WHITE, state.board!!.sideToMove)

        vm.onMoveClick("g1f3")
        vm.awaitState("2. Nf3 is played") { it.path == listOf("e4", "e5", "Nf3") }
        state = vm.uiState.value
        assertEquals("King's Knight Opening", state.opening!!.name)
        val nc6 = state.moves.first { it.san == "Nc6" }
        assertEquals("C44", nc6.opening.eco)
        assertEquals("King's Knight Opening: Normal Variation", nc6.opening.name)

        vm.onMoveClick("b8c6")
        vm.awaitState("2... Nc6 is played") { it.path == listOf("e4", "e5", "Nf3", "Nc6") }
        state = vm.uiState.value
        assertEquals("C44", state.opening!!.eco)
        val bb5 = state.moves.first { it.san == "Bb5" }
        assertEquals("C60", bb5.opening.eco)
        assertEquals("Ruy Lopez", bb5.opening.name)

        vm.onMoveClick("f1b5")
        vm.awaitState("3. Bb5 is played") { it.path == listOf("e4", "e5", "Nf3", "Nc6", "Bb5") }
        state = vm.uiState.value
        assertEquals("C60", state.opening!!.eco)
        assertEquals("Ruy Lopez", state.opening!!.name)
        assertEquals("f1b5", state.board!!.lastMove?.toUci())
        assertTrue(state.canGoBack)

        // Back one move returns to 2... Nc6 and its name, then Start again returns to the start.
        vm.onBackMove()
        vm.awaitState("back to 2... Nc6") { it.path == listOf("e4", "e5", "Nf3", "Nc6") }
        assertEquals("C44", vm.uiState.value.opening!!.eco)
        assertTrue(vm.uiState.value.moves.any { it.san == "Bb5" })

        vm.onStartAgain()
        vm.awaitState("back at the start") { it.atStart && it.opening == null }
        state = vm.uiState.value
        assertEquals(20, state.moves.size)
        assertNull(state.board!!.lastMove)
        assertFalse(state.canGoBack)
        vm.closeAll()
    }

    @Test
    fun h3IsADeadEndAndALegalMoveOutsideTheBundledDataIsNotPlayed() {
        val vm = viewModel()
        vm.start()
        vm.awaitState("the bundled book loads") { !it.loading }

        // 1. h3 is in the book as a one-move line, so no next opening move is listed.
        vm.onMoveClick("h2h3")
        vm.awaitState("1. h3 is played") { it.path == listOf("h3") }
        assertEquals("Clemenz Opening", vm.uiState.value.opening!!.name)
        assertTrue("No bundled moves after 1. h3", vm.uiState.value.moves.isEmpty())

        // 1... a6 is legal chess but not an opening move in the bundled data.
        vm.onMoveClick("a7a6")
        Thread.sleep(100)
        assertEquals(listOf("h3"), vm.uiState.value.path)
        assertEquals("h2h3", vm.uiState.value.board!!.lastMove?.toUci())
        vm.closeAll()
    }
}
