package io.github.saravanaa2411.kuttyknight.core.data.puzzle

/**
 * One bundled Lichess puzzle, after its setup move.
 *
 * The Lichess CSV gives the FEN before the opponent's setup move, and the first move in its
 * move list is that opponent move. This model stores the position after the setup move:
 * - [fen] is the position with the solver to move.
 * - [moves] are UCI moves starting with the solver's first move, for example `d3d6`.
 *
 * So every move in [moves] is legal in [fen], and the first one is the solution's first move.
 * [themes] are Lichess puzzle theme names, such as `fork`, `pin`, `mateIn2` or `endgame`.
 * [setupMove] is the opponent's move that leads into [fen], in UCI text, so the board can
 * show it as the last move. It is null for older puzzle data that does not store it.
 */
data class Puzzle(
    val id: String,
    val fen: String,
    val moves: List<String>,
    val rating: Int,
    val ratingDeviation: Int,
    val popularity: Int,
    val plays: Int,
    val themes: List<String>,
    val setupMove: String? = null,
)
