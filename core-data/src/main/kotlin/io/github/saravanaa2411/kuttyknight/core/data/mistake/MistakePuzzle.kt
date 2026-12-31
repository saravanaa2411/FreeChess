package io.github.saravanaa2411.kuttyknight.core.data.mistake

/** Where one mistake puzzle is in the engine check. */
enum class MistakeCheckState(val stored: String) {
    /** Found in a saved review, not checked with the engine yet. */
    PENDING("pending"),
    /** Checked and accepted: it has a clear answer. */
    ACCEPTED("accepted"),
    /** Checked and skipped: no clear answer, my old move qualifies, or forced. */
    SKIPPED("skipped");

    companion object {
        fun fromStored(text: String?): MistakeCheckState? =
            entries.firstOrNull { it.stored == text }
    }
}

/**
 * One position from my own reviewed games where I played a Mistake or a Blunder.
 *
 * [id] is the position key (board, side to move, castling, legal en passant), so the same
 * position is stored only once. [fen] is the position before my move. [playedMove] is my old
 * move in UCI text and [playedSan] is the same move in SAN for the screen. [acceptedMoves]
 * are the engine moves accepted as a solution, best first; it is empty until checked.
 */
data class MistakePuzzle(
    val id: String,
    val gameId: Long,
    val ply: Int,
    val fen: String,
    val playedMove: String,
    val playedSan: String,
    val bestMove: String? = null,
    val acceptedMoves: List<String> = emptyList(),
    val checkState: MistakeCheckState = MistakeCheckState.PENDING,
)

/**
 * Stored spaced repetition state of one mistake puzzle.
 *
 * [stage] is the number of solved reviews in a row, capped at 4. [dueDay] and [lastDay] are
 * days since 1970, UTC. A missed puzzle is due again the same day and resets the stage.
 */
data class MistakeProgress(
    val mistakeId: String,
    val stage: Int = 0,
    val dueDay: Long,
    val lastDay: Long,
    val solvedCount: Int = 0,
    val missedCount: Int = 0,
)

/** Spacing between solved mistake reviews: 1, 3, 7, then 14 days. */
object MistakeSchedule {

    val INTERVAL_DAYS: LongArray = longArrayOf(1L, 3L, 7L, 14L)

    /** True when the puzzle is new or its due day is today or earlier. */
    fun isDue(progress: MistakeProgress?, today: Long): Boolean =
        progress == null || progress.dueDay <= today

    /**
     * The progress after one attempt on [today]. A solved attempt moves one step on:
     * 1, 3, 7, then 14 days again. A missed attempt is due again the same day and resets
     * the stage to 0.
     */
    fun record(
        existing: MistakeProgress?,
        mistakeId: String,
        solved: Boolean,
        today: Long,
    ): MistakeProgress {
        val old = existing ?: MistakeProgress(mistakeId = mistakeId, dueDay = today, lastDay = today)
        if (!solved) {
            return old.copy(
                stage = 0,
                dueDay = today,
                lastDay = today,
                missedCount = old.missedCount + 1,
            )
        }
        val interval = INTERVAL_DAYS[old.stage.coerceIn(0, INTERVAL_DAYS.lastIndex)]
        return old.copy(
            stage = (old.stage + 1).coerceAtMost(4),
            dueDay = today + interval,
            lastDay = today,
            solvedCount = old.solvedCount + 1,
        )
    }
}
