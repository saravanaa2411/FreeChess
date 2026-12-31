package io.github.saravanaa2411.kuttyknight.core.data.mistake

/** Mistake puzzles from my own reviewed games, their engine check results and progress. */
interface MistakeRepository {

    /** Today as a UTC day number, from the repository clock. */
    suspend fun today(): Long

    /**
     * Finds candidate puzzles from saved games and their deepest saved review and stores
     * new ones as pending. Only my own Mistake and Blunder moves are used; imported games
     * are skipped and the same position is stored only once. Returns the number added.
     */
    suspend fun syncCandidates(): Int

    suspend fun all(): List<MistakePuzzle>

    suspend fun pending(): List<MistakePuzzle>

    suspend fun accepted(): List<MistakePuzzle>

    /** Stores an accepted check result with its accepted moves, best first. */
    suspend fun saveAccepted(id: String, acceptedMoves: List<String>, bestMove: String)

    /** Stores that the position was checked and skipped, so it is not checked again. */
    suspend fun saveSkipped(id: String)

    suspend fun progress(mistakeId: String): MistakeProgress?

    suspend fun allProgress(): List<MistakeProgress>

    /** Stores a solved or missed attempt and returns the new progress. */
    suspend fun record(mistakeId: String, solved: Boolean): MistakeProgress
}

/** Stores nothing. Used as a default in tests that do not use mistake puzzles. */
object EmptyMistakeRepository : MistakeRepository {

    private const val MILLIS_PER_DAY = 86_400_000L

    override suspend fun today(): Long = Math.floorDiv(System.currentTimeMillis(), MILLIS_PER_DAY)

    override suspend fun syncCandidates(): Int = 0

    override suspend fun all(): List<MistakePuzzle> = emptyList()

    override suspend fun pending(): List<MistakePuzzle> = emptyList()

    override suspend fun accepted(): List<MistakePuzzle> = emptyList()

    override suspend fun saveAccepted(id: String, acceptedMoves: List<String>, bestMove: String) = Unit

    override suspend fun saveSkipped(id: String) = Unit

    override suspend fun progress(mistakeId: String): MistakeProgress? = null

    override suspend fun allProgress(): List<MistakeProgress> = emptyList()

    override suspend fun record(mistakeId: String, solved: Boolean): MistakeProgress =
        MistakeSchedule.record(null, mistakeId, solved, today())
}
