package io.github.saravanaa2411.chessteacher.core.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EngineMemoryTest {

    private fun gb(count: Int): Long = count.toLong() * 1024L * 1024L * 1024L

    @Test
    fun aPhoneWithTwoGigabytesGetsTheSmallHash() {
        assertEquals(8, EngineMemory.hashMbFor(gb(2)))
        assertEquals(8, EngineMemory.hashMbFor(gb(3)))
    }

    @Test
    fun aPhoneWithFourGigabytesGetsTheMediumHash() {
        assertEquals(16, EngineMemory.hashMbFor(gb(4)))
        assertEquals(16, EngineMemory.hashMbFor(gb(6)))
    }

    @Test
    fun aPhoneWithEightGigabytesGetsTheLargeHash() {
        assertEquals(32, EngineMemory.hashMbFor(gb(8)))
        assertEquals(32, EngineMemory.hashMbFor(gb(16)))
    }

    @Test
    fun playAlwaysUsesOneThread() {
        for (ram in listOf(2, 4, 8)) {
            val options = EngineMemory.optionsFor(gb(ram))
            assertEquals(1, options.threads)
            assertTrue("The hash must be 8 to 32 MB", options.hashMb in 8..32)
        }
    }

    @Test
    fun theDefaultOptionsAreSane() {
        val options = EngineOptions()
        assertEquals(EngineMemory.HASH_MB_MEDIUM, options.hashMb)
        assertEquals(EngineMemory.PLAY_THREADS, options.threads)
        assertEquals(EngineMemory.MEDIUM_RAM_BYTES, EngineMemory.SMALL_RAM_BYTES * 2)
    }
}
