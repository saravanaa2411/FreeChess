package io.github.saravanaa2411.kuttyknight.feature.puzzles

import io.github.saravanaa2411.kuttyknight.core.data.puzzle.Puzzle
import io.github.saravanaa2411.kuttyknight.core.data.puzzle.PuzzleMode
import io.github.saravanaa2411.kuttyknight.core.data.puzzle.PuzzleRating
import io.github.saravanaa2411.kuttyknight.core.data.puzzle.PuzzleThemeSummary
import io.github.saravanaa2411.kuttyknight.core.data.mistake.MistakePuzzle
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

/** The mode buttons at the top of the puzzle screen. */
enum class PuzzleTab {
    NORMAL,
    THEMES,
    DAILY,
    MISTAKES,
}

/** The screen shows the puzzle trainer, the theme list or my mistakes. */
enum class PuzzleSection {
    TRAINER,
    THEME_LIST,
    MISTAKES,
}

/** What the puzzle screen shows. */
data class PuzzleUiState(
    val loading: Boolean = true,
    /** The puzzle on the board, or null while loading or when there is none. */
    val puzzle: Puzzle? = null,
    /** The board snapshot: position, highlight of the last move, selection and promotion. */
    val board: BoardUiState? = null,
    val arrows: List<BoardArrow> = emptyList(),
    /** The mode of the puzzle on the board or being loaded. */
    val mode: PuzzleMode = PuzzleMode.NORMAL,
    /** True when the theme list shows instead of the board. */
    val section: PuzzleSection = PuzzleSection.TRAINER,
    /** The theme key of theme practice, or null in the other modes. */
    val selectedTheme: String? = null,
    /** The theme list with its solved counts. */
    val themes: List<PuzzleThemeSummary> = emptyList(),
    val rating: Int = PuzzleRating.START_RATING,
    /** The rating change of this attempt, or null when nothing changed it yet. */
    val ratingChange: Int? = null,
    /** True when the attempt changed the rating, false when it was not rated, null before. */
    val ratingCounted: Boolean? = null,
    val streak: Int = 0,
    val bestStreak: Int = 0,
    /** The daily streak as it shows today: 0 after a missed day. */
    val dailyStreak: Int = 0,
    val dailyBestStreak: Int = 0,
    val message: PuzzleMessage = PuzzleMessage.YOUR_MOVE,
    val hintStage: PuzzleHintStage = PuzzleHintStage.NONE,
    val solved: Boolean = false,
    /** True after a wrong move, or when the puzzle was resumed as failed. */
    val failed: Boolean = false,
    val solutionShown: Boolean = false,
    /** Number of accepted mistake puzzles; shown on the My mistakes tab. */
    val mistakesCount: Int = 0,
    /** The mistake puzzle on the board, or null when there is none. */
    val mistakePuzzle: MistakePuzzle? = null,
    /** True while unchecked mistake positions are checked with the engine. */
    val mistakeChecking: Boolean = false,
    val mistakeDone: Int = 0,
    val mistakeTotal: Int = 0,
    /** True when some mistake positions wait for the engine check. */
    val mistakeHasPending: Boolean = false,
    /** True when the last engine check stopped with a problem. */
    val mistakeCheckFailed: Boolean = false,
) {

    /** True when a puzzle or a mistake puzzle is on the board. */
    private val hasPuzzle: Boolean get() = puzzle != null || mistakePuzzle != null

    /** True when the attempt is over. The Next button works. */
    val finished: Boolean get() = solved || solutionShown

    /** The Hint button works until the arrow is shown or the attempt is over. */
    val canHint: Boolean get() = hasPuzzle && !finished && hintStage != PuzzleHintStage.ARROW

    /** Show solution works until the attempt is over. */
    val canShowSolution: Boolean get() = hasPuzzle && !finished

    /** Next works after the puzzle is solved or the solution is shown. */
    val canNext: Boolean get() = hasPuzzle && finished
}
