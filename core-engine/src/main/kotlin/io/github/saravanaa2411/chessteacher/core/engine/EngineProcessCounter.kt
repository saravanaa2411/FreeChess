package io.github.saravanaa2411.chessteacher.core.engine

import java.util.concurrent.atomic.AtomicInteger

/**
 * Counts the real engine programs alive in this app.
 *
 * Every Stockfish process holds a large network in memory, so the app must never keep two.
 * The Engine test screen shows this number in debug builds.
 */
object EngineProcessCounter {

    private val alive = AtomicInteger(0)

    /** The number of engine programs that are running now. */
    val count: Int get() = alive.get()

    internal fun started() {
        alive.incrementAndGet()
    }

    internal fun stopped() {
        alive.updateAndGet { current -> if (current > 0) current - 1 else 0 }
    }
}
