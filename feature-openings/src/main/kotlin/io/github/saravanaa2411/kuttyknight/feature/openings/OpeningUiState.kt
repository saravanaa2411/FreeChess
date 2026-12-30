package io.github.saravanaa2411.kuttyknight.feature.openings

import io.github.saravanaa2411.kuttyknight.core.data.opening.OpeningLine
import io.github.saravanaa2411.kuttyknight.core.data.opening.OpeningProgress
import io.github.saravanaa2411.kuttyknight.ui.board.BoardArrow
import io.github.saravanaa2411.kuttyknight.ui.board.BoardUiState

/** The two trainer modes. The screen turns these into Kids or Adult words. */
enum class OpeningTab {
    LEARN,
    PRACTICE,
}

/** What the line above the buttons says. The screen turns it into Kids or Adult words. */
enum class OpeningMessage {
    NONE,
    YOUR_MOVE,
    WRONG,
    BOOK_OUTSIDE,
    HINT,
    LEARN_DONE,
    REMEMBERED,
    NOT_REMEMBERED,
}

/** One line in the list with its stored progress. */
data class OpeningLineItem(
    val line: OpeningLine,
    val progress: OpeningProgress?,
    /** True when the line is new or its due day is today or earlier. */
    val dueToday: Boolean,
)

/** What the opening trainer screen shows. */
data class OpeningUiState(
    val loading: Boolean = true,
    /** The selected mode: Learn or Practice. */
    val tab: OpeningTab = OpeningTab.LEARN,
    /** All lines with their progress. */
    val items: List<OpeningLineItem> = emptyList(),
    /** The number of lines that are due today, new lines included. */
    val dueToday: Int = 0,
    /** The day number used for the due checks. */
    val today: Long = 0,
    /** The line on the board, or null when the line list shows. */
    val active: OpeningLine? = null,
    /** The mode of the active line, or null in the line list. */
    val activeMode: OpeningTab? = null,
    /** The board snapshot, or null in the line list. */
    val board: BoardUiState? = null,
    val arrows: List<BoardArrow> = emptyList(),
    val message: OpeningMessage = OpeningMessage.NONE,
    /** Learn mode: the number of moves already shown. */
    val learnStep: Int = 0,
    /** Learn mode: the total number of moves in the line. */
    val learnTotal: Int = 0,
    /** True when the learn line reached the end or the practice line is complete. */
    val completed: Boolean = false,
    /** True after a hint in this practice attempt. */
    val hintUsed: Boolean = false,
    /** True while a wrong practice move is on the board before it is taken back. */
    val wrongMovePending: Boolean = false,
    /** The result of a completed practice attempt, or null before it ends. */
    val remembered: Boolean? = null,
) {
    /** True when a line is open on the board. */
    val inLine: Boolean get() = active != null

    /** The previous learn move works before the end and after at least one move. */
    val canLearnPrevious: Boolean
        get() = inLine && activeMode == OpeningTab.LEARN && learnStep > 0

    /** The next learn move works until the line reaches the end. */
    val canLearnNext: Boolean
        get() = inLine && activeMode == OpeningTab.LEARN && learnStep < learnTotal

    /** The hint works in practice until the line is complete and no wrong move shows. */
    val canHint: Boolean
        get() = inLine && activeMode == OpeningTab.PRACTICE && !completed && !wrongMovePending

    /** Practice again works after a completed practice attempt. */
    val canPracticeAgain: Boolean
        get() = inLine && activeMode == OpeningTab.PRACTICE && completed
}
