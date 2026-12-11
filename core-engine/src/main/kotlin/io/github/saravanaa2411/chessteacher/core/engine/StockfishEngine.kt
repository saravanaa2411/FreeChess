package io.github.saravanaa2411.chessteacher.core.engine

import java.io.File
import java.io.PrintWriter
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/** What one engine test produced. */
data class EngineReply(
    /** Every raw line the engine printed, in order. */
    val lines: List<String>,
    /** First word after "bestmove", for example "e2e4". Null if the engine failed. */
    val bestMove: String?,
    /** Time from process start to bestmove, in milliseconds. */
    val elapsedMillis: Long,
    /** Full error text with the exception. Null when the test succeeded. */
    val error: String?,
)

/**
 * Starts a Stockfish binary, talks UCI to it, and stops it.
 *
 * Blocking. Call it from a background thread, never from the main thread.
 */
class StockfishEngine(
    private val binaryPath: String,
    private val startTimeoutMillis: Long = 10_000,
    private val searchTimeoutMillis: Long = 60_000,
) {

    fun run(depth: Int = 10, position: String = "startpos"): EngineReply {
        val startedAt = System.currentTimeMillis()
        val lines = mutableListOf<String>()
        val errors = StringBuilder()
        var process: Process? = null

        fun fail(message: String, cause: Throwable? = null): EngineReply {
            errors.append(message)
            cause?.let { errors.append("\n").append(it.stackTraceToString()) }
            return EngineReply(
                lines = lines.toList(),
                bestMove = null,
                elapsedMillis = System.currentTimeMillis() - startedAt,
                error = errors.toString(),
            )
        }

        try {
            val binary = File(binaryPath)
            if (!binary.isFile) return fail("Engine binary not found: $binaryPath")
            if (!binary.canExecute()) return fail("Engine binary is not executable: $binaryPath")

            val started = ProcessBuilder(binary.absolutePath)
                .redirectErrorStream(true)
                .start()
            process = started

            val input = PrintWriter(started.outputStream.bufferedWriter())
            val queue = LinkedBlockingQueue<String>()

            Thread {
                try {
                    started.inputStream.bufferedReader().useLines { seq ->
                        for (line in seq) {
                            synchronized(lines) { lines.add(line) }
                            queue.put(line)
                        }
                    }
                } catch (ignored: Exception) {
                    // Stream closed after the process stopped.
                }
            }.apply {
                isDaemon = true
                name = "stockfish-reader"
                start()
            }

            fun send(command: String) {
                input.println(command)
                input.flush()
            }

            fun awaitLine(timeoutMillis: Long, matches: (String) -> Boolean): String? {
                val deadline = System.currentTimeMillis() + timeoutMillis
                while (true) {
                    val left = deadline - System.currentTimeMillis()
                    if (left <= 0) return null
                    val line = queue.poll(left, TimeUnit.MILLISECONDS) ?: return null
                    if (matches(line)) return line
                }
            }

            send("uci")
            if (awaitLine(startTimeoutMillis) { it.trim() == "uciok" } == null) {
                return fail("No \"uciok\" from the engine within $startTimeoutMillis ms")
            }

            send("isready")
            if (awaitLine(startTimeoutMillis) { it.trim() == "readyok" } == null) {
                return fail("No \"readyok\" from the engine within $startTimeoutMillis ms")
            }

            send("position $position")
            send("go depth $depth")
            val bestLine = awaitLine(searchTimeoutMillis) { it.startsWith("bestmove") }
                ?: return fail("No \"bestmove\" from the engine within $searchTimeoutMillis ms")

            return EngineReply(
                lines = synchronized(lines) { lines.toList() },
                bestMove = bestLine.trim().split(" ").getOrNull(1),
                elapsedMillis = System.currentTimeMillis() - startedAt,
                error = null,
            )
        } catch (e: Exception) {
            return fail("Engine test failed", e)
        } finally {
            runCatching { process?.outputStream?.close() }
            process?.let {
                it.destroy()
                if (!it.waitFor(2, TimeUnit.SECONDS)) it.destroyForcibly()
            }
        }
    }
}
