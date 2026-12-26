package io.github.saravanaa2411.kuttyknight.core.data.game

import io.github.saravanaa2411.kuttyknight.core.chess.Color

/** How a saved game ended. [stored] is the text in the database. */
enum class GameOutcome(val stored: String, val pgnToken: String) {
    ONGOING("ongoing", "*"),
    ABANDONED("abandoned", "*"),
    WHITE_WINS("1-0", "1-0"),
    BLACK_WINS("0-1", "0-1"),
    DRAW("1/2-1/2", "1/2-1/2"),

    /** An imported game whose PGN result is "*". It is never an unfinished game. */
    NO_RESULT("no_result", "*");

    /** True when the game is over. */
    val isFinished: Boolean get() = this != ONGOING

    /** A short text for the game list. */
    val text: String
        get() = when (this) {
            ONGOING -> "In progress"
            ABANDONED -> "Abandoned"
            WHITE_WINS -> "White wins"
            BLACK_WINS -> "Black wins"
            DRAW -> "Draw"
            NO_RESULT -> "No result"
        }

    /** The outcome of a game for [humanColor], after the human resigned. */
    fun afterResign(humanColor: Color): GameOutcome =
        if (humanColor == Color.WHITE) BLACK_WINS else WHITE_WINS

    companion object {
        /** The outcome for [stored], or null when the text is not one we wrote. */
        fun fromStored(stored: String): GameOutcome? = entries.firstOrNull { it.stored == stored }
    }
}

/** One saved game, read back from storage. */
data class SavedGame(
    val id: Long,
    val startedAt: Long,
    val updatedAt: Long,
    val pgn: String,
    val fen: String,
    /** The color the human played, or null for an imported game. */
    val humanColor: Color?,
    /** The level of the bot, or null for an imported game. */
    val level: Int?,
    val outcome: GameOutcome,
    val title: String?,
    /** The number of moves in the game, both players together. */
    val moveCount: Int,
    /** The id of the bot the human played, or null for an old game without one. */
    val botId: String? = null,
    /** True when the game came from a PGN file or pasted text. */
    val imported: Boolean = false,
    /** The White player from the PGN tags, or null when the tag is missing or "?". */
    val whiteName: String? = null,
    /** The Black player from the PGN tags, or null when the tag is missing or "?". */
    val blackName: String? = null,
) {

    /** True when the game is over, by a result or as abandoned. */
    val isFinished: Boolean get() = outcome.isFinished

    /** The result in words, or null while the game still runs. */
    val resultText: String? get() = if (outcome == GameOutcome.ONGOING) null else outcome.text
}

/** The data of a game to store. The id is separate: a game without one is new. */
data class GameRecord(
    val startedAt: Long,
    val pgn: String,
    val fen: String,
    /** The color the human played, or null for an imported game. */
    val humanColor: Color?,
    /** The level of the bot, or null for an imported game. */
    val level: Int?,
    val outcome: GameOutcome,
    val title: String? = null,
    /** The id of the bot the human played, or null when there is no bot. */
    val botId: String? = null,
    /** True when the game came from PGN import. */
    val imported: Boolean = false,
)
