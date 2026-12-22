package io.github.saravanaa2411.chessteacher.core.data.review

/**
 * Saves and reads game reviews. A review is stored per game, so a finished review is never
 * run again and a cancelled one resumes from its saved plies.
 */
interface ReviewRepository {

    /** The stored review of [gameId], or null when there is none. */
    suspend fun load(gameId: Long): GameReview?

    /** Stores the run row of [gameId], replacing an older one. */
    suspend fun saveMeta(
        gameId: Long,
        speed: String,
        moveCount: Int,
        pliesDone: Int,
        nodesPerSecond: Long?,
        completed: Boolean,
    )

    /** Stores one ply, replacing an older row of the same ply. */
    suspend fun savePly(ply: ReviewPly)

    /** Drops the review and plies of [gameId]. */
    suspend fun delete(gameId: Long)

    /** The newest measured nodes per second of any review, or null. */
    suspend fun latestNodesPerSecond(): Long?
}
