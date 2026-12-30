package io.github.saravanaa2411.kuttyknight.core.data.opening

/** Opening trainer progress with spaced repetition. [today] uses a UTC day number. */
interface OpeningProgressRepository {

    /** The day number of now. */
    suspend fun today(): Long

    /** All stored line progress. */
    suspend fun all(): List<OpeningProgress>

    /** Stores the result of one practice attempt and returns the new progress. */
    suspend fun record(lineId: String, remembered: Boolean): OpeningProgress
}

/** Stores nothing. Used as a default in tests that do not use the opening trainer. */
object EmptyOpeningProgressRepository : OpeningProgressRepository {

    override suspend fun today(): Long = RoomOpeningProgressRepository.dayOf(System.currentTimeMillis())

    override suspend fun all(): List<OpeningProgress> = emptyList()

    override suspend fun record(lineId: String, remembered: Boolean): OpeningProgress =
        OpeningSchedule.record(null, lineId, remembered, today())
}

/**
 * The [OpeningProgressRepository] on top of Room. [clock] gives the time in milliseconds,
 * for tests with a fake clock. Days are counted in UTC from 1970.
 */
class RoomOpeningProgressRepository(
    private val dao: OpeningProgressDao,
    private val clock: () -> Long = System::currentTimeMillis,
) : OpeningProgressRepository {

    override suspend fun today(): Long = dayOf(clock())

    override suspend fun all(): List<OpeningProgress> = dao.all().map { it.toModel() }

    override suspend fun record(lineId: String, remembered: Boolean): OpeningProgress {
        val existing = dao.progress(lineId)?.toModel()
        val updated = OpeningSchedule.record(existing, lineId, remembered, today())
        dao.upsert(updated.toEntity())
        return updated
    }

    companion object {
        const val MILLIS_PER_DAY: Long = 86_400_000L

        /** The UTC day number of [millis]. */
        fun dayOf(millis: Long): Long = Math.floorDiv(millis, MILLIS_PER_DAY)
    }
}

private fun OpeningProgressEntity.toModel(): OpeningProgress = OpeningProgress(
    lineId = lineId,
    stage = stage,
    dueDay = dueDay,
    lastDay = lastDay,
    rememberedCount = rememberedCount,
    missedCount = missedCount,
    learned = learned,
)

private fun OpeningProgress.toEntity(): OpeningProgressEntity = OpeningProgressEntity(
    lineId = lineId,
    stage = stage,
    dueDay = dueDay,
    lastDay = lastDay,
    rememberedCount = rememberedCount,
    missedCount = missedCount,
    learned = learned,
)
