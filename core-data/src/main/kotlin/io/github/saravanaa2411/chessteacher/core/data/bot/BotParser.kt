package io.github.saravanaa2411.chessteacher.core.data.bot

import io.github.saravanaa2411.chessteacher.core.chess.GameState
import io.github.saravanaa2411.chessteacher.core.chess.MoveResult
import org.json.JSONObject

/** Reads the bot list from its JSON data file. Uses the JSON support of Android, no extra library. */
object BotParser {

    /** The file name of the bot list in the app assets. */
    const val FILE_NAME: String = "bots.json"

    const val MIN_LEVEL: Int = 1
    const val MAX_LEVEL: Int = 20
    const val MIN_ELO: Int = 400
    const val MAX_ELO: Int = 3000

    /** Reads the bots in file order. Throws [IllegalArgumentException] when a field is missing or bad. */
    fun parse(json: String): List<Bot> {
        val root = try {
            JSONObject(json)
        } catch (error: Exception) {
            throw IllegalArgumentException("Bot file is not valid JSON", error)
        }
        val array = root.optJSONArray("bots")
            ?: throw IllegalArgumentException("Bot file has no bots list")
        return List(array.length()) { index -> bot(array.getJSONObject(index), index) }
    }

    private fun bot(json: JSONObject, index: Int): Bot {
        val id = text(json, "id", index)
        val name = text(json, "name", index)
        val avatar = text(json, "avatar", index)
        val bio = text(json, "bio", index)
        val styleId = text(json, "style", index)
        val style = BotStyle.fromId(styleId)
            ?: throw IllegalArgumentException("Bot $id has an unknown style: $styleId")
        val elo = json.optInt("elo", -1)
        if (elo !in MIN_ELO..MAX_ELO) {
            throw IllegalArgumentException("Bot $id has an elo outside $MIN_ELO to $MAX_ELO: $elo")
        }
        val level = json.optInt("level", -1)
        if (level !in MIN_LEVEL..MAX_LEVEL) {
            throw IllegalArgumentException("Bot $id has a level outside $MIN_LEVEL to $MAX_LEVEL: $level")
        }
        return Bot(id, name, avatar, bio, style, elo, level, openings(json, id))
    }

    /** Reads the optional opening list of bot [botId]. No list means an empty list. */
    private fun openings(json: JSONObject, botId: String): List<List<String>> {
        val array = json.optJSONArray("openings") ?: return emptyList()
        return List(array.length()) { index ->
            val line = array.optJSONArray(index)
                ?: throw IllegalArgumentException("Bot $botId opening $index is not a move list")
            if (line.length() == 0) {
                throw IllegalArgumentException("Bot $botId opening $index is empty")
            }
            val moves = List(line.length()) { moveIndex ->
                val move = line.optString(moveIndex, "").trim().lowercase()
                if (move.isEmpty()) {
                    throw IllegalArgumentException("Bot $botId opening $index has an empty move")
                }
                move
            }
            checkLine(botId, index, moves)
            moves
        }
    }

    /** Replays [moves] from the start position and throws when a move or the reached FEN is bad. */
    private fun checkLine(botId: String, index: Int, moves: List<String>) {
        val state = GameState.startPosition()
        for (move in moves) {
            val result = state.makeMoveUci(move)
            if (result !is MoveResult.Played) {
                val reason = (result as MoveResult.Illegal).reason
                throw IllegalArgumentException("Bot $botId opening $index has a bad move $move: $reason")
            }
        }
        val fen = state.toFen()
        if (GameState.fromFen(fen) == null) {
            throw IllegalArgumentException("Bot $botId opening $index has a bad FEN: $fen")
        }
    }

    private fun text(json: JSONObject, key: String, index: Int): String {
        val value = json.optString(key, "").trim()
        if (value.isEmpty()) throw IllegalArgumentException("Bot $index has no $key")
        return value
    }
}
