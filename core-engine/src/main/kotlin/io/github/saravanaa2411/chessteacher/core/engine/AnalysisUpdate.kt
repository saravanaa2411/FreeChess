package io.github.saravanaa2411.chessteacher.core.engine

/** What a position is, besides a normal engine search. */
enum class PositionFlag {
    /** A normal position: the engine searched it. */
    NONE,

    /** Checkmate: the side to move is mated. No search runs. */
    MATED,

    /** Stalemate: the side to move has no legal move. No search runs. */
    STALEMATE,

    /** Only one legal move: that move is the answer and no search runs. */
    FORCED,
}

/** One update from [EngineManager.analyzePosition]. */
sealed interface AnalysisUpdate {

    /** The search is running. */
    data class Progress(
        val depth: Int,
        val nodes: Long,
        val nodesPerSecond: Long,
        /** The lines known so far, in rank order. */
        val lines: List<AnalysisLine>,
    ) : AnalysisUpdate

    /** The search is finished or needs no search. [lines] are in rank order. */
    data class Done(
        val lines: List<AnalysisLine>,
        /** The move the engine picked, in UCI text. Null when there is no move. */
        val bestMove: String?,
        val flag: PositionFlag = PositionFlag.NONE,
    ) : AnalysisUpdate

    /** The search could not run or stopped with a problem. [message] is a short text. */
    data class Failed(val message: String) : AnalysisUpdate
}
