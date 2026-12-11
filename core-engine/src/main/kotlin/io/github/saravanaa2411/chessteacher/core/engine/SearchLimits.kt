package io.github.saravanaa2411.chessteacher.core.engine

/**
 * How long or how deep the engine may search.
 *
 * Set at least one value: [depth], [moveTimeMs] or [nodes].
 */
data class SearchLimits(
    /** Search depth in plies. */
    val depth: Int? = null,
    /** Time for this move, in milliseconds. */
    val moveTimeMs: Long? = null,
    /** Stop after this many nodes. */
    val nodes: Long? = null,
) {
    init {
        require(depth != null || moveTimeMs != null || nodes != null) {
            "Set at least one limit: depth, moveTimeMs or nodes"
        }
        require(depth == null || depth > 0) { "depth must be 1 or more" }
        require(moveTimeMs == null || moveTimeMs > 0) { "moveTimeMs must be 1 or more" }
        require(nodes == null || nodes > 0) { "nodes must be 1 or more" }
    }

    /** The UCI command for these limits, for example "go depth 10". */
    fun toGoCommand(): String = buildString {
        append("go")
        depth?.let { append(" depth ").append(it) }
        moveTimeMs?.let { append(" movetime ").append(it) }
        nodes?.let { append(" nodes ").append(it) }
    }

    companion object {
        fun depth(depth: Int): SearchLimits = SearchLimits(depth = depth)
    }
}
