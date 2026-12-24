package io.github.saravanaa2411.chessteacher.feature.review

import io.github.saravanaa2411.chessteacher.core.data.review.GameReview
import io.github.saravanaa2411.chessteacher.core.data.review.ReviewPly
import io.github.saravanaa2411.chessteacher.core.data.review.ReviewRepository

/** A [ReviewRepository] in memory for tests. */
class InMemoryReviewRepository : ReviewRepository {

    private data class Key(val gameId: Long, val speed: String)

    private data class Meta(
        val gameId: Long,
        val speed: String,
        val moveCount: Int,
        val pliesDone: Int,
        val nodesPerSecond: Long?,
        val updatedAt: Long,
        val completed: Boolean,
    )

    private val metas = mutableMapOf<Key, Meta>()
    private val plies = mutableMapOf<Key, MutableMap<Int, ReviewPly>>()
    private var time = 1_000L

    override suspend fun list(gameId: Long): List<GameReview> =
        metas.values.filter { it.gameId == gameId }.map(::toModel)

    override suspend fun load(gameId: Long, speed: String): GameReview? =
        metas[Key(gameId, speed)]?.let(::toModel)

    override suspend fun saveMeta(
        gameId: Long,
        speed: String,
        moveCount: Int,
        pliesDone: Int,
        nodesPerSecond: Long?,
        completed: Boolean,
    ) {
        metas[Key(gameId, speed)] = Meta(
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
        plies.getOrPut(Key(ply.gameId, ply.speed)) { mutableMapOf() }[ply.ply] = ply
    }

    override suspend fun delete(gameId: Long, speed: String) {
        val key = Key(gameId, speed)
        metas.remove(key)
        plies.remove(key)
    }

    override suspend fun latestNodesPerSecond(): Long? = metas.values
        .filter { (it.nodesPerSecond ?: 0) > 0 }
        .maxByOrNull { it.updatedAt }
        ?.nodesPerSecond

    private fun toModel(meta: Meta): GameReview = GameReview(
        gameId = meta.gameId,
        speed = meta.speed,
        moveCount = meta.moveCount,
        pliesDone = meta.pliesDone,
        nodesPerSecond = meta.nodesPerSecond,
        completed = meta.completed,
        plies = plies[Key(meta.gameId, meta.speed)]?.values?.sortedBy { it.ply } ?: emptyList(),
    )
}
