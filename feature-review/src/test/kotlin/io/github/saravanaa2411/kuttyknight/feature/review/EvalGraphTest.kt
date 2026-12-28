package io.github.saravanaa2411.kuttyknight.feature.review

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EvalGraphTest {

    private fun graph(vararg wins: Double): EvalGraph {
        val points = wins.mapIndexed { ply, win -> EvalPoint(ply, win) }
        return EvalGraph(
            points = points,
            summary = EvalGraphSummary(
                moves = wins.size - 1,
                startPercent = 50,
                endPercent = 50,
                highPercent = 50,
                lowPercent = 50,
                biggestSwing = null,
            ),
        )
    }

    @Test
    fun graphHeightIsFixedInEveryState() {
        assertEquals(72, EVAL_GRAPH_HEIGHT_DP)
        assertEquals(40, EVAL_DETAILS_HEIGHT_DP)
        val small = graph(0.5, 0.4, 0.9, 0.5)
        val long = graph(*DoubleArray(151) { i -> if (i % 2 == 0) 0.5 else 0.2 })
        val verdicts = listOf(
            MoveVerdict(MoveLabel.BEST, 0.0),
            MoveVerdict(MoveLabel.BLUNDER, 0.4),
            MoveVerdict(MoveLabel.MISTAKE, 0.2),
        )
        val states = listOf(
            evalGraphLayout(small, emptyList(), selectedPly = -1), // no selection
            evalGraphLayout(small, verdicts, selectedPly = 1), // labelled move selected
            evalGraphLayout(small, verdicts, selectedPly = 2), // blunder selected
            evalGraphLayout(small, listOf(null, null, null), selectedPly = 3), // long text / no label
            evalGraphLayout(long, emptyList(), selectedPly = 150), // long game
        )
        for (layout in states) {
            assertEquals("The graph height never changes", EVAL_GRAPH_HEIGHT_DP, layout.heightDp)
        }
        // The dot layout only differs in the selected flag, never in the fixed height.
        assertTrue(states.all { it.heightDp == states.first().heightDp })
    }

    @Test
    fun everyMoveOfBothPlayersHasADotAtItsPlyAndWinChance() {
        val g = graph(0.5, 0.25, 0.75, 1.0, 0.0)
        val verdicts = listOf(
            MoveVerdict(MoveLabel.GOOD, 0.01),
            MoveVerdict(MoveLabel.BLUNDER, 0.4),
            MoveVerdict(MoveLabel.MISTAKE, 0.2),
            MoveVerdict(MoveLabel.BEST, 0.0),
        )

        val layout = evalGraphLayout(g, verdicts, selectedPly = 2)

        // One dot per move, not for the start position.
        assertEquals(listOf(1, 2, 3, 4), layout.dots.map { it.ply })
        assertEquals(4, layout.dots.size)
        // White moves are odd plies, Black moves are even plies.
        assertEquals(listOf(true, false, true, false), layout.dots.map { it.white })
        // Positions along the width: ply / last ply. Height: 1 - win chance.
        val last = 4f
        for (dot in layout.dots) {
            assertEquals(dot.ply / last, dot.xFraction, 1e-6f)
        }
        assertEquals(1.0 - 0.25, layout.dots[0].yFraction.toDouble(), 1e-6)
        assertEquals(1.0 - 0.75, layout.dots[1].yFraction.toDouble(), 1e-6)
        assertEquals(1.0 - 1.0, layout.dots[2].yFraction.toDouble(), 1e-6)
        assertEquals(1.0 - 0.0, layout.dots[3].yFraction.toDouble(), 1e-6)
        // Shapes: circle for Good, diamond for Blunder, square for Mistake, circle for Best.
        assertEquals(
            listOf(EvalDotShape.CIRCLE, EvalDotShape.DIAMOND, EvalDotShape.SQUARE, EvalDotShape.CIRCLE),
            layout.dots.map { it.shape },
        )
        // Only the selected move dot is selected.
        assertEquals(listOf(false, true, false, false), layout.dots.map { it.selected })
    }

    @Test
    fun mistakeAndBlunderDifferByShapeNotOnlyByColor() {
        val circle = evalDotShape(MoveLabel.GOOD)
        val square = evalDotShape(MoveLabel.MISTAKE)
        val diamond = evalDotShape(MoveLabel.BLUNDER)
        assertNotEquals(circle, square)
        assertNotEquals(circle, diamond)
        assertNotEquals(square, diamond)
        assertEquals(circle, evalDotShape(MoveLabel.BEST))
        assertEquals(circle, evalDotShape(MoveLabel.INACCURACY))
        assertEquals(circle, evalDotShape(null))
    }

    @Test
    fun tappingTheGraphSelectsTheNearestMove() {
        val lastPly = 80
        // Anywhere in the graph is touch area, wider than the dot.
        assertEquals(1, nearestMovePly(0f, lastPly))
        assertEquals(1, nearestMovePly(-0.5f, lastPly))
        assertEquals(1, nearestMovePly(0.004f, lastPly))
        assertEquals(40, nearestMovePly(0.5f, lastPly))
        assertEquals(40, nearestMovePly(0.505f, lastPly))
        assertEquals(39, nearestMovePly(0.49f, lastPly))
        assertEquals(80, nearestMovePly(1f, lastPly))
        assertEquals(80, nearestMovePly(2f, lastPly))
        assertEquals(80, nearestMovePly(0.999f, lastPly))
        // A game with one move, and a game with very many moves.
        assertEquals(1, nearestMovePly(0.5f, 1))
        assertEquals(1, nearestMovePly(0f, 0))
        assertEquals(150, nearestMovePly(0.5f, 300))
        // The selected move is always a move (1 or more), never the start position.
        for (step in 0..20) {
            assertTrue(nearestMovePly(step / 20f, lastPly) in 1..lastPly)
        }
    }

    @Test
    fun longGamesGetSmallerDotsThatDoNotOverlap() {
        val width = 1080f
        val base = 6f
        val shortGame = evalDotRadiusPx(width, 40, base)
        val longGame = evalDotRadiusPx(width, 160, base)
        assertEquals(base, shortGame, 1e-6f)
        assertTrue("A long game has smaller dots", longGame < shortGame)
        // Two dots never overlap: the diameter is under the distance between moves.
        assertTrue(2f * longGame < width / 160f)
        assertTrue(2f * shortGame < width / 40f)
        // No width or ply value gives a dot bigger than the base radius.
        assertEquals(base, evalDotRadiusPx(0f, 40, base), 1e-6f)
        assertEquals(base, evalDotRadiusPx(width, 0, base), 1e-6f)
        assertFalse(evalDotRadiusPx(width, 200, base) >= base)
    }
}
