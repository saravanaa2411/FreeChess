package io.github.saravanaa2411.kuttyknight.core.data.puzzle

import kotlin.random.Random

/**
 * Picks the next puzzle for the player and stores the attempts.
 *
 * The pool is every bundled puzzle with a rating in the range around the player rating.
 * A puzzle is not picked again until every puzzle in that pool was attempted.
 */
class PuzzleTrainer(
    private val puzzles: PuzzleRepository,
    private val progress: PuzzleProgressRepository,
    private val random: Random = Random.Default,
) {

    /** The next puzzle of the player rating pool, or null when the pool is empty. */
    suspend fun nextPuzzle(): Puzzle? {
        val player = progress.player()
        val range = PuzzleSelection.ratingRange(player.rating)
        val candidates = puzzles.puzzlesByRating(
            minRating = range.first,
            maxRating = range.last,
            limit = Int.MAX_VALUE,
        )
        val lastAttempts = progress.allProgress().associate { it.puzzleId to it.lastAttemptAt }
        return PuzzleSelection.choose(candidates, lastAttempts, random)
    }

    /** Stores one attempt of [puzzle] and updates the rating. */
    suspend fun recordAttempt(
        puzzle: Puzzle,
        solved: Boolean,
        hinted: Boolean = false,
        retried: Boolean = false,
    ): PuzzleAttemptOutcome = progress.recordAttempt(
        puzzleId = puzzle.id,
        puzzleRating = puzzle.rating,
        solved = solved,
        hinted = hinted,
        retried = retried,
    )
}
