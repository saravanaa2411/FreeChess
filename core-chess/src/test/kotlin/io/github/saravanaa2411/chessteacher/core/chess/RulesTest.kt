package io.github.saravanaa2411.chessteacher.core.chess

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RulesTest {

    @Test
    fun startPositionHasTwentyMoves() {
        val state = GameState.startPosition()
        assertEquals(20, state.legalMoves().size)
        assertEquals(2, state.legalMovesFrom(Square.of("e2")!!).size)
        assertEquals(Color.WHITE, state.sideToMove)
        assertEquals(Square.of("e1"), state.kingSquare())
        assertEquals(Square.of("e8"), state.kingSquare(Color.BLACK))
    }

    @Test
    fun whiteCanCastleBothSides() {
        val state = GameState.fromFen("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1")!!
        val moves = state.legalMoves().map { it.toUci() }
        assertTrue("e1g1" in moves)
        assertTrue("e1c1" in moves)

        assertTrue(state.makeMoveUci("e1g1").isPlayed)
        assertEquals("O-O", state.moveHistory.last())
        assertEquals(Square.of("g1"), state.kingSquare(Color.WHITE))
        assertEquals(Piece(Color.WHITE, PieceType.ROOK), state.pieceAt(Square.of("f1")!!))
    }

    @Test
    fun blackCanCastleBothSides() {
        val state = GameState.fromFen("r3k2r/8/8/8/8/8/8/R3K2R b KQkq - 0 1")!!
        assertTrue(state.makeMoveUci("e8c8").isPlayed)
        assertEquals("O-O-O", state.moveHistory.last())
    }

    @Test
    fun cannotCastleThroughAnAttackedSquare() {
        val kingSide = GameState.fromFen("4k3/8/8/8/8/8/5r2/R3K2R w KQ - 0 1")!!
        val kingSideMoves = kingSide.legalMoves().map { it.toUci() }
        assertFalse("e1g1" in kingSideMoves)
        assertTrue("e1c1" in kingSideMoves)

        val queenSide = GameState.fromFen("4k3/8/8/8/8/8/3r4/R3K2R w KQ - 0 1")!!
        val queenSideMoves = queenSide.legalMoves().map { it.toUci() }
        assertTrue("e1g1" in queenSideMoves)
        assertFalse("e1c1" in queenSideMoves)
    }

    @Test
    fun castlingCanBeUndone() {
        val state = GameState.fromFen("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1")!!
        val before = state.toFen()
        state.makeMoveUci("e1c1")
        assertEquals("e1c1", state.undo()?.toUci())
        assertEquals(before, state.toFen())
        assertTrue(state.moveHistory.isEmpty())
    }

    @Test
    fun enPassantCapture() {
        val state = GameState.fromFen("rnbqkbnr/ppp1p1pp/8/3pPp2/8/8/PPPP1PPP/RNBQKBNR w KQkq f6 0 3")!!
        val result = state.makeMoveUci("e5f6")
        assertTrue(result.isPlayed)
        assertEquals("exf6", (result as MoveResult.Played).san)
        assertEquals("3p4", rankOf(state, 5))
        assertEquals("5P2", rankOf(state, 6))
    }

    @Test
    fun enPassantCanBeUndone() {
        val state = GameState.fromFen("rnbqkbnr/ppp1p1pp/8/3pPp2/8/8/PPPP1PPP/RNBQKBNR w KQkq f6 0 3")!!
        val before = state.toFen()
        state.makeMoveUci("e5f6")
        assertEquals("e5f6", state.undo()?.toUci())
        assertEquals(before, state.toFen())
        assertEquals(Piece(Color.BLACK, PieceType.PAWN), state.pieceAt(Square.of("f5")!!))
    }

    @Test
    fun allFourPromotions() {
        val pieces = mapOf(
            "a7a8q" to PieceType.QUEEN,
            "a7a8r" to PieceType.ROOK,
            "a7a8b" to PieceType.BISHOP,
            "a7a8n" to PieceType.KNIGHT,
        )
        for ((uci, type) in pieces) {
            val state = GameState.fromFen("4k3/P7/8/8/8/8/8/4K3 w - - 0 1")!!
            val before = state.toFen()
            val result = state.makeMoveUci(uci)
            assertTrue(result.isPlayed, "promotion $uci")
            assertEquals(Piece(Color.WHITE, type), state.pieceAt(Square.of("a8")!!))
            assertTrue(state.undo()?.promotion == type)
            assertEquals(before, state.toFen())
        }
    }

    @Test
    fun promotionSan() {
        val state = GameState.fromFen("4k3/P7/8/8/8/8/8/4K3 w - - 0 1")!!
        val result = state.makeMoveUci("a7a8q") as MoveResult.Played
        assertEquals("a8=Q+", result.san)
        assertEquals(PieceType.QUEEN, result.move.promotion)
    }

    @Test
    fun foolSMate() {
        val state = GameState.startPosition()
        state.makeMoveSan("f3")
        state.makeMoveSan("e5")
        state.makeMoveSan("g4")
        val last = state.makeMoveSan("Qh4#")
        assertTrue(last.isPlayed)
        assertEquals(GameResult.BlackWins, state.result)
        assertTrue(state.isCheck)
        assertEquals("Qh4#", state.moveHistory.last())
        assertTrue(state.legalMoves().isEmpty())
    }

    @Test
    fun stalemate() {
        val state = GameState.fromFen("7k/5Q2/6K1/8/8/8/8/8 b - - 0 1")!!
        assertTrue(state.legalMoves().isEmpty())
        assertFalse(state.isCheck)
        assertEquals(GameResult.Draw(DrawReason.Stalemate), state.result)
    }

    @Test
    fun insufficientMaterial() {
        assertEquals(
            GameResult.Draw(DrawReason.InsufficientMaterial),
            GameState.fromFen("8/8/8/8/8/4k3/8/4K3 w - - 0 1")!!.result,
        )
        assertEquals(
            GameResult.Draw(DrawReason.InsufficientMaterial),
            GameState.fromFen("8/8/8/8/8/4k3/8/2B1K3 w - - 0 1")!!.result,
        )
        assertEquals(
            GameResult.Draw(DrawReason.InsufficientMaterial),
            GameState.fromFen("8/8/8/8/8/4k3/2B5/4K2b w - - 0 1")!!.result,
        )
        assertEquals(
            GameResult.Ongoing,
            GameState.fromFen("8/8/8/8/8/4k3/2N5/4K2b w - - 0 1")!!.result,
        )
    }

    @Test
    fun fiftyMoveRule() {
        val state = GameState.fromFen("8/8/8/4k3/8/8/4K3/R7 w - - 100 60")!!
        assertEquals(GameResult.Draw(DrawReason.FiftyMove), state.result)
    }

    @Test
    fun threefoldRepetition() {
        val state = GameState.startPosition()
        repeat(2) {
            state.makeMoveSan("Nf3")
            state.makeMoveSan("Nf6")
            state.makeMoveSan("Ng1")
            state.makeMoveSan("Ng8")
        }
        assertEquals(GameResult.Draw(DrawReason.ThreefoldRepetition), state.result)
        assertEquals(
            GameState.START_FEN.split(' ').take(4),
            state.toFen().split(' ').take(4),
        )
    }

    @Test
    fun undoAfterCapture() {
        val state = GameState.startPosition()
        val before = state.toFen()
        state.makeMoveUci("e2e4")
        state.makeMoveUci("d7d5")
        state.makeMoveUci("e4d5")
        assertEquals(Piece(Color.WHITE, PieceType.PAWN), state.pieceAt(Square.of("d5")!!))
        state.undo()
        state.undo()
        state.undo()
        assertEquals(before, state.toFen())
        assertTrue(state.uciHistory.isEmpty())
        assertEquals(Color.WHITE, state.sideToMove)
    }

    private fun rankOf(state: GameState, rank: Int): String =
        state.toFen().substringBefore(' ').split('/')[8 - rank]
}
