package io.github.saravanaa2411.chessteacher.core.data.review

/** The [ReviewRepository] on top of Room. [clock] gives the save time, for tests. */
class RoomReviewRepository(
    private val dao: GameReviewDao,
    private val clock: () -> Long = System::currentTimeMillis,
) : ReviewRepository {

    override suspend fun list(gameId: Long): List<GameReview> {
        val metas = dao.reviews(gameId)
        if (metas.isEmpty()) return emptyList()
        val pliesBySpeed = dao.allPlies(gameId).groupBy { it.speed }
        return metas.map { meta -> toModel(meta, pliesBySpeed[meta.speed].orEmpty()) }
    }

    override suspend fun load(gameId: Long, speed: String): GameReview? {
        val meta = dao.review(gameId, speed) ?: return null
        return toModel(meta, dao.plies(gameId, speed))
    }

    override suspend fun saveMeta(
        gameId: Long,
        speed: String,
        moveCount: Int,
        pliesDone: Int,
        nodesPerSecond: Long?,
        completed: Boolean,
    ) {
        dao.upsertReview(
            GameReviewEntity(
                gameId = gameId,
                speed = speed,
                moveCount = moveCount,
                pliesDone = pliesDone,
                nodesPerSecond = nodesPerSecond,
                updatedAt = clock(),
                completed = completed,
            ),
        )
    }

    override suspend fun savePly(ply: ReviewPly) {
        dao.upsertPly(
            ReviewPlyEntity(
                gameId = ply.gameId,
                speed = ply.speed,
                ply = ply.ply,
                fen = ply.fen,
                playedMove = ply.playedMove,
                bestMove = ply.bestMove,
                scoreBefore = ply.scoreBefore?.toStored(),
                scoreAfter = ply.scoreAfter?.toStored(),
                label = ply.label,
            ),
        )
    }

    override suspend fun delete(gameId: Long, speed: String) {
        dao.deleteAll(gameId, speed)
    }

    override suspend fun latestNodesPerSecond(): Long? = dao.latestNodesPerSecond()

    private fun toModel(meta: GameReviewEntity, plies: List<ReviewPlyEntity>): GameReview = GameReview(
        gameId = meta.gameId,
        speed = meta.speed,
        moveCount = meta.moveCount,
        pliesDone = meta.pliesDone,
        nodesPerSecond = meta.nodesPerSecond,
        completed = meta.completed,
        plies = plies.map(::toPly),
    )

    private fun toPly(entity: ReviewPlyEntity): ReviewPly = ReviewPly(
        gameId = entity.gameId,
        speed = entity.speed,
        ply = entity.ply,
        fen = entity.fen,
        playedMove = entity.playedMove,
        bestMove = entity.bestMove,
        scoreBefore = ReviewScore.parse(entity.scoreBefore),
        scoreAfter = ReviewScore.parse(entity.scoreAfter),
        label = entity.label,
    )
}
