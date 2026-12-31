package io.github.saravanaa2411.kuttyknight.core.data.mistake

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import io.github.saravanaa2411.kuttyknight.core.data.game.SavedGameEntity

/**
 * One mistake puzzle in the main app database. It is deleted by Room when its game is
 * deleted, and its progress goes with it.
 */
@Entity(
    tableName = "mistake_puzzles",
    foreignKeys = [
        ForeignKey(
            entity = SavedGameEntity::class,
            parentColumns = ["id"],
            childColumns = ["game_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("game_id")],
)
data class MistakePuzzleEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "game_id") val gameId: Long,
    val ply: Int,
    val fen: String,
    @ColumnInfo(name = "played_move") val playedMove: String,
    @ColumnInfo(name = "played_san") val playedSan: String,
    @ColumnInfo(name = "best_move") val bestMove: String?,
    /** Accepted moves in UCI text, separated by commas. Empty until checked. */
    @ColumnInfo(name = "accepted_moves") val acceptedMoves: String,
    @ColumnInfo(name = "check_state") val checkState: String,
)
