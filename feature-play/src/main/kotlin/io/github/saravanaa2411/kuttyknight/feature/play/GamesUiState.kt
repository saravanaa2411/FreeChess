package io.github.saravanaa2411.kuttyknight.feature.play

import io.github.saravanaa2411.kuttyknight.core.chess.PgnGameSummary
import io.github.saravanaa2411.kuttyknight.core.data.bot.Bot
import io.github.saravanaa2411.kuttyknight.core.data.game.SavedGame
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** What went wrong on the "My games" screen. The screen turns it into words. */
enum class GamesError {
    LIST,
    OPEN,
    DELETE,
}

/** What went wrong when a PGN file or pasted text was imported. */
sealed interface GamesImportError {
    /** The file or text is bigger than the 1 MB limit. */
    data object TooLarge : GamesImportError

    /** The text holds no PGN game. */
    data object NotPgn : GamesImportError

    /** The FEN tag of the game is not a position we can play. */
    data object BadFen : GamesImportError

    /** The file could not be read from the picker. */
    data object ReadFailed : GamesImportError

    /** The imported game could not be saved in the database. */
    data object SaveFailed : GamesImportError

    /** A move is not legal or not readable. */
    data class IllegalMove(val move: String, val moveNumber: Int, val black: Boolean) : GamesImportError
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
    /** The games of an imported PGN file, while the user picks one. */
    val importChoices: List<PgnGameSummary> = emptyList(),
    /** The import problem the user must see, or null while all is well. */
    val importError: GamesImportError? = null,
    /** True while an imported game is being read or saved. */
    val importBusy: Boolean = false,
) {

    val isEmpty: Boolean get() = !loading && games.isEmpty() && error == null && review == null
}

/** "12 Dec 2026, 14:05" for a saved game, in the language of the phone. */
fun formatGameDate(millis: Long): String {
    val format = SimpleDateFormat("d MMM yyyy, HH:mm", Locale.getDefault())
    return format.format(Date(millis))
}
