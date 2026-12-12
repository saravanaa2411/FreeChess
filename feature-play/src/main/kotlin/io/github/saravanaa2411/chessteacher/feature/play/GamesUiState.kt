package io.github.saravanaa2411.chessteacher.feature.play

import io.github.saravanaa2411.chessteacher.core.data.game.SavedGame
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** What the "My games" screen shows. */
data class GamesUiState(
    val games: List<SavedGame> = emptyList(),
    val loading: Boolean = true,
    /** A text for the user when the list could not be read. */
    val error: String? = null,
    /** The game the user opened, or null for the list. */
    val review: GameReview? = null,
    /** The game the user asked to delete, while the confirmation is open. */
    val deleteTarget: SavedGame? = null,
) {

    val isEmpty: Boolean get() = !loading && games.isEmpty() && error == null && review == null
}

/** "12 Dec 2026, 14:05" for a saved game. */
fun formatGameDate(millis: Long): String {
    val format = SimpleDateFormat("d MMM yyyy, HH:mm", Locale.getDefault())
    return format.format(Date(millis))
}

/** "40 moves" for the list. */
fun moveCountText(count: Int): String = if (count == 1) "1 move" else "$count moves"
