package io.github.saravanaa2411.chessteacher.core.data.review

/**
 * Saves and reads game reviews. A review is stored per game and speed, so a finished review is
 * never run again and a cancelled one resumes from its saved plies.
 */
interface ReviewRepository {

    /** Every stored review of [gameId], one per speed, with its plies. */
    suspend fun list(gameId: Long): List<GameReview>

    /** The stored review of [gameId] at [speed], or null when there is none. */
    suspend fun load(gameId: Long, speed: String): GameReview?

    /** Stores the run row of [gameId] at [speed], replacing an older one. */
    suspend fun saveMeta(
        gameId: Long,
        speed: String,
        moveCount: Int,
        pliesDone: Int,
        nodesPerSecond: Long?,
        completed: Boolean,
    )

    /** Stores one ply, replacing an older row of the same ply and speed. */
    suspend fun savePly(ply: ReviewPly)

    /** Drops the review and plies of [gameId] at [speed]. */
    suspend fun delete(gameId: Long, speed: String)

    /** The newest measured nodes per second of any review, or null. */
    suspend fun latestNodesPerSecond(): Long?
}
