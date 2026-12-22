package io.github.saravanaa2411.chessteacher.core.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ProgressThrottleTest {

    @Test
    fun theFirstUpdateAlwaysPasses() {
        val throttle = ProgressThrottle(100) { 0L }
        assertTrue(throttle.shouldEmit())
    }

    @Test
    fun updatesWaitForTheInterval() {
        var now = 0L
        val throttle = ProgressThrottle(100) { now }

        assertTrue(throttle.shouldEmit())
        now = 50
        assertFalse(throttle.shouldEmit())
        now = 99
        assertFalse(throttle.shouldEmit())
        now = 100
        assertTrue(throttle.shouldEmit())
        now = 150
        assertFalse(throttle.shouldEmit())
        now = 200
        assertTrue(throttle.shouldEmit())
    }

    @Test
    fun atMostAboutTenUpdatesPerSecond() {
        var now = 0L
        val throttle = ProgressThrottle(100) { now }
        var emitted = 0
        // Ten calls per second, for one second.
        repeat(100) {
            if (throttle.shouldEmit()) emitted++
            now += 10
        }
        assertTrue(emitted in 9..11, "Emitted $emitted updates in one second")
        assertEquals(10, emitted)
    }
}
