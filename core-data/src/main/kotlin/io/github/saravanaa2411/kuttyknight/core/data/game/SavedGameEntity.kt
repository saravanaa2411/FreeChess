package io.github.saravanaa2411.kuttyknight.core.data.game

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * One game in the database.
 *
 * The text fields hold plain values, so a future migration can move them without a converter.
 * [result] is "ongoing", "abandoned", or a PGN result token such as "1-0".
 */
@Entity(tableName = "saved_games")
data class SavedGameEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "started_at") val startedAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    /** The whole game in PGN text. This is the move list. */
    val pgn: String,
    /** The FEN of the position after the last move. */
    val fen: String,
    /** "white" or "black": the color the human played. Null for an imported game. */
    @ColumnInfo(name = "human_color") val humanColor: String?,
    /** The level of the engine, 1 to 20. Null for an imported game. */
    val level: Int?,
    /** "ongoing", "abandoned", "1-0", "0-1", "1/2-1/2" or "no_result". */
    val result: String,
    /** The opening or another title for the game list. Null while there is no text. */
    val title: String?,
    /** The id of the bot the human played, or null for an old game without one. */
    @ColumnInfo(name = "bot_id") val botId: String? = null,
    /** 1 for a game that came from PGN import, 0 for a played game. */
    @ColumnInfo(name = "imported", defaultValue = "0") val imported: Boolean = false,
)
