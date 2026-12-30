package io.github.saravanaa2411.kuttyknight.core.data.puzzle

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction

/** The database calls for puzzle rating and progress. */
@Dao
interface PuzzleProgressDao {

    @Query("SELECT * FROM puzzle_player WHERE id = 0")
    suspend fun player(): PuzzlePlayerEntity?

    @Query("SELECT * FROM puzzle_progress WHERE puzzle_id = :puzzleId")
    suspend fun progress(puzzleId: String): PuzzleProgressEntity?

    @Query("SELECT * FROM puzzle_progress")
    suspend fun allProgress(): List<PuzzleProgressEntity>

    @Query("SELECT * FROM puzzle_session WHERE mode = :mode")
    suspend fun session(mode: String): PuzzleSessionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlayer(player: PuzzlePlayerEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProgress(progress: PuzzleProgressEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSession(session: PuzzleSessionEntity)

    /** Saves the session and, when given, the player row in one step. */
    @Transaction
    suspend fun saveSession(session: PuzzleSessionEntity, player: PuzzlePlayerEntity? = null) {
        upsertSession(session)
        if (player != null) upsertPlayer(player)
    }

    /** Saves the puzzle row, the player row and the session in one step. */
    @Transaction
    suspend fun saveAttempt(
        progress: PuzzleProgressEntity,
        player: PuzzlePlayerEntity,
        session: PuzzleSessionEntity,
    ) {
        upsertProgress(progress)
        upsertPlayer(player)
        upsertSession(session)
    }
}
