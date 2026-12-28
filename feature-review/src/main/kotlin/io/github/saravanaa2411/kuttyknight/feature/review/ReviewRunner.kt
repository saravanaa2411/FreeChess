package io.github.saravanaa2411.kuttyknight.feature.review

import io.github.saravanaa2411.kuttyknight.core.data.review.GameReview
import io.github.saravanaa2411.kuttyknight.core.data.review.ReviewPly
import io.github.saravanaa2411.kuttyknight.core.data.review.ReviewRepository
import io.github.saravanaa2411.kuttyknight.core.engine.AnalysisRequest
import io.github.saravanaa2411.kuttyknight.core.engine.AnalysisScore
import io.github.saravanaa2411.kuttyknight.core.engine.AnalysisUpdate
import io.github.saravanaa2411.kuttyknight.core.engine.EngineManager
import io.github.saravanaa2411.kuttyknight.core.engine.PositionFlag
import io.github.saravanaa2411.kuttyknight.core.engine.SearchLimits
import kotlinx.coroutines.CancellationException

/** The review run failed with [message]. */
internal class ReviewRunException(message: String) : Exception(message)

/**
 * Runs the game review: one MultiPV 1 search per position, so N+1 searches for N plies.
 *
 * Each search result is the best result for its position (best move and score before the
 * next move) and, for the position before it, the score after the played move. All scores
 * are from White's point of view; the engine's side-to-move score is flipped once, inside
 * [EngineManager.analyzePosition].
 *
 * Results are saved after every search, one review per game and speed. A cancelled run keeps
 * its partial rows, and the next run at the same speed continues from them without searching
 * finished positions again.
 */
internal class ReviewRunner(
    private val manager: EngineManager,
    private val repository: ReviewRepository,
    /** Writes the review log lines: nodes per second and time of each search and of the run. */
    private val log: (String) -> Unit = {},
    /** Monotonic clock in nanoseconds; tests pass a fake clock. */
    private val clockNanos: () -> Long = System::nanoTime,
) {

    /**
     * Runs or continues the review of [gameId] at [speed]. [onProgress] gets the number of
     * plies done, the total plies and the measured nodes per second.
     * Throws [ReviewRunException] when the engine fails. A cancel throws [CancellationException].
     */
    suspend fun run(
        gameId: Long,
        pgn: String,
        speed: ReviewSpeed,
        onProgress: (done: Int, total: Int, nodesPerSecond: Long) -> Unit,
    ) = run(gameId, pgn, speed, null, onProgress)

    /**
     * Same as [run], and records each search in [timing] when it is given (debug reports).
     * [timing] comes before [onProgress] so a trailing lambda still binds to [onProgress].
     */
    suspend fun run(
        gameId: Long,
        pgn: String,
        speed: ReviewSpeed,
        timing: ReviewTimingTracker?,
        onProgress: (done: Int, total: Int, nodesPerSecond: Long) -> Unit,
    ) {
        val runStart = clockNanos()
        val positions = reviewPositions(pgn) ?: throw ReviewRunException(UNREADABLE)
        val total = positions.moveCount
        val existing = repository.load(gameId, speed.stored)
        val resumable = existing != null && matches(existing, total)
        if (existing != null && !resumable) repository.delete(gameId, speed.stored)
        val saved = if (resumable) existing else null
        val stored = sortedMapOf<Int, ReviewPly>()
        saved?.plies?.forEach { stored[it.ply] = it }
        var done = saved?.pliesDone?.coerceIn(0, total) ?: 0
        var measuredNps = saved?.nodesPerSecond ?: 0L

        if (total == 0) {
            repository.saveMeta(gameId, speed.stored, 0, 0, null, completed = true)
            timing?.addResumed(total + 1)
            logRun(gameId, speed, 0, runStart, measuredNps)
            onProgress(0, 0, measuredNps)
            return
        }
        if (done >= total) {
            repository.saveMeta(
                gameId,
                saved?.speed ?: speed.stored,
                total,
                total,
                measuredNps.takeIf { it > 0 },
                completed = true,
            )
            timing?.addResumed(total + 1)
            logRun(gameId, speed, 0, runStart, measuredNps)
            onProgress(done, total, measuredNps)
            return
        }

        // A pending row (done + 1) holds the best move for the next ply, so start one position later.
        var position = when {
            done >= total -> total + 1
            saved != null && stored.containsKey(done + 1) -> done + 1
            else -> 0
        }
        // Positions before this one come from saved data and are not searched again.
        timing?.addResumed(position)

        var searches = 0
        while (position <= total) {
            val result = search(position, positions.fens[position], speed.limits)
            searches++
            timing?.onSearch(position, result)
            log(
                "review search game=$gameId speed=${speed.stored} position=$position " +
                    "depth=${speed.depth} movetime=${speed.moveTimeMs} " +
                    "nps=${result.nodesPerSecond} timeMs=${result.elapsedMillis} totalTimeMs=${elapsedMillis(runStart)}",
            )
            if (result.nodesPerSecond > measuredNps) measuredNps = result.nodesPerSecond

            // Search of position p finishes ply p (its score after) and starts ply p + 1 (its before data).
            if (position >= 1) {
                val ply = position
                val before = stored[ply]
                val playedMove = before?.playedMove ?: positions.ucis[ply - 1]
                val bestMove = before?.bestMove
                val beforeScore = before?.scoreBefore
                // A mated or stalemated position has no search score of its own: a mate is a
                // win for the side that just moved, and stalemate is a draw.
                val afterScore = (result.score ?: terminalScore(ply, result.flag))?.toReviewScore()
                val finished = ReviewPly(
                    gameId = gameId,
                    speed = speed.stored,
                    ply = ply,
                    fen = before?.fen ?: positions.fens[ply - 1],
                    playedMove = playedMove,
                    bestMove = bestMove,
                    scoreBefore = beforeScore,
                    scoreAfter = afterScore,
                    label = classifyMove(ply, playedMove, bestMove, beforeScore, afterScore)?.label?.stored,
                )
                stored[ply] = finished
                repository.savePly(finished)
                done = ply
            }
            if (position < total) {
                val next = position + 1
                val pending = ReviewPly(
                    gameId = gameId,
                    speed = speed.stored,
                    ply = next,
                    fen = positions.fens[position],
                    playedMove = positions.ucis[position],
                    bestMove = result.bestMove,
                    scoreBefore = result.score?.toReviewScore(),
                    scoreAfter = null,
                    label = null,
                )
                stored[next] = pending
                repository.savePly(pending)
            }
            repository.saveMeta(
                gameId = gameId,
                speed = speed.stored,
                moveCount = total,
                pliesDone = done,
                nodesPerSecond = measuredNps.takeIf { it > 0 },
                completed = done >= total,
            )
            onProgress(done, total, measuredNps)
            position++
        }
        logRun(gameId, speed, searches, runStart, measuredNps)
    }

    /** Logs the end of a run: number of searches, elapsed time and the nodes per second. */
    private fun logRun(gameId: Long, speed: ReviewSpeed, searches: Int, start: Long, nps: Long) {
        log(
            "review run game=$gameId speed=${speed.stored} searches=$searches " +
                "timeMs=${elapsedMillis(start)} nps=$nps",
        )
    }

    private fun elapsedMillis(startNanos: Long): Long = (clockNanos() - startNanos) / 1_000_000

    /** True when [review] can be resumed as it is. */
    private fun matches(review: GameReview, total: Int): Boolean {
        if (review.moveCount != total) return false
        if (review.pliesDone !in 0..total) return false
        val byPly = review.plies.associateBy { it.ply }
        if (byPly.keys.any { it !in 1..total }) return false
        for (ply in 1..review.pliesDone) {
            if (!byPly.containsKey(ply)) return false
        }
        if (review.pliesDone < total && review.pliesDone > 0 && !byPly.containsKey(review.pliesDone + 1)) {
            return false
        }
        return true
    }

    /** One MultiPV 1 search at full strength; the engine manager restores the old settings. */
    private suspend fun search(position: Int, fen: String, limits: SearchLimits): MeasuredSearch =
        reviewSearch(manager, fen, limits, clockNanos)

    /**
     * The score after a finished position, from White's point of view: mate for the side that
     * just moved when the side to move is mated, a draw for stalemate, else null.
     */
    private fun terminalScore(ply: Int, flag: PositionFlag): AnalysisScore? = when (flag) {
        PositionFlag.MATED -> AnalysisScore.Mate(if (ply % 2 == 1) 1 else -1)
        PositionFlag.STALEMATE -> AnalysisScore.Centipawns(0)
        else -> null
    }

    companion object {
        internal const val UNREADABLE = "This game cannot be read."
        const val NO_RESULT = "The engine sent no result."
    }
}

/** One MultiPV 1 review search at full strength; the engine manager restores the old settings. */
internal suspend fun reviewSearch(
    manager: EngineManager,
    fen: String,
    limits: SearchLimits,
    clockNanos: () -> Long,
): MeasuredSearch {
    val request = AnalysisRequest(fen = fen, limits = limits, lines = 1)
    val start = clockNanos()
    var done: AnalysisUpdate.Done? = null
    var nps = 0L
    var nodes = 0L
    var depth = 0
    manager.analyzePosition(request).collect { update ->
        when (update) {
            is AnalysisUpdate.Progress -> {
                if (update.nodesPerSecond > nps) nps = update.nodesPerSecond
                if (update.nodes > nodes) nodes = update.nodes
                if (update.depth > depth) depth = update.depth
            }

            is AnalysisUpdate.Done -> done = update
            is AnalysisUpdate.Failed -> throw ReviewRunException(update.message)
        }
    }
    val finished = done ?: throw ReviewRunException(ReviewRunner.NO_RESULT)
    val line = finished.lines.firstOrNull { it.rank == 1 } ?: finished.lines.firstOrNull()
    val lineDepth = finished.lines.maxOfOrNull { it.depth } ?: 0
    return MeasuredSearch(
        bestMove = finished.bestMove ?: line?.firstMove,
        score = line?.score,
        nodesPerSecond = nps,
        nodes = nodes,
        depth = maxOf(depth, lineDepth),
        elapsedMillis = (clockNanos() - start) / 1_000_000,
        flag = finished.flag,
    )
}
