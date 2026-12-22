package io.github.saravanaa2411.chessteacher.core.data.review

import androidx.room.ColumnInfo
import androidx.room.Entity

/**
 * One reviewed ply in the database. [scoreBefore] and [scoreAfter] hold text such as
 * "cp 35" or "mate 3". The pair ([gameId], [ply]) is the key.
 */
@Entity(tableName = "review_plies", primaryKeys = ["game_id", "ply"])
data class ReviewPlyEntity(
    @ColumnInfo(name = "game_id") val gameId: Long,
    val ply: Int,
    val fen: String,
    @ColumnInfo(name = "played_move") val playedMove: String,
    @ColumnInfo(name = "best_move") val bestMove: String?,
    @ColumnInfo(name = "score_before") val scoreBefore: String?,
    @ColumnInfo(name = "score_after") val scoreAfter: String?,
    val label: String?,
)
