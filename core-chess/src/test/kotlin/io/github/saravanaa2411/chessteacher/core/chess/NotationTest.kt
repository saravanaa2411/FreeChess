package io.github.saravanaa2411.chessteacher.core.chess

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NotationTest {

    @Test
    fun fenRoundTrip() {
        for (fen in listOf(KIWIPETE, QUEEN_CHECK, START_FEN)) {
            val state = GameState.fromFen(fen)!!
            assertEquals(fen, state.toFen())
        }
    }

    @Test
    fun fenRoundTripAfterMoves() {
        val state = GameState.startPosition()
        state.makeMoveUci("e2e4")
        state.makeMoveUci("e7e5")
        state.makeMoveUci("g1f3")
        val fen = state.toFen()
        assertEquals(fen, GameState.fromFen(fen)!!.toFen())
    }

    @Test
    fun badFenReturnsNull() {
        assertNull(GameState.fromFen("not a fen"))
        assertNull(GameState.fromFen(""))
    }

    @Test
    fun uciInput() {
        val state = GameState.startPosition()
        val result = state.makeMoveUci("e2e4") as MoveResult.Played
        assertEquals("e4", result.san)
        assertEquals(Move(Square.of("e2")!!, Square.of("e4")!!), result.move)
        assertEquals(listOf("e4"), state.moveHistory)
        assertEquals(listOf("e2e4"), state.uciHistory)
    }

    @Test
    fun sanInput() {
        val state = GameState.startPosition()
        assertEquals("Nf3", (state.makeMoveSan("Nf3") as MoveResult.Played).san)
        assertEquals("e5", (state.makeMoveSan("e5") as MoveResult.Played).san)
        assertTrue(state.makeMoveSan("O-O").isPlayed.not())
    }

    @Test
    fun sanInputWithCheckMarkAndCastlingZeros() {
        val castling = GameState.fromFen("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1")!!
        assertTrue(castling.makeMoveSan("0-0").isPlayed)
        assertEquals("O-O", castling.moveHistory.last())

        val check = GameState.fromFen(QUEEN_CHECK)!!
        val result = check.makeMoveSan("Qd8+") as MoveResult.Played
        assertEquals("Qd8+", result.san)
    }

    @Test
    fun illegalMovesReturnAnError() {
        val state = GameState.startPosition()
        val before = state.toFen()

        assertTrue(state.makeMoveUci("e2e5") is MoveResult.Illegal)
        assertTrue(state.makeMoveUci("zz99") is MoveResult.Illegal)
        assertTrue(state.makeMoveUci("e2e4q") is MoveResult.Illegal)
        assertTrue(state.makeMoveSan("Qh5") is MoveResult.Illegal)
        assertTrue(state.makeMoveSan("Kd2") is MoveResult.Illegal)
        assertTrue(state.makeMove(Move(Square.of("a1")!!, Square.of("a8")!!)) is MoveResult.Illegal)

        assertEquals(before, state.toFen())
        assertTrue(state.moveHistory.isEmpty())
        assertNull(state.undo())
    }

    @Test
    fun sanDisambiguatesTwoKnights() {
        val state = GameState.fromFen("4k3/8/8/8/8/5N2/8/1N2K3 w - - 0 1")!!
        val result = state.makeMoveSan("Nbd2") as MoveResult.Played
        assertEquals("Nbd2", result.san)
        assertEquals(Square.of("b1"), result.move.from)
    }

    @Test
    fun pawnCaptureSan() {
        val state = GameState.fromFen("rnbqkbnr/ppp1pppp/8/3p4/4P3/8/PPPP1PPP/RNBQKBNR w KQkq d6 0 3")!!
        val result = state.makeMoveUci("e4d5") as MoveResult.Played
        assertEquals("exd5", result.san)
    }

    @Test
    fun pgnRoundTrip() {
        val state = GameState.startPosition()
        for (move in listOf("e4", "e5", "Nf3", "Nc6", "Bb5", "a6")) {
            assertTrue(state.makeMoveSan(move).isPlayed, move)
        }
        val headers = mapOf("White" to "Alice", "Black" to "Bob", "Event" to "Test game")
        val pgn = state.toPgn(headers)

        val loaded = GameState.fromPgn(pgn)!!
        assertEquals(state.moveHistory, loaded.moveHistory)
        assertEquals(state.uciHistory, loaded.uciHistory)
        assertEquals(state.toFen(), loaded.toFen())
        assertEquals(state.result, loaded.result)
        assertEquals(pgn, loaded.toPgn(headers))
    }

    @Test
    fun pgnWithCommentsVariationsAndNumbers() {
        val pgn = """
            [Event "Commented"]
            [White "Alice"]

            1. e4 {best by test} e5 (1... c5 2. Nf3 d6) 2. Nf3 $1 Nc6 3. Bb5 a6 1/2-1/2
        """.trimIndent()

        val state = GameState.fromPgn(pgn)!!
        assertEquals(listOf("e4", "e5", "Nf3", "Nc6", "Bb5", "a6"), state.moveHistory)
        assertEquals(Color.WHITE, state.sideToMove)
    }

    @Test
    fun pgnFromPositionWithFenHeader() {
        val pgn = """
            [FEN "$KIWIPETE"]
            [SetUp "1"]
            [White "Carol"]

            1. O-O
        """.trimIndent()

        val state = GameState.fromPgn(pgn)!!
        assertEquals(listOf("O-O"), state.moveHistory)
        assertTrue(state.toPgn().contains("[FEN \"$KIWIPETE\"]"))
    }

    @Test
    fun badPgnReturnsNull() {
        assertNull(GameState.fromPgn("1. e4 e5 2. Qxz9"))
        assertNull(GameState.fromPgn("1. e4 e5 2. e6"))
    }

    private companion object {
        const val START_FEN = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"
        const val KIWIPETE = "r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1"
        const val QUEEN_CHECK = "4k3/8/8/8/8/8/8/3QK3 w - - 0 1"
    }
}
