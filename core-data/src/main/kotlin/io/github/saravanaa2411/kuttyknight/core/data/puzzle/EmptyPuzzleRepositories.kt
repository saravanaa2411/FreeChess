package io.github.saravanaa2411.kuttyknight.core.data.puzzle

/** A puzzle repository with no puzzles. Used as a default in tests and when no data is wired. */
object EmptyPuzzleRepository : PuzzleRepository {

    override suspend fun count(): Int = 0

    override suspend fun puzzle(id: String): Puzzle? = null

    override suspend fun puzzleAt(index: Int): Puzzle? = null

    override suspend fun puzzlesByRating(
        minRating: Int,
        maxRating: Int,
        limit: Int,
        offset: Int,
    ): List<Puzzle> = emptyList()

    override suspend fun puzzlesByTheme(
        theme: String,
        minRating: Int,
        maxRating: Int,
        limit: Int,
        offset: Int,
    ): List<Puzzle> = emptyList()

    override suspend fun themeNames(): List<String> = emptyList()
}

/** A progress repository that stores nothing. Used as a default in tests and when no data is wired. */
object EmptyPuzzleProgressRepository : PuzzleProgressRepository {

    override suspend fun player(): PuzzlePlayer =
        PuzzlePlayer(PuzzleRating.START_RATING, 0, 0, 0)

    override suspend fun today(): Long = 0L

    override suspend fun progress(puzzleId: String): PuzzleProgress? = null

    override suspend fun allProgress(): List<PuzzleProgress> = emptyList()

    override suspend fun session(mode: PuzzleMode): PuzzleSession? = null

    override suspend fun startSession(
        puzzleId: String,
        mode: PuzzleMode,
        theme: String?,
    ): PuzzleSession = PuzzleSession(
        mode = mode,
        puzzleId = puzzleId,
        theme = theme,
        failed = false,
        hinted = false,
        finished = false,
        solved = false,
    )

    override suspend fun markHinted(puzzleId: String, mode: PuzzleMode): PuzzleSession? = null

    override suspend fun recordFail(
        puzzleId: String,
        puzzleRating: Int,
        mode: PuzzleMode,
    ): PuzzleAttemptOutcome? = null

    override suspend fun recordSolve(
        puzzleId: String,
        puzzleRating: Int,
        mode: PuzzleMode,
    ): PuzzleAttemptOutcome? = null

    override suspend fun finishSession(puzzleId: String, mode: PuzzleMode) = Unit
}
