package io.github.saravanaa2411.kuttyknight.feature.review

import java.util.Locale

/** The device and app facts that go into a timing report. For debug builds only. */
data class ReviewReportEnvironment(
    val appVersion: String = "",
    val gitCommit: String = "",
    val phoneModel: String = "",
    val androidVersion: String = "",
    val cores: Int = 0,
    val ramBytes: Long = 0L,
)

/** One measured review search: what it found and how much work it did. */
internal data class MeasuredSearch(
    val bestMove: String?,
    val score: io.github.saravanaa2411.kuttyknight.core.engine.AnalysisScore?,
    val nodesPerSecond: Long,
    val nodes: Long,
    val depth: Int,
    val elapsedMillis: Long,
    val flag: io.github.saravanaa2411.kuttyknight.core.engine.PositionFlag,
)

/**
 * The numbers of one review run (or benchmark run), from a run start to its end.
 *
 * Time comes from [clockNanos], so tests can use a fake clock. A pause is the time the app
 * spent in the background between a stop and a resume; it is not counted in the total time.
 */
internal class ReviewTimingTracker(
    val positionsTotal: Int,
    private val timeCapMs: Long,
    private val clockNanos: () -> Long,
) {
    private var runStart = clockNanos()
    private var pausedAt: Long? = null
    private var pausedTotalNanos = 0L

    private val searchedPositions = mutableSetOf<Int>()
    private val resumedPositions = mutableSetOf<Int>()
    private var searchMillis = 0L
    private var slowestMillis = -1L
    private var slowestPosition = -1
    private var timeCapHits = 0
    private var depthSum = 0L
    private var nodesSum = 0L
    private var npsSum = 0L
    private var interruptions = 0
    private var resumes = 0
    private var stalls = 0
    private var longestStallMs = 0L

    val positionsSearched: Int get() = searchedPositions.size
    val positionsResumed: Int get() = resumedPositions.size

    /**
     * Positions 0 until [count] were skipped because saved plies exist. A position this run
     * already searched (before a background stop) is not counted as resumed.
     */
    fun addResumed(count: Int) {
        for (position in 0 until count) {
            if (position !in searchedPositions) resumedPositions += position
        }
    }

    /** Records one measured search of the position at [position] (0-based search index). */
    fun onSearch(position: Int, result: MeasuredSearch) {
        searchedPositions += position
        val elapsed = result.elapsedMillis.coerceAtLeast(0)
        searchMillis += elapsed
        if (elapsed > slowestMillis) {
            slowestMillis = elapsed
            slowestPosition = position
        }
        if (elapsed >= timeCapMs) timeCapHits++
        depthSum += result.depth
        nodesSum += result.nodes
        npsSum += result.nodesPerSecond
    }

    /** The app went to the background and the run stopped. */
    fun pause() {
        if (pausedAt != null) return
        pausedAt = clockNanos()
        interruptions++
    }

    /** The app came back and the run continues. */
    fun resume() {
        val at = pausedAt ?: return
        pausedTotalNanos += (clockNanos() - at).coerceAtLeast(0)
        pausedAt = null
        resumes++
    }

    fun addStallSummary(summary: StallSummary) {
        if (summary.count <= 0) return
        stalls += summary.count
        if (summary.longestMs > longestStallMs) longestStallMs = summary.longestMs
    }

    /** The end of the run, with all numbers. */
    fun finish(): ReviewTiming {
        val now = pausedAt ?: clockNanos()
        val totalMillis = ((now - runStart - pausedTotalNanos).coerceAtLeast(0)) / 1_000_000
        val searched = positionsSearched
        return ReviewTiming(
            positionsTotal = positionsTotal,
            positionsSearched = searched,
            positionsResumed = positionsResumed,
            totalTimeMs = totalMillis,
            averagePositionMs = if (searched == 0) 0 else searchMillis / searched,
            slowestPositionMs = if (slowestMillis < 0) 0 else slowestMillis,
            slowestPosition = slowestPosition,
            timeCapHits = timeCapHits,
            averageDepth = if (searched == 0) 0 else (depthSum / searched).toInt(),
            averageNodesPerSecond = if (searched == 0) 0 else npsSum / searched,
            nodesPerSecond = if (searchMillis <= 0) 0 else nodesSum * 1_000 / searchMillis,
            interruptions = interruptions,
            resumes = resumes,
            stalls = stalls,
            longestStallMs = longestStallMs,
        )
    }
}

/** The measured numbers of one review or benchmark run. */
internal data class ReviewTiming(
    val positionsTotal: Int,
    val positionsSearched: Int,
    val positionsResumed: Int,
    val totalTimeMs: Long,
    val averagePositionMs: Long,
    val slowestPositionMs: Long,
    val slowestPosition: Int,
    val timeCapHits: Int,
    val averageDepth: Int,
    val averageNodesPerSecond: Long,
    val nodesPerSecond: Long,
    val interruptions: Int,
    val resumes: Int,
    val stalls: Int,
    val longestStallMs: Long,
) {

    /** The plain-text timing report for the screen, Copy and Share. Debug builds only. */
    fun toText(
        environment: ReviewReportEnvironment,
        speed: ReviewSpeed,
        threads: Int,
        hashMb: Int,
        benchmark: Boolean,
        status: String,
        error: String? = null,
        engineMemoryBytes: Long? = null,
        aliveEngines: Int = 0,
    ): String = buildString {
        appendLine("KuttyKnight review timing (debug)")
        appendLine(if (benchmark) "Mode: benchmark, built-in 40-move game" else "Mode: review")
        appendLine("Status: $status" + if (error != null) ": $error" else "")
        appendLine("App: ${environment.appVersion} (commit ${environment.gitCommit})")
        appendLine("Phone: ${environment.phoneModel}")
        appendLine("Android: ${environment.androidVersion}")
        appendLine("CPU cores: ${environment.cores}")
        appendLine("RAM: ${gigabytes(environment.ramBytes)}")
        appendLine("Engine: threads $threads, hash $hashMb MB")
        appendLine("Speed: ${speed.name.lowercase(Locale.US)} (depth ${speed.depth}, time cap ${speed.moveTimeMs} ms)")
        appendLine(
            "Positions: $positionsTotal total, $positionsSearched searched, " +
                "$positionsResumed resumed from saved",
        )
        appendLine("Total time: ${seconds(totalTimeMs)}")
        appendLine("Average position: $averagePositionMs ms")
        val slowest = if (slowestPosition >= 0 && positionsSearched > 0) {
            "Slowest position: $slowestPositionMs ms (search ${slowestPosition + 1} of $positionsTotal)"
        } else {
            "Slowest position: $slowestPositionMs ms"
        }
        appendLine(slowest)
        appendLine("Hit time cap: $timeCapHits of $positionsSearched")
        appendLine("Average depth reached: $averageDepth")
        appendLine("Nodes per second: $nodesPerSecond (average per search $averageNodesPerSecond)")
        appendLine("Engine memory: ${engineMemoryBytes?.let(::megabytes) ?: "not available"}")
        appendLine("Interruptions: $interruptions background, $resumes resume")
        appendLine(
            "Main-thread stalls over ${STALL_THRESHOLD_MS} ms: $stalls (longest $longestStallMs ms)",
        )
        appendLine("Engine programs alive: $aliveEngines")
    }

    private fun seconds(millis: Long): String = String.format(Locale.US, "%.2f s", millis / 1000.0)

    private fun gigabytes(bytes: Long): String = String.format(Locale.US, "%.1f GB", bytes / 1_073_741_824.0)

    private fun megabytes(bytes: Long): String = String.format(Locale.US, "%.1f MB", bytes / 1_048_576.0)

    companion object {
        /** A main-thread stall over this many milliseconds is counted. */
        const val STALL_THRESHOLD_MS: Long = 700
    }
}
