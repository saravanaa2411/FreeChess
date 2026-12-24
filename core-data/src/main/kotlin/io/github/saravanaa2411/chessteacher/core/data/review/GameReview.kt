package io.github.saravanaa2411.chessteacher.core.data.review

/** The saved review of one game at one speed: how far it got and the plies done so far. */
data class GameReview(
    val gameId: Long,
    /** The speed used: "quick", "normal" or "deep". */
    val speed: String,
    /** The number of plies in the game this review is for. */
    val moveCount: Int,
    /** How many plies have their score after the move. */
    val pliesDone: Int,
    /** The measured nodes per second of this review, or null. */
    val nodesPerSecond: Long?,
    val completed: Boolean,
    val plies: List<ReviewPly>,
)
