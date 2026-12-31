package io.github.saravanaa2411.kuttyknight.core.data.mistake

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey

/** Spaced repetition progress of one mistake puzzle. Deleted with its mistake puzzle. */
@Entity(
    tableName = "mistake_progress",
    foreignKeys = [
        ForeignKey(
            entity = MistakePuzzleEntity::class,
            parentColumns = ["id"],
            childColumns = ["mistake_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class MistakeProgressEntity(
    @PrimaryKey @ColumnInfo(name = "mistake_id") val mistakeId: String,
    val stage: Int,
    @ColumnInfo(name = "due_day") val dueDay: Long,
    @ColumnInfo(name = "last_day") val lastDay: Long,
    @ColumnInfo(name = "solved_count") val solvedCount: Int,
    @ColumnInfo(name = "missed_count") val missedCount: Int,
)
