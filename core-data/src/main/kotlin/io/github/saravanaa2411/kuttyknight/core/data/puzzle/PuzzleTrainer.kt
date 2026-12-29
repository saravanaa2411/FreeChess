package io.github.saravanaa2411.kuttyknight.core.data.puzzle

import kotlin.random.Random

/**
 * Picks the next puzzle for the player and stores the attempts.
 *
 * The pool is every bundled puzzle with a rating in the range around the player rating.
 * A puzzle is not picked again until every puzzle in that pool was attempted. An unfinished
 * attempt is picked up again after an app restart, so its rating state stays.
 */
class PuzzleTrainer(
    private val puzzles: PuzzleRepository,
    private val progress: PuzzleProgressRepository,
    private val random: Random = Random.Default,
) {

    /**
     * The next puzzle: the unfinished attempt when there is one, else a puzzle from the
     * player rating pool. Returns null when the pool is empty.
     */
    suspend fun nextPuzzle(): Puzzle? {
        val active = progress.session()
        if (active != null && !active.finished) {
            puzzles.puzzle(active.puzzleId)?.let { return it }
        }
        val player = progress.player()
        val range = PuzzleSelection.ratingRange(player.rating)
        val candidates = puzzles.puzzlesByRating(
            minRating = range.first,
            maxRating = range.last,
            limit = Int.MAX_VALUE,
        )
        val lastAttempts = progress.allProgress().associate { it.puzzleId to it.lastAttemptAt }
        val chosen = PuzzleSelection.choose(candidates, lastAttempts, random) ?: return null
        progress.startSession(chosen.id)
        return chosen
    }

    /** Marks a hint in the current attempt; the attempt is then not rated. */
    suspend fun markHinted(puzzle: Puzzle): PuzzleSession? = progress.markHinted(puzzle.id)

    /** Records the first wrong move as a rated fail at once. Later wrong moves do nothing. */
    suspend fun recordWrongMove(puzzle: Puzzle): PuzzleAttemptOutcome? =
        progress.recordFail(puzzle.id, puzzle.rating)

    /** Shows the solution: records a rated fail when nothing was recorded yet, and ends the attempt. */
    suspend fun showSolution(puzzle: Puzzle): PuzzleAttemptOutcome? {
        val outcome = progress.recordFail(puzzle.id, puzzle.rating)
        progress.finishSession(puzzle.id)
        return outcome
    }

    /** Records the solve. It is rated only for a first-try solve without a hint. */
    suspend fun recordSolve(puzzle: Puzzle): PuzzleAttemptOutcome? =
        progress.recordSolve(puzzle.id, puzzle.rating)

    /** Ends the current attempt of [puzzle]; the next puzzle starts a new attempt. */
    suspend fun finishPuzzle(puzzle: Puzzle) {
        progress.finishSession(puzzle.id)
    }
}
