package io.github.saravanaa2411.kuttyknight.feature.review

import io.github.saravanaa2411.kuttyknight.core.data.opening.Opening
import io.github.saravanaa2411.kuttyknight.core.engine.AnalysisLine
import io.github.saravanaa2411.kuttyknight.core.engine.AnalysisScore
import io.github.saravanaa2411.kuttyknight.core.engine.PositionFlag
import io.github.saravanaa2411.kuttyknight.ui.board.BoardArrow
import io.github.saravanaa2411.kuttyknight.ui.board.BoardUiState

/** What the review screen shows. */
data class ReviewUiState(
    val loading: Boolean = false,
    /** True when the game could not be read. */
    val failed: Boolean = false,
    val game: ReviewGame? = null,
    /** The board on screen: the game position or the what-if position. */
    val board: BoardUiState? = null,
    /** The latest known opening name at the shown game position, or null. */
    val opening: Opening? = null,
    /** The number of game moves played up to the shown game position, 0 to moveCount. */
    val currentIndex: Int = 0,
    /** True while the board shows one what-if move. */
    val inVariation: Boolean = false,
    /** True while the board shows a position pasted as FEN. Nothing of it is saved. */
    val pastedFen: Boolean = false,
    /** The PGN of the whole game for Share PGN and Save PGN, or null when it cannot be read. */
    val exportPgn: String? = null,
    /** The FEN of the position shown on the board, for Copy FEN. */
    val boardFen: String? = null,
    /** The label of the shown move, when it exists. */
    val moveLabel: MoveLabel? = null,
    /** The win-probability loss of the shown move in percentage points, when it exists. */
    val moveLoss: Int? = null,
    /** The eval of the shown move from White's point of view, when it exists. */
    val moveEval: AnalysisScore? = null,
    /** The label and loss of every game move in move order; null for a move without one. */
    val moveVerdicts: List<MoveVerdict?> = emptyList(),
    /** Accuracy % of each side over the reviewed moves, when it exists. */
    val accuracy: ReviewAccuracy = ReviewAccuracy(),
    /** The eval graph over the game, or null when there is no score. */
    val evalGraph: EvalGraph? = null,
    /** Mistakes and Blunders of the reviewed moves, in move order. */
    val keyMoments: List<KeyMoment> = emptyList(),
    /** Small variations under the main line: the top engine line and the what-if moves. */
    val variations: List<ReviewVariation> = emptyList(),
    /** The engine lines of the shown position, best first. */
    val lines: List<AnalysisLine> = emptyList(),
    /** Rank of the line whose first move is drawn as an arrow, or null. */
    val selectedRank: Int? = null,
    /** The selected line arrow and, after a Mistake or Blunder, the best-move arrow. */
    val arrows: List<BoardArrow> = emptyList(),
    /** The eval bar for the board orientation, or null when there is no score yet. */
    val eval: EvalDisplay? = null,
    /** The score behind [eval], from White's point of view, for the screen reader text. */
    val evalScore: AnalysisScore? = null,
    /** True while the engine searches the shown position. */
    val busy: Boolean = false,
    /** True when the engine could not analyse the shown position. */
    val analysisFailed: Boolean = false,
    /** Mated, stalemate or forced-move position, when the engine reports it. */
    val flag: PositionFlag = PositionFlag.NONE,
    /** The review speed chosen: the review shown, or the target of the next run. */
    val reviewSpeed: ReviewSpeed = ReviewSpeed.NORMAL,
    /** Speed of the main Review game button: Normal, or Quick on a slow phone. */
    val mainSpeed: ReviewSpeed = ReviewSpeed.NORMAL,
    /** Speeds that have a complete saved review of the game. */
    val reviewCompletedSpeeds: Set<ReviewSpeed> = emptySet(),
    /** True while the game review run is on. */
    val reviewRunning: Boolean = false,
    /** True when the whole game review is saved. */
    val reviewCompleted: Boolean = false,
    /** Plies of the game review that are done. */
    val reviewDone: Int = 0,
    /** Plies in the game of the review. */
    val reviewTotal: Int = 0,
    /** True when the last review run failed. */
    val reviewFailed: Boolean = false,
    /** True while a review run is on; the screen stays on. */
    val keepScreenOn: Boolean = false,
    /** Debug timing report of the last run, or null when there is none. */
    val reviewReport: String? = null,
)
