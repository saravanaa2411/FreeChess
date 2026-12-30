package io.github.saravanaa2411.kuttyknight.core.data.puzzle

import kotlin.random.Random

/**
 * Picks the next puzzle for the player and stores the attempts.
 *
 * Each mode has its own pool and its own unfinished attempt:
 * - Normal: every bundled puzzle with a rating in the range around the player rating.
 * - Theme: puzzles with the chosen Lichess theme in that rating range.
 * - Daily: the puzzle for today's local date, the same all day and chosen offline.
 *
 * A puzzle is not picked again until every puzzle in that pool was attempted. An unfinished
 * attempt is picked up again after an app restart, so its rating state stays.
 */
class PuzzleTrainer(
    private val puzzles: PuzzleRepository,
    private val progress: PuzzleProgressRepository,
    private val random: Random = Random.Default,
) {

    /**
     * The next puzzle for [mode]. Theme practice needs [theme]. Returns the unfinished
     * attempt of that mode when there is one, else a puzzle from the mode's pool. Null when
     * the pool is empty or, for theme practice, when no theme is given.
     */
    suspend fun nextPuzzle(
        mode: PuzzleMode = PuzzleMode.NORMAL,
        theme: PuzzleTheme? = null,
    ): Puzzle? = when (mode) {
        PuzzleMode.NORMAL -> nextNormal()
        PuzzleMode.THEME -> nextTheme(theme)
        PuzzleMode.DAILY -> nextDaily()
    }

    private suspend fun nextNormal(): Puzzle? {
        val active = progress.session(PuzzleMode.NORMAL)
        if (active != null && !active.finished) {
            puzzles.puzzle(active.puzzleId)?.let { return it }
        }
        val range = PuzzleSelection.ratingRange(progress.player().rating)
        val candidates = puzzles.puzzlesByRating(
            minRating = range.first,
            maxRating = range.last,
            limit = Int.MAX_VALUE,
        )
        val chosen = choose(candidates) ?: return null
        progress.startSession(chosen.id, PuzzleMode.NORMAL)
        return chosen
    }

    private suspend fun nextTheme(theme: PuzzleTheme?): Puzzle? {
        if (theme == null) return null
        val active = progress.session(PuzzleMode.THEME)
        if (active != null && !active.finished && active.theme == theme.lichessTheme) {
            puzzles.puzzle(active.puzzleId)?.let { return it }
        }
        val range = PuzzleSelection.ratingRange(progress.player().rating)
        val candidates = puzzles.puzzlesByTheme(
            theme = theme.lichessTheme,
            minRating = range.first,
            maxRating = range.last,
            limit = Int.MAX_VALUE,
        )
        val chosen = choose(candidates) ?: return null
        progress.startSession(chosen.id, PuzzleMode.THEME, theme = theme.lichessTheme)
        return chosen
    }

    private suspend fun nextDaily(): Puzzle? {
        val count = puzzles.count()
        if (count <= 0) return null
        val index = DailyPuzzle.indexFor(progress.today(), count)
        val daily = puzzles.puzzleAt(index) ?: return null
        val active = progress.session(PuzzleMode.DAILY)
        if (active == null || active.puzzleId != daily.id) {
            progress.startSession(daily.id, PuzzleMode.DAILY)
        }
        return daily
    }

    private suspend fun choose(candidates: List<Puzzle>): Puzzle? {
        if (candidates.isEmpty()) return null
        val lastAttempts = progress.allProgress().associate { it.puzzleId to it.lastAttemptAt }
        return PuzzleSelection.choose(candidates, lastAttempts, random)
    }

    /** The theme list with the number of solved puzzles for each theme. */
    suspend fun themeSummaries(): List<PuzzleThemeSummary> {
        val solvedIds = progress.allProgress()
            .filter { it.solved > 0 }
            .map { it.puzzleId }
        val counts = IntArray(PuzzleTheme.entries.size)
        for (id in solvedIds) {
            val puzzle = puzzles.puzzle(id) ?: continue
            for ((index, theme) in PuzzleTheme.entries.withIndex()) {
                if (theme.lichessTheme in puzzle.themes) counts[index]++
            }
        }
        return PuzzleTheme.entries.mapIndexed { index, theme ->
            PuzzleThemeSummary(theme = theme, solved = counts[index])
        }
    }

    /** Marks a hint in the current attempt of [mode]; a rated attempt is then not rated. */
    suspend fun markHinted(puzzle: Puzzle, mode: PuzzleMode = PuzzleMode.NORMAL): PuzzleSession? =
        progress.markHinted(puzzle.id, mode)

    /** Records the first wrong move as a rated fail at once. Later wrong moves do nothing. */
    suspend fun recordWrongMove(
        puzzle: Puzzle,
        mode: PuzzleMode = PuzzleMode.NORMAL,
    ): PuzzleAttemptOutcome? = progress.recordFail(puzzle.id, puzzle.rating, mode)

    /** Shows the solution: records a rated fail when nothing was recorded yet, and ends the attempt. */
    suspend fun showSolution(
        puzzle: Puzzle,
        mode: PuzzleMode = PuzzleMode.NORMAL,
    ): PuzzleAttemptOutcome? {
        val outcome = progress.recordFail(puzzle.id, puzzle.rating, mode)
        progress.finishSession(puzzle.id, mode)
        return outcome
    }

    /** Records the solve. It is rated only for a first-try solve without a hint in the rated modes. */
    suspend fun recordSolve(
        puzzle: Puzzle,
        mode: PuzzleMode = PuzzleMode.NORMAL,
    ): PuzzleAttemptOutcome? = progress.recordSolve(puzzle.id, puzzle.rating, mode)

    /** Ends the current attempt of [puzzle] in [mode]; the next puzzle starts a new attempt. */
    suspend fun finishPuzzle(puzzle: Puzzle, mode: PuzzleMode = PuzzleMode.NORMAL) {
        progress.finishSession(puzzle.id, mode)
    }
}
