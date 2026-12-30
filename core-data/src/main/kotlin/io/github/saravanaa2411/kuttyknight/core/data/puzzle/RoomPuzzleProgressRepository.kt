package io.github.saravanaa2411.kuttyknight.core.data.puzzle

import java.util.TimeZone

/** The [PuzzleProgressRepository] on top of Room. [clock] gives the time, for tests. */
class RoomPuzzleProgressRepository(
    private val dao: PuzzleProgressDao,
    private val clock: () -> Long = System::currentTimeMillis,
    private val timeZone: TimeZone = TimeZone.getDefault(),
) : PuzzleProgressRepository {

    override suspend fun player(): PuzzlePlayer = dao.player()?.toModel()
        ?: PuzzlePlayer(
            rating = PuzzleRating.START_RATING,
            ratedAttempts = 0,
            streak = 0,
            bestStreak = 0,
        )

    override suspend fun today(): Long = DailyPuzzle.dayNumber(clock(), timeZone)

    override suspend fun progress(puzzleId: String): PuzzleProgress? = dao.progress(puzzleId)?.toModel()

    override suspend fun allProgress(): List<PuzzleProgress> = dao.allProgress().map { it.toModel() }

    override suspend fun session(mode: PuzzleMode): PuzzleSession? =
        dao.session(mode.storageKey)?.toModel()

    override suspend fun startSession(
        puzzleId: String,
        mode: PuzzleMode,
        theme: String?,
    ): PuzzleSession {
        val existing = dao.session(mode.storageKey)
        val keep = existing != null &&
            existing.puzzleId == puzzleId &&
            (!existing.finished || mode == PuzzleMode.DAILY)
        if (keep) return existing!!.toModel()
        val fresh = PuzzleSession(
            mode = mode,
            puzzleId = puzzleId,
            theme = theme,
            failed = false,
            hinted = false,
            finished = false,
            solved = false,
        )
        dao.upsertSession(fresh.toEntity())
        return fresh
    }

    override suspend fun markHinted(puzzleId: String, mode: PuzzleMode): PuzzleSession? {
        val session = dao.session(mode.storageKey) ?: return null
        if (session.puzzleId != puzzleId || session.finished) return null
        val updated = session.copy(hinted = true)
        val player = player()
        // The daily puzzle never touches the global solve streak.
        val resetPlayer = if (mode != PuzzleMode.DAILY && player.streak != 0) {
            player.copy(streak = 0)
        } else {
            null
        }
        dao.saveSession(updated, resetPlayer?.toEntity())
        return updated.toModel()
    }

    override suspend fun recordFail(
        puzzleId: String,
        puzzleRating: Int,
        mode: PuzzleMode,
    ): PuzzleAttemptOutcome? {
        val session = dao.session(mode.storageKey) ?: return null
        if (session.puzzleId != puzzleId || session.finished || session.failed || session.hinted) {
            return null
        }
        val old = dao.progress(puzzleId)
        val newProgress = PuzzleProgress(
            puzzleId = puzzleId,
            attempts = (old?.attempts ?: 0) + 1,
            solved = old?.solved ?: 0,
            failed = (old?.failed ?: 0) + 1,
            streak = if (mode == PuzzleMode.DAILY) old?.streak ?: 0 else 0,
            lastAttemptAt = clock(),
        )
        val player = player()
        if (mode == PuzzleMode.DAILY) {
            dao.saveAttempt(newProgress.toEntity(), player.toEntity(), session.copy(failed = true))
            return PuzzleAttemptOutcome(
                progress = newProgress,
                player = player,
                ratingBefore = player.rating,
                ratingAfter = player.rating,
                ratingCounted = false,
            )
        }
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
        dao.saveAttempt(newProgress.toEntity(), newPlayer.toEntity(), session.copy(failed = true))
        return PuzzleAttemptOutcome(
            progress = newProgress,
            player = newPlayer,
            ratingBefore = before,
            ratingAfter = after,
            ratingCounted = true,
        )
    }

    override suspend fun recordSolve(
        puzzleId: String,
        puzzleRating: Int,
        mode: PuzzleMode,
    ): PuzzleAttemptOutcome? {
        val session = dao.session(mode.storageKey) ?: return null
        if (session.puzzleId != puzzleId || session.finished) return null
        val clean = !session.failed && !session.hinted
        val player = player()
        val before = player.rating
        val old = dao.progress(puzzleId)
        val done = session.copy(finished = true, solved = true)
        if (mode == PuzzleMode.DAILY) {
            val day = today()
            val newDailyStreak = when {
                player.dailyLastDay == day -> player.dailyStreak
                player.dailyLastDay == day - 1 -> player.dailyStreak + 1
                else -> 1
            }
            val newPlayer = player.copy(
                dailyStreak = newDailyStreak,
                dailyBestStreak = maxOf(player.dailyBestStreak, newDailyStreak),
                dailyLastDay = day,
            )
            val newProgress = PuzzleProgress(
                puzzleId = puzzleId,
                attempts = (old?.attempts ?: 0) + 1,
                solved = (old?.solved ?: 0) + 1,
                failed = old?.failed ?: 0,
                streak = old?.streak ?: 0,
                lastAttemptAt = clock(),
            )
            dao.saveAttempt(newProgress.toEntity(), newPlayer.toEntity(), done)
            return PuzzleAttemptOutcome(
                progress = newProgress,
                player = newPlayer,
                ratingBefore = before,
                ratingAfter = before,
                ratingCounted = false,
            )
        }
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
        val newPlayer = player.copy(
            rating = after,
            ratedAttempts = player.ratedAttempts + if (clean) 1 else 0,
            streak = newStreak,
            bestStreak = maxOf(player.bestStreak, newStreak),
        )
        val newProgress = PuzzleProgress(
            puzzleId = puzzleId,
            attempts = (old?.attempts ?: 0) + 1,
            solved = (old?.solved ?: 0) + 1,
            failed = old?.failed ?: 0,
            streak = if (clean) (old?.streak ?: 0) + 1 else 0,
            lastAttemptAt = clock(),
        )
        dao.saveAttempt(newProgress.toEntity(), newPlayer.toEntity(), done)
        return PuzzleAttemptOutcome(
            progress = newProgress,
            player = newPlayer,
            ratingBefore = before,
            ratingAfter = after,
            ratingCounted = clean,
        )
    }

    override suspend fun finishSession(puzzleId: String, mode: PuzzleMode) {
        val session = dao.session(mode.storageKey) ?: return
        if (session.puzzleId != puzzleId || session.finished) return
        dao.upsertSession(session.copy(finished = true))
    }

    private fun PuzzlePlayerEntity.toModel(): PuzzlePlayer =
        PuzzlePlayer(
            rating = rating,
            ratedAttempts = ratedAttempts,
            streak = streak,
            bestStreak = bestStreak,
            dailyStreak = dailyStreak,
            dailyBestStreak = dailyBestStreak,
            dailyLastDay = dailyLastDay,
        )

    private fun PuzzleProgressEntity.toModel(): PuzzleProgress = PuzzleProgress(
        puzzleId = puzzleId,
        attempts = attempts,
        solved = solved,
        failed = failed,
        streak = streak,
        lastAttemptAt = lastAttemptAt,
    )

    private fun PuzzleSessionEntity.toModel(): PuzzleSession = PuzzleSession(
        mode = PuzzleMode.fromKey(mode),
        puzzleId = puzzleId,
        theme = theme,
        failed = failed,
        hinted = hinted,
        finished = finished,
        solved = solved,
    )

    private fun PuzzlePlayer.toEntity(): PuzzlePlayerEntity = PuzzlePlayerEntity(
        rating = rating,
        ratedAttempts = ratedAttempts,
        streak = streak,
        bestStreak = bestStreak,
        dailyStreak = dailyStreak,
        dailyBestStreak = dailyBestStreak,
        dailyLastDay = dailyLastDay,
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
        mode = mode.storageKey,
        puzzleId = puzzleId,
        theme = theme,
        failed = failed,
        hinted = hinted,
        finished = finished,
        solved = solved,
    )
}
