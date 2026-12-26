package io.github.saravanaa2411.kuttyknight.core.data.game

import io.github.saravanaa2411.kuttyknight.core.chess.Color
import io.github.saravanaa2411.kuttyknight.core.chess.GameState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Builds the PGN text of a saved game for the share sheet and for "Save PGN".
 *
 * The text has the standard tags (Event, Site, Date, Round, White, Black, Result). A game
 * against a bot has the bot name and "You" as the players; an imported game keeps its own
 * tags. A game that did not start from the normal position gets SetUp and FEN tags. The
 * movetext is plain SAN, with no engine comments.
 */
object GameExport {

    /** The PGN of [game], or null when its stored PGN cannot be read. */
    fun exportPgn(
        game: SavedGame,
        botName: String?,
        date: String = formatDate(game.startedAt),
    ): String? {
        val state = GameState.fromPgn(game.pgn) ?: return null
        val original = state.pgnHeaders
        val result = game.outcome.pgnToken
        val white: String
        val black: String
        if (game.imported) {
            white = present(original["White"]) ?: "?"
            black = present(original["Black"]) ?: "?"
        } else {
            val bot = present(botName) ?: "Bot"
            if (game.humanColor == Color.BLACK) {
                white = bot
                black = HUMAN
            } else {
                white = HUMAN
                black = bot
            }
        }
        val headers = linkedMapOf(
            "Event" to (present(original["Event"]) ?: "KuttyKnight"),
            "Site" to (present(original["Site"]) ?: "?"),
            "Date" to (validDate(original["Date"]) ?: date),
            "Round" to (present(original["Round"]) ?: "-"),
            "White" to white,
            "Black" to black,
            "Result" to result,
        )
        return state.toPgn(headers, result)
    }

    /** A PGN date for [millis], for example "2026.12.26". */
    fun formatDate(millis: Long): String {
        val format = SimpleDateFormat("yyyy.MM.dd", Locale.US)
        return format.format(Date(millis))
    }

    private const val HUMAN = "You"

    private fun present(value: String?): String? =
        value?.trim()?.takeIf { it.isNotEmpty() && it != "?" }

    private fun validDate(value: String?): String? {
        val text = value?.trim() ?: return null
        if (text == "????.??.??") return null
        return text.takeIf { Regex("""\d{4}\.\d{2}\.\d{2}""").matches(it) }
    }
}
