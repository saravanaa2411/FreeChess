package io.github.saravanaa2411.kuttyknight.core.data.game

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/** The database calls for saved games. */
@Dao
interface SavedGameDao {

    @Query("SELECT * FROM saved_games ORDER BY started_at DESC, id DESC")
    fun observeAll(): Flow<List<SavedGameEntity>>

    @Query("SELECT * FROM saved_games ORDER BY started_at DESC, id DESC")
    suspend fun all(): List<SavedGameEntity>

    @Query("SELECT * FROM saved_games WHERE id = :id")
    suspend fun byId(id: Long): SavedGameEntity?

    @Query(
        "SELECT * FROM saved_games WHERE result = 'ongoing' AND imported = 0 " +
            "ORDER BY updated_at DESC, id DESC LIMIT 1",
    )
    suspend fun unfinished(): SavedGameEntity?

    @Insert
    suspend fun insert(game: SavedGameEntity): Long

    @Update
    suspend fun update(game: SavedGameEntity)

    @Query("DELETE FROM saved_games WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("UPDATE saved_games SET result = 'abandoned' WHERE result = 'ongoing' AND imported = 0")
    suspend fun abandonUnfinished()

    /** Abandons the running game and stores [game] as the new one, in one step. */
    @Transaction
    suspend fun startNew(game: SavedGameEntity): Long {
        abandonUnfinished()
        return insert(game)
    }
}
