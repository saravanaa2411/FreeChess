package io.github.saravanaa2411.kuttyknight.core.data.puzzle

/**
 * The player rating, the number of rated attempts behind it, and the global solve streak.
 *
 * [streak] counts consecutive first-try solves without a hint. A hint or a failed puzzle
 * sets it to 0. [bestStreak] is the best value [streak] ever reached.
 */
data class PuzzlePlayer(
    val rating: Int,
    val ratedAttempts: Int,
    val streak: Int = 0,
    val bestStreak: Int = 0,
)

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
 * The current puzzle attempt. It is stored in the main database, so a rotation or an app
 * restart keeps the rating state of the puzzle in progress.
 */
data class PuzzleSession(
    val puzzleId: String,
    /** A rated fail was already recorded for this attempt. */
    val failed: Boolean,
    /** A hint was used, so this attempt is not rated. */
    val hinted: Boolean,
    /** The attempt is over: solved or the solution was shown. */
    val finished: Boolean,
)

/** The stored result of one attempt and how it changed the player rating. */
data class PuzzleAttemptOutcome(
    val progress: PuzzleProgress,
    val player: PuzzlePlayer,
    val ratingBefore: Int,
    val ratingAfter: Int,
    val ratingCounted: Boolean,
)
