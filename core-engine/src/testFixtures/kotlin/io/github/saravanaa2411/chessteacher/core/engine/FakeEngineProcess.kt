package io.github.saravanaa2411.chessteacher.core.engine

import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * A fake engine for tests. It answers like Stockfish, but it never starts a
 * real program.
 */
class FakeEngineProcess : EngineProcess {

    /** Every command the manager sent, in order. */
    val written = CopyOnWriteArrayList<String>()

    private val output = LinkedBlockingQueue<String>()

    @Volatile
    private var alive = false

    @Volatile
    private var waitingForStop = false

    /** When true, "go" is answered only after the manager sends "stop". */
    @Volatile
    var waitForStop: Boolean = false

    /** When true, [start] fails, as a broken binary would. */
    @Volatile
    var failStart: Boolean = false

    /** Lines sent before "readyok", like the late output of an earlier search. */
    @Volatile
    var staleLinesBeforeReady: List<String> = emptyList()

    /** The "info" lines sent before every "bestmove". */
    @Volatile
    var infoLines: List<String> = listOf(
        "info depth 1 seldepth 1 multipv 1 score cp 10 nodes 10 nps 1000 hashfull 0 tbhits 0 time 1 pv e2e4",
    )

    /** The last line of each search. */
    @Volatile
    var bestMoveLine: String = "bestmove e2e4 ponder c7c5"

    val isAliveNow: Boolean
        get() = alive

    override val isAlive: Boolean
        get() = alive

    override fun start() {
        if (failStart) throw EngineException("The fake engine cannot start")
        alive = true
    }

    override fun writeLine(line: String) {
        written += line
        if (!alive) throw EngineException("Engine is not running")
        when {
            line == "uci" -> output += "uciok"
            line == "isready" -> {
                staleLinesBeforeReady.forEach { output += it }
                output += "readyok"
            }
            line == "stop" -> {
                if (waitingForStop) {
                    waitingForStop = false
                    finishSearch()
                }
            }

            line.startsWith("go") -> {
                if (waitForStop) waitingForStop = true else finishSearch()
            }

            line == "quit" -> die()
        }
    }

    override fun readLine(timeoutMillis: Long): String? {
        if (!alive) return null
        return output.poll(timeoutMillis, TimeUnit.MILLISECONDS)
    }

    override fun stop() {
        alive = false
        output.clear()
    }

    /** Simulates a crash: the program ends and the output stops. */
    fun die() {
        alive = false
        waitingForStop = false
        output.clear()
    }

    /** Commands that start with [prefix]. */
    fun commands(prefix: String): List<String> = written.filter { it.startsWith(prefix) }

    private fun finishSearch() {
        infoLines.forEach { output += it }
        output += bestMoveLine
    }
}
