package io.github.saravanaa2411.chessteacher.core.engine.uci

/**
 * The values of one "info" line. Every field is optional, because the engine
 * sends different sets of fields at different depths.
 */
data class UciInfo(
    val depth: Int? = null,
    val selDepth: Int? = null,
    /** 1 or more. More than 1 means the engine reports several best lines. */
    val multipv: Int? = null,
    val score: UciScore? = null,
    /** True when the score is only a lower bound. */
    val lowerBound: Boolean = false,
    /** True when the score is only an upper bound. */
    val upperBound: Boolean = false,
    val nodes: Long? = null,
    val nps: Long? = null,
    /** How full the hash table is, in per mille (0-1000). */
    val hashFull: Int? = null,
    val tbhits: Long? = null,
    val timeMillis: Long? = null,
    /** The best line, as UCI moves. Empty when the line has no "pv". */
    val pv: List<String> = emptyList(),
)
