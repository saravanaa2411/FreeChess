package io.github.saravanaa2411.kuttyknight.core.data.opening

import io.github.saravanaa2411.kuttyknight.core.chess.Color

/** One short opening line for the trainer. All text comes from the data file. */
data class OpeningLine(
    /** Stable id of the line; the stored progress uses it. */
    val id: String,
    /** The side the learner plays. The app plays the other side in practice. */
    val learnerColor: Color,
    /** Short opening name, matched by the bundled opening names. */
    val name: String,
    /** One short sentence, written for this app. */
    val sentence: String,
    /** The whole line in UCI moves, both sides, from the standard start. */
    val moves: List<String>,
) {
    /** Number of full moves in the line. */
    val fullMoves: Int get() = (moves.size + 1) / 2
}
