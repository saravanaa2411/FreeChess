package io.github.saravanaa2411.chessteacher.feature.review

import io.github.saravanaa2411.chessteacher.core.engine.AnalysisLine
import io.github.saravanaa2411.chessteacher.core.engine.PositionFlag
import io.github.saravanaa2411.chessteacher.ui.board.BoardArrow
import io.github.saravanaa2411.chessteacher.ui.board.BoardUiState

/** What the review screen shows. */
data class ReviewUiState(
    val loading: Boolean = false,
    /** True when the game could not be read. */
    val failed: Boolean = false,
    val game: ReviewGame? = null,
    /** The board on screen: the game position or the what-if position. */
    val board: BoardUiState? = null,
    /** True while the board shows one what-if move. */
    val inVariation: Boolean = false,
    /** The engine lines of the shown position, best first. */
    val lines: List<AnalysisLine> = emptyList(),
    /** Rank of the line whose first move is drawn as an arrow, or null. */
    val selectedRank: Int? = null,
    val arrows: List<BoardArrow> = emptyList(),
    /** The eval bar for the board orientation, or null when there is no score yet. */
    val eval: EvalDisplay? = null,
    /** True while the engine searches the shown position. */
    val busy: Boolean = false,
    /** True when the engine could not analyse the shown position. */
    val analysisFailed: Boolean = false,
    /** Mated, stalemate or forced-move position, when the engine reports it. */
    val flag: PositionFlag = PositionFlag.NONE,
)
