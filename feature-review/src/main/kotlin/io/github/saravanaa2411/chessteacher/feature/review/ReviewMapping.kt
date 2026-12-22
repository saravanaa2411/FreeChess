package io.github.saravanaa2411.chessteacher.feature.review

import io.github.saravanaa2411.chessteacher.core.data.review.ReviewScore
import io.github.saravanaa2411.chessteacher.core.engine.AnalysisScore

/** Turns an engine score from White's point of view into the stored form. */
internal fun AnalysisScore.toReviewScore(): ReviewScore = when (this) {
    is AnalysisScore.Centipawns -> ReviewScore(isMate = false, value = cp)
    is AnalysisScore.Mate -> ReviewScore(isMate = true, value = moves)
}

/** Turns a stored score back into an engine score from White's point of view. */
internal fun ReviewScore.toAnalysisScore(): AnalysisScore =
    if (isMate) AnalysisScore.Mate(value) else AnalysisScore.Centipawns(value)
