package io.github.saravanaa2411.kuttyknight.core.data.opening

import io.github.saravanaa2411.kuttyknight.core.chess.GameState
import io.github.saravanaa2411.kuttyknight.core.chess.MoveResult

/**
 * Read-only opening lookup by position key. The bundled book loads its asset off the main
 * thread on the first call.
 */
interface OpeningBook {

    /** The opening of [positionKey], or null when the position is not a known opening. */
    suspend fun lookup(positionKey: String): Opening?
}

/** An opening book with no entries. Used as a default in tests and when no data is wired. */
object EmptyOpeningBook : OpeningBook {
    override suspend fun lookup(positionKey: String): Opening? = null
}

/**
 * Matches openings by position, not by move order.
 *
 * A game that starts from the standard position is replayed from the start. At every position
 * the opening book is asked for a name. The latest known name is kept after the game leaves
 * known theory, so the screen still shows the last opening that was reached. A game that
 * starts from a custom FEN has no opening name.
 */
object OpeningMatcher {

    /**
     * The latest known opening after every half move of the game, or null when the game does
     * not start from the standard position. Entry 0 is the start position; entry i is the
     * position after i half moves. Each entry is the latest known name up to that position.
     */
    suspend fun byPly(
        book: OpeningBook,
        startFen: String,
        uciMoves: List<String>,
    ): List<Opening?>? {
        if (startFen != GameState.START_FEN) return null
        val state = GameState.startPosition()
        val result = ArrayList<Opening?>(uciMoves.size + 1)
        var latest: Opening? = safeLookup(book, state.positionKey())
        result += latest
        for (uci in uciMoves) {
            if (state.makeMoveUci(uci) !is MoveResult.Played) break
            val found = safeLookup(book, state.positionKey())
            if (found != null) latest = found
            result += latest
        }
        return result
    }

    /** The latest known opening at the end of the game, or null for a custom start or empty book. */
    suspend fun latest(
        book: OpeningBook,
        startFen: String,
        uciMoves: List<String>,
    ): Opening? = byPly(book, startFen, uciMoves)?.lastOrNull()

    private suspend fun safeLookup(book: OpeningBook, key: String): Opening? =
        runCatching { book.lookup(key) }.getOrNull()
}
