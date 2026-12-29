package io.github.saravanaa2411.kuttyknight.core.data.puzzle

/**
 * Stores the puzzle rating, the global solve streak and the attempts of each puzzle in the
 * main app database.
 *
 * It is keyed by the Lichess puzzle id and lives apart from the bundled puzzle file, so
 * a puzzle data update never removes progress.
 *
 * Rating rules:
 * - The first wrong move records a rated fail at once, even when the player leaves or
 *   solves the puzzle on retry.
 * - Showing the solution before any wrong move records a rated fail too.
 * - A hint before any move makes the attempt unrated: the rating does not change.
 * - Each puzzle attempt is rated only once. The session row keeps this across a rotation
 *   and an app restart.
 * - The global streak goes up on a clean first-try solve (no hint, no wrong move), and a
 *   hint or a fail sets it to 0. The best streak keeps the highest value.
 */
interface PuzzleProgressRepository {

    /** The player rating and streak. The defaults start at 800 with no attempts and streaks of 0. */
    suspend fun player(): PuzzlePlayer

    /** Stored progress of one puzzle, or null when it was never attempted. */
    suspend fun progress(puzzleId: String): PuzzleProgress?

    /** Every attempted puzzle, for pool selection and statistics. */
    suspend fun allProgress(): List<PuzzleProgress>

    /** The current or last puzzle attempt, or null when no puzzle was started. */
    suspend fun session(): PuzzleSession?

    /**
     * Starts the attempt of [puzzleId]. An unfinished attempt of the same puzzle is kept,
     * so a rotation or a restart never resets its rating state.
     */
    suspend fun startSession(puzzleId: String): PuzzleSession

    /**
     * Marks that a hint was used in the attempt of [puzzleId]. It makes the attempt
     * unrated and breaks the solve streak. Returns the session, or null when none is open.
     */
    suspend fun markHinted(puzzleId: String): PuzzleSession?

    /**
     * Records a fail for the attempt of [puzzleId]: a wrong move or the solution shown.
     * A clean attempt gets a rated fail and breaks the streak. A hinted or already failed
     * attempt gets no change. Returns null when nothing was recorded.
     */
    suspend fun recordFail(puzzleId: String, puzzleRating: Int): PuzzleAttemptOutcome?

    /**
     * Records the solve of the attempt of [puzzleId]. A clean attempt gets a rated solve
     * and adds one to the streak and the best streak. A hinted or failed attempt is stored
     * but not rated, and its streak stays 0. Returns null when the attempt is already over
     * or was never started.
     */
    suspend fun recordSolve(puzzleId: String, puzzleRating: Int): PuzzleAttemptOutcome?

    /** Ends the attempt of [puzzleId]; the next puzzle starts a new attempt. */
    suspend fun finishSession(puzzleId: String)
}
