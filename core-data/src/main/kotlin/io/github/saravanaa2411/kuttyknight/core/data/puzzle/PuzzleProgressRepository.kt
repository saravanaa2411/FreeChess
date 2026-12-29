package io.github.saravanaa2411.kuttyknight.core.data.puzzle

/**
 * Stores the puzzle rating and the attempts of each puzzle in the main app database.
 *
 * It is keyed by the Lichess puzzle id and lives apart from the bundled puzzle file, so
 * a puzzle data update never removes progress.
 */
interface PuzzleProgressRepository {

    /** The player rating. The default is [PuzzleRating.START_RATING] with no attempts. */
    suspend fun player(): PuzzlePlayer

    /** Stored progress of one puzzle, or null when it was never attempted. */
    suspend fun progress(puzzleId: String): PuzzleProgress?

    /** Every attempted puzzle, for pool selection and statistics. */
    suspend fun allProgress(): List<PuzzleProgress>

    /**
     * Stores one attempt of [puzzleId] and updates the rating.
     *
     * A hinted or retried attempt is stored in the puzzle row but does not change the
     * rating and does not count as a rated attempt.
     */
    suspend fun recordAttempt(
        puzzleId: String,
        puzzleRating: Int,
        solved: Boolean,
        hinted: Boolean = false,
        retried: Boolean = false,
    ): PuzzleAttemptOutcome
}
