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
    suspend fun reviews(gameId: Long): List<GameReviewEntity>

    @Query("SELECT * FROM game_reviews WHERE game_id = :gameId AND speed = :speed")
    suspend fun review(gameId: Long, speed: String): GameReviewEntity?

    @Query("SELECT * FROM review_plies WHERE game_id = :gameId ORDER BY speed, ply")
    suspend fun allPlies(gameId: Long): List<ReviewPlyEntity>

    @Query("SELECT * FROM review_plies WHERE game_id = :gameId AND speed = :speed ORDER BY ply")
    suspend fun plies(gameId: Long, speed: String): List<ReviewPlyEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertReview(review: GameReviewEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPly(ply: ReviewPlyEntity)

    @Query("DELETE FROM review_plies WHERE game_id = :gameId AND speed = :speed")
    suspend fun deletePlies(gameId: Long, speed: String)

    @Query("DELETE FROM game_reviews WHERE game_id = :gameId AND speed = :speed")
    suspend fun deleteReview(gameId: Long, speed: String)

    /** Drops the review of [gameId] at [speed]: the plies and the run row. */
    @Transaction
    suspend fun deleteAll(gameId: Long, speed: String) {
        deletePlies(gameId, speed)
        deleteReview(gameId, speed)
    }

    /** The newest measured speed of any review, or null when none is stored. */
    @Query(
        "SELECT nodes_per_second FROM game_reviews WHERE nodes_per_second > 0 " +
            "ORDER BY updated_at DESC, game_id DESC LIMIT 1",
    )
    suspend fun latestNodesPerSecond(): Long?
}
