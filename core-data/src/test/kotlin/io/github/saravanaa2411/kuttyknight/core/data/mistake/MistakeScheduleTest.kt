package io.github.saravanaa2411.kuttyknight.core.data.mistake

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Spaced repetition for mistake puzzles: 1, 3, 7, 14 days and same-day misses. */
class MistakeScheduleTest {

    @Test
    fun solvedMistakesMoveThroughOneThreeSevenAndFourteenDays() {
        var progress: MistakeProgress? = null
        val days = mutableListOf<Long>()
        var today = 100L
        repeat(5) {
            progress = MistakeSchedule.record(progress, "m1", solved = true, today = today)
            days += progress!!.dueDay - today
            today = progress!!.dueDay
        }
        assertEquals(listOf(1L, 3L, 7L, 14L, 14L), days)
        assertEquals(4, progress!!.stage)
        assertEquals(5, progress!!.solvedCount)
        assertEquals(0, progress!!.missedCount)
    }

    @Test
    fun aMissedMistakeIsDueAgainTheSameDayAndResetsTheStage() {
        var progress = MistakeSchedule.record(null, "m1", solved = true, today = 10L)
        progress = MistakeSchedule.record(progress, "m1", solved = true, today = 11L)
        assertEquals(2, progress.stage)
        assertEquals(14L, progress.dueDay)

        val missed = MistakeSchedule.record(progress, "m1", solved = false, today = 12L)
        assertEquals(0, missed.stage)
        assertEquals(12L, missed.dueDay)
        assertEquals(12L, missed.lastDay)
        assertEquals(1, missed.missedCount)
        assertEquals(2, missed.solvedCount)
        assertTrue(MistakeSchedule.isDue(missed, 12L))
        assertFalse(MistakeSchedule.isDue(missed, 11L))
    }

    @Test
    fun aNewMistakeIsDueToday() {
        assertTrue(MistakeSchedule.isDue(null, 42L))
        val first = MistakeSchedule.record(null, "m1", solved = false, today = 42L)
        assertEquals(42L, first.dueDay)
        assertEquals(1, first.missedCount)
        assertTrue(MistakeSchedule.isDue(first, 42L))
    }
}
