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
import org.junit.Test

/**
 * Feeds the real Stockfish 19 transcript saved in review_golden.txt through the game
 * review. The game is Scholar's mate: 1. e4 e5 2. Bc4 Nc6 3. Qh5 Nf6?? 4. Qxf7#.
 * The labels are checked on the real engine numbers.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ReviewGoldenTest {

    /** One searched position of the transcript: its info lines and its bestmove line. */
    private data class RecordedPosition(val infoLines: List<String>, val bestMoveLine: String?)

    private fun recordedPositions(): List<RecordedPosition> {
        val stream = javaClass.classLoader!!.getResourceAsStream("review_golden.txt")
        assertNotNull("Test resource review_golden.txt is missing", stream)
        val sections = mutableListOf<RecordedPosition>()
        var infos = mutableListOf<String>()
        var best: String? = null
        fun finish() {
            if (infos.isNotEmpty() || best != null) {
                sections += RecordedPosition(infos.toList(), best)
                infos = mutableListOf()
                best = null
            }
        }
        stream.bufferedReader().use { reader ->
            reader.forEachLine { raw ->
                val line = raw.trim()
                when {
                    line.startsWith("# position") -> finish()
                    line.startsWith("info ") -> infos += line
                    line.startsWith("bestmove") -> best = line
                }
            }
        }
        finish()
        return sections
    }

    @Test
    fun recordedRealGameOutputGivesTheExpectedLabels() {
        val pgn = GameState.startPosition().apply {
            listOf("e2e4", "e7e5", "f1c4", "b8c6", "d1h5", "g8f6", "h5f7").forEach { makeMoveUci(it) }
        }.toPgn()
        val positions = reviewPositions(pgn)!!
        assertEquals(7, positions.moveCount)
        // Positions 0 to 6 are searched; position 7 is checkmate, so the engine skips it.
        val recorded = recordedPositions()
        assertEquals(7, recorded.size)
        val byFen = positions.fens.take(7).zip(recorded).toMap()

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
    }
}
