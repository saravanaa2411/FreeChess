package io.github.saravanaa2411.chessteacher.feature.review

/** How deep the review run searches each position. */
enum class ReviewSpeed(val stored: String, val depth: Int) {
    QUICK("quick", 8),
    NORMAL("normal", 12),
    DEEP("deep", 16);

    companion object {
        const val QUICK_DEPTH: Int = 8
        const val NORMAL_DEPTH: Int = 12
        const val DEEP_DEPTH: Int = 16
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
