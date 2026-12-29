package io.github.saravanaa2411.kuttyknight.core.data.puzzle

import kotlin.random.Random

/**
 * Picks the next puzzle from the pool around the player rating.
 *
 * A puzzle that was already attempted is not picked again while the pool has any puzzle
 * the player never attempted. When every puzzle in the pool was attempted, a new pass
 * starts with the puzzles played longest ago.
 */
object PuzzleSelection {
    const val POOL_RADIUS: Int = 100

    /** Puzzle rating range for [playerRating], inside the bundled rating range. */
    fun ratingRange(playerRating: Int, radius: Int = POOL_RADIUS): IntRange {
        val low = (playerRating - radius).coerceIn(PuzzleRepository.MIN_RATING, PuzzleRepository.MAX_RATING)
        val high = (playerRating + radius).coerceIn(PuzzleRepository.MIN_RATING, PuzzleRepository.MAX_RATING)
        return low..high
    }

    /** True when every puzzle of [candidates] was already attempted. */
    fun isPoolUsedUp(candidates: List<Puzzle>, lastAttempts: Map<String, Long>): Boolean =
        candidates.isNotEmpty() && candidates.all { it.id in lastAttempts }

    /**
     * Picks one puzzle from [candidates]. Fresh puzzles come first. When the pool is used
     * up, the pick is one of the puzzles with the oldest attempt time. Null when empty.
     */
    fun choose(candidates: List<Puzzle>, lastAttempts: Map<String, Long>, random: Random): Puzzle? {
        if (candidates.isEmpty()) return null
        val fresh = candidates.filter { it.id !in lastAttempts }
        if (fresh.isNotEmpty()) return fresh[random.nextInt(fresh.size)]
        val oldest = candidates.minOf { lastAttempts.getValue(it.id) }
        val again = candidates.filter { lastAttempts.getValue(it.id) == oldest }
        return again[random.nextInt(again.size)]
    }
}
