package io.github.saravanaa2411.kuttyknight.core.data.puzzle

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * The puzzle rating, the global solve streak and the daily streak of the player. One row
 * only, with id 0.
 *
 * This row lives in the main app database, never in the bundled puzzle file, so a puzzle
 * data update keeps the rating and the streaks.
 */
@Entity(tableName = "puzzle_player")
data class PuzzlePlayerEntity(
    @PrimaryKey val id: Int = SINGLETON_ID,
    val rating: Int,
    @ColumnInfo(name = "rated_attempts") val ratedAttempts: Int,
    @ColumnInfo(name = "streak", defaultValue = "0") val streak: Int = 0,
    @ColumnInfo(name = "best_streak", defaultValue = "0") val bestStreak: Int = 0,
    @ColumnInfo(name = "daily_streak", defaultValue = "0") val dailyStreak: Int = 0,
    @ColumnInfo(name = "daily_best_streak", defaultValue = "0") val dailyBestStreak: Int = 0,
    @ColumnInfo(name = "daily_last_day") val dailyLastDay: Long? = null,
) {
    companion object {
        const val SINGLETON_ID: Int = 0
    }
}
