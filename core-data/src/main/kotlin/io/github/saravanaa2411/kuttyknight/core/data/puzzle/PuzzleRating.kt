package io.github.saravanaa2411.kuttyknight.core.data.puzzle

import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Elo-style player rating for rated puzzle attempts.
 *
 * The player starts at [START_RATING]. The K factor is larger for the first
 * [FAST_START_PUZZLES] rated puzzles, so a new player reaches the right level faster:
 * attempts 1-10 use K 80, attempts 11-30 use K 48, and later attempts use K 32.
 * The rating stays inside [MIN_RATING] to [MAX_RATING].
 */
object PuzzleRating {
    const val START_RATING: Int = 800
    const val FAST_START_PUZZLES: Int = 30
    const val MIN_RATING: Int = 100
    const val MAX_RATING: Int = 3500

    private const val SCALE = 400.0

    /** Chance that a player with [playerRating] solves a puzzle with [puzzleRating]. */
    fun expectedScore(playerRating: Int, puzzleRating: Int): Double =
        1.0 / (1.0 + 10.0.pow((puzzleRating - playerRating) / SCALE))

    /** K factor for the next rated puzzle, given [ratedAttemptsBefore] earlier rated puzzles. */
    fun kFactor(ratedAttemptsBefore: Int): Int = when {
        ratedAttemptsBefore < 10 -> 80
        ratedAttemptsBefore < FAST_START_PUZZLES -> 48
        else -> 32
    }

    /** The rating after one rated attempt. A hinted or retried attempt must not call this. */
    fun newRating(
        currentRating: Int,
        puzzleRating: Int,
        solved: Boolean,
        ratedAttemptsBefore: Int,
    ): Int {
        val actual = if (solved) 1.0 else 0.0
        val change = kFactor(ratedAttemptsBefore) * (actual - expectedScore(currentRating, puzzleRating))
        return (currentRating + change).roundToInt().coerceIn(MIN_RATING, MAX_RATING)
    }
}
