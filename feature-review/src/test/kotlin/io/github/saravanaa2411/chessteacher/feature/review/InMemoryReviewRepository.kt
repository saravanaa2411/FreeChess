package io.github.saravanaa2411.chessteacher.feature.review

import io.github.saravanaa2411.chessteacher.core.data.review.GameReview
import io.github.saravanaa2411.chessteacher.core.data.review.ReviewPly
import io.github.saravanaa2411.chessteacher.core.data.review.ReviewRepository

/** A [ReviewRepository] in memory for tests. */
class InMemoryReviewRepository : ReviewRepository {

    private data class Meta(
        val gameId: Long,
        val speed: String,
        val moveCount: Int,
        val pliesDone: Int,
        val nodesPerSecond: Long?,
        val updatedAt: Long,
        val completed: Boolean,
    )

    private val metas = mutableMapOf<Long, Meta>()
    private val plies = mutableMapOf<Long, MutableMap<Int, ReviewPly>>()
    private var time = 1_000L

    override suspend fun load(gameId: Long): GameReview? {
        val meta = metas[gameId] ?: return null
        return GameReview(
            gameId = meta.gameId,
            speed = meta.speed,
            moveCount = meta.moveCount,
            pliesDone = meta.pliesDone,
            nodesPerSecond = meta.nodesPerSecond,
            completed = meta.completed,
            plies = plies[gameId]?.values?.sortedBy { it.ply } ?: emptyList(),
        )
    }

    override suspend fun saveMeta(
        gameId: Long,
        speed: String,
        moveCount: Int,
        pliesDone: Int,
        nodesPerSecond: Long?,
        completed: Boolean,
    ) {
        metas[gameId] = Meta(
            gameId = gameId,
            speed = speed,
            moveCount = moveCount,
            pliesDone = pliesDone,
            nodesPerSecond = nodesPerSecond,
            updatedAt = ++time,
            completed = completed,
        )
    }

    override suspend fun savePly(ply: ReviewPly) {
        plies.getOrPut(ply.gameId) { mutableMapOf() }[ply.ply] = ply
    }

    override suspend fun delete(gameId: Long) {
        metas.remove(gameId)
        plies.remove(gameId)
    }

    override suspend fun latestNodesPerSecond(): Long? = metas.values
        .filter { (it.nodesPerSecond ?: 0) > 0 }
        .maxByOrNull { it.updatedAt }
        ?.nodesPerSecond
}
