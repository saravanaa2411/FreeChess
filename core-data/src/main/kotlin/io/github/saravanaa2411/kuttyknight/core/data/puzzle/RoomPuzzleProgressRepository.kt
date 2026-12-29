package io.github.saravanaa2411.kuttyknight.core.data.puzzle

/** The [PuzzleProgressRepository] on top of Room. [clock] gives the attempt time, for tests. */
class RoomPuzzleProgressRepository(
    private val dao: PuzzleProgressDao,
    private val clock: () -> Long = System::currentTimeMillis,
) : PuzzleProgressRepository {

    override suspend fun player(): PuzzlePlayer = dao.player()?.toModel()
        ?: PuzzlePlayer(PuzzleRating.START_RATING, 0)

    override suspend fun progress(puzzleId: String): PuzzleProgress? = dao.progress(puzzleId)?.toModel()

    override suspend fun allProgress(): List<PuzzleProgress> = dao.allProgress().map { it.toModel() }

    override suspend fun recordAttempt(
        puzzleId: String,
        puzzleRating: Int,
        solved: Boolean,
        hinted: Boolean,
        retried: Boolean,
    ): PuzzleAttemptOutcome {
        val player = player()
        val old = dao.progress(puzzleId)
        val counted = !hinted && !retried
        val before = player.rating
        val after = if (counted) {
            PuzzleRating.newRating(before, puzzleRating, solved, player.ratedAttempts)
        } else {
            before
        }
        val newPlayer = PuzzlePlayer(
            rating = after,
            ratedAttempts = player.ratedAttempts + if (counted) 1 else 0,
        )
        val newProgress = PuzzleProgress(
            puzzleId = puzzleId,
            attempts = (old?.attempts ?: 0) + 1,
            solved = (old?.solved ?: 0) + if (solved) 1 else 0,
            failed = (old?.failed ?: 0) + if (solved) 0 else 1,
            streak = if (solved) (old?.streak ?: 0) + 1 else 0,
            lastAttemptAt = clock(),
        )
        dao.saveAttempt(newProgress.toEntity(), newPlayer.toEntity())
        return PuzzleAttemptOutcome(
            progress = newProgress,
            player = newPlayer,
            ratingBefore = before,
            ratingAfter = after,
            ratingCounted = counted,
        )
    }

    private fun PuzzlePlayerEntity.toModel(): PuzzlePlayer = PuzzlePlayer(rating, ratedAttempts)

    private fun PuzzleProgressEntity.toModel(): PuzzleProgress = PuzzleProgress(
        puzzleId = puzzleId,
        attempts = attempts,
        solved = solved,
        failed = failed,
        streak = streak,
        lastAttemptAt = lastAttemptAt,
    )

    private fun PuzzlePlayer.toEntity(): PuzzlePlayerEntity =
        PuzzlePlayerEntity(rating = rating, ratedAttempts = ratedAttempts)

    private fun PuzzleProgress.toEntity(): PuzzleProgressEntity = PuzzleProgressEntity(
        puzzleId = puzzleId,
        attempts = attempts,
        solved = solved,
        failed = failed,
        streak = streak,
        lastAttemptAt = lastAttemptAt,
    )
}
