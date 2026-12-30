package io.github.saravanaa2411.kuttyknight.core.data.puzzle

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * The puzzle attempts in progress, one row per mode: normal, theme and daily.
 *
 * It keeps the rating state across a rotation and an app restart, so a failed puzzle is
 * never rated a second time, a clean puzzle is never rated twice, and the modes never
 * overwrite each other's unfinished state.
 */
@Entity(tableName = "puzzle_session")
data class PuzzleSessionEntity(
    @PrimaryKey @ColumnInfo(name = "mode") val mode: String,
    @ColumnInfo(name = "puzzle_id") val puzzleId: String,
    @ColumnInfo(name = "theme") val theme: String?,
    val failed: Boolean,
    val hinted: Boolean,
    val finished: Boolean,
    @ColumnInfo(name = "solved", defaultValue = "0") val solved: Boolean = false,
)
