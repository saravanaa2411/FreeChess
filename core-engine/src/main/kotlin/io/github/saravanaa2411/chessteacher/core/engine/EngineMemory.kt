package io.github.saravanaa2411.chessteacher.core.engine

/** The engine options the app sets at start. */
data class EngineOptions(
    /** Size of the engine hash table, in megabytes. */
    val hashMb: Int = EngineMemory.HASH_MB_MEDIUM,
    /** Search threads. One for play, so the phone stays cool. */
    val threads: Int = EngineMemory.PLAY_THREADS,
)

/**
 * The memory numbers for Stockfish, in one table.
 *
 * The engine hash table is RAM the engine keeps for its search. A phone with less RAM gets a
 * smaller table. One thread is enough for play and uses less power.
 */
object EngineMemory {

    private const val GIB: Long = 1024L * 1024L * 1024L
    private const val PAGE_BYTES: Long = 4096L

    /** Up to this much RAM, the phone counts as small. */
    const val SMALL_RAM_BYTES: Long = 3L * GIB

    /** Up to this much RAM, the phone counts as medium. */
    const val MEDIUM_RAM_BYTES: Long = 6L * GIB

    const val HASH_MB_SMALL: Int = 8
    const val HASH_MB_MEDIUM: Int = 16
    const val HASH_MB_LARGE: Int = 32

    /** Threads for play. */
    const val PLAY_THREADS: Int = 1

    /**
     * Threads for a game review: up to half the cores of the device, never less than one.
     * Play keeps one thread, so the phone stays cool.
     */
    fun reviewThreads(cores: Int): Int = (cores.coerceAtLeast(1) / 2).coerceAtLeast(1).coerceAtMost(cores.coerceAtLeast(1))

    /** The hash size for a device with [totalMemoryBytes] of RAM. */
    fun hashMbFor(totalMemoryBytes: Long): Int = when {
        totalMemoryBytes <= SMALL_RAM_BYTES -> HASH_MB_SMALL
        totalMemoryBytes <= MEDIUM_RAM_BYTES -> HASH_MB_MEDIUM
        else -> HASH_MB_LARGE
    }

    /** The engine options for a device with [totalMemoryBytes] of RAM. */
    fun optionsFor(totalMemoryBytes: Long): EngineOptions =
        EngineOptions(hashMb = hashMbFor(totalMemoryBytes), threads = PLAY_THREADS)

    /**
     * The resident memory of the process [pid] in bytes, or null when the system does not tell.
     * Reads the second field of `/proc/<pid>/statm`, in pages of 4 KiB.
     */
    fun residentBytes(pid: Long): Long? = runCatching {
        val text = java.io.File("/proc/$pid/statm").readText().trim()
        val pages = text.split(' ').getOrNull(1)?.toLongOrNull() ?: return null
        pages * PAGE_BYTES
    }.getOrNull()
}
