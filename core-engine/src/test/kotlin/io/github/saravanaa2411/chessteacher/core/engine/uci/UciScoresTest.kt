package io.github.saravanaa2411.chessteacher.core.engine.uci

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UciScoresTest {

    @Test
    fun centipawnsKeepSignForWhiteToMove() {
        assertEquals(150, UciScores.whiteCentipawns(UciScore.Centipawns(150), whiteToMove = true))
        assertEquals(-150, UciScores.whiteCentipawns(UciScore.Centipawns(150), whiteToMove = false))
        assertEquals(-40, UciScores.whiteCentipawns(UciScore.Centipawns(-40), whiteToMove = true))
        assertEquals(40, UciScores.whiteCentipawns(UciScore.Centipawns(-40), whiteToMove = false))
        assertEquals(0, UciScores.whiteCentipawns(UciScore.Centipawns(0), whiteToMove = false))
        assertNull(UciScores.whiteCentipawns(null, whiteToMove = true))
    }

    @Test
    fun mateForWhiteIsAlmostMateScore() {
        assertEquals(9_997, UciScores.whiteCentipawns(UciScore.Mate(3), whiteToMove = true))
        assertEquals(-9_997, UciScores.whiteCentipawns(UciScore.Mate(3), whiteToMove = false))
    }

    @Test
    fun mateAgainstWhiteIsNegative() {
        assertEquals(-9_998, UciScores.whiteCentipawns(UciScore.Mate(-2), whiteToMove = true))
        assertEquals(9_998, UciScores.whiteCentipawns(UciScore.Mate(-2), whiteToMove = false))
    }

    @Test
    fun soonerMateScoresHigher() {
        val mate1 = UciScores.whiteCentipawns(UciScore.Mate(1), whiteToMove = true)!!
        val mate5 = UciScores.whiteCentipawns(UciScore.Mate(5), whiteToMove = true)!!
        assertTrue(mate1 > mate5)

        val matedIn1 = UciScores.whiteCentipawns(UciScore.Mate(-1), whiteToMove = true)!!
        val matedIn5 = UciScores.whiteCentipawns(UciScore.Mate(-5), whiteToMove = true)!!
        assertTrue(matedIn1 < matedIn5)
    }

    @Test
    fun equalPositionIsHalf() {
        assertEquals(0.5, UciScores.winProbabilityForWhite(0), 1e-9)
    }

    @Test
    fun probabilityRisesWithScore() {
        val loss = UciScores.winProbabilityForWhite(-300)
        val even = UciScores.winProbabilityForWhite(0)
        val win = UciScores.winProbabilityForWhite(300)
        assertTrue(loss < even)
        assertTrue(even < win)
        assertEquals(1.0 - UciScores.winProbabilityForWhite(-300), UciScores.winProbabilityForWhite(300), 1e-9)
    }

    @Test
    fun probabilityStaysInRangeForMateScores() {
        val mate = UciScores.winProbabilityForWhite(9_997)
        val mated = UciScores.winProbabilityForWhite(-9_997)
        assertTrue(mate in 0.0..1.0)
        assertTrue(mated in 0.0..1.0)
        assertTrue(mate > 0.99)
        assertTrue(mated < 0.01)
    }

    @Test
    fun probabilityFromEngineScoreUsesSideToMove() {
        val white = UciScores.winProbabilityForWhite(UciScore.Centipawns(200), whiteToMove = true)!!
        val black = UciScores.winProbabilityForWhite(UciScore.Centipawns(200), whiteToMove = false)!!
        assertEquals(1.0, white + black, 1e-9)
        assertNull(UciScores.winProbabilityForWhite(null, whiteToMove = true))
    }
}
