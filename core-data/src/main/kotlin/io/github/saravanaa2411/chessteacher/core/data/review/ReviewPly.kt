package io.github.saravanaa2411.chessteacher.core.data.review

/**
 * One reviewed half move (ply), for M4 puzzles and M7 commentary.
 *
 * [speed] is the review speed it belongs to: "quick", "normal" or "deep".
 * [fen] is the position before the move. [playedMove] and [bestMove] are UCI text, for
 * example "e2e4". [bestMove] is null when the position has no move. [scoreBefore] and
 * [scoreAfter] are from White's point of view; either is null when the engine had no score
 * (for example a forced move or a finished position). [label] is the move label key, for
 * example "best" or "blunder", or null when the move has no label.
 */
data class ReviewPly(
    val gameId: Long,
    val speed: String,
    val ply: Int,
    val fen: String,
    val playedMove: String,
    val bestMove: String?,
    val scoreBefore: ReviewScore?,
    val scoreAfter: ReviewScore?,
    val label: String?,
)
