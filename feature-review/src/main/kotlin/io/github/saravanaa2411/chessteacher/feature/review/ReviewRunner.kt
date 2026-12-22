package io.github.saravanaa2411.chessteacher.feature.review

import io.github.saravanaa2411.chessteacher.core.data.review.GameReview
import io.github.saravanaa2411.chessteacher.core.data.review.ReviewPly
import io.github.saravanaa2411.chessteacher.core.data.review.ReviewRepository
import io.github.saravanaa2411.chessteacher.core.engine.AnalysisRequest
import io.github.saravanaa2411.chessteacher.core.engine.AnalysisScore
import io.github.saravanaa2411.chessteacher.core.engine.AnalysisUpdate
import io.github.saravanaa2411.chessteacher.core.engine.EngineManager
import io.github.saravanaa2411.chessteacher.core.engine.SearchLimits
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
 * Results are saved after every search. A cancelled run keeps its partial rows, and the
 * next run continues from them without searching finished positions again.
 */
internal class ReviewRunner(
    private val manager: EngineManager,
    private val repository: ReviewRepository,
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
    ) {
        val positions = reviewPositions(pgn) ?: throw ReviewRunException(UNREADABLE)
        val total = positions.moveCount
        val existing = repository.load(gameId)
        val resumable = existing != null && matches(existing, total)
        if (existing != null && !resumable) repository.delete(gameId)
        val saved = if (resumable) existing else null
        val stored = sortedMapOf<Int, ReviewPly>()
        saved?.plies?.forEach { stored[it.ply] = it }
        var done = saved?.pliesDone?.coerceIn(0, total) ?: 0
        var measuredNps = saved?.nodesPerSecond ?: 0L

        if (total == 0) {
            repository.saveMeta(gameId, speed.stored, 0, 0, null, completed = true)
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
            onProgress(done, total, measuredNps)
            return
        }

        // A pending row (done + 1) holds the best move for the next ply, so start one position later.
        var position = when {
            done >= total -> total + 1
            saved != null && stored.containsKey(done + 1) -> done + 1
            else -> 0
        }

        while (position <= total) {
            val result = search(positions.fens[position], SearchLimits(depth = speed.depth))
            if (result.nodesPerSecond > measuredNps) measuredNps = result.nodesPerSecond

            // Search of position p finishes ply p (its score after) and starts ply p + 1 (its before data).
            if (position >= 1) {
                val ply = position
                val before = stored[ply]
                val finished = ReviewPly(
                    gameId = gameId,
                    ply = ply,
                    fen = before?.fen ?: positions.fens[ply - 1],
                    playedMove = before?.playedMove ?: positions.ucis[ply - 1],
                    bestMove = before?.bestMove,
                    scoreBefore = before?.scoreBefore,
                    scoreAfter = result.score?.toReviewScore(),
                    label = before?.label,
                )
                stored[ply] = finished
                repository.savePly(finished)
                done = ply
            }
            if (position < total) {
                val next = position + 1
                val pending = ReviewPly(
                    gameId = gameId,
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
    }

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
    private suspend fun search(fen: String, limits: SearchLimits): SearchResult {
        val request = AnalysisRequest(fen = fen, limits = limits, lines = 1)
        var done: AnalysisUpdate.Done? = null
        var nps = 0L
        manager.analyzePosition(request).collect { update ->
            when (update) {
                is AnalysisUpdate.Progress -> if (update.nodesPerSecond > nps) nps = update.nodesPerSecond
                is AnalysisUpdate.Done -> done = update
                is AnalysisUpdate.Failed -> throw ReviewRunException(update.message)
            }
        }
        val finished = done ?: throw ReviewRunException(NO_RESULT)
        val line = finished.lines.firstOrNull { it.rank == 1 } ?: finished.lines.firstOrNull()
        return SearchResult(
            bestMove = finished.bestMove ?: line?.firstMove,
            score = line?.score,
            nodesPerSecond = nps,
        )
    }

    private data class SearchResult(
        val bestMove: String?,
        val score: AnalysisScore?,
        val nodesPerSecond: Long,
    )

    private companion object {
        const val UNREADABLE = "This game cannot be read."
        const val NO_RESULT = "The engine sent no result."
    }
}
