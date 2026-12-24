package io.github.saravanaa2411.chessteacher.feature.review

import io.github.saravanaa2411.chessteacher.core.chess.GameState
import io.github.saravanaa2411.chessteacher.core.chess.MoveResult

/**
 * One small variation under the main line: the top engine line of the shown game position, or
 * one what-if move the user played. There is one level of variation only.
 */
data class ReviewVariation(
    /** True for the top engine line; false for a what-if move of the user. */
    val engine: Boolean,
    /** The moves of the variation in SAN, first move first. */
    val sans: List<String>,
    /** Where the variation starts: the number of game moves played before it. */
    val startIndex: Int,
    /** The first move in UCI text, for the arrow overlay. */
    val firstMove: String?,
    /** True when the variation is open: its move is shown on the board. */
    val open: Boolean,
    /** The index of the what-if row, or -1 for the engine line. */
    val whatIfIndex: Int = -1,
    /** True when the engine line goes on after [sans]. */
    val truncated: Boolean = false,
)

/** How many moves of an engine line a variation shows. Keeps the list short and readable. */
const val VARIATION_MAX_MOVES: Int = 6

/**
 * The first moves of a UCI line from [fen], in SAN, up to [maxMoves]. Stops at the first move
 * that cannot be played. Returns an empty list when the line is empty or the FEN is bad.
 */
fun variationSans(fen: String, pv: List<String>, maxMoves: Int = VARIATION_MAX_MOVES): List<String> {
    val state = GameState.fromFen(fen) ?: return emptyList()
    val sans = ArrayList<String>()
    for (uci in pv.take(maxMoves)) {
        if (state.makeMoveUci(uci) !is MoveResult.Played) break
        val san = state.moveHistory.lastOrNull() ?: break
        sans += san
    }
    return sans
}

/**
 * The move text of a variation, from [startIndex] moves into the game: "1. e4 e5 2. Nf3" or
 * "1... e5 2. Nf3". The text is plain and complete; when [truncated] is true an ellipsis shows
 * that the line goes on.
 */
fun variationText(startIndex: Int, sans: List<String>, truncated: Boolean = false): String {
    val text = StringBuilder()
    sans.forEachIndexed { offset, san ->
        val ply = startIndex + offset + 1
        val number = (ply + 1) / 2
        if (text.isNotEmpty()) text.append(' ')
        when {
            ply % 2 == 1 -> text.append(number).append(". ").append(san)
            offset == 0 -> text.append(number).append("... ").append(san)
            else -> text.append(san)
        }
    }
    if (truncated && text.isNotEmpty()) text.append(" …")
    return text.toString()
}
