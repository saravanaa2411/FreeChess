package io.github.saravanaa2411.kuttyknight.feature.openings

import io.github.saravanaa2411.kuttyknight.core.chess.Color
import io.github.saravanaa2411.kuttyknight.core.chess.GameState
import io.github.saravanaa2411.kuttyknight.core.chess.MoveResult
import io.github.saravanaa2411.kuttyknight.core.chess.Square
import io.github.saravanaa2411.kuttyknight.core.data.opening.Opening
import io.github.saravanaa2411.kuttyknight.core.data.opening.OpeningBook
import io.github.saravanaa2411.kuttyknight.core.data.opening.OpeningLine
import io.github.saravanaa2411.kuttyknight.core.data.opening.OpeningLineRepository
import io.github.saravanaa2411.kuttyknight.core.data.opening.OpeningProgress
import io.github.saravanaa2411.kuttyknight.core.data.opening.OpeningProgressRepository
import io.github.saravanaa2411.kuttyknight.core.data.opening.OpeningSchedule
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** The opening trainer flow with a fake opening book and a fake clock. */
class OpeningsViewModelTest {

    private val dayMillis = 86_400_000L

    /** A fake progress store in memory with a controllable clock. */
    private class FakeProgressRepository(var nowMillis: Long) : OpeningProgressRepository {
        val saved = mutableMapOf<String, OpeningProgress>()

        override suspend fun today(): Long = Math.floorDiv(nowMillis, 86_400_000L)

        override suspend fun all(): List<OpeningProgress> = saved.values.toList()

        override suspend fun record(lineId: String, remembered: Boolean): OpeningProgress {
            val updated = OpeningSchedule.record(saved[lineId], lineId, remembered, today())
            saved[lineId] = updated
            return updated
        }
    }

    private class FakeLineRepository(private val lines: List<OpeningLine>) : OpeningLineRepository {
        override suspend fun lines(): List<OpeningLine> = lines
    }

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

    private val italian = OpeningLine(
        id = "italian",
        learnerColor = Color.WHITE,
        name = "Italian Game",
        sentence = "White and Black build a solid center and castle early.",
        moves = listOf(
            "e2e4", "e7e5", "g1f3", "b8c6", "f1c4", "f8c5",
            "c2c3", "g8f6", "d2d3", "d7d6", "e1g1",
        ),
    )

    private val sicilian = OpeningLine(
        id = "sicilian",
        learnerColor = Color.BLACK,
        name = "Sicilian Defense",
        sentence = "Black answers e4 with c5 and fights for the center from the side.",
        moves = listOf(
            "e2e4", "c7c5", "g1f3", "d7d6", "d2d4", "c5d4",
            "f3d4", "g8f6", "b1c3", "a7a6", "c1g5", "e7e6",
        ),
    )

    private val day100 = 100L * dayMillis

    private fun viewModel(
        progress: FakeProgressRepository,
        lines: List<OpeningLine> = listOf(italian, sicilian),
        book: OpeningBook = FakeBook(emptyMap()),
    ): OpeningsViewModel = OpeningsViewModel(
        linesRepository = FakeLineRepository(lines),
        progressRepository = progress,
        book = book,
        dispatcher = kotlinx.coroutines.Dispatchers.Default,
    )

    private fun await(what: String, timeoutMillis: Long = 5_000, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMillis
        while (System.currentTimeMillis() < deadline) {
            if (condition()) return
            Thread.sleep(10)
        }
        fail("Timed out waiting until $what")
    }

    private fun OpeningsViewModel.tap(name: String) {
        onSquareTap(Square.of(name)!!)
    }

    private fun OpeningsViewModel.awaitStart() {
        start()
        await("the list is loaded") {
            val state = uiState.value
            !state.loading && state.items.size == 2
        }
    }

    private fun OpeningsViewModel.awaitState(what: String, condition: (OpeningUiState) -> Boolean) {
        await(what) { condition(uiState.value) }
    }

    private fun OpeningsViewModel.playLine(line: OpeningLine) {
        val firstLearnerPly = if (line.learnerColor == Color.WHITE) 0 else 1
        for (index in line.moves.indices) {
            if (index % 2 != firstLearnerPly) continue
            val uci = line.moves[index]
            val from = Square.of(uci.substring(0, 2))!!
            val to = Square.of(uci.substring(2, 4))!!
            onDrop(from, to)
            val reply = line.moves.getOrNull(index + 1)
            await("move $uci is played") {
                val state = uiState.value
                state.completed || (reply != null && state.board?.lastMove?.toUci() == reply)
            }
        }
    }

    @Test
    fun theListShowsAllLinesAndTheNumberDueToday() {
        val progress = FakeProgressRepository(day100)
        val vm = viewModel(progress)
        vm.awaitStart()
        val state = vm.uiState.value

        assertEquals(2, state.items.size)
        assertEquals("Both new lines are due today", 2, state.dueToday)
        assertEquals(100L, state.today)
        assertTrue(state.items.all { it.progress == null && it.dueToday })
        assertEquals("Italian Game", state.items[0].line.name)
        assertEquals("White and Black build a solid center and castle early.", state.items[0].line.sentence)
        vm.closeAll()
    }

    @Test
    fun learnModeShowsAnArrowForEachMoveAndStepsThroughTheLine() {
        val vm = viewModel(FakeProgressRepository(day100))
        vm.awaitStart()
        vm.onSelectTab(OpeningTab.LEARN)
        vm.onLineClick("italian")
        vm.awaitState("learn opens") { it.active?.id == "italian" && it.activeMode == OpeningTab.LEARN }

        var state = vm.uiState.value
        assertEquals(Color.WHITE, state.board!!.orientation)
        assertEquals("e2e4", state.arrows.single().from.name + state.arrows.single().to.name)
        assertEquals(0, state.learnStep)
        assertEquals(11, state.learnTotal)
        assertEquals(OpeningMessage.NONE, state.message)

        // Each Next shows the next move and the arrow of the move after it.
        for (index in italian.moves.indices) {
            val expectedNext = italian.moves[index]
            assertEquals("arrow for move ${index + 1}", expectedNext, state.arrows.single().let { it.from.name + it.to.name })
            vm.onLearnNext()
            vm.awaitState("step ${index + 1}") { it.learnStep == index + 1 }
            state = vm.uiState.value
            assertEquals("last move after step ${index + 1}", expectedNext, state.board!!.lastMove?.toUci())
            if (index + 1 < italian.moves.size) {
                assertEquals(
                    "arrow for move ${index + 2}",
                    italian.moves[index + 1],
                    state.arrows.single().let { it.from.name + it.to.name },
                )
                assertFalse(state.completed)
            }
        }
        state = vm.uiState.value
        assertTrue("The line is complete at the end", state.completed)
        assertEquals(OpeningMessage.LEARN_DONE, state.message)
        assertTrue("No arrow after the last move", state.arrows.isEmpty())
        assertFalse(state.canLearnNext)

        // Back one move shows the last move again and its arrow.
        vm.onLearnPrevious()
        vm.awaitState("back one move") { it.learnStep == italian.moves.size - 1 }
        state = vm.uiState.value
        assertFalse(state.completed)
        assertEquals(italian.moves.last(), state.arrows.single().let { it.from.name + it.to.name })
        vm.closeAll()
    }

    @Test
    fun practicePlaysTheOtherSideAndTheBoardFacesTheLearner() {
        val progress = FakeProgressRepository(day100)
        val vm = viewModel(progress)
        vm.awaitStart()
        vm.onSelectTab(OpeningTab.PRACTICE)
        vm.onLineClick("italian")
        vm.awaitState("practice opens") { it.active?.id == "italian" && it.activeMode == OpeningTab.PRACTICE }

        var state = vm.uiState.value
        assertEquals(Color.WHITE, state.board!!.orientation)
        assertEquals(Color.WHITE, state.board!!.sideToMove)
        assertEquals(OpeningMessage.YOUR_MOVE, state.message)
        assertNull(state.board!!.lastMove)

        // 1. e4: the app answers 1... e5 by itself.
        vm.tap("e2")
        vm.tap("e4")
        vm.awaitState("the app replies e5") {
            it.board != null && it.board.lastMove?.toUci() == "e7e5" && it.board.sideToMove == Color.WHITE
        }
        assertEquals(OpeningMessage.YOUR_MOVE, vm.uiState.value.message)
        assertNull("A practice attempt is not progress yet", progress.saved["italian"])

        // Each right move gets the app reply, until the line ends and is remembered.
        vm.tap("g1")
        vm.tap("f3")
        vm.awaitState("the app replies Nc6") {
            it.board != null && it.board.lastMove?.toUci() == "b8c6" && it.board.sideToMove == Color.WHITE
        }
        vm.tap("f1")
        vm.tap("c4")
        vm.awaitState("the app replies Bc5") {
            it.board != null && it.board.lastMove?.toUci() == "f8c5" && it.board.sideToMove == Color.WHITE
        }
        vm.tap("c2")
        vm.tap("c3")
        vm.awaitState("the app replies Nf6") {
            it.board != null && it.board.lastMove?.toUci() == "g8f6" && it.board.sideToMove == Color.WHITE
        }
        vm.tap("d2")
        vm.tap("d3")
        vm.awaitState("the app replies d6") {
            it.board != null && it.board.lastMove?.toUci() == "d7d6" && it.board.sideToMove == Color.WHITE
        }
        vm.tap("e1")
        vm.tap("g1")
        vm.awaitState("castling ends the line") { it.completed }
        state = vm.uiState.value
        assertTrue(state.completed)
        assertEquals(OpeningMessage.REMEMBERED, state.message)
        assertEquals(true, state.remembered)
        val saved = progress.saved["italian"]!!
        assertEquals(1, saved.stage)
        assertEquals(101L, saved.dueDay)
        assertTrue(saved.learned)
        assertEquals(1, progress.saved.size)
        // The line was due today before; now it is due tomorrow.
        vm.onBackToLines()
        vm.awaitState("the list is back") { !it.inLine && it.items.isNotEmpty() }
        assertEquals("Only the new Sicilian line is due today", 1, vm.uiState.value.dueToday)
        vm.closeAll()
    }

    @Test
    fun blackLineStartsWithTheAppMoveAndFacesBlack() {
        val vm = viewModel(FakeProgressRepository(day100))
        vm.awaitStart()
        vm.onSelectTab(OpeningTab.PRACTICE)
        vm.onLineClick("sicilian")
        vm.awaitState("practice opens for Black") {
            it.active?.id == "sicilian" && it.board != null
        }
        val state = vm.uiState.value
        assertEquals(Color.BLACK, state.board!!.orientation)
        assertEquals(Color.BLACK, state.board!!.sideToMove)
        assertEquals("The app plays 1. e4 first", "e2e4", state.board!!.lastMove?.toUci())
        assertEquals(OpeningMessage.YOUR_MOVE, state.message)

        // The learner plays the Black moves; the app answers with White moves.
        vm.tap("c7")
        vm.tap("c5")
        vm.awaitState("the app replies Nf3") {
            it.board != null && it.board.lastMove?.toUci() == "g1f3" && it.board.sideToMove == Color.BLACK
        }
        vm.closeAll()
    }

    @Test
    fun wrongMoveIsTakenBackAndABookMoveOutsideTheLineIsNamed() {
        // 1. d4 is in the fake book, 1. a3 is not.
        val book = FakeBook(mapOf(key("d2d4") to Opening("A40", "Queen's Pawn Game")))
        val progress = FakeProgressRepository(day100)
        val vm = viewModel(progress, book = book)
        vm.awaitStart()
        vm.onSelectTab(OpeningTab.PRACTICE)
        vm.onLineClick("italian")
        vm.awaitState("practice opens") { it.active != null && it.board != null }

        // A legal move outside the line that is in the opening book: it shows, then goes back.
        vm.tap("d2")
        vm.tap("d4")
        vm.awaitState("the book move message shows") {
            it.message == OpeningMessage.BOOK_OUTSIDE && it.wrongMovePending
        }
        var state = vm.uiState.value
        assertEquals("The wrong move shows on the board first", "d2d4", state.board!!.lastMove?.toUci())
        assertFalse("The board is not back yet", boardFen(state) == GameState.START_FEN)
        assertFalse(state.canHint)
        assertTrue(state.arrows.isEmpty())
        assertFalse(state.completed)
        assertNull("A book move outside the line is not progress yet", progress.saved["italian"])
        vm.awaitState("the book move is taken back") { !it.wrongMovePending }
        state = vm.uiState.value
        assertEquals("The wrong move is taken back after a moment", GameState.START_FEN, boardFen(state))
        assertNull("No last move stays on the board", state.board!!.lastMove)
        assertEquals("The gentle message stays", OpeningMessage.BOOK_OUTSIDE, state.message)

        // A legal move outside the line that is not in the opening book.
        vm.tap("a2")
        vm.tap("a3")
        vm.awaitState("the gentle wrong message shows") {
            it.message == OpeningMessage.WRONG && it.wrongMovePending
        }
        assertEquals("a2a3", vm.uiState.value.board!!.lastMove?.toUci())
        vm.awaitState("the wrong move is taken back") { !it.wrongMovePending }
        state = vm.uiState.value
        assertEquals(GameState.START_FEN, boardFen(state))
        assertFalse(state.completed)

        // The learner can still finish the line, but it is not counted as remembered.
        vm.playLine(italian)
        vm.awaitState("the line is complete") { it.completed }
        state = vm.uiState.value
        assertEquals(OpeningMessage.NOT_REMEMBERED, state.message)
        assertEquals(false, state.remembered)
        val saved = progress.saved["italian"]!!
        assertEquals("Due the same day", 100L, saved.dueDay)
        assertEquals(0, saved.stage)
        assertEquals(0, saved.rememberedCount)
        assertEquals(1, saved.missedCount)
        assertFalse("The line is not learned", saved.learned)
        vm.onBackToLines()
        vm.awaitState("the list is back") { !it.inLine && it.items.isNotEmpty() }
        assertEquals("The missed line is still due today", 2, vm.uiState.value.dueToday)
        vm.closeAll()
    }

    @Test
    fun hintShowsTheArrowAndCountsAsNotRemembered() {
        val progress = FakeProgressRepository(day100)
        val vm = viewModel(progress)
        vm.awaitStart()
        vm.onSelectTab(OpeningTab.PRACTICE)
        vm.onLineClick("italian")
        vm.awaitState("practice opens") { it.active != null && it.board != null }

        vm.onHint()
        vm.awaitState("the hint arrow shows") { it.message == OpeningMessage.HINT }
        var state = vm.uiState.value
        assertTrue(state.hintUsed)
        assertEquals("e2", state.arrows.single().from.name)
        assertEquals("e4", state.arrows.single().to.name)
        assertFalse(state.completed)
        assertEquals("A hint alone does not move a piece", GameState.START_FEN, boardFen(state))
        assertNull(progress.saved["italian"])

        vm.playLine(italian)
        vm.awaitState("the line is complete") { it.completed }
        state = vm.uiState.value
        assertEquals(OpeningMessage.NOT_REMEMBERED, state.message)
        assertEquals(false, state.remembered)
        val saved = progress.saved["italian"]!!
        assertEquals(100L, saved.dueDay)
        assertEquals(0, saved.stage)
        assertFalse(saved.learned)
        assertTrue(OpeningSchedule.isDue(saved, 100L))
        vm.closeAll()
    }

    @Test
    fun dueLinesComeBackWhenTheFakeClockMovesForwardAndProgressSurvivesRestart() {
        val progress = FakeProgressRepository(day100)
        var vm = viewModel(progress)
        vm.awaitStart()
        vm.onSelectTab(OpeningTab.PRACTICE)
        vm.onLineClick("italian")
        vm.awaitState("practice opens") { it.active != null && it.board != null }
        vm.playLine(italian)
        vm.awaitState("the line is remembered") { it.completed }
        val savedDue = progress.saved["italian"]!!.dueDay
        assertEquals(101L, savedDue)
        vm.closeAll()

        // A new view model, as after a restart, sees the stored progress.
        vm = viewModel(progress)
        vm.awaitStart()
        var state = vm.uiState.value
        assertNotNull(state.items.first { it.line.id == "italian" }.progress)
        assertEquals("Tomorrow the learned line is not due yet", 1, state.dueToday)

        // Move the fake clock to the due day: the line is due again.
        progress.nowMillis = 101L * dayMillis
        vm.onBackToLines()
        vm.awaitState("the due count refreshes") { it.today == 101L }
        state = vm.uiState.value
        assertEquals(2, state.dueToday)
        val italianItem = state.items.first { it.line.id == "italian" }
        assertTrue(italianItem.dueToday)
        assertTrue(italianItem.progress!!.learned)
        vm.closeAll()
    }

    @Test
    fun wrongMoveShowsForOneSecondWithBlockedInputThenTakesBackWithAFakeClock() = runTest {
        val progress = FakeProgressRepository(day100)
        val book = FakeBook(mapOf(key("d2d4") to Opening("A40", "Queen's Pawn Game")))
        val dispatcher = StandardTestDispatcher(testScheduler)
        val vm = OpeningsViewModel(
            linesRepository = FakeLineRepository(listOf(italian)),
            progressRepository = progress,
            book = book,
            dispatcher = dispatcher,
        )
        vm.start()
        advanceUntilIdle()
        vm.onSelectTab(OpeningTab.PRACTICE)
        vm.onLineClick("italian")
        advanceUntilIdle()

        // Wrong book move at fake time 0: it shows on the board and input is blocked.
        vm.onDrop(Square.of("d2")!!, Square.of("d4")!!)
        runCurrent()
        var state = vm.uiState.value
        assertEquals("d2d4", state.board!!.lastMove?.toUci())
        assertTrue(state.wrongMovePending)
        assertFalse(state.canHint)
        assertEquals(OpeningMessage.BOOK_OUTSIDE, state.message)

        // A correct move and a hint during the second are ignored.
        vm.onDrop(Square.of("e2")!!, Square.of("e4")!!)
        vm.onHint()
        runCurrent()
        state = vm.uiState.value
        assertEquals("d2d4", state.board!!.lastMove?.toUci())
        assertTrue(state.wrongMovePending)
        assertEquals(OpeningMessage.BOOK_OUTSIDE, state.message)
        assertFalse(state.hintUsed)

        // At 999 ms the wrong move still shows.
        advanceTimeBy(999L)
        runCurrent()
        assertEquals("d2d4", vm.uiState.value.board!!.lastMove?.toUci())
        assertTrue(vm.uiState.value.wrongMovePending)

        // At 1000 ms it is taken back, the message stays, and input works again.
        advanceTimeBy(1L)
        runCurrent()
        state = vm.uiState.value
        assertFalse(state.wrongMovePending)
        assertNull("The wrong move is gone", state.board!!.lastMove)
        assertEquals(Color.WHITE, state.board!!.sideToMove)
        assertEquals(OpeningMessage.BOOK_OUTSIDE, state.message)
        assertTrue(state.canHint)

        // The same view model survives a rotation; the timer of the next wrong move finishes.
        vm.onDrop(Square.of("e2")!!, Square.of("e4")!!)
        runCurrent()
        vm.onDrop(Square.of("a2")!!, Square.of("a3")!!)
        runCurrent()
        assertEquals("a2a3", vm.uiState.value.board!!.lastMove?.toUci())
        assertEquals(OpeningMessage.WRONG, vm.uiState.value.message)
        advanceTimeBy(500L)
        runCurrent()
        assertEquals("a2a3", vm.uiState.value.board!!.lastMove?.toUci())
        advanceTimeBy(500L)
        runCurrent()
        assertEquals("e7e5", vm.uiState.value.board!!.lastMove?.toUci())
        assertFalse(vm.uiState.value.wrongMovePending)

        // Leaving the line during the second cancels the takeback and clears the board.
        vm.onDrop(Square.of("a2")!!, Square.of("a3")!!)
        runCurrent()
        assertTrue(vm.uiState.value.wrongMovePending)
        vm.onBackToLines()
        runCurrent()
        assertFalse(vm.uiState.value.inLine)
        assertFalse(vm.uiState.value.wrongMovePending)
        assertNull(vm.uiState.value.board)
        advanceTimeBy(2_000L)
        runCurrent()
        assertFalse(vm.uiState.value.inLine)
        assertNull(vm.uiState.value.board)
        vm.closeAll()
    }

    private fun boardFen(state: OpeningUiState): String {
        val board = state.board ?: return ""
        // Rebuild the FEN from the game start plus the shown last move is not needed for the
        // start position check: the pieces and side to move must equal the start position.
        val start = GameState.startPosition()
        val samePieces = board.pieces == io.github.saravanaa2411.kuttyknight.ui.board.BoardUiState
            .fromGame(start).pieces
        val sameSide = board.sideToMove == start.sideToMove
        return if (samePieces && sameSide) GameState.START_FEN else "changed"
    }
}
