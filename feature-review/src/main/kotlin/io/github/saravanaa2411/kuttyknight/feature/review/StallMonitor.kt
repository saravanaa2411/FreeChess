package io.github.saravanaa2411.kuttyknight.feature.review

/** How many main-thread stalls over the threshold happened, and the longest one. */
data class StallSummary(val count: Int = 0, val longestMs: Long = 0L)

/**
 * Finds main-thread stalls: the main thread calls [onBeat] often, and a gap between two beats
 * longer than [thresholdMillis] is a stall. The clock is injectable for tests.
 */
class StallDetector(
    private val thresholdMillis: Long = ReviewTiming.STALL_THRESHOLD_MS,
    private val clock: () -> Long,
) {
    var count: Int = 0
        private set
    var longestMillis: Long = 0L
        private set

    private var lastBeat: Long? = null

    /** Starts a new measurement. */
    fun reset() {
        count = 0
        longestMillis = 0L
        lastBeat = null
    }

    /** The main thread is alive now. Returns the stall in milliseconds, or 0 for no stall. */
    fun onBeat(): Long {
        val now = clock()
        val previous = lastBeat
        lastBeat = now
        if (previous == null) return 0L
        val gap = (now - previous).coerceAtLeast(0)
        if (gap > thresholdMillis) {
            count++
            if (gap > longestMillis) longestMillis = gap
            return gap
        }
        return 0L
    }
}

/** Watches the main thread while a review or benchmark runs. */
interface StallMonitor {
    fun start()

    /** Stops watching and gives the result. */
    fun stop(): StallSummary
}

/** A monitor that sees no stalls. Used when no monitor is passed (tests, non-Android). */
object NoStallMonitor : StallMonitor {
    override fun start() = Unit

    override fun stop(): StallSummary = StallSummary()
}
