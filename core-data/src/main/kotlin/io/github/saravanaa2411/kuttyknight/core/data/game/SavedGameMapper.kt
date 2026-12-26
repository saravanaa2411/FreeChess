package io.github.saravanaa2411.kuttyknight.core.data.game

import io.github.saravanaa2411.kuttyknight.core.chess.Color
import io.github.saravanaa2411.kuttyknight.core.chess.GameState

/** Turns stored rows into games. A row that does not make sense gives null, never a crash. */
internal object SavedGameMapper {

    /** The stored text for [color], or null when there is no human color. */
    fun colorToStored(color: Color?): String? = when (color) {
        Color.WHITE -> WHITE
        Color.BLACK -> BLACK
        null -> null
    }

    /** The game in [entity], or null when a value is unknown or the PGN is broken. */
    fun toSavedGame(entity: SavedGameEntity): SavedGame? {
        val imported = entity.imported
        val color = when (val stored = entity.humanColor?.trim()?.lowercase()) {
            null -> if (imported) null else return null
            WHITE -> Color.WHITE
            BLACK -> Color.BLACK
            else -> return null
        }
        val level = entity.level?.coerceIn(MIN_LEVEL, MAX_LEVEL)
        if (level == null && !imported) return null
        val outcome = GameOutcome.fromStored(entity.result.trim()) ?: return null
        // The PGN is the move list: without it there is nothing to show or resume.
        val game = GameState.fromPgn(entity.pgn) ?: return null
        // The FEN is stored for a quick read. A broken one means a broken row.
        if (GameState.fromFen(entity.fen) == null) return null
        val headers = game.pgnHeaders
        return SavedGame(
            id = entity.id,
            startedAt = entity.startedAt,
            updatedAt = entity.updatedAt,
            pgn = entity.pgn,
            fen = entity.fen,
            humanColor = color,
            level = level,
            outcome = outcome,
            title = entity.title?.takeIf { it.isNotBlank() },
            moveCount = game.uciHistory.size,
            botId = entity.botId?.trim()?.takeIf { it.isNotEmpty() },
            imported = imported,
            whiteName = playerName(headers["White"]),
            blackName = playerName(headers["Black"]),
        )
    }

    private fun playerName(value: String?): String? =
        value?.trim()?.takeIf { it.isNotEmpty() && it != "?" }

    private const val WHITE = "white"
    private const val BLACK = "black"

    /** The same range as LevelMapping, kept here so core-data does not need core-engine. */
    private const val MIN_LEVEL = 1
    private const val MAX_LEVEL = 20
}
