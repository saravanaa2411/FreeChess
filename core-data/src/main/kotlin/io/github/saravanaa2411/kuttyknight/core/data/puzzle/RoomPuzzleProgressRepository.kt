package io.github.saravanaa2411.kuttyknight.core.data.puzzle

/** The [PuzzleProgressRepository] on top of Room. [clock] gives the attempt time, for tests. */
class RoomPuzzleProgressRepository(
    private val dao: PuzzleProgressDao,
    private val clock: () -> Long = System::currentTimeMillis,
) : PuzzleProgressRepository {

    override suspend fun player(): PuzzlePlayer = dao.player()?.toModel()
        ?: PuzzlePlayer(
            rating = PuzzleRating.START_RATING,
            ratedAttempts = 0,
            streak = 0,
            bestStreak = 0,
        )

    override suspend fun progress(puzzleId: String): PuzzleProgress? = dao.progress(puzzleId)?.toModel()

    override suspend fun allProgress(): List<PuzzleProgress> = dao.allProgress().map { it.toModel() }

    override suspend fun session(): PuzzleSession? = dao.session()?.toModel()

    override suspend fun startSession(puzzleId: String): PuzzleSession {
        val existing = dao.session()
        if (existing != null && existing.puzzleId == puzzleId && !existing.finished) {
            return existing.toModel()
        }
        val fresh = PuzzleSession(
            puzzleId = puzzleId,
            failed = false,
            hinted = false,
            finished = false,
        )
        dao.upsertSession(fresh.toEntity())
        return fresh
    }

    override suspend fun markHinted(puzzleId: String): PuzzleSession? {
        val session = dao.session() ?: return null
        if (session.puzzleId != puzzleId || session.finished) return null
        val updated = session.copy(hinted = true)
        val player = player()
        val resetPlayer = if (player.streak != 0) player.copy(streak = 0) else null
        dao.saveSession(updated, resetPlayer?.toEntity())
        return updated.toModel()
    }

    override suspend fun recordFail(puzzleId: String, puzzleRating: Int): PuzzleAttemptOutcome? {
        val session = dao.session() ?: return null
        if (session.puzzleId != puzzleId || session.finished || session.failed || session.hinted) {
            return null
        }
        val player = player()
        val before = player.rating
        val after = PuzzleRating.newRating(
            currentRating = before,
            puzzleRating = puzzleRating,
            solved = false,
            ratedAttemptsBefore = player.ratedAttempts,
        )
        val newPlayer = player.copy(
            rating = after,
            ratedAttempts = player.ratedAttempts + 1,
            streak = 0,
        )
        val old = dao.progress(puzzleId)
        val newProgress = PuzzleProgress(
            puzzleId = puzzleId,
            attempts = (old?.attempts ?: 0) + 1,
            solved = old?.solved ?: 0,
            failed = (old?.failed ?: 0) + 1,
            streak = 0,
            lastAttemptAt = clock(),
        )
        dao.saveAttempt(newProgress.toEntity(), newPlayer.toEntity(), session.copy(failed = true))
        return PuzzleAttemptOutcome(
            progress = newProgress,
            player = newPlayer,
            ratingBefore = before,
            ratingAfter = after,
            ratingCounted = true,
        )
    }

    override suspend fun recordSolve(puzzleId: String, puzzleRating: Int): PuzzleAttemptOutcome? {
        val session = dao.session() ?: return null
        if (session.puzzleId != puzzleId || session.finished) return null
        val clean = !session.failed && !session.hinted
        val player = player()
        val before = player.rating
        val after = if (clean) {
            PuzzleRating.newRating(
                currentRating = before,
                puzzleRating = puzzleRating,
                solved = true,
                ratedAttemptsBefore = player.ratedAttempts,
            )
        } else {
            before
        }
        val newStreak = if (clean) player.streak + 1 else 0
        val newPlayer = PuzzlePlayer(
            rating = after,
            ratedAttempts = player.ratedAttempts + if (clean) 1 else 0,
            streak = newStreak,
            bestStreak = maxOf(player.bestStreak, newStreak),
        )
        val old = dao.progress(puzzleId)
        val newProgress = PuzzleProgress(
            puzzleId = puzzleId,
            attempts = (old?.attempts ?: 0) + 1,
            solved = (old?.solved ?: 0) + 1,
            failed = old?.failed ?: 0,
            streak = if (clean) (old?.streak ?: 0) + 1 else 0,
            lastAttemptAt = clock(),
        )
        dao.saveAttempt(newProgress.toEntity(), newPlayer.toEntity(), session.copy(finished = true))
        return PuzzleAttemptOutcome(
            progress = newProgress,
            player = newPlayer,
            ratingBefore = before,
            ratingAfter = after,
            ratingCounted = clean,
        )
    }

    override suspend fun finishSession(puzzleId: String) {
        val session = dao.session() ?: return
        if (session.puzzleId != puzzleId || session.finished) return
        dao.upsertSession(session.copy(finished = true))
    }

    private fun PuzzlePlayerEntity.toModel(): PuzzlePlayer =
        PuzzlePlayer(rating, ratedAttempts, streak, bestStreak)

    private fun PuzzleProgressEntity.toModel(): PuzzleProgress = PuzzleProgress(
        puzzleId = puzzleId,
        attempts = attempts,
        solved = solved,
        failed = failed,
        streak = streak,
        lastAttemptAt = lastAttemptAt,
    )

    private fun PuzzleSessionEntity.toModel(): PuzzleSession =
        PuzzleSession(puzzleId = puzzleId, failed = failed, hinted = hinted, finished = finished)

    private fun PuzzlePlayer.toEntity(): PuzzlePlayerEntity = PuzzlePlayerEntity(
        rating = rating,
        ratedAttempts = ratedAttempts,
        streak = streak,
        bestStreak = bestStreak,
    )

    private fun PuzzleProgress.toEntity(): PuzzleProgressEntity = PuzzleProgressEntity(
        puzzleId = puzzleId,
        attempts = attempts,
        solved = solved,
        failed = failed,
        streak = streak,
        lastAttemptAt = lastAttemptAt,
    )

    private fun PuzzleSession.toEntity(): PuzzleSessionEntity = PuzzleSessionEntity(
        puzzleId = puzzleId,
        failed = failed,
        hinted = hinted,
        finished = finished,
    )
}
