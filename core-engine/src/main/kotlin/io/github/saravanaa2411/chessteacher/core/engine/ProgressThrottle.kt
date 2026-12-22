package io.github.saravanaa2411.chessteacher.core.engine

/**
 * Lets the first update through at once, then at most one update every [minIntervalMillis].
 */
internal class ProgressThrottle(
    private val minIntervalMillis: Long,
    private val clock: () -> Long,
) {
    private var lastEmittedMillis: Long? = null

    /** True when a progress update may go out now. */
    fun shouldEmit(): Boolean {
        val now = clock()
        val last = lastEmittedMillis
        if (last != null && now - last < minIntervalMillis) return false
        lastEmittedMillis = now
        return true
    }
}
