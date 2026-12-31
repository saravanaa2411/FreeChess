package io.github.saravanaa2411.kuttyknight.core.engine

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

    /** True while a search is waiting for "stop" or [answerNow]. */
    val isWaitingForAnswer: Boolean
        get() = waitingForStop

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

    /**
     * When set, gives the "info" lines for each search instead of [infoLines].
     * The argument is the FEN sent with the last "position" command, or "startpos".
     */
    @Volatile
    var infoLinesForPosition: ((String) -> List<String>)? = null

    /** Searches after this many finish normally wait for "stop", like a long search. */
    @Volatile
    var searchesBeforeHanging: Int = Int.MAX_VALUE

    private var searchCount = 0
    private var lastPosition: String = "startpos"

    /** The last line of each search. */
    @Volatile
    var bestMoveLine: String = "bestmove e2e4 ponder c7c5"

    /**
     * When set, gives the last line of each search instead of [bestMoveLine].
     * The argument is the FEN sent with the last "position" command, or "startpos".
     */
    @Volatile
    var bestMoveLineForPosition: ((String) -> String?)? = null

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
            line == "stop" -> handleStop()

            line.startsWith("position") -> {
                lastPosition = line.removePrefix("position").trim().removePrefix("fen").trim()
            }

            line.startsWith("go") -> handleGo()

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

    /** Lets a search that waits for "stop" finish now, without a "stop" command. */
    @Synchronized
    fun answerNow() {
        if (waitingForStop) {
            waitingForStop = false
            finishSearch()
        }
    }

    @Synchronized
    private fun handleGo() {
        searchCount++
        if (waitForStop || searchCount > searchesBeforeHanging) {
            waitingForStop = true
        } else {
            finishSearch()
        }
    }

    @Synchronized
    private fun handleStop() {
        if (waitingForStop) {
            waitingForStop = false
            finishSearch()
        }
    }

    /** Commands that start with [prefix]. */
    fun commands(prefix: String): List<String> = written.filter { it.startsWith(prefix) }

    private fun finishSearch() {
        val lines = infoLinesForPosition?.invoke(lastPosition) ?: infoLines
        lines.forEach { output += it }
        output += bestMoveLineForPosition?.invoke(lastPosition) ?: bestMoveLine
    }
}
