package io.github.saravanaa2411.chessteacher.feature.play

import io.github.saravanaa2411.chessteacher.core.data.bot.Bot
import io.github.saravanaa2411.chessteacher.core.data.game.SavedGame
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** What went wrong on the "My games" screen. The screen turns it into words. */
enum class GamesError {
    LIST,
    OPEN,
    DELETE,
}

/** What the "My games" screen shows. */
data class GamesUiState(
    val games: List<SavedGame> = emptyList(),
    val loading: Boolean = true,
    /** The problem the user must see, or null while all is well. */
    val error: GamesError? = null,
    /** The game the user opened, or null for the list. */
    val review: GameReview? = null,
    /** The game the user asked to delete, while the confirmation is open. */
    val deleteTarget: SavedGame? = null,
    /** The bots, so a game can show the name and avatar of its bot. */
    val bots: List<Bot> = emptyList(),
) {

    val isEmpty: Boolean get() = !loading && games.isEmpty() && error == null && review == null
}

/** "12 Dec 2026, 14:05" for a saved game, in the language of the phone. */
fun formatGameDate(millis: Long): String {
    val format = SimpleDateFormat("d MMM yyyy, HH:mm", Locale.getDefault())
    return format.format(Date(millis))
}
