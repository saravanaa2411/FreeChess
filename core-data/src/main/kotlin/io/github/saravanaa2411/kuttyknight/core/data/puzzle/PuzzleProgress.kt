package io.github.saravanaa2411.kuttyknight.core.data.puzzle

/** The player rating and the number of rated attempts behind it. */
data class PuzzlePlayer(
    val rating: Int,
    val ratedAttempts: Int,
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

/** The stored result of one attempt and how it changed the player rating. */
data class PuzzleAttemptOutcome(
    val progress: PuzzleProgress,
    val player: PuzzlePlayer,
    val ratingBefore: Int,
    val ratingAfter: Int,
    val ratingCounted: Boolean,
)
