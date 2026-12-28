package io.github.saravanaa2411.kuttyknight.feature.review

import io.github.saravanaa2411.kuttyknight.core.engine.AnalysisScore
import io.github.saravanaa2411.kuttyknight.core.engine.PositionFlag
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReviewTimingTest {

    private class FakeClock(var nowNanos: Long = 0L) {
        fun advance(millis: Long) {
            nowNanos += millis * 1_000_000L
        }

        fun read(): Long = nowNanos
    }

    @Test
    fun stallDetectorCountsGapsOverTheThreshold() {
        var now = 0L
        val detector = StallDetector(thresholdMillis = 700, clock = { now })

        detector.onBeat()
        now = 100
        assertEquals(0L, detector.onBeat())
        now = 200
        assertEquals(0L, detector.onBeat())
        // A 700 ms gap is not "over 700 ms".
        now = 900
        assertEquals(0L, detector.onBeat())
        // A 900 ms gap is a stall.
        now = 1_800
        assertEquals(900L, detector.onBeat())
        now = 1_900
        assertEquals(0L, detector.onBeat())

        assertEquals(1, detector.count)
        assertEquals(900L, detector.longestMillis)

        detector.reset()
        assertEquals(0, detector.count)
        assertEquals(0L, detector.longestMillis)
    }

    @Test
    fun trackerReportsTheNumbersOfTheRun() {
        val clock = FakeClock()
        val tracker = ReviewTimingTracker(positionsTotal = 4, timeCapMs = 600, clockNanos = clock::read)
        // Position 0 hit the 600 ms cap; positions 1..3 were fast.
        clock.advance(600)
        tracker.onSearch(0, search(depth = 8, nodes = 1200, nps = 2000, elapsed = 600))
        clock.advance(100)
        tracker.onSearch(1, search(depth = 6, nodes = 600, nps = 1000, elapsed = 100))
        clock.advance(100)
        tracker.onSearch(2, search(depth = 6, nodes = 600, nps = 1000, elapsed = 100))
        clock.advance(100)
        tracker.onSearch(3, search(depth = 4, nodes = 400, nps = 1000, elapsed = 100))
        // Two stalls were seen by the monitor.
        tracker.addStallSummary(StallSummary(count = 2, longestMs = 900))

        val timing = tracker.finish()

        assertEquals(4, timing.positionsTotal)
        assertEquals(4, timing.positionsSearched)
        assertEquals(0, timing.positionsResumed)
        assertEquals(900, timing.totalTimeMs)
        assertEquals(225, timing.averagePositionMs)
        assertEquals(600, timing.slowestPositionMs)
        assertEquals(0, timing.slowestPosition)
        assertEquals(1, timing.timeCapHits)
        assertEquals(6, timing.averageDepth) // (8 + 6 + 6 + 4) / 4
        assertEquals(1250, timing.averageNodesPerSecond) // (2000 + 1000 + 1000 + 1000) / 4
        // 2800 nodes in 0.9 s.
        assertEquals(3111, timing.nodesPerSecond)
        assertEquals(0, timing.interruptions)
        assertEquals(0, timing.resumes)
        assertEquals(2, timing.stalls)
        assertEquals(900, timing.longestStallMs)
    }

    @Test
    fun pausedTimeIsNotCountedAndResumedPositionsAreCountedOnce() {
        val clock = FakeClock()
        val tracker = ReviewTimingTracker(positionsTotal = 4, timeCapMs = 600, clockNanos = clock::read)
        clock.advance(100)
        tracker.onSearch(0, search(depth = 4, nodes = 100, nps = 1000, elapsed = 100))
        // Background: the run pauses for 5 seconds.
        tracker.pause()
        clock.advance(5_000)
        tracker.resume()
        // Position 0 was already searched in this run, so only positions 1..3 count as resumed.
        tracker.addResumed(2)
        clock.advance(100)
        tracker.onSearch(2, search(depth = 4, nodes = 100, nps = 1000, elapsed = 100))
        clock.advance(100)
        tracker.onSearch(3, search(depth = 4, nodes = 100, nps = 1000, elapsed = 100))

        val timing = tracker.finish()

        assertEquals(300, timing.totalTimeMs)
        assertEquals(3, timing.positionsSearched)
        assertEquals(1, timing.positionsResumed)
        assertEquals(1, timing.interruptions)
        assertEquals(1, timing.resumes)
    }

    @Test
    fun reportTextHasAllRequiredFields() {
        val timing = ReviewTiming(
            positionsTotal = 81,
            positionsSearched = 80,
            positionsResumed = 1,
            totalTimeMs = 12_345,
            averagePositionMs = 150,
            slowestPositionMs = 600,
            slowestPosition = 12,
            timeCapHits = 3,
            averageDepth = 9,
            averageNodesPerSecond = 120_000,
            nodesPerSecond = 110_000,
            interruptions = 1,
            resumes = 1,
            stalls = 2,
            longestStallMs = 850,
        )
        val environment = ReviewReportEnvironment(
            appVersion = "0.1.0",
            gitCommit = "abc1234",
            phoneModel = "Pixel Test",
            androidVersion = "Android 14 (API 34)",
            cores = 6,
            ramBytes = 6L * 1024 * 1024 * 1024,
        )
        val text = timing.toText(
            environment = environment,
            speed = ReviewSpeed.NORMAL,
            threads = 3,
            hashMb = 32,
            benchmark = false,
            status = "done",
            engineMemoryBytes = 96L * 1024 * 1024,
            aliveEngines = 1,
        )

        assertTrue(text.contains("App: 0.1.0 (commit abc1234)"))
        assertTrue(text.contains("Phone: Pixel Test"))
        assertTrue(text.contains("Android: Android 14 (API 34)"))
        assertTrue(text.contains("CPU cores: 6"))
        assertTrue(text.contains("RAM: 6.0 GB"))
        assertTrue(text.contains("Engine: threads 3, hash 32 MB"))
        assertTrue(text.contains("Speed: normal (depth 12, time cap 600 ms)"))
        assertTrue(text.contains("Positions: 81 total, 80 searched, 1 resumed from saved"))
        assertTrue(text.contains("Total time: 12.35 s"))
        assertTrue(text.contains("Average position: 150 ms"))
        assertTrue(text.contains("Slowest position: 600 ms (search 13 of 81)"))
        assertTrue(text.contains("Hit time cap: 3 of 80"))
        assertTrue(text.contains("Average depth reached: 9"))
        assertTrue(text.contains("Nodes per second: 110000 (average per search 120000)"))
        assertTrue(text.contains("Engine memory: 96.0 MB"))
        assertTrue(text.contains("Interruptions: 1 background, 1 resume"))
        assertTrue(text.contains("Main-thread stalls over 700 ms: 2 (longest 850 ms)"))
        assertTrue(text.contains("Engine programs alive: 1"))
        assertFalse(text.contains("Mode: benchmark"))
        assertTrue(text.contains("Status: done"))
    }

    @Test
    fun reportTextMarksBenchmarkAndMissingMemory() {
        val timing = ReviewTimingTracker(positionsTotal = 1, timeCapMs = 250, clockNanos = { 0L }).finish()
        val text = timing.toText(
            environment = ReviewReportEnvironment(),
            speed = ReviewSpeed.QUICK,
            threads = 1,
            hashMb = 8,
            benchmark = true,
            status = "failed",
            error = "boom",
            engineMemoryBytes = null,
            aliveEngines = 0,
        )
        assertTrue(text.contains("Mode: benchmark, built-in 40-move game"))
        assertTrue(text.contains("Status: failed: boom"))
        assertTrue(text.contains("Engine memory: not available"))
        assertTrue(text.contains("Engine programs alive: 0"))
    }

    private fun search(depth: Int, nodes: Long, nps: Long, elapsed: Long): MeasuredSearch =
        MeasuredSearch(
            bestMove = "e2e4",
            score = AnalysisScore.Centipawns(10),
            nodesPerSecond = nps,
            nodes = nodes,
            depth = depth,
            elapsedMillis = elapsed,
            flag = PositionFlag.NONE,
        )
}
