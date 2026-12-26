package io.github.saravanaa2411.kuttyknight.core.data.game

import kotlinx.coroutines.flow.Flow

/**
 * Saves games and reads them back. Nothing here touches the network.
 *
 * A game that cannot be read back (bad PGN, bad color, bad result) is skipped, never thrown.
 */
interface GameRepository {

    /**
     * Saves [record]. A null [id] starts a new game, and marks any unfinished game as
     * abandoned, so there is never more than one unfinished game.
     * Returns the id of the saved game.
     */
    suspend fun save(id: Long?, record: GameRecord): Long

    /**
     * Stores an imported game as a new game. It never touches the unfinished game, so the
     * player can import a file without losing the game in progress.
     * Returns the id of the saved game.
     */
    suspend fun importGame(record: GameRecord): Long

    /** Saves [record] and drops the game [id]. Used when a game turns out to be unreadable. */
    suspend fun discard(id: Long)

    /** The one unfinished game, newest first, or null. */
    suspend fun unfinished(): SavedGame?

    /** All games, newest first. Unreadable games are left out. */
    fun observeGames(): Flow<List<SavedGame>>

    /** One game, or null when it is gone or unreadable. */
    suspend fun game(id: Long): SavedGame?

    /** Removes one game. */
    suspend fun delete(id: Long)

    /** Marks every unfinished game as abandoned. */
    suspend fun abandonUnfinished()
}
