package io.github.saravanaa2411.kuttyknight.core.data.puzzle

/**
 * The player rating, the number of rated attempts behind it, and the global solve streak.
 *
 * [streak] counts consecutive first-try solves without a hint. A hint or a failed puzzle
 * sets it to 0. [bestStreak] is the best value [streak] ever reached.
 *
 * [dailyStreak] counts consecutive days on which the daily puzzle was solved.
 * [dailyLastDay] is the local day number of the last daily solve.
 */
data class PuzzlePlayer(
    val rating: Int,
    val ratedAttempts: Int,
    val streak: Int = 0,
    val bestStreak: Int = 0,
    val dailyStreak: Int = 0,
    val dailyBestStreak: Int = 0,
    val dailyLastDay: Long? = null,
)

/**
 * The daily streak as it shows on [day]: it stays while the last daily solve was today or
 * yesterday, and reads 0 after a missed day.
 */
fun PuzzlePlayer.dailyStreakOn(day: Long): Int {
    val last = dailyLastDay ?: return 0
    return if (last == day || last == day - 1) dailyStreak else 0
}

/** Stored progress of one puzzle, keyed by its Lichess id. */
data class PuzzleProgress(
    val puzzleId: String,
    val attempts: Int,
    val solved: Int,
    val failed: Int,
    val streak: Int,
    val lastAttemptAt: Long,
)

/**
 * One puzzle attempt of a mode. It is stored in the main database, so a rotation or an app
 * restart keeps the rating state of the puzzle in progress. Normal, theme and daily puzzles
 * have separate attempts and never overwrite each other.
 */
data class PuzzleSession(
    val mode: PuzzleMode = PuzzleMode.NORMAL,
    val puzzleId: String,
    /** The Lichess theme of a theme practice attempt, or null in the other modes. */
    val theme: String? = null,
    /** A rated fail was already recorded for this attempt. */
    val failed: Boolean,
    /** A hint was used, so this attempt is not rated. */
    val hinted: Boolean,
    /** The attempt is over: solved or the solution was shown. */
    val finished: Boolean,
    /** The puzzle was solved in this attempt. */
    val solved: Boolean = false,
)

/** The stored result of one attempt and how it changed the player rating. */
data class PuzzleAttemptOutcome(
    val progress: PuzzleProgress,
    val player: PuzzlePlayer,
    val ratingBefore: Int,
    val ratingAfter: Int,
    val ratingCounted: Boolean,
)
