package io.github.saravanaa2411.kuttyknight.core.data.puzzle

/**
 * Stores the puzzle rating, the global solve streak, the daily streak and the attempts of
 * each puzzle in the main app database.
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
 *
 * Mode rules:
 * - Normal, theme and daily attempts are stored in separate session rows, so they never
 *   overwrite each other's unfinished state.
 * - Theme practice follows the same rating rules as the normal trainer.
 * - The daily puzzle never changes the rating or the global streak. Solving it adds one to
 *   the daily streak when the last daily solve was yesterday.
 */
interface PuzzleProgressRepository {

    /** The player rating, streaks and daily streak. Defaults: 800 rating, all streaks 0. */
    suspend fun player(): PuzzlePlayer

    /** Today as a local day number, from the repository clock. */
    suspend fun today(): Long

    /** Stored progress of one puzzle, or null when it was never attempted. */
    suspend fun progress(puzzleId: String): PuzzleProgress?

    /** Every attempted puzzle, for pool selection, statistics and theme counts. */
    suspend fun allProgress(): List<PuzzleProgress>

    /** The current or last attempt of [mode], or null when no puzzle was started there. */
    suspend fun session(mode: PuzzleMode = PuzzleMode.NORMAL): PuzzleSession?

    /**
     * Starts the attempt of [puzzleId] in [mode]. An unfinished attempt of the same puzzle
     * is kept, so a rotation or a restart never resets its rating state. The daily mode
     * also keeps a finished attempt of the same puzzle, so the daily puzzle stays done all
     * day. [theme] is the Lichess theme of a theme practice attempt.
     */
    suspend fun startSession(
        puzzleId: String,
        mode: PuzzleMode = PuzzleMode.NORMAL,
        theme: String? = null,
    ): PuzzleSession

    /**
     * Marks that a hint was used in the attempt of [puzzleId] in [mode]. It makes the
     * attempt unrated and, outside the daily mode, breaks the solve streak. Returns the
     * session, or null when none is open.
     */
    suspend fun markHinted(
        puzzleId: String,
        mode: PuzzleMode = PuzzleMode.NORMAL,
    ): PuzzleSession?

    /**
     * Records a fail for the attempt of [puzzleId] in [mode]: a wrong move or the solution
     * shown. A clean rated attempt gets a rated fail and breaks the streak. A hinted or
     * already failed attempt gets no change. The daily mode stores the fail without a
     * rating change. Returns null when nothing was recorded.
     */
    suspend fun recordFail(
        puzzleId: String,
        puzzleRating: Int,
        mode: PuzzleMode = PuzzleMode.NORMAL,
    ): PuzzleAttemptOutcome?

    /**
     * Records the solve of the attempt of [puzzleId] in [mode]. In the rated modes a clean
     * attempt gets a rated solve and adds one to the streak and the best streak. A hinted
     * or failed attempt is stored but not rated, and its streak stays 0. In the daily mode
     * the rating and the global streak stay, and a consecutive-day solve adds one to the
     * daily streak. Returns null when the attempt is already over or was never started.
     */
    suspend fun recordSolve(
        puzzleId: String,
        puzzleRating: Int,
        mode: PuzzleMode = PuzzleMode.NORMAL,
    ): PuzzleAttemptOutcome?

    /** Ends the attempt of [puzzleId] in [mode]; the next puzzle starts a new attempt. */
    suspend fun finishSession(
        puzzleId: String,
        mode: PuzzleMode = PuzzleMode.NORMAL,
    )
}
