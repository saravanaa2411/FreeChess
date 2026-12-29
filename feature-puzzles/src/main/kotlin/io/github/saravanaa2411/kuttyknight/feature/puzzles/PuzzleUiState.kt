package io.github.saravanaa2411.kuttyknight.feature.puzzles

import io.github.saravanaa2411.kuttyknight.core.data.puzzle.Puzzle
import io.github.saravanaa2411.kuttyknight.core.data.puzzle.PuzzleRating
import io.github.saravanaa2411.kuttyknight.ui.board.BoardArrow
import io.github.saravanaa2411.kuttyknight.ui.board.BoardUiState

/** How far the two-step hint is: the piece first, then the arrow. */
enum class PuzzleHintStage {
    NONE,
    PIECE,
    ARROW,
}

/** What the line above the buttons says. The screen turns it into Kids or Adult words. */
enum class PuzzleMessage {
    YOUR_MOVE,
    WRONG,
    HINT_PIECE,
    HINT_ARROW,
    SOLVED,
    SOLUTION_SHOWN,
    NO_PUZZLE,
}

/** What the puzzle screen shows. */
data class PuzzleUiState(
    val loading: Boolean = true,
    /** The puzzle on the board, or null while loading or when there is none. */
    val puzzle: Puzzle? = null,
    /** The board snapshot: position, highlight of the last move, selection and promotion. */
    val board: BoardUiState? = null,
    val arrows: List<BoardArrow> = emptyList(),
    val rating: Int = PuzzleRating.START_RATING,
    /** The rating change of this attempt, or null when nothing changed it yet. */
    val ratingChange: Int? = null,
    /** True when the attempt changed the rating, false when it was not rated, null before. */
    val ratingCounted: Boolean? = null,
    val streak: Int = 0,
    val bestStreak: Int = 0,
    val message: PuzzleMessage = PuzzleMessage.YOUR_MOVE,
    val hintStage: PuzzleHintStage = PuzzleHintStage.NONE,
    val solved: Boolean = false,
    /** True after a wrong move, or when the puzzle was resumed as failed. */
    val failed: Boolean = false,
    val solutionShown: Boolean = false,
) {

    /** True when the attempt is over. The Next button works. */
    val finished: Boolean get() = solved || solutionShown

    /** The Hint button works until the arrow is shown or the attempt is over. */
    val canHint: Boolean get() = puzzle != null && !finished && hintStage != PuzzleHintStage.ARROW

    /** Show solution works until the attempt is over. */
    val canShowSolution: Boolean get() = puzzle != null && !finished

    /** Next works after the puzzle is solved or the solution is shown. */
    val canNext: Boolean get() = puzzle != null && finished
}
