package io.github.saravanaa2411.chessteacher.feature.review

import org.junit.Assert.assertEquals
import org.junit.Test

class ReviewSpeedTest {

    @Test
    fun everySearchIsDepthOrMoveTimeWhicheverComesFirst() {
        assertEquals("go depth 8 movetime 250", ReviewSpeed.QUICK.limits.toGoCommand())
        assertEquals("go depth 12 movetime 600", ReviewSpeed.NORMAL.limits.toGoCommand())
        assertEquals("go depth 16 movetime 2000", ReviewSpeed.DEEP.limits.toGoCommand())
    }

    @Test
    fun timeCapsAndWorstCaseTimesForEightyOneSearches() {
        assertEquals(250L, ReviewSpeed.QUICK.moveTimeMs)
        assertEquals(600L, ReviewSpeed.NORMAL.moveTimeMs)
        assertEquals(2_000L, ReviewSpeed.DEEP.moveTimeMs)

        // 81 searches x cap: Quick 20.25 s, Normal 48.6 s, Deep 162 s.
        assertEquals(81, ReviewSpeed.WORST_CASE_SEARCHES)
        assertEquals(20_250L, ReviewSpeed.worstCaseMillis(ReviewSpeed.QUICK))
        assertEquals(48_600L, ReviewSpeed.worstCaseMillis(ReviewSpeed.NORMAL))
        assertEquals(162_000L, ReviewSpeed.worstCaseMillis(ReviewSpeed.DEEP))
    }
}
