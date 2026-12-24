package io.github.saravanaa2411.chessteacher.feature.review

import io.github.saravanaa2411.chessteacher.core.engine.SearchLimits

private const val QUICK_DEPTH_VALUE = 8
private const val NORMAL_DEPTH_VALUE = 12
private const val DEEP_DEPTH_VALUE = 16
private const val QUICK_TIME_MS = 250L
private const val NORMAL_TIME_MS = 600L
private const val DEEP_TIME_MS = 2_000L

/**
 * How deep and how long the review run searches each position.
 *
 * Every review search is "depth [depth] OR movetime [moveTimeMs], whichever comes first".
 * An 81-search game (40 moves, 81 positions) has these worst cases:
 * Quick 81 * 250 ms = 20.25 s, Normal 81 * 600 ms = 48.6 s, Deep 81 * 2000 ms = 162 s.
 */
enum class ReviewSpeed(val stored: String, val depth: Int, val moveTimeMs: Long) {
    QUICK("quick", QUICK_DEPTH_VALUE, QUICK_TIME_MS),
    NORMAL("normal", NORMAL_DEPTH_VALUE, NORMAL_TIME_MS),
    DEEP("deep", DEEP_DEPTH_VALUE, DEEP_TIME_MS);

    /** The limits of one review search: [depth] or [moveTimeMs], whichever comes first. */
    val limits: SearchLimits get() = SearchLimits(depth = depth, moveTimeMs = moveTimeMs)

    companion object {
        const val QUICK_DEPTH: Int = QUICK_DEPTH_VALUE
        const val NORMAL_DEPTH: Int = NORMAL_DEPTH_VALUE
        const val DEEP_DEPTH: Int = DEEP_DEPTH_VALUE

        /** Time cap of one review search, in milliseconds. Tune later. */
        const val QUICK_MOVE_TIME_MS: Long = QUICK_TIME_MS
        const val NORMAL_MOVE_TIME_MS: Long = NORMAL_TIME_MS
        const val DEEP_MOVE_TIME_MS: Long = DEEP_TIME_MS

        /** Searches in a 40-move game: 80 plies, so N+1 = 81 searches. */
        const val WORST_CASE_SEARCHES: Int = 81

        /** Worst case time of a whole review at [speed], in milliseconds. */
        fun worstCaseMillis(speed: ReviewSpeed): Long = WORST_CASE_SEARCHES * speed.moveTimeMs

        /** Below this measured speed (nodes per second), Quick is the default. */
        const val SLOW_NODES_PER_SECOND: Long = 150_000

        /** From this measured speed (nodes per second), Deep is the default. */
        const val FAST_NODES_PER_SECOND: Long = 500_000

        /** Reads a stored speed, or null for unknown text. */
        fun fromStored(text: String?): ReviewSpeed? = entries.firstOrNull { it.stored == text }

        /** The default speed for a phone that measured [nodesPerSecond], or null before any run. */
        fun defaultFor(nodesPerSecond: Long?): ReviewSpeed = when {
            nodesPerSecond == null || nodesPerSecond <= 0 -> NORMAL
            nodesPerSecond < SLOW_NODES_PER_SECOND -> QUICK
            nodesPerSecond < FAST_NODES_PER_SECOND -> NORMAL
            else -> DEEP
        }
    }
}
