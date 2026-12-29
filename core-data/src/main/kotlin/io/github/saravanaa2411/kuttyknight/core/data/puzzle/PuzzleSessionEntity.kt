package io.github.saravanaa2411.kuttyknight.core.data.puzzle

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * The puzzle attempt in progress. One row only, with id 0.
 *
 * It keeps the rating state across a rotation and an app restart, so a failed puzzle is
 * never rated a second time and a clean puzzle is never rated twice.
 */
@Entity(tableName = "puzzle_session")
data class PuzzleSessionEntity(
    @PrimaryKey val id: Int = SINGLETON_ID,
    @ColumnInfo(name = "puzzle_id") val puzzleId: String,
    val failed: Boolean,
    val hinted: Boolean,
    val finished: Boolean,
) {
    companion object {
        const val SINGLETON_ID: Int = 0
    }
}
