package io.github.saravanaa2411.chessteacher.feature.review

import io.github.saravanaa2411.chessteacher.core.chess.Color
import io.github.saravanaa2411.chessteacher.core.data.review.ReviewPly
import io.github.saravanaa2411.chessteacher.core.data.review.ReviewScore
import io.github.saravanaa2411.chessteacher.core.engine.uci.UciScores
import kotlin.math.exp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReviewStatsTest {

    private fun verdict(label: MoveLabel, loss: Double) = MoveVerdict(label, loss)

    private fun cp(value: Int) = ReviewScore(isMate = false, value = value)

    @Test
    fun moveAccuracyFollowsTheLichessCurve() {
        // The constants are in one table.
        assertEquals(103.1668, AccuracyTable.CURVE_SCALE, 0.0)
        assertEquals(0.04354, AccuracyTable.CURVE_DECAY, 0.0)
        assertEquals(-3.1669, AccuracyTable.CURVE_OFFSET, 0.0)
        assertEquals(1.0, AccuracyTable.UNCERTAINTY_BONUS, 0.0)

        // Lichess: a 10-point loss scores about 64%, a 20-point loss about 41%.
        assertEquals(100.0, moveAccuracyPercent(0.0), 1e-9)
        assertEquals("A move that gains chances scores 100", 100.0, moveAccuracyPercent(-3.0), 1e-9)
        assertEquals(80.82, moveAccuracyPercent(5.0), 0.01)
        assertEquals(64.58, moveAccuracyPercent(10.0), 0.01)
        assertEquals(41.02, moveAccuracyPercent(20.0), 0.01)
        assertTrue("A 20-point loss scores far under 80", moveAccuracyPercent(20.0) < 50.0)
        assertEquals("The curve never goes below 0", 0.0, moveAccuracyPercent(100.0), 1e-9)
        assertEquals(0.0, moveAccuracyPercent(500.0), 1e-9)
        // The curve is not linear: 20 points is far below 80%.
        assertTrue(moveAccuracyPercent(20.0) < 100.0 * (1.0 - 0.20) - 30.0)
    }

    @Test
    fun gameAccuracyIsTheCombinedAverageOfTheMoves() {
        // A perfect game: every move loses nothing, so both sides score 100.
        val perfect = List(8) { verdict(MoveLabel.BEST, 0.0) }
        val flat = List(9) { 50.0 }
        assertEquals(ReviewAccuracy(white = 100, black = 100), accuracyOf(perfect, flat))

        // Same input, same output.
        assertEquals(accuracyOf(perfect, flat), accuracyOf(perfect, flat))

        // One White blunder (0.5 loss) makes White clearly lower than Black's 100.
        val blundered = listOf(verdict(MoveLabel.BLUNDER, 0.5)) + List(7) { verdict(MoveLabel.BEST, 0.0) }
        val withBlunder = accuracyOf(blundered, flat)
        assertEquals(100, withBlunder.black)
        assertTrue("A side with one blunder: ${withBlunder.white}", withBlunder.white!! < 70)
        assertTrue(withBlunder.white!! < withBlunder.black!!)

        // A 20-point loss (0.20) scores 41 for that side, far under 80.
        assertEquals(
            ReviewAccuracy(white = 41, black = null),
            accuracyOf(listOf(verdict(MoveLabel.BLUNDER, 0.20)), listOf(50.0, 50.0)),
        )

        // Moves without a label do not count; a side with no move has no accuracy.
        assertEquals(ReviewAccuracy(null, null), accuracyOf(emptyList(), listOf(50.0)))
        assertEquals(ReviewAccuracy(null, null), accuracyOf(listOf(verdict(MoveLabel.BEST, 0.0)), emptyList()))
        assertEquals(
            ReviewAccuracy(white = 100, black = null),
            accuracyOf(listOf(verdict(MoveLabel.BEST, 0.0)), listOf(50.0, 50.0)),
        )
        assertEquals(
            ReviewAccuracy(white = null, black = 100),
            accuracyOf(listOf(null, verdict(MoveLabel.BEST, 0.0)), listOf(50.0, 50.0, 50.0)),
        )
    }

    @Test
    fun keyMomentsAreTheMistakesAndBlundersInMoveOrder() {
        val verdicts = listOf(
            verdict(MoveLabel.BEST, 0.0), // ply 1 White
            verdict(MoveLabel.GOOD, 0.01), // ply 2 Black
            verdict(MoveLabel.MISTAKE, 0.25), // ply 3 White
            verdict(MoveLabel.INACCURACY, 0.12), // ply 4 Black
            verdict(MoveLabel.BLUNDER, 0.40), // ply 5 White
            verdict(MoveLabel.BLUNDER, 0.55), // ply 6 Black
            null, // ply 7: no label
        )
        assertEquals(
            listOf(
                KeyMoment(3, Color.WHITE, MoveLabel.MISTAKE, 25),
                KeyMoment(5, Color.WHITE, MoveLabel.BLUNDER, 40),
                KeyMoment(6, Color.BLACK, MoveLabel.BLUNDER, 55),
            ),
            keyMomentsOf(verdicts),
        )
        assertEquals(emptyList<KeyMoment>(), keyMomentsOf(listOf(verdict(MoveLabel.BEST, 0.0))))
    }

    @Test
    fun evalGraphAndItsDescriptionText() {
        val loss = 0.5 - UciScores.winProbabilityForWhite(-600)
        val plies = listOf(
            ReviewPly(1L, "normal", 1, "f0", "e2e4", "d2d4", cp(0), cp(-600), "blunder"),
            ReviewPly(1L, "normal", 2, "f1", "e7e5", "e7e5", cp(-600), cp(0), "best"),
            ReviewPly(1L, "normal", 3, "f2", "g1f3", "g1f3", cp(0), cp(0), "best"),
        )
        val verdicts = listOf(
            MoveVerdict(MoveLabel.BLUNDER, loss),
            MoveVerdict(MoveLabel.BEST, 0.0),
            MoveVerdict(MoveLabel.BEST, 0.0),
        )

        val graph = buildEvalGraph(plies, verdicts, 3)!!
        assertEquals(4, graph.points.size)
        assertEquals(0.5, graph.points[0].whiteWin, 1e-12)
        assertEquals(UciScores.winProbabilityForWhite(-600), graph.points[1].whiteWin, 1e-12)
        assertEquals(0.5, graph.points[2].whiteWin, 1e-12)
        assertEquals(0.5, graph.points[3].whiteWin, 1e-12)

        val summary = graph.summary
        assertEquals(3, summary.moves)
        assertEquals(50, summary.startPercent)
        assertEquals(50, summary.endPercent)
        assertEquals(50, summary.highPercent)
        assertEquals(10, summary.lowPercent)
        val swing = summary.biggestSwing!!
        assertEquals(KeyMoment(1, Color.WHITE, MoveLabel.BLUNDER, 40), swing)

        val text = evalGraphDescription(summary, whiteWord = "White", blackWord = "Black") { label ->
            "Word:${label.stored}"
        }
        assertEquals(
            "Win chance graph for 3 moves. White starts at 50% and ends at 50%. " +
                "Highest 50%, lowest 10%. Biggest change after move 1, White: Word:blunder, loss 40%.",
            text,
        )

        // The description of a game without a swing has no biggest-change sentence.
        val calm = summary.copy(biggestSwing = null)
        assertEquals(
            "Win chance graph for 3 moves. White starts at 50% and ends at 50%. " +
                "Highest 50%, lowest 10%.",
            evalGraphDescription(calm, whiteWord = "White", blackWord = "Black") { it.stored },
        )
    }

    @Test
    fun evalGraphCarriesScoresOverGapsAndSkipsMissingData() {
        // Ply 1 has a score before only: position 1 keeps the score of position 0.
        val gap = buildEvalGraph(
            listOf(ReviewPly(1L, "normal", 1, "f0", "e2e4", null, cp(100), null, null)),
            listOf(null),
            1,
        )!!
        assertEquals(2, gap.points.size)
        assertEquals(UciScores.winProbabilityForWhite(100), gap.points[0].whiteWin, 1e-12)
        assertEquals(UciScores.winProbabilityForWhite(100), gap.points[1].whiteWin, 1e-12)
        assertNull(gap.summary.biggestSwing)

        // A move with no win-probability loss makes no biggest swing.
        val plies = listOf(
            ReviewPly(1L, "normal", 1, "f0", "e2e4", "e2e4", cp(0), cp(0), "best"),
        )
        val flat = buildEvalGraph(plies, listOf(verdict(MoveLabel.BEST, 0.0)), 1)!!
        assertNull(flat.summary.biggestSwing)

        assertNull(buildEvalGraph(emptyList(), emptyList(), 3))
        assertNull(buildEvalGraph(plies, listOf(null), 0))
    }
}
