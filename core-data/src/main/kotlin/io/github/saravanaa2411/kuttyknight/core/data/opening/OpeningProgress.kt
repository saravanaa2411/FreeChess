package io.github.saravanaa2411.kuttyknight.core.data.opening

/**
 * Stored spaced repetition state of one opening line.
 *
 * [stage] is the number of remembered completions in a row, capped at 4. [dueDay] and
 * [lastDay] are day numbers (days since 1970, UTC). [learned] is true after the first
 * remembered completion. A missed or hinted attempt is due again the same day and does not
 * set [learned].
 */
data class OpeningProgress(
    val lineId: String,
    val stage: Int = 0,
    val dueDay: Long,
    val lastDay: Long,
    val rememberedCount: Int = 0,
    val missedCount: Int = 0,
    val learned: Boolean = false,
)

/** The spacing between remembered reviews: 1, 3, 7, then 14 days. */
object OpeningSchedule {

    /** The next due day after a remembered review, for each stage. */
    val INTERVAL_DAYS: LongArray = longArrayOf(1L, 3L, 7L, 14L)

    /** True when the line is new or its due day is today or earlier. */
    fun isDue(progress: OpeningProgress?, today: Long): Boolean =
        progress == null || progress.dueDay <= today

    /**
     * The progress after one practice attempt on [today].
     *
     * A remembered attempt moves one step on: 1, 3, 7, then 14 days again. Any other
     * attempt, from a hint, a wrong move or a book move outside the line, is due again the
     * same day and resets the stage. It never sets [OpeningProgress.learned] for a new line.
     */
    fun record(
        existing: OpeningProgress?,
        lineId: String,
        remembered: Boolean,
        today: Long,
    ): OpeningProgress {
        val old = existing ?: OpeningProgress(lineId = lineId, dueDay = today, lastDay = today)
        if (!remembered) {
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
            rememberedCount = old.rememberedCount + 1,
            learned = true,
        )
    }
}
