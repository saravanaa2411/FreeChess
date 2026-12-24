package io.github.saravanaa2411.chessteacher.feature.review

import io.github.saravanaa2411.chessteacher.core.data.review.ReviewScore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MoveLabelTest {

    private fun cp(value: Int) = ReviewScore(isMate = false, value = value)

    private fun mate(moves: Int) = ReviewScore(isMate = true, value = moves)

    @Test
    fun labelsComeFromTheWinProbabilityLoss() {
        // A move that keeps 95.4% of White's winning chances (4.6 points lost): Good.
        val good = classifyMove(1, "played", "best", cp(0), cp(-50))!!
        assertEquals(MoveLabel.GOOD, good.label)
        assertEquals(5, good.lossPercent)
        assertTrue(good.loss * 100.0 < MoveLabelThresholds.INACCURACY_PERCENT)

        // Loss of about 9 percentage points: Inaccuracy on the Lichess scale (5 points).
        val inaccuracy = classifyMove(1, "played", "best", cp(0), cp(-100))!!
        assertEquals(MoveLabel.INACCURACY, inaccuracy.label)
        assertEquals(9, inaccuracy.lossPercent)

        // Loss of about 13.5 percentage points: Mistake on the Lichess scale (10 points).
        val mistake = classifyMove(1, "played", "best", cp(0), cp(-150))!!
        assertEquals(MoveLabel.MISTAKE, mistake.label)
        assertEquals(13, mistake.lossPercent)

        // Loss of about 25 percentage points: Blunder on the Lichess scale (15 points).
        val blunder = classifyMove(1, "played", "best", cp(0), cp(-300))!!
        assertEquals(MoveLabel.BLUNDER, blunder.label)
        assertEquals(25, blunder.lossPercent)

        // A move that improves the position has a loss of zero.
        val improved = classifyMove(1, "played", "best", cp(0), cp(500))!!
        assertEquals(MoveLabel.GOOD, improved.label)
        assertEquals(0, improved.lossPercent)
    }

    @Test
    fun labelThresholdsAreLichessPointsOfWinProbability() {
        // Lichess: 5, 10 and 15 percentage points of win probability.
        assertEquals(5.0, MoveLabelThresholds.INACCURACY_PERCENT, 0.0)
        assertEquals(10.0, MoveLabelThresholds.MISTAKE_PERCENT, 0.0)
        assertEquals(15.0, MoveLabelThresholds.BLUNDER_PERCENT, 0.0)

        // A 6-point loss is an Inaccuracy; a 12-point loss a Mistake; a 16-point loss a Blunder.
        // The losses are made directly, as classifyMove takes them from the win-probability numbers.
        val inaccuracy = classifyMove(1, "played", "best", cp(0), cp(-65))!!
        assertTrue(inaccuracy.loss * 100.0 >= 5.0 && inaccuracy.loss * 100.0 < 10.0)
        assertEquals(MoveLabel.INACCURACY, inaccuracy.label)
        val mistake = classifyMove(1, "played", "best", cp(0), cp(-135))!!
        assertTrue(mistake.loss * 100.0 >= 10.0 && mistake.loss * 100.0 < 15.0)
        assertEquals(MoveLabel.MISTAKE, mistake.label)
        val blunder = classifyMove(1, "played", "best", cp(0), cp(-180))!!
        assertTrue(blunder.loss * 100.0 >= 15.0)
        assertEquals(MoveLabel.BLUNDER, blunder.label)
    }

    @Test
    fun theBestMoveIsAlwaysLabelledBest() {
        val best = classifyMove(1, "e2e4", "e2e4", cp(0), cp(-500))!!
        assertEquals(MoveLabel.BEST, best.label)

        // A forced position has no score before: the best move still gets Best and no loss.
        val forced = classifyMove(1, "e2e4", "e2e4", null, cp(500))!!
        assertEquals(MoveLabel.BEST, forced.label)
        assertEquals(0, forced.lossPercent)
        assertEquals(0.0, forced.loss, 1e-12)

        // No best-move data and no score: no label.
        assertNull(classifyMove(1, "e2e4", null, null, cp(500)))
        assertNull(classifyMove(0, "e2e4", "e2e4", cp(0), cp(0)))
    }

    @Test
    fun aForcedMoveIsNeverAMistake() {
        // 2...g6 is the only legal move of its position. Even with a bad score after it,
        // the best-move rule keeps it Best.
        val forced = classifyMove(4, "g7g6", "g7g6", null, cp(900))!!
        assertEquals(MoveLabel.BEST, forced.label)
        assertEquals(0, forced.lossPercent)

        // A forced move whose scores exist but where the engine made a search noise error:
        // the best-move rule still keeps it Best.
        val noisy = classifyMove(4, "g7g6", "g7g6", cp(0), cp(-600))!!
        assertEquals(MoveLabel.BEST, noisy.label)
    }

    @Test
    fun mateScoresCountAsAWinForTheMatingSide() {
        // White misses mate in 2 and the chance drops to an even position: Blunder.
        val missed = classifyMove(1, "e2e4", "d1h5", mate(2), cp(0))!!
        assertEquals(MoveLabel.BLUNDER, missed.label)
        assertTrue("Loss is about half a win: ${missed.loss}", missed.loss > 0.49)

        // White finds mate in 1 with the best move: Best.
        val found = classifyMove(1, "h5f7", "h5f7", cp(50), mate(1))!!
        assertEquals(MoveLabel.BEST, found.label)

        // White plays the best move but only shortens the mate: still Best.
        val shorter = classifyMove(1, "d1h5", "d1h5", mate(4), mate(2))!!
        assertEquals(MoveLabel.BEST, shorter.label)

        // Black to move, mated in 2 and mated in 3 after the move: a small change, Good.
        val blackLost = classifyMove(2, "g8f6", "g7g6", mate(2), mate(3))!!
        assertEquals(MoveLabel.GOOD, blackLost.label)

        // Black mates in 3, then in 1: the best move.
        val blackMates = classifyMove(2, "d8h4", "d8h4", mate(-3), mate(-1))!!
        assertEquals(MoveLabel.BEST, blackMates.label)

        // Black is getting mated in 3, and gets mated in 1 after the move: both are lost,
        // so the win-probability loss is tiny and the label stays Good.
        val blackLostFaster = classifyMove(2, "g8f6", "g7g6", mate(3), mate(1))!!
        assertEquals(MoveLabel.GOOD, blackLostFaster.label)

        // Black is winning with mate in 3, but plays a move that lets White mate in 1: Blunder.
        val blackBlunder = classifyMove(2, "g8f6", "g7g6", mate(-3), mate(1))!!
        assertEquals(MoveLabel.BLUNDER, blackBlunder.label)
        assertTrue("Black loses nearly all winning chances: ${blackBlunder.loss}", blackBlunder.loss > 0.99)
    }

    @Test
    fun aSmallChangeInADecidedPositionIsNotAMistake() {
        // The same 150 centipawn drop is a Mistake in a balanced position...
        val balanced = classifyMove(1, "e2e4", "d2d4", cp(0), cp(-150))!!
        assertEquals(MoveLabel.MISTAKE, balanced.label)

        // ...but only a Good move when White is already winning by a lot.
        val whiteWinning = classifyMove(1, "e2e4", "d2d4", cp(1500), cp(1200))!!
        assertEquals(MoveLabel.GOOD, whiteWinning.label)
        assertTrue(whiteWinning.loss * 100.0 < MoveLabelThresholds.INACCURACY_PERCENT)

        // The same for Black when Black is already winning by a lot.
        val blackWinning = classifyMove(2, "e7e5", "c7c5", cp(-1500), cp(-1200))!!
        assertEquals(MoveLabel.GOOD, blackWinning.label)
        assertTrue(blackWinning.loss * 100.0 < MoveLabelThresholds.INACCURACY_PERCENT)
    }

    @Test
    fun theMoverSideIsFlippedOnEveryPly() {
        // A blunder drops the mover's own win probability, whichever color moves.
        val blunders = listOf(
            1 to (cp(0) to cp(-500)), // White blunders: White's chances drop.
            2 to (cp(0) to cp(500)), // Black blunders: White's chances rise.
            3 to (cp(0) to cp(-500)),
            4 to (cp(0) to cp(500)),
        )
        for ((ply, scores) in blunders) {
            val verdict = classifyMove(ply, "played", "best", scores.first, scores.second)!!
            assertEquals("Ply $ply is a blunder", MoveLabel.BLUNDER, verdict.label)
            assertEquals("Ply $ply loss", 0.363, verdict.loss, 0.001)
            assertEquals("Ply $ply loss percent", 36, verdict.lossPercent)
        }

        // A move that raises the mover's win probability is never a mistake.
        val goodMoves = listOf(
            1 to (cp(0) to cp(500)), // White improves.
            2 to (cp(0) to cp(-500)), // Black improves.
        )
        for ((ply, scores) in goodMoves) {
            val verdict = classifyMove(ply, "played", "best", scores.first, scores.second)!!
            assertEquals("Ply $ply is good", MoveLabel.GOOD, verdict.label)
            assertEquals("Ply $ply loss", 0.0, verdict.loss, 1e-9)
        }
    }

    @Test
    fun storedLabelKeysRoundTrip() {
        MoveLabel.entries.forEach { label ->
            assertEquals(label, MoveLabel.fromStored(label.stored))
        }
        assertNull(MoveLabel.fromStored(null))
        assertNull(MoveLabel.fromStored("???"))
        assertTrue(MoveLabel.MISTAKE.showsBestMove)
        assertTrue(MoveLabel.BLUNDER.showsBestMove)
        assertEquals(false, MoveLabel.INACCURACY.showsBestMove)
        assertEquals(false, MoveLabel.GOOD.showsBestMove)
        assertEquals(false, MoveLabel.BEST.showsBestMove)
    }

    @Test
    fun labelsUseKidsAndAdultStringResources() {
        MoveLabel.entries.forEach { label ->
            assertNotEquals(
                "Kids and Adult labels are separate strings for $label",
                moveLabelText(label, kids = false),
                moveLabelText(label, kids = true),
            )
        }
        assertEquals(R.string.review_label_blunder, moveLabelText(MoveLabel.BLUNDER, kids = false))
        assertEquals(R.string.review_label_blunder_kids, moveLabelText(MoveLabel.BLUNDER, kids = true))
    }
}
