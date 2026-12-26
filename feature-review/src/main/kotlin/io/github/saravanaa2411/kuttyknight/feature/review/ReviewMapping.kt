package io.github.saravanaa2411.kuttyknight.feature.review

import io.github.saravanaa2411.kuttyknight.core.data.review.ReviewScore
import io.github.saravanaa2411.kuttyknight.core.engine.AnalysisScore
import io.github.saravanaa2411.kuttyknight.ui.board.ArrowStyle
import io.github.saravanaa2411.kuttyknight.ui.board.BoardArrow

/** Turns an engine score from White's point of view into the stored form. */
internal fun AnalysisScore.toReviewScore(): ReviewScore = when (this) {
    is AnalysisScore.Centipawns -> ReviewScore(isMate = false, value = cp)
    is AnalysisScore.Mate -> ReviewScore(isMate = true, value = moves)
}

/** Turns a stored score back into an engine score from White's point of view. */
internal fun ReviewScore.toAnalysisScore(): AnalysisScore =
    if (isMate) AnalysisScore.Mate(value) else AnalysisScore.Centipawns(value)

/**
 * Gives the best-move arrow of the review its screen reader text: the review uses
 * [ArrowStyle.HINT] only for that arrow, so the reader says "Best move" and not "Hint".
 * Other arrows are unchanged.
 */
internal fun spokenArrows(arrows: List<BoardArrow>, bestMoveWord: String): List<BoardArrow> =
    arrows.map { arrow ->
        if (arrow.style == ArrowStyle.HINT) arrow.copy(spokenLabel = bestMoveWord) else arrow
    }
