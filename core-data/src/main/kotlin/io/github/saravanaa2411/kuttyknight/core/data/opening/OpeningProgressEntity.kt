package io.github.saravanaa2411.kuttyknight.core.data.opening

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/** One opening line's spaced repetition progress in the main app database. */
@Entity(tableName = "opening_progress")
data class OpeningProgressEntity(
    @PrimaryKey @ColumnInfo(name = "line_id") val lineId: String,
    val stage: Int,
    @ColumnInfo(name = "due_day") val dueDay: Long,
    @ColumnInfo(name = "last_day") val lastDay: Long,
    @ColumnInfo(name = "remembered_count") val rememberedCount: Int,
    @ColumnInfo(name = "missed_count") val missedCount: Int,
    val learned: Boolean,
)
