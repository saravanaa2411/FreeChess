package io.github.saravanaa2411.chessteacher.core.engine

import io.github.saravanaa2411.chessteacher.core.engine.uci.UciScores
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Feeds the real Stockfish 19 transcript saved in stockfish19_real.txt through the
 * analysis API. The transcript has one PV line per depth and no "multipv" token, so the
 * API must return the one line that exists.
 */
class PositionAnalysisGoldenTest {

    /** An engine that answers with the saved transcript lines instead of a real search. */
    private class RealTranscriptEngine(transcript: List<String>) : EngineProcess {

        private val output = LinkedBlockingQueue<String>()
        private val searchLines = transcript.drop(transcript.indexOf("readyok") + 1)
        private val bestMoveLine = searchLines.last()
        private var alive = false

        override val isAlive: Boolean
            get() = alive

        override fun start() {
            alive = true
        }

        override fun writeLine(line: String) {
            if (!alive) throw EngineException("Engine is not running")
            when {
                line == "uci" -> output += "uciok"
                line == "isready" -> output += "readyok"
                line.startsWith("go") -> searchLines.forEach { output += it }
                line == "stop" -> output += bestMoveLine
                line == "quit" -> alive = false
            }
        }

        override fun readLine(timeoutMillis: Long): String? {
            if (!alive && output.isEmpty()) return null
            return output.poll(timeoutMillis, TimeUnit.MILLISECONDS)
        }

        override fun stop() {
            alive = false
            output.clear()
        }
    }

    private fun transcriptLines(): List<String> {
        val stream = javaClass.classLoader!!.getResourceAsStream("stockfish19_real.txt")
        assertNotNull(stream, "Test resource stockfish19_real.txt is missing")
        return stream.bufferedReader().use { it.readLines() }.filter { it.isNotBlank() }
    }

    @Test
    fun realStockfishOutputGivesBestMoveAndScore() = runTest {
        val engine = RealTranscriptEngine(transcriptLines())
        var tick = 0L
        val manager = EngineManager(
            createProcess = { engine },
            ioDispatcher = StandardTestDispatcher(testScheduler),
            clock = { tick += 200; tick },
        )
        manager.start()

        val updates = manager.analyzePosition(
            AnalysisRequest(
                fen = "startpos",
                limits = SearchLimits(depth = 10),
                lines = 3,
            ),
        ).toList()

        val progress = updates.filterIsInstance<AnalysisUpdate.Progress>()
        assertTrue(progress.isNotEmpty(), "No progress updates")
        assertEquals(1, progress.first().depth)
        assertTrue(progress.all { it.lines.isNotEmpty() })
        assertEquals(10, progress.last().depth)
        val depths = progress.map { it.depth }
        assertEquals(depths.sorted(), depths, "Depths went backwards: $depths")

        val done = assertIs<AnalysisUpdate.Done>(updates.last())
        assertEquals(PositionFlag.NONE, done.flag)
        assertEquals("e2e4", done.bestMove)
        val line = done.lines.single()
        assertEquals(1, line.rank)
        assertEquals("e2e4", line.firstMove)
        assertEquals(AnalysisScore.Centipawns(31), line.score)
        assertEquals(10, line.depth)
        assertEquals(
            listOf("e2e4", "c7c5", "g1f3", "b8c6", "d2d4", "c5d4", "f3d4", "g8f6"),
            line.pv,
        )
        assertEquals(
            UciScores.winProbabilityForWhite(31),
            line.winProbabilityForWhite!!,
            1e-12,
        )
        manager.stop()
    }
}
