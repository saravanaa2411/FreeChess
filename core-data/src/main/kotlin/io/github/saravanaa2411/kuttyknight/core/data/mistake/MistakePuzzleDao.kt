package io.github.saravanaa2411.kuttyknight.core.data.mistake

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import io.github.saravanaa2411.kuttyknight.core.data.game.SavedGameEntity
import io.github.saravanaa2411.kuttyknight.core.data.review.ReviewPlyEntity

/** The database calls for mistake puzzles. */
@Dao
interface MistakePuzzleDao {

    @Query("SELECT * FROM mistake_puzzles ORDER BY game_id DESC, ply ASC")
    suspend fun all(): List<MistakePuzzleEntity>

    @Query("SELECT * FROM mistake_puzzles WHERE id = :id")
    suspend fun puzzle(id: String): MistakePuzzleEntity?

    @Query("SELECT * FROM mistake_puzzles WHERE check_state = :state ORDER BY game_id DESC, ply ASC")
    suspend fun byState(state: String): List<MistakePuzzleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPuzzle(puzzle: MistakePuzzleEntity)

    @Query("SELECT * FROM mistake_progress")
    suspend fun allProgress(): List<MistakeProgressEntity>

    @Query("SELECT * FROM mistake_progress WHERE mistake_id = :mistakeId")
    suspend fun progress(mistakeId: String): MistakeProgressEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProgress(progress: MistakeProgressEntity)

    /** Saves a checked result (accepted or skipped) and the progress row together. */
    @androidx.room.Transaction
    suspend fun saveResult(puzzle: MistakePuzzleEntity, progress: MistakeProgressEntity? = null) {
        upsertPuzzle(puzzle)
        if (progress != null) upsertProgress(progress)
    }

    /** Saved games played by the human. Imported games and games without a color are left out. */
    @Query("SELECT * FROM saved_games WHERE imported = 0 AND human_color IS NOT NULL ORDER BY id")
    suspend fun sourceGames(): List<SavedGameEntity>

    @Query("SELECT speed FROM game_reviews WHERE game_id = :gameId")
    suspend fun reviewSpeeds(gameId: Long): List<String>

    @Query(
        "SELECT * FROM review_plies WHERE game_id = :gameId AND speed = :speed " +
            "AND label IN ('mistake', 'blunder') ORDER BY ply",
    )
    suspend fun mistakePlies(gameId: Long, speed: String): List<ReviewPlyEntity>
}
