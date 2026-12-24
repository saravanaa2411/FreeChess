package io.github.saravanaa2411.chessteacher.core.data.review

import androidx.room.ColumnInfo
import androidx.room.Entity

/**
 * One review run per game and speed. [gameId] is the id of the saved game and [speed] is
 * "quick", "normal" or "deep"; the pair ([gameId], [speed]) is the key.
 * [pliesDone] counts the plies with a result after the move, so a cancelled run can resume.
 */
@Entity(tableName = "game_reviews", primaryKeys = ["game_id", "speed"])
data class GameReviewEntity(
    @ColumnInfo(name = "game_id") val gameId: Long,
    val speed: String,
    @ColumnInfo(name = "move_count") val moveCount: Int,
    @ColumnInfo(name = "plies_done") val pliesDone: Int,
    @ColumnInfo(name = "nodes_per_second") val nodesPerSecond: Long?,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    val completed: Boolean,
)
