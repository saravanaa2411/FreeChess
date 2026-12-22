package io.github.saravanaa2411.chessteacher.feature.review

import io.github.saravanaa2411.chessteacher.core.chess.Color
import io.github.saravanaa2411.chessteacher.core.engine.AnalysisScore
import io.github.saravanaa2411.chessteacher.core.engine.uci.UciScore
import io.github.saravanaa2411.chessteacher.core.engine.uci.UciScores
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EvalDisplayTest {

    @Test
    fun centipawnsShowAsSignedPawnNumbers() {
        assertEquals("+0.35", scoreText(AnalysisScore.Centipawns(35), Color.WHITE))
        assertEquals("-1.20", scoreText(AnalysisScore.Centipawns(-120), Color.WHITE))
        assertEquals("0.00", scoreText(AnalysisScore.Centipawns(0), Color.WHITE))
        assertEquals("+0.05", scoreText(AnalysisScore.Centipawns(5), Color.WHITE))
        assertEquals("+10.00", scoreText(AnalysisScore.Centipawns(1000), Color.WHITE))
        assertNull(scoreText(null, Color.WHITE))
    }

    @Test
    fun theNumberAndBarFollowTheFlip() {
        val score = AnalysisScore.Centipawns(120)
        val whiteBottom = evalDisplay(score, Color.WHITE)!!
        assertEquals("+1.20", whiteBottom.text)
        assertEquals(UciScores.winProbabilityForWhite(120), whiteBottom.bottomShare, 1e-12)

        val blackBottom = evalDisplay(score, Color.BLACK)!!
        assertEquals("-1.20", blackBottom.text)
        assertEquals(1.0 - UciScores.winProbabilityForWhite(120), blackBottom.bottomShare, 1e-12)
        assertEquals(
            UciScores.winProbabilityForWhite(-120),
            blackBottom.bottomShare,
            1e-12,
        )
    }

    @Test
    fun mateTextIsMThreeNotANumberAndFollowsTheFlip() {
        val whiteMates = evalDisplay(AnalysisScore.Mate(3), Color.WHITE)!!
        assertEquals("M3", whiteMates.text)
        assertEquals(
            UciScores.winProbabilityForWhite(UciScore.Mate(3), whiteToMove = true)!!,
            whiteMates.bottomShare,
            1e-12,
        )

        val flipped = evalDisplay(AnalysisScore.Mate(3), Color.BLACK)!!
        assertEquals("-M3", flipped.text)
        assertEquals(1.0 - whiteMates.bottomShare, flipped.bottomShare, 1e-12)
    }

    @Test
    fun mateAgainstWhiteShowsMinusMWithWhiteAtTheBottom() {
        val whiteIsMated = evalDisplay(AnalysisScore.Mate(-2), Color.WHITE)!!
        assertEquals("-M2", whiteIsMated.text)
        assertEquals("M2", evalDisplay(AnalysisScore.Mate(-2), Color.BLACK)!!.text)
        assertEquals(
            UciScores.winProbabilityForWhite(UciScore.Mate(-2), whiteToMove = true)!!,
            whiteIsMated.bottomShare,
            1e-12,
        )
    }

    @Test
    fun noScoreShowsNoBar() {
        assertNull(evalDisplay(null, Color.WHITE))
        assertNull(evalDisplay(null, Color.BLACK))
    }
}
