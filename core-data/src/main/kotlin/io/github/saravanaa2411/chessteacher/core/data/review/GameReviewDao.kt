package io.github.saravanaa2411.chessteacher.core.data.review

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction

/** The database calls for game reviews. */
@Dao
interface GameReviewDao {

    @Query("SELECT * FROM game_reviews WHERE game_id = :gameId")
    suspend fun review(gameId: Long): GameReviewEntity?

    @Query("SELECT * FROM review_plies WHERE game_id = :gameId ORDER BY ply")
    suspend fun plies(gameId: Long): List<ReviewPlyEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertReview(review: GameReviewEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPly(ply: ReviewPlyEntity)

    @Query("DELETE FROM review_plies WHERE game_id = :gameId")
    suspend fun deletePlies(gameId: Long)

    @Query("DELETE FROM game_reviews WHERE game_id = :gameId")
    suspend fun deleteReview(gameId: Long)

    /** Drops the review of [gameId]: the plies and the run row. */
    @Transaction
    suspend fun deleteAll(gameId: Long) {
        deletePlies(gameId)
        deleteReview(gameId)
    }

    /** The newest measured speed of any review, or null when none is stored. */
    @Query(
        "SELECT nodes_per_second FROM game_reviews WHERE nodes_per_second > 0 " +
            "ORDER BY updated_at DESC, game_id DESC LIMIT 1",
    )
    suspend fun latestNodesPerSecond(): Long?
}
