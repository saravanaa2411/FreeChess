package io.github.saravanaa2411.kuttyknight.feature.review

import io.github.saravanaa2411.kuttyknight.core.chess.Color
import io.github.saravanaa2411.kuttyknight.core.chess.GameState
import io.github.saravanaa2411.kuttyknight.core.chess.MoveResult
import io.github.saravanaa2411.kuttyknight.core.chess.Square
import io.github.saravanaa2411.kuttyknight.core.data.game.GameOutcome
import io.github.saravanaa2411.kuttyknight.core.data.game.GameRecord
import io.github.saravanaa2411.kuttyknight.core.data.game.GameRepository
import io.github.saravanaa2411.kuttyknight.core.data.game.SavedGame
import io.github.saravanaa2411.kuttyknight.core.data.opening.EmptyOpeningBook
import io.github.saravanaa2411.kuttyknight.core.data.opening.Opening
import io.github.saravanaa2411.kuttyknight.core.data.opening.OpeningBook
import io.github.saravanaa2411.kuttyknight.core.data.review.ReviewPly
import io.github.saravanaa2411.kuttyknight.core.data.review.ReviewScore
import io.github.saravanaa2411.kuttyknight.core.engine.AnalysisScore
import io.github.saravanaa2411.kuttyknight.core.engine.EngineManager
import io.github.saravanaa2411.kuttyknight.core.engine.FakeEngineProcess
import io.github.saravanaa2411.kuttyknight.core.engine.uci.UciScores
import io.github.saravanaa2411.kuttyknight.ui.board.ArrowStyle
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ReviewViewModelTest {

    private class FakeRepository(private val games: Map<Long, SavedGame>) : GameRepository {
        var saves = 0

        override suspend fun save(id: Long?, record: GameRecord): Long {
            saves++
            return id ?: 1L
        }

        override suspend fun importGame(record: GameRecord): Long {
            saves++
            return 1L
        }

        override suspend fun discard(id: Long) = Unit

        override suspend fun unfinished(): SavedGame? = null

        override fun observeGames(): Flow<List<SavedGame>> = flowOf(games.values.toList())

        override suspend fun game(id: Long): SavedGame? = games[id]

        override suspend fun delete(id: Long) = Unit

        override suspend fun abandonUnfinished() = Unit
    }

    private fun square(name: String) = Square.of(name)!!

    private fun savedGame(
        id: Long,
        pgn: String,
        outcome: GameOutcome = GameOutcome.WHITE_WINS,
    ): SavedGame {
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

    private fun key(vararg ucis: String): String {
        val state = GameState.startPosition()
        for (uci in ucis) {
            assertTrue("Illegal setup move $uci", state.makeMoveUci(uci) is MoveResult.Played)
        }
        return state.positionKey()
    }

    private class FakeOpeningBook(private val entries: Map<String, Opening>) : OpeningBook {
        override suspend fun lookup(positionKey: String): Opening? = entries[positionKey]
    }

    /** A view model with a fake engine that answers at once. */
    private class Harness(
        vararg games: SavedGame,
        openingBook: OpeningBook = EmptyOpeningBook,
    ) {
        val fake = FakeEngineProcess()
        private val dispatcher = UnconfinedTestDispatcher()
        private val manager = EngineManager(
            createProcess = { fake },
            ioDispatcher = dispatcher,
            handshakeTimeoutMillis = 2_000,
            searchTimeoutMillis = 5_000,
        )
        val reviewRepository = InMemoryReviewRepository()
        val repository = FakeRepository(games.associateBy { it.id })
        val viewModel = ReviewViewModel(
            repository = repository,
            reviewRepository = reviewRepository,
            createEngine = { manager },
            dispatcher = dispatcher,
            openingBook = openingBook,
        )
    }

    @Test
    fun openLoadsTheFinalPositionAndAnalysesIt() {
        val harness = Harness(savedGame(7L, "1. e4 e5 2. Nf3 *"))
        val vm = harness.viewModel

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

        assertEquals(Color.BLACK, state.board!!.sideToMove)
        assertEquals(Color.WHITE, state.board!!.orientation)
        assertEquals(3, state.currentIndex)
        assertNull(state.moveLabel)
        assertNull(state.moveEval)
        assertEquals(1, state.lines.size)
        assertEquals("e2e4", state.lines[0].firstMove)
        // Black is to move and the score is +10 cp for Black: -0.10 for White at the bottom.
        assertEquals("-0.10", state.eval!!.text)
        assertFalse(state.busy)
        assertTrue(harness.fake.commands("go").isNotEmpty())
        assertTrue(harness.fake.written.contains("setoption name MultiPV value 3"))
    }

    @Test
    fun reviewShowsTheLatestKnownOpeningForStandardAndImportedGamesAndOnJump() {
        val book = FakeOpeningBook(
            mapOf(
                key("e2e4") to Opening("B00", "King's Pawn Opening"),
                key("e2e4", "e7e5") to Opening("C20", "King's Pawn Game"),
                key("e2e4", "e7e5", "g1f3", "b8c6", "f1b5") to Opening("C60", "Ruy Lopez"),
                key(
                    "e2e4", "e7e5", "g1f3", "b8c6", "f1b5", "a7a6",
                ) to Opening("C70", "Ruy Lopez: Morphy Defense"),
            ),
        )
        // An imported game, standard start, with a move after the opening data.
        val imported = savedGame(4L, "1. e4 e5 2. Nf3 Nc6 3. Bb5 a6 4. h3 *")
            .copy(imported = true, humanColor = null, level = null)
        val harness = Harness(imported, openingBook = book)
        val vm = harness.viewModel

        vm.open(4L)
        val state = vm.uiState.value
        assertFalse(state.loading)
        assertTrue(state.game!!.imported)
        // h3 leaves theory: the latest known name stays on the final position.
        assertEquals(7, state.currentIndex)
        assertEquals("Ruy Lopez: Morphy Defense", state.opening?.name)
        assertEquals("C70", state.opening?.eco)

        vm.jumpToMove(5)
        assertEquals("Ruy Lopez", vm.uiState.value.opening?.name)
        vm.jumpToMove(4)
        assertEquals("King's Pawn Game", vm.uiState.value.opening?.name)
        vm.jumpToMove(1)
        assertEquals("King's Pawn Opening", vm.uiState.value.opening?.name)
        vm.jumpToMove(0)
        assertNull("The start position has no opening name", vm.uiState.value.opening)
    }

    @Test
    fun reviewOfAGameFromACustomFenHasNoOpeningName() {
        val book = FakeOpeningBook(
            mapOf(
                key("e2e4") to Opening("B00", "King's Pawn Opening"),
                key("e2e4", "e7e5") to Opening("C20", "King's Pawn Game"),
                key("e2e4", "e7e5", "g1f3", "b8c6", "f1b5") to Opening("C60", "Ruy Lopez"),
            ),
        )
        val pgn = """
            [SetUp "1"]
            [FEN "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq - 0 1"]

            1... e5 2. Nf3 Nc6 3. Bb5 *
        """.trimIndent() + "\n"
        val game = savedGame(6L, pgn).copy(imported = true, humanColor = null, level = null)
        val vm = Harness(game, openingBook = book).viewModel

        vm.open(6L)
        val state = vm.uiState.value
        assertFalse(state.loading)
        assertNotNull(state.game)
        assertNull("A game from a custom FEN has no opening name", state.opening)
        vm.jumpToMove(1)
        assertNull("No earlier position may show a name either", vm.uiState.value.opening)
    }

    @Test
    fun aMissingOrBrokenGameShowsAnErrorWithoutTheEngine() {
        val missing = Harness()
        missing.viewModel.open(9L)
        assertTrue(missing.viewModel.uiState.value.failed)
        assertNull(missing.viewModel.uiState.value.game)
        assertTrue("The engine must stay off", missing.fake.written.isEmpty())

        val broken = Harness(savedGame(3L, "1. e4 e5 *").copy(pgn = "not a pgn 1. Zz9 *"))
        broken.viewModel.open(3L)
        assertTrue(broken.viewModel.uiState.value.failed)
        assertNull(broken.viewModel.uiState.value.game)
        assertTrue("The engine must stay off", broken.fake.written.isEmpty())
    }

    @Test
    fun topThreeLinesComeInRankOrderAndHideOldStrength() {
        val harness = Harness(savedGame(1L, "1. e4 e5 *"))
        harness.fake.infoLines = listOf(
            "info depth 6 multipv 3 score cp 15 nodes 10 nps 1000 time 1 pv g1f3 g8f6",
            "info depth 6 multipv 1 score cp 35 nodes 10 nps 1000 time 1 pv e2e4 e7e5",
            "info depth 6 multipv 2 score cp 25 nodes 10 nps 1000 time 1 pv d2d4 d7d5",
        )
        val vm = harness.viewModel

        vm.open(1L)

        val state = vm.uiState.value
        assertEquals(listOf(1, 2, 3), state.lines.map { it.rank })
        assertEquals(listOf("e2e4", "d2d4", "g1f3"), state.lines.map { it.firstMove })
        assertEquals("+0.35", state.eval!!.text)
        assertTrue(state.arrows.isEmpty())
    }

    @Test
    fun tappingALineShowsItsFirstMoveAsAnArrowAndTappingAgainHidesIt() {
        val harness = Harness(savedGame(1L, "1. e4 e5 *"))
        harness.fake.infoLines = listOf(
            "info depth 6 multipv 1 score cp 35 nodes 10 nps 1000 time 1 pv e2e4 e7e5",
            "info depth 6 multipv 2 score cp 25 nodes 10 nps 1000 time 1 pv d2d4 d7d5",
            "info depth 6 multipv 3 score cp 15 nodes 10 nps 1000 time 1 pv g1f3 g8f6",
        )
        val vm = harness.viewModel
        vm.open(1L)

        vm.onLineClick(2)

        val shown = vm.uiState.value
        assertEquals(2, shown.selectedRank)
        val arrow = shown.arrows.single()
        assertEquals(square("d2"), arrow.from)
        assertEquals(square("d4"), arrow.to)
        assertEquals(ArrowStyle.ALTERNATIVE, arrow.style)

        vm.onLineClick(1)
        val other = vm.uiState.value.arrows.single()
        assertEquals(1, vm.uiState.value.selectedRank)
        assertEquals(square("e2"), other.from)
        assertEquals(square("e4"), other.to)

        vm.onLineClick(1)
        assertNull(vm.uiState.value.selectedRank)
        assertTrue(vm.uiState.value.arrows.isEmpty())
    }

    @Test
    fun evalBarNumberAndBarFollowTheFlip() {
        val harness = Harness(savedGame(1L, "1. e4 e5 *"))
        harness.fake.infoLines = listOf(
            "info depth 5 multipv 1 score cp 40 nodes 10 nps 1000 time 1 pv e2e4 e7e5",
        )
        val vm = harness.viewModel
        vm.open(1L)

        val before = vm.uiState.value.eval!!
        assertEquals(Color.WHITE, vm.uiState.value.board!!.orientation)
        assertEquals("+0.40", before.text)
        assertEquals(UciScores.winProbabilityForWhite(40), before.bottomShare, 1e-12)

        vm.flip()

        val after = vm.uiState.value.eval!!
        assertEquals(Color.BLACK, vm.uiState.value.board!!.orientation)
        assertEquals("-0.40", after.text)
        assertEquals(1.0 - before.bottomShare, after.bottomShare, 1e-12)
        assertEquals(UciScores.winProbabilityForWhite(-40), after.bottomShare, 1e-12)
    }

    @Test
    fun mateTextFollowsTheFlipForWhiteAndBlackToMove() {
        // White to move and mates in 3.
        val whiteMove = Harness(savedGame(1L, "1. e4 e5 *"))
        whiteMove.fake.infoLines = listOf(
            "info depth 8 multipv 1 score mate 3 nodes 10 nps 1000 time 1 pv e2e4 e7e5 d1h5",
        )
        whiteMove.viewModel.open(1L)
        assertEquals("M3", whiteMove.viewModel.uiState.value.eval!!.text)
        whiteMove.viewModel.flip()
        assertEquals("-M3", whiteMove.viewModel.uiState.value.eval!!.text)

        // Black to move and mates in 2: White is mated, so the text follows the flip.
        val blackMove = Harness(savedGame(2L, "1. e4 *"))
        blackMove.fake.infoLines = listOf(
            "info depth 8 multipv 1 score mate 2 nodes 10 nps 1000 time 1 pv e7e5 d1h5",
        )
        blackMove.viewModel.open(2L)
        assertEquals("-M2", blackMove.viewModel.uiState.value.eval!!.text)
        blackMove.viewModel.flip()
        assertEquals("M2", blackMove.viewModel.uiState.value.eval!!.text)
    }

    @Test
    fun whatIfMoveIsAnalysedAndBackToGameRestoresThePosition() {
        val harness = Harness(savedGame(4L, "1. e4 e5 *"))
        harness.fake.infoLines = listOf(
            "info depth 5 multipv 1 score cp 30 nodes 10 nps 1000 time 1 pv e2e4 e7e5",
        )
        val vm = harness.viewModel
        vm.open(4L)
        assertFalse(vm.uiState.value.inVariation)
        assertEquals(1, harness.fake.commands("go").size)

        vm.onDrop(square("d2"), square("d4"))

        val variation = vm.uiState.value
        assertTrue(variation.inVariation)
        assertEquals(Color.WHITE, variation.board!!.pieces[square("d4")]?.color)
        assertNull(variation.board!!.pieces[square("d2")])
        assertEquals(Color.BLACK, variation.board!!.sideToMove)
        assertEquals(2, harness.fake.commands("go").size)
        assertNotNull("The what-if position is analysed", variation.eval)
        assertTrue(variation.lines.isNotEmpty())

        // One level of variation only: a second move does nothing.
        vm.onDrop(square("g1"), square("f3"))
        val stillVariation = vm.uiState.value
        assertTrue(stillVariation.inVariation)
        assertEquals(Color.WHITE, stillVariation.board!!.pieces[square("g1")]?.color)
        assertNull(stillVariation.board!!.pieces[square("f3")])
        assertEquals(2, harness.fake.commands("go").size)

        vm.onLineClick(1)
        // The what-if arrow and the first-move arrow of the chosen engine line.
        assertEquals(2, vm.uiState.value.arrows.size)

        vm.backToGame()

        val back = vm.uiState.value
        assertFalse(back.inVariation)
        assertNull(back.selectedRank)
        assertTrue(back.arrows.isEmpty())
        assertEquals(Color.WHITE, back.board!!.pieces[square("e4")]?.color)
        assertEquals(Color.WHITE, back.board!!.pieces[square("d2")]?.color)
        assertNull(back.board!!.pieces[square("d4")])
        assertEquals(Color.WHITE, back.board!!.sideToMove)
        assertEquals(3, harness.fake.commands("go").size)
        assertTrue(back.lines.isNotEmpty())
    }

    @Test
    fun jumpToMoveShowsThatPositionHighlightsItAndAnalysesIt() {
        val harness = Harness(savedGame(1L, "1. e4 e5 2. Nf3 *"))
        val vm = harness.viewModel
        vm.open(1L)
        assertEquals(3, vm.uiState.value.currentIndex)
        assertEquals(1, harness.fake.commands("go").size)

        vm.jumpToMove(1)

        val afterE4 = vm.uiState.value
        assertFalse(afterE4.inVariation)
        assertEquals(1, afterE4.currentIndex)
        assertEquals(Color.WHITE, afterE4.board!!.pieces[square("e4")]?.color)
        assertNull(afterE4.board!!.pieces[square("e5")])
        assertEquals(Color.BLACK, afterE4.board!!.sideToMove)
        assertEquals(2, harness.fake.commands("go").size)
        assertTrue(afterE4.lines.isNotEmpty())
        assertNull(afterE4.selectedRank)
        assertTrue(afterE4.arrows.isEmpty())

        vm.jumpToMove(2)

        val afterE5 = vm.uiState.value
        assertEquals(2, afterE5.currentIndex)
        assertEquals(Color.BLACK, afterE5.board!!.pieces[square("e5")]?.color)
        assertEquals(Color.WHITE, afterE5.board!!.sideToMove)
        assertEquals(3, harness.fake.commands("go").size)

        // Tapping the move that is shown again changes nothing and starts no new search.
        vm.jumpToMove(2)
        assertEquals(3, harness.fake.commands("go").size)
    }

    @Test
    fun jumpingFromAWhatIfMoveLeavesTheVariation() {
        val harness = Harness(savedGame(5L, "1. e4 e5 *"))
        val vm = harness.viewModel
        vm.open(5L)
        vm.onDrop(square("d2"), square("d4"))
        assertTrue(vm.uiState.value.inVariation)
        assertEquals(2, harness.fake.commands("go").size)

        vm.jumpToMove(1)

        val state = vm.uiState.value
        assertFalse(state.inVariation)
        assertEquals(1, state.currentIndex)
        assertEquals(Color.WHITE, state.board!!.pieces[square("e4")]?.color)
        assertNull(state.board!!.pieces[square("e5")])
        assertNull(state.board!!.pieces[square("d4")])
        assertEquals(Color.BLACK, state.board!!.sideToMove)
        assertEquals(3, harness.fake.commands("go").size)
    }

    @Test
    fun backToGameAfterWhatIfAtAJumpedPositionReturnsToThatMove() {
        val harness = Harness(savedGame(6L, "1. e4 e5 2. Nf3 *"))
        val vm = harness.viewModel
        vm.open(6L)
        vm.jumpToMove(1)
        vm.onDrop(square("d7"), square("d5"))
        assertTrue(vm.uiState.value.inVariation)
        assertEquals(Color.BLACK, vm.uiState.value.board!!.pieces[square("d5")]?.color)
        assertEquals(3, harness.fake.commands("go").size)

        vm.backToGame()

        val state = vm.uiState.value
        assertFalse(state.inVariation)
        assertEquals(1, state.currentIndex)
        assertEquals(Color.BLACK, state.board!!.pieces[square("d7")]?.color)
        assertNull(state.board!!.pieces[square("d5")])
        assertNull(state.board!!.pieces[square("e5")])
        assertEquals(Color.BLACK, state.board!!.sideToMove)
        assertEquals(4, harness.fake.commands("go").size)
        assertTrue(state.lines.isNotEmpty())
    }

    @Test
    fun aMistakeOrBlunderShowsItsLabelLossAndTheBestMoveArrow() {
        val harness = Harness(savedGame(1L, "1. e4 e5 *"))
        val afterE4 = GameState.startPosition().apply { makeMoveUci("e2e4") }.toFen()
        runBlocking {
            harness.reviewRepository.saveMeta(1L, "normal", 2, 2, 50_000L, completed = true)
            // Ply 1: White played e4, not the best move, but with no loss: Good.
            harness.reviewRepository.savePly(
                ReviewPly(
                    gameId = 1L,
                    speed = "normal",
                    ply = 1,
                    fen = GameState.START_FEN,
                    playedMove = "e2e4",
                    bestMove = "d2d4",
                    scoreBefore = ReviewScore(isMate = false, value = 0),
                    scoreAfter = ReviewScore(isMate = false, value = 0),
                    label = "good",
                ),
            )
            // Ply 2: Black played e5 instead of c5 and lost about 36% win probability: Blunder.
            harness.reviewRepository.savePly(
                ReviewPly(
                    gameId = 1L,
                    speed = "normal",
                    ply = 2,
                    fen = afterE4,
                    playedMove = "e7e5",
                    bestMove = "c7c5",
                    scoreBefore = ReviewScore(isMate = false, value = 0),
                    scoreAfter = ReviewScore(isMate = false, value = 500),
                    label = "blunder",
                ),
            )
        }
        val vm = harness.viewModel

        vm.open(1L)

        // A saved review opens on the first move of the game.
        val firstMove = vm.uiState.value
        assertEquals(ReviewSpeed.NORMAL, firstMove.reviewSpeed)
        assertEquals(1, firstMove.currentIndex)
        assertEquals(MoveLabel.GOOD, firstMove.moveLabel)
        assertEquals(0, firstMove.moveLoss)
        assertEquals(AnalysisScore.Centipawns(0), firstMove.moveEval)
        assertEquals(listOf(MoveLabel.GOOD, MoveLabel.BLUNDER), firstMove.moveVerdicts.map { it?.label })
        assertTrue("A Good move shows no best-move arrow", firstMove.arrows.isEmpty())

        vm.jumpToMove(2)

        val finalState = vm.uiState.value
        assertEquals(2, finalState.currentIndex)
        assertEquals(MoveLabel.BLUNDER, finalState.moveLabel)
        assertEquals(36, finalState.moveLoss)
        assertEquals(AnalysisScore.Centipawns(500), finalState.moveEval)
        val arrow = finalState.arrows.single()
        assertEquals(square("c7"), arrow.from)
        assertEquals(square("c5"), arrow.to)
        assertEquals(ArrowStyle.HINT, arrow.style)

        vm.jumpToMove(1)

        val earlier = vm.uiState.value
        assertEquals(1, earlier.currentIndex)
        assertEquals(MoveLabel.GOOD, earlier.moveLabel)
        assertTrue("A Good move shows no best-move arrow", earlier.arrows.isEmpty())
    }

    @Test
    fun theTopEngineLineShowsAsAVariationAndOpensAndClosesWithAnArrow() {
        val harness = Harness(savedGame(1L, "1. e4 e5 2. Nf3 *"))
        harness.fake.infoLines = listOf(
            "info depth 6 multipv 1 score cp 35 nodes 10 nps 1000 time 1 pv g8f6 d2d4 d7d5",
        )
        val vm = harness.viewModel
        vm.open(1L)

        val shown = vm.uiState.value
        val variation = shown.variations.single()
        assertTrue(variation.engine)
        assertEquals(listOf("Nf6", "d4", "d5"), variation.sans)
        assertEquals(3, variation.startIndex)
        assertEquals("g8f6", variation.firstMove)
        assertFalse(variation.open)
        assertTrue("A closed variation shows no arrow", shown.arrows.isEmpty())
        assertEquals(
            "2... Nf6 3. d4 d5",
            variationText(variation.startIndex, variation.sans, variation.truncated),
        )

        vm.onVariationClick(variation)

        val open = vm.uiState.value
        assertTrue(open.variations.single().open)
        val arrow = open.arrows.single()
        assertEquals(square("g8"), arrow.from)
        assertEquals(square("f6"), arrow.to)
        assertEquals(ArrowStyle.ALTERNATIVE, arrow.style)

        // A tap on the open row closes the variation again.
        vm.onVariationClick(open.variations.single())
        assertFalse(vm.uiState.value.variations.single().open)
        assertTrue(vm.uiState.value.arrows.isEmpty())

        // The Close variation button closes it too.
        vm.onVariationClick(vm.uiState.value.variations.single())
        assertTrue(vm.uiState.value.variations.single().open)
        vm.closeVariation()
        assertFalse(vm.uiState.value.variations.single().open)
        assertTrue(vm.uiState.value.arrows.isEmpty())
    }

    @Test
    fun aWhatIfMoveBecomesAVariationThatOpensAndCloses() {
        val harness = Harness(savedGame(1L, "1. e4 e5 *"))
        harness.fake.infoLines = listOf(
            "info depth 5 multipv 1 score cp 30 nodes 10 nps 1000 time 1 pv d2d4 d7d5",
        )
        val vm = harness.viewModel
        vm.open(1L)
        // The top engine line is the first variation at the shown game position.
        assertTrue(vm.uiState.value.variations.single().engine)
        assertTrue(vm.uiState.value.arrows.isEmpty())

        vm.onDrop(square("d2"), square("d4"))

        // While the what-if is open, the list shows only Your move: one level of variation.
        val open = vm.uiState.value
        assertTrue(open.inVariation)
        val whatIf = open.variations.single()
        assertFalse(whatIf.engine)
        assertEquals(listOf("d4"), whatIf.sans)
        assertEquals(2, whatIf.startIndex)
        assertTrue(whatIf.open)
        assertEquals("2. d4", variationText(whatIf.startIndex, whatIf.sans))
        val variationArrow = open.arrows.single()
        assertEquals(square("d2"), variationArrow.from)
        assertEquals(square("d4"), variationArrow.to)
        assertEquals(ArrowStyle.ALTERNATIVE, variationArrow.style)

        // The Close variation button leaves the what-if and shows the game position again.
        vm.closeVariation()

        val closed = vm.uiState.value
        assertFalse(closed.inVariation)
        assertEquals(2, closed.currentIndex)
        assertEquals(Color.WHITE, closed.board!!.pieces[square("d2")]?.color)
        assertNull(closed.board!!.pieces[square("d4")])
        assertTrue(closed.arrows.isEmpty())
        assertEquals(2, closed.variations.size)
        assertTrue(closed.variations[0].engine)
        assertFalse(closed.variations[1].engine)
        assertFalse(closed.variations[1].open)
        assertEquals(0, closed.variations[1].whatIfIndex)

        // A tap on the Your move row opens it on the board again.
        vm.onVariationClick(closed.variations[1])

        val reopened = vm.uiState.value
        assertTrue(reopened.inVariation)
        assertEquals(Color.WHITE, reopened.board!!.pieces[square("d4")]?.color)
        assertNull(reopened.board!!.pieces[square("d2")])
        assertTrue(reopened.variations.single().open)
        assertEquals(square("d2"), reopened.arrows.single().from)

        // A tap on the open Your move row closes it.
        vm.onVariationClick(reopened.variations.single())
        assertFalse(vm.uiState.value.inVariation)
        assertEquals(Color.WHITE, vm.uiState.value.board!!.pieces[square("d2")]?.color)
        assertNull(vm.uiState.value.board!!.pieces[square("d4")])
    }

    @Test
    fun closeClearsTheScreenAndStopsTheEngine() {
        val harness = Harness(savedGame(1L, "1. e4 *"))
        val vm = harness.viewModel
        vm.open(1L)
        assertTrue(harness.fake.commands("go").isNotEmpty())

        vm.close()

        val state = vm.uiState.value
        assertNull(state.game)
        assertNull(state.board)
        assertTrue(state.lines.isEmpty())
        assertNull(state.eval)
        assertFalse(state.loading)
        assertFalse(state.failed)
        assertTrue("The review engine must stop", harness.fake.commands("quit").isNotEmpty())
    }

    @Test
    fun anEngineThatCannotStartShowsAnAnalysisError() {
        val harness = Harness(savedGame(1L, "1. e4 *"))
        harness.fake.failStart = true
        val vm = harness.viewModel

        vm.open(1L)

        val state = vm.uiState.value
        assertNotNull(state.game)
        assertTrue(state.analysisFailed)
        assertFalse(state.busy)
        assertNull(state.eval)
        assertTrue(state.lines.isEmpty())
    }

    @Test
    fun pastedFenOpensOnTheBoardWithoutSavingAndBackToGameReturns() {
        val harness = Harness(savedGame(1L, "1. e4 e5 *"))
        harness.fake.infoLines = listOf(
            "info depth 5 multipv 1 score cp 30 nodes 10 nps 1000 time 1 pv e2e4 e7e5",
        )
        val vm = harness.viewModel
        vm.open(1L)
        val before = vm.uiState.value.boardFen!!
        assertEquals(1, harness.fake.commands("go").size)

        val kiwipete = "r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1"
        assertTrue(vm.pasteFen(kiwipete))

        val pasted = vm.uiState.value
        assertTrue(pasted.pastedFen)
        assertFalse(pasted.inVariation)
        assertEquals(kiwipete, pasted.boardFen)
        assertEquals(32, pasted.board!!.pieces.size)
        assertEquals(Color.WHITE, pasted.board!!.sideToMove)
        assertNull(pasted.moveLabel)
        assertEquals(2, harness.fake.commands("go").size)
        assertTrue("The pasted position is analysed", pasted.lines.isNotEmpty())
        assertEquals(listOf("e4", "e5"), pasted.game!!.moves)

        // Bad FEN text changes nothing.
        assertFalse(vm.pasteFen("not a fen"))
        assertTrue(vm.uiState.value.pastedFen)
        assertEquals(kiwipete, vm.uiState.value.boardFen)

        vm.backToGame()

        val back = vm.uiState.value
        assertFalse(back.pastedFen)
        assertFalse(back.inVariation)
        assertEquals(before, back.boardFen)
        assertEquals(Color.WHITE, back.board!!.pieces[square("e4")]?.color)
        assertEquals(3, harness.fake.commands("go").size)
        assertEquals("A pasted FEN is never saved", 0, harness.repository.saves)
    }

    @Test
    fun anImportedGameOpensAndShowsItsExportPgnAndFen() {
        val pgn = "[White \"Alice\"]\n[Black \"Bob\"]\n\n1. d4 d5 *\n"
        val state = GameState.fromPgn(pgn)!!
        val imported = SavedGame(
            id = 9L,
            startedAt = 1_000L,
            updatedAt = 2_000L,
            pgn = pgn,
            fen = state.toFen(),
            humanColor = null,
            level = null,
            outcome = GameOutcome.NO_RESULT,
            title = null,
            moveCount = 2,
            imported = true,
            whiteName = "Alice",
            blackName = "Bob",
        )
        val harness = Harness(imported)
        val vm = harness.viewModel

        vm.open(9L)

        val shown = vm.uiState.value
        assertFalse(shown.failed)
        val game = shown.game!!
        assertTrue(game.imported)
        assertNull(game.humanColor)
        assertNull(game.level)
        assertEquals(Color.WHITE, game.board.orientation)
        assertEquals(listOf("d4", "d5"), game.moves)
        assertEquals(state.toFen(), shown.boardFen)
        val export = shown.exportPgn
        assertNotNull(export)
        assertTrue("Export keeps White: $export", export!!.contains("[White \"Alice\"]"))
        assertTrue("Export keeps Black: $export", export.contains("[Black \"Bob\"]"))
        assertTrue("Export keeps the star result: $export", export.trimEnd().endsWith("*"))
        assertEquals(1, harness.fake.commands("go").size)
    }
}
