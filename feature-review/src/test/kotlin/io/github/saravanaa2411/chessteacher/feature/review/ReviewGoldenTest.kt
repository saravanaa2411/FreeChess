package io.github.saravanaa2411.chessteacher.feature.review

import io.github.saravanaa2411.chessteacher.core.chess.GameState
import io.github.saravanaa2411.chessteacher.core.data.review.ReviewScore
import io.github.saravanaa2411.chessteacher.core.engine.EngineManager
import io.github.saravanaa2411.chessteacher.core.engine.FakeEngineProcess
import io.github.saravanaa2411.chessteacher.core.engine.uci.UciScore
import io.github.saravanaa2411.chessteacher.core.engine.uci.UciScores
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Feeds the real Stockfish 19 transcripts saved in the test resources through the game
 * review. The labels, scores and accuracy are checked on the real engine numbers.
 *
 * - review_golden.txt: Scholar's mate, 1. e4 e5 2. Bc4 Nc6 3. Qh5 Nf6?? 4. Qxf7# (7 plies).
 * - review_golden_long.txt: a real 35-ply game with a clear blunder and a missed mate.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ReviewGoldenTest {

    /** One searched position of a transcript: its number, info lines and bestmove line. */
    private data class RecordedPosition(
        val position: Int,
        val infoLines: List<String>,
        val bestMoveLine: String?,
    )

    private fun recordedPositions(resource: String): List<RecordedPosition> {
        val stream = javaClass.classLoader!!.getResourceAsStream(resource)
        assertNotNull("Test resource $resource is missing", stream)
        val sections = mutableListOf<RecordedPosition>()
        var position = -1
        var infos = mutableListOf<String>()
        var best: String? = null
        fun finish() {
            if (position >= 0) {
                sections += RecordedPosition(position, infos.toList(), best)
                infos = mutableListOf()
                best = null
            }
        }
        stream.bufferedReader().use { reader ->
            reader.forEachLine { raw ->
                val line = raw.trim()
                when {
                    line.startsWith("# position ") -> {
                        finish()
                        position = line.removePrefix("# position ").trim().toIntOrNull() ?: -1
                    }
                    line.startsWith("info ") -> infos += line
                    line.startsWith("bestmove") -> best = line
                }
            }
        }
        finish()
        return sections
    }

    /** Runs the real transcript through the review with a fake engine that replays it. */
    private fun reviewRecorded(pgn: String, resource: String): InMemoryReviewRepository {
        val positions = reviewPositions(pgn)!!
        val recorded = recordedPositions(resource)
        val byFen = recorded.associateBy { positions.fens[it.position] }
        val fake = FakeEngineProcess()
        fake.infoLinesForPosition = { fen -> byFen[fen]?.infoLines ?: emptyList() }
        fake.bestMoveLineForPosition = { fen -> byFen[fen]?.bestMoveLine }
        val manager = EngineManager(
            createProcess = { fake },
            ioDispatcher = UnconfinedTestDispatcher(),
            handshakeTimeoutMillis = 2_000,
            searchTimeoutMillis = 5_000,
        )
        val repository = InMemoryReviewRepository()
        runBlocking {
            manager.start()
            ReviewRunner(manager, repository).run(1L, pgn, ReviewSpeed.NORMAL) { _, _, _ -> }
            manager.stop()
        }
        return repository
    }

    @Test
    fun recordedRealGameOutputGivesTheExpectedLabels() {
        val pgn = GameState.startPosition().apply {
            listOf("e2e4", "e7e5", "f1c4", "b8c6", "d1h5", "g8f6", "h5f7").forEach { makeMoveUci(it) }
        }.toPgn()
        val positions = reviewPositions(pgn)!!
        assertEquals(7, positions.moveCount)
        // Positions 0 to 6 are searched; position 7 is checkmate, so the engine skips it.
        val recorded = recordedPositions("review_golden.txt")
        assertEquals(7, recorded.size)
        val repository = reviewRecorded(pgn, "review_golden.txt")

        val saved = runBlocking { repository.load(1L, "normal") }!!
        assertEquals(7, saved.plies.size)
        assertEquals(
            listOf("best", "good", "good", "good", "good", "blunder", "best"),
            saved.plies.map { it.label },
        )

        // Real numbers, White's point of view: start position +32, then +25 after 1. e4
        // (the engine gave -25 for Black to move).
        val first = saved.plies[0]
        assertEquals("e2e4", first.playedMove)
        assertEquals("e2e4", first.bestMove)
        assertEquals(ReviewScore(isMate = false, value = 32), first.scoreBefore)
        assertEquals(ReviewScore(isMate = false, value = 25), first.scoreAfter)

        // 2. Bc4 was not the engine's first choice (2. Nf3), but only a Good move.
        val bishop = saved.plies[2]
        assertEquals("f1c4", bishop.playedMove)
        assertEquals("g1f3", bishop.bestMove)
        assertEquals("good", bishop.label)

        // 3...Nf6?? is the blunder: best was 3...g6, and White then mates in 1.
        val blunder = saved.plies[5]
        assertEquals(6, blunder.ply)
        assertEquals("g8f6", blunder.playedMove)
        assertEquals("g7g6", blunder.bestMove)
        assertEquals(ReviewScore(isMate = false, value = -40), blunder.scoreBefore)
        assertEquals(ReviewScore(isMate = true, value = 1), blunder.scoreAfter)
        assertEquals("blunder", blunder.label)

        val verdict = classifyMove(6, "g8f6", "g7g6", blunder.scoreBefore, blunder.scoreAfter)!!
        assertEquals(MoveLabel.BLUNDER, verdict.label)
        // Before the blunder Black wins about 53.7% of the time; after it, never.
        val blackBefore = 1.0 - UciScores.winProbabilityForWhite(-40)
        val blackAfter = 1.0 - UciScores.winProbabilityForWhite(UciScore.Mate(1), whiteToMove = true)!!
        assertEquals(blackBefore - blackAfter, verdict.loss, 1e-9)
        assertEquals(54, verdict.lossPercent)

        // 4. Qxf7# finishes a mated position: mate for White, and the best move.
        val mate = saved.plies[6]
        assertEquals("h5f7", mate.playedMove)
        assertEquals("h5f7", mate.bestMove)
        assertEquals(ReviewScore(isMate = true, value = 1), mate.scoreAfter)
        assertEquals("best", mate.label)

        // Every non-best move of this game loses less than 5 points, so the stricter Lichess
        // thresholds give the same labels as before: no move becomes an Inaccuracy.
        val verdicts = saved.plies.map { ply ->
            classifyMove(ply.ply, ply.playedMove, ply.bestMove, ply.scoreBefore, ply.scoreAfter)
        }
        val losses = verdicts.map { it?.lossPercent }
        assertEquals(listOf(1, 1, 4, 2, 5, 54, 0), losses)
        // 3. Qh5 lost 4.9 points, just under the 5-point Inaccuracy limit: still a Good move.
        assertEquals(MoveLabel.GOOD, verdicts[4]!!.label)
        assertTrue(verdicts[4]!!.loss * 100.0 < MoveLabelThresholds.INACCURACY_PERCENT)
    }

    @Test
    fun recordedLongRealGameGivesTheExpectedLabelsAndAMissedMate() {
        // Lichess hyperbullet game NgxdBxO7, 2026.06.13: penguingim1 vs narci_omererdem.
        // 1. e4 e5 2. Bc4 Qf6 3. Qh5 c6 4. d4 b5 5. dxe5 Qxf2+ 6. Kxf2 bxc4 7. Nf3 g6
        // 8. Qh4 h5 9. Bd2 f6 10. Ba5 fxe5 11. Qd8+ Kf7 12. Rf1 Bc5+ 13. Ke2 Bb4 14. Nxe5+
        // Ke6 15. Nxg6 Bxa5 16. Nf8+ Ke5 17. Qg5+ Kd4 18. Rd1+ Kxe4 19. Ng6 (White won on time).
        val ucis = listOf(
            "e2e4", "e7e5", "f1c4", "d8f6", "d1h5", "c7c6", "d2d4", "b7b5",
            "d4e5", "f6f2", "e1f2", "b5c4", "g1f3", "g7g6", "h5h4", "h7h5",
            "c1d2", "f7f6", "d2a5", "f6e5", "h4d8", "e8f7", "h1f1", "f8c5",
            "f2e2", "c5b4", "f3e5", "f7e6", "e5g6", "b4a5", "g6f8", "e6e5",
            "d8g5", "e5d4", "f1d1", "d4e4", "f8g6",
        )
        val pgn = GameState.startPosition().apply { ucis.forEach { makeMoveUci(it) } }.toPgn()
        val positions = reviewPositions(pgn)!!
        assertEquals(37, positions.moveCount)
        // Positions 0 to 37 are searched, except position 21 (11...Kf7 is the only legal move).
        val recorded = recordedPositions("review_golden_long.txt")
        assertEquals(37, recorded.size)
        val repository = reviewRecorded(pgn, "review_golden_long.txt")

        val saved = runBlocking { repository.load(1L, "normal") }!!
        assertEquals(37, saved.plies.size)
        assertEquals(
            listOf(
                "best", "good", "good", "inaccuracy", "inaccuracy", "good", "good", "blunder",
                "best", "blunder", "best", "best", "good", "best", "best", "good",
                "good", "good", "good", "good", "best", "best", "good", "good",
                "good", "good", "best", "best", "good", "good", "good", "best",
                "good", "good", "good", "best", "good",
            ),
            saved.plies.map { it.label },
        )

        // 4...b5?? is a clear blunder: 15.7 points of win probability, a Blunder on the Lichess scale.
        val early = saved.plies[7]
        assertEquals("b7b5", early.playedMove)
        assertEquals("e5d4", early.bestMove)
        assertEquals(ReviewScore(isMate = false, value = 29), early.scoreBefore)
        assertEquals(ReviewScore(isMate = false, value = 209), early.scoreAfter)
        assertEquals("blunder", early.label)
        val earlyVerdict = classifyMove(8, "b7b5", "e5d4", early.scoreBefore, early.scoreAfter)!!
        assertEquals(MoveLabel.BLUNDER, earlyVerdict.label)
        assertEquals(16, earlyVerdict.lossPercent)

        // 5...Qxf2+?? is the bigger blunder: 27.3 points.
        val bigger = saved.plies[9]
        assertEquals("blunder", bigger.label)
        val biggerVerdict = classifyMove(10, "f6f2", "g7g6", bigger.scoreBefore, bigger.scoreAfter)!!
        assertEquals(MoveLabel.BLUNDER, biggerVerdict.label)
        assertEquals(27, biggerVerdict.lossPercent)

        // 11...Kf7 is the only legal move of its position: Best, with no score before.
        val forced = saved.plies[21]
        assertEquals("e8f7", forced.playedMove)
        assertEquals("e8f7", forced.bestMove)
        assertNull(forced.scoreBefore)
        assertEquals("best", forced.label)

        // 16.Nf8+ missed the mate: White had mate in 2 (16.Qe8), and the played move keeps only a
        // winning position. It is a small loss in win probability, so the label is Good.
        val missed = saved.plies[30]
        assertEquals("g6f8", missed.playedMove)
        assertEquals("d8e8", missed.bestMove)
        assertEquals(ReviewScore(isMate = true, value = 2), missed.scoreBefore)
        assertEquals(ReviewScore(isMate = false, value = 1319), missed.scoreAfter)
        assertEquals("good", missed.label)
        val missedVerdict = classifyMove(31, "g6f8", "d8e8", missed.scoreBefore, missed.scoreAfter)!!
        assertTrue("The missed mate loses under 1 point", missedVerdict.loss < 0.01)

        // Accuracy from the same numbers: White played almost all Best moves, Black blundered.
        val verdicts = saved.plies.map { ply ->
            classifyMove(ply.ply, ply.playedMove, ply.bestMove, ply.scoreBefore, ply.scoreAfter)
        }
        val graph = buildEvalGraph(saved.plies, verdicts, 37)!!
        val accuracy = accuracyOf(verdicts, graph.points.map { it.whiteWin * 100.0 })
        assertEquals(ReviewAccuracy(white = 96, black = 70), accuracy)
        assertEquals(
            listOf(8, 10),
            verdicts.mapIndexedNotNull { index, verdict ->
                if (verdict?.label?.showsBestMove == true) index + 1 else null
            },
        )
    }
}
