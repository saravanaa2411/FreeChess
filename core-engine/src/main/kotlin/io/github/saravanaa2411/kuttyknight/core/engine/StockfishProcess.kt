package io.github.saravanaa2411.kuttyknight.core.engine

import java.io.File
import java.io.PrintWriter
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * A real Stockfish program, started from a file.
 *
 * The binary must be executable. On Android that means it comes from
 * `nativeLibraryDir` as `libstockfish.so`.
 */
class StockfishProcess(
    private val binaryPath: String,
    private val stopWaitMillis: Long = 2_000,
) : EngineProcess {

    private val lines = LinkedBlockingQueue<String>()

    @Volatile
    private var process: Process? = null

    @Volatile
    private var input: PrintWriter? = null

    @Volatile
    private var readerDone: Boolean = true

    override val isAlive: Boolean
        get() = process?.isAlive == true && !readerDone

    // Process.pid() needs Android 16 (API 37.2). Read the hidden field on older phones.
    override val pid: Long?
        get() = process?.let { running ->
            runCatching { running.pid() }.getOrElse {
                runCatching {
                    val field = running.javaClass.getDeclaredField("pid")
                    field.isAccessible = true
                    field.getInt(running).toLong()
                }.getOrNull()
            }
        }

    override fun start() {
        if (process != null) return
        val binary = File(binaryPath)
        if (!binary.isFile) throw EngineException("Engine binary not found: $binaryPath")
        if (!binary.canExecute()) throw EngineException("Engine binary is not executable: $binaryPath")

        val started = try {
            ProcessBuilder(binary.absolutePath)
                .redirectErrorStream(true)
                .start()
        } catch (e: Exception) {
            throw EngineException("Cannot start $binaryPath", e)
        }

        lines.clear()
        process = started
        EngineProcessCounter.started()
        input = PrintWriter(started.outputStream.bufferedWriter())
        readerDone = false
        Thread({ readOutput(started) }, "stockfish-reader").apply {
            isDaemon = true
            start()
        }
    }

    override fun writeLine(line: String) {
        val writer = input ?: throw EngineException("Engine is not running")
        try {
            writer.println(line)
            writer.flush()
        } catch (e: Exception) {
            throw EngineException("Cannot write \"$line\" to the engine", e)
        }
    }

    override fun readLine(timeoutMillis: Long): String? {
        if (readerDone && lines.isEmpty()) return null
        return lines.poll(timeoutMillis, TimeUnit.MILLISECONDS)
    }

    override fun stop() {
        val running = process ?: return
        process = null
        EngineProcessCounter.stopped()

        runCatching { input?.close() }
        input = null

        // The program should exit by itself. Kill it when it does not.
        if (!running.waitFor(stopWaitMillis, TimeUnit.MILLISECONDS)) {
            running.destroyForcibly()
        }
        readerDone = true
    }

    private fun readOutput(running: Process) {
        try {
            running.inputStream.bufferedReader().useLines { seq ->
                for (line in seq) lines.put(line)
            }
        } catch (ignored: Exception) {
            // The stream closed after the program stopped.
        } finally {
            readerDone = true
        }
    }
}
