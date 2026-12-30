package io.github.saravanaa2411.kuttyknight.core.data.opening

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

/** The database calls for opening trainer progress. */
@Dao
interface OpeningProgressDao {

    @Query("SELECT * FROM opening_progress")
    suspend fun all(): List<OpeningProgressEntity>

    @Query("SELECT * FROM opening_progress WHERE line_id = :lineId")
    suspend fun progress(lineId: String): OpeningProgressEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(progress: OpeningProgressEntity)
}
