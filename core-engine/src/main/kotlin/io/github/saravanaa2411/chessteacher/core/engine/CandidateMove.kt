package io.github.saravanaa2411.chessteacher.core.engine

/**
 * One of the top lines of a MultiPV search.
 *
 * [scoreCp] is in centipawns from the side to move and is null for a mate score. [mateIn] is
 * the mate distance: positive when the side to move mates in that many moves, negative when
 * it gets mated, and null when there is no mate.
 */
data class CandidateMove(
    val uci: String,
    val scoreCp: Int? = null,
    val mateIn: Int? = null,
    val depth: Int = 0,
    val pv: List<String> = emptyList(),
) {
    /** True when the side to move has a forced mate. */
    val isMateForUs: Boolean get() = mateIn != null && mateIn > 0

    /** True when the side to move gets mated. */
    val isMated: Boolean get() = mateIn != null && mateIn < 0

    /**
     * One number for comparisons: bigger is better. A mate for us beats any score, and any
     * score beats getting mated. A faster mate is better, and a slower loss is better.
     */
    val strength: Int
        get() = when {
            isMateForUs -> MATE_SCORE - mateIn!!
            isMated -> -MATE_SCORE - mateIn!!
            else -> scoreCp ?: 0
        }

    companion object {
        private const val MATE_SCORE = 1_000_000
    }
}
