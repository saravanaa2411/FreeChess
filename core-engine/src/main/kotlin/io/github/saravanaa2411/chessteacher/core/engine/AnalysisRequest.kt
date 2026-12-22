package io.github.saravanaa2411.chessteacher.core.engine

/**
 * One position to analyse.
 *
 * [limits] must set [SearchLimits.depth] or [SearchLimits.moveTimeMs] (or both).
 * [lines] is how many top lines the engine reports: 1 to 3.
 */
data class AnalysisRequest(
    val fen: String,
    val limits: SearchLimits,
    val lines: Int = DEFAULT_LINES,
) {
    init {
        require(fen.isNotBlank()) { "fen must not be blank" }
        require(limits.depth != null || limits.moveTimeMs != null) {
            "limits must set depth or moveTimeMs"
        }
        require(lines in MIN_LINES..MAX_LINES) {
            "lines must be between $MIN_LINES and $MAX_LINES"
        }
    }

    companion object {
        /** The fewest lines an analysis can ask for. */
        const val MIN_LINES: Int = 1

        /** The most lines an analysis can ask for. */
        const val MAX_LINES: Int = 3

        /** The top lines an analysis asks for when the caller does not choose. */
        const val DEFAULT_LINES: Int = 3
    }
}
