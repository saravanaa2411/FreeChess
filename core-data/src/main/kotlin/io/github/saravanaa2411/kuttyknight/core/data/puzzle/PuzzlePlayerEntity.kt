package io.github.saravanaa2411.kuttyknight.core.data.puzzle

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * The puzzle rating of the player. One row only, with id 0.
 *
 * This row lives in the main app database, never in the bundled puzzle file, so a puzzle
 * data update keeps the rating.
 */
@Entity(tableName = "puzzle_player")
data class PuzzlePlayerEntity(
    @PrimaryKey val id: Int = SINGLETON_ID,
    val rating: Int,
    @ColumnInfo(name = "rated_attempts") val ratedAttempts: Int,
) {
    companion object {
        const val SINGLETON_ID: Int = 0
    }
}
