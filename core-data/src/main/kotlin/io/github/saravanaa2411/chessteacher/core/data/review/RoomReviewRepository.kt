package io.github.saravanaa2411.chessteacher.core.data.review

/** The [ReviewRepository] on top of Room. [clock] gives the save time, for tests. */
class RoomReviewRepository(
    private val dao: GameReviewDao,
    private val clock: () -> Long = System::currentTimeMillis,
) : ReviewRepository {

    override suspend fun load(gameId: Long): GameReview? {
        val meta = dao.review(gameId) ?: return null
        return GameReview(
            gameId = meta.gameId,
            speed = meta.speed,
            moveCount = meta.moveCount,
            pliesDone = meta.pliesDone,
            nodesPerSecond = meta.nodesPerSecond,
            completed = meta.completed,
            plies = dao.plies(gameId).map(::toModel),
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

    override suspend fun delete(gameId: Long) {
        dao.deleteAll(gameId)
    }

    override suspend fun latestNodesPerSecond(): Long? = dao.latestNodesPerSecond()

    private fun toModel(entity: ReviewPlyEntity): ReviewPly = ReviewPly(
        gameId = entity.gameId,
        ply = entity.ply,
        fen = entity.fen,
        playedMove = entity.playedMove,
        bestMove = entity.bestMove,
        scoreBefore = ReviewScore.parse(entity.scoreBefore),
        scoreAfter = ReviewScore.parse(entity.scoreAfter),
        label = entity.label,
    )
}
