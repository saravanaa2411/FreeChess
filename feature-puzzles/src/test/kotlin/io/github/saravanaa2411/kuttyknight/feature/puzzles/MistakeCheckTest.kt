package io.github.saravanaa2411.kuttyknight.feature.puzzles

import io.github.saravanaa2411.kuttyknight.core.engine.AnalysisLine
import io.github.saravanaa2411.kuttyknight.core.engine.AnalysisScore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Exact check rules: top 3, within 5 win-probability points, skip when unclear or forced. */
class MistakeCheckTest {

    private val start = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"

    private fun line(rank: Int, move: String, cp: Int?, mate: Int? = null) = AnalysisLine(
        rank = rank,
        firstMove = move,
        pv = listOf(move),
        score = when {
            mate != null -> AnalysisScore.Mate(mate)
            cp != null -> AnalysisScore.Centipawns(cp)
            else -> null
        },
        depth = 16,
    )

    @Test
    fun acceptsTheBestMoveWhenOnlyItIsWithinFivePoints() {
        val lines = listOf(
            line(1, "e2e4", cp = 0),
            line(2, "d2d4", cp = -600),
            line(3, "g1f3", cp = -600),
        )
        val result = evaluateMistakeCheck(start, "a2a3", lines, legalMoveCount = 20)
        assertEquals(MistakeCheck.Accepted(listOf("e2e4"), "e2e4"), result)
    }

    @Test
    fun acceptsEveryLineWithinFiveWinProbabilityPoints() {
        // For White, best cp 60 -> 55.5%. cp 30 -> 52.7% (2.8 points away), cp -200 -> 32.4%.
        val lines = listOf(
            line(1, "e2e4", cp = 60),
            line(2, "d2d4", cp = 30),
            line(3, "g1f3", cp = -200),
        )
        val result = evaluateMistakeCheck(start, "a2a3", lines, legalMoveCount = 20)
        assertEquals(MistakeCheck.Accepted(listOf("e2e4", "d2d4"), "e2e4"), result)
    }

    @Test
    fun skipWhenAllThreeLinesQualify() {
        val lines = listOf(
            line(1, "e2e4", cp = 0),
            line(2, "d2d4", cp = 0),
            line(3, "g1f3", cp = 0),
        )
        assertEquals(
            MistakeCheck.Skipped,
            evaluateMistakeCheck(start, "a2a3", lines, legalMoveCount = 20),
        )
    }

    @Test
    fun skipWhenMyOldMoveStillQualifies() {
        val lines = listOf(
            line(1, "e2e4", cp = 60),
            line(2, "d2d4", cp = 30),
            line(3, "g1f3", cp = -200),
        )
        assertEquals(
            MistakeCheck.Skipped,
            evaluateMistakeCheck(start, "d2d4", lines, legalMoveCount = 20),
        )
    }

    @Test
    fun skipWhenOnlyOneMoveIsLegalOrWhenLinesAreMissing() {
        val lines = listOf(line(1, "e2e4", cp = 0))
        assertEquals(
            MistakeCheck.Skipped,
            evaluateMistakeCheck(start, "a2a3", lines, legalMoveCount = 1),
        )
        assertTrue(
            evaluateMistakeCheck(start, "a2a3", emptyList(), legalMoveCount = 20) is MistakeCheck.Skipped,
        )
        assertEquals(
            MistakeCheck.Skipped,
            evaluateMistakeCheck(start, "a2a3", listOf(line(1, "e2e4", cp = null)), 20),
        )
    }

    @Test
    fun mateLinesCountAsWinsAndBlackWinProbabilityIsFlipped() {
        val whiteLines = listOf(
            line(1, "d1d8", cp = null, mate = 1),
            line(2, "a1a8", cp = 600),
            line(3, "d1d7", cp = 600),
        )
        assertEquals(
            MistakeCheck.Accepted(listOf("d1d8"), "d1d8"),
            evaluateMistakeCheck(start, "a2a3", whiteLines, 20),
        )
        // Black to move: a score good for White is bad for the mover; the mover's best is the
        // lowest White chance. These lines keep only the best for Black.
        val blackFen = start.replace(" w ", " b ")
        val blackLines = listOf(
            line(1, "e7e5", cp = 0),
            line(2, "d7d5", cp = 0),
            line(3, "c7c5", cp = 0),
        )
        assertEquals(
            MistakeCheck.Skipped,
            evaluateMistakeCheck(blackFen, "a7a6", blackLines, 20),
        )
    }
}
