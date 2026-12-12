package io.github.saravanaa2411.chessteacher.core.engine

/**
 * One engine program, seen as a stream of text lines.
 *
 * Every method blocks. The manager calls them on a background dispatcher.
 * Tests use a fake implementation.
 */
interface EngineProcess {

    /** True while the program runs. */
    val isAlive: Boolean

    /** The process id, when the system gives one. Null for a fake. */
    val pid: Long? get() = null

    /** Starts the program. Throws [EngineException] when it cannot start. */
    fun start()

    /** Writes one command line. Throws [EngineException] when the program is gone. */
    fun writeLine(line: String)

    /** Reads one output line. Null when the timeout passes or the program ended. */
    fun readLine(timeoutMillis: Long): String?

    /** Closes the program and frees the resources. Safe to call twice. */
    fun stop()
}

/** A problem with the engine itself: it cannot start, it died, or it went quiet. */
class EngineException(message: String, cause: Throwable? = null) : Exception(message, cause)
