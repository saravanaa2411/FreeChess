package io.github.saravanaa2411.chessteacher.core.engine

import io.github.saravanaa2411.chessteacher.core.engine.uci.UciInfo

/** Keeps the newest engine line for each MultiPV rank of one search. */
internal class AnalysisCollector(
    private val whiteToMove: Boolean,
    private val maxLines: Int,
) {
    private val latest = sortedMapOf<Int, UciInfo>()

    /**
     * Stores [info] as the newest line for its rank.
     * Returns all lines in rank order, or null when the line is ignored.
     */
    fun accept(info: UciInfo): List<AnalysisLine>? {
        if (info.pv.isEmpty()) return null
        val rank = (info.multipv ?: 1).coerceAtLeast(1)
        if (rank > maxLines) return null
        latest[rank] = info
        return lines()
    }

    /** The newest lines, ordered by rank. */
    fun lines(): List<AnalysisLine> = latest.map { (rank, info) ->
        AnalysisLine(
            rank = rank,
            firstMove = info.pv.first(),
            pv = info.pv,
            score = info.score?.toAnalysisScore(whiteToMove),
            depth = info.depth ?: 0,
        )
    }
}
