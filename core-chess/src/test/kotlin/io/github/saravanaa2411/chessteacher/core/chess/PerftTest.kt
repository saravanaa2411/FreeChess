package io.github.saravanaa2411.chessteacher.core.chess

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Perft counts the legal moves at each depth. The known numbers prove that move
 * generation, castling, en passant and promotion all work.
 */
class PerftTest {

    @Test
    fun perftStartPositionDepth1() = assertEquals(20L, perft(GameState.startPosition(), 1))

    @Test
    fun perftStartPositionDepth2() = assertEquals(400L, perft(GameState.startPosition(), 2))

    @Test
    fun perftStartPositionDepth3() = assertEquals(8902L, perft(GameState.startPosition(), 3))

    @Test
    fun perftStartPositionDepth4() = assertEquals(197281L, perft(GameState.startPosition(), 4))

    @Test
    fun perftKiwipeteDepth1() = assertEquals(48L, perft(kiwipete(), 1))

    @Test
    fun perftKiwipeteDepth2() = assertEquals(2039L, perft(kiwipete(), 2))

    @Test
    fun perftKiwipeteDepth3() = assertEquals(97862L, perft(kiwipete(), 3))

    private fun kiwipete(): GameState = GameState.fromFen(KIWIPETE)!!

    private fun perft(state: GameState, depth: Int): Long {
        if (depth == 0) return 1
        var nodes = 0L
        for (move in state.legalMoves()) {
            if (!state.makeMove(move).isPlayed) continue
            nodes += perft(state, depth - 1)
            state.undo()
        }
        return nodes
    }

    private companion object {
        const val KIWIPETE = "r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1"
    }
}
