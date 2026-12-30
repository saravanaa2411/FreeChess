package io.github.saravanaa2411.kuttyknight.core.data.puzzle

/** Read-only access to the bundled puzzle database. */
interface PuzzleRepository {

    /** Number of puzzles in the bundled set. */
    suspend fun count(): Int

    /** One puzzle by its Lichess id, or null when the id is not in the set. */
    suspend fun puzzle(id: String): Puzzle?

    /**
     * The puzzle at [index] in the whole set, ordered by rating and then by id, or null
     * when [index] is outside the set. The daily puzzle selector uses it.
     */
    suspend fun puzzleAt(index: Int): Puzzle?

    /** Puzzles with a rating in [minRating] to [maxRating], sorted by rating and then by id. */
    suspend fun puzzlesByRating(
        minRating: Int = MIN_RATING,
        maxRating: Int = MAX_RATING,
        limit: Int = DEFAULT_LIMIT,
        offset: Int = 0,
    ): List<Puzzle>

    /**
     * Puzzles that have [theme], with a rating in [minRating] to [maxRating],
     * sorted by rating and then by id. An unknown theme gives an empty list.
     */
    suspend fun puzzlesByTheme(
        theme: String,
        minRating: Int = MIN_RATING,
        maxRating: Int = MAX_RATING,
        limit: Int = DEFAULT_LIMIT,
        offset: Int = 0,
    ): List<Puzzle>

    /** All theme names in the bundled set, in alphabetical order. */
    suspend fun themeNames(): List<String>

    companion object {
        const val MIN_RATING: Int = 400
        const val MAX_RATING: Int = 2500
        const val DEFAULT_LIMIT: Int = 50
    }
}
