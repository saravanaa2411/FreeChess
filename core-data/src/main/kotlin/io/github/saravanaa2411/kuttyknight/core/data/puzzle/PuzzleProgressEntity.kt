package io.github.saravanaa2411.kuttyknight.core.data.puzzle

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Attempts of one puzzle in the main app database, keyed by the Lichess puzzle id.
 *
 * It is not stored in the bundled puzzle file, because that file is replaced on data updates.
 */
@Entity(tableName = "puzzle_progress")
data class PuzzleProgressEntity(
    @PrimaryKey @ColumnInfo(name = "puzzle_id") val puzzleId: String,
    val attempts: Int,
    val solved: Int,
    val failed: Int,
    val streak: Int,
    @ColumnInfo(name = "last_attempt_at") val lastAttemptAt: Long,
)
