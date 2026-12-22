package io.github.saravanaa2411.chessteacher.feature.review

import io.github.saravanaa2411.chessteacher.core.chess.GameState

/** The positions of a game: [fens] has one more entry than [ucis]. */
internal data class ReviewPositions(
    val fens: List<String>,
    val ucis: List<String>,
) {
    /** The number of plies: one search per position gives this many plus one. */
    val moveCount: Int get() = ucis.size
}

/** Builds every position of the game in [pgn], from the start to the final position. */
internal fun reviewPositions(pgn: String): ReviewPositions? {
    val state = GameState.fromPgn(pgn) ?: return null
    val ucis = state.uciHistory
    val fens = ArrayList<String>(ucis.size + 1)
    fens += state.toFen()
    repeat(ucis.size) {
        state.undo() ?: return null
        fens += state.toFen()
    }
    fens.reverse()
    return ReviewPositions(fens = fens, ucis = ucis)
}
