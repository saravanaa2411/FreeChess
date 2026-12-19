package io.github.saravanaa2411.chessteacher.core.data.bot

import io.github.saravanaa2411.chessteacher.core.chess.GameState
import io.github.saravanaa2411.chessteacher.core.chess.MoveResult
import io.github.saravanaa2411.chessteacher.core.data.messages.MessageJson

/**
 * Reads the bot list from its JSON data file. Pure Kotlin, no Android imports, so the JVM
 * tests can load the real data file too.
 */
object BotParser {

    /** The file name of the bot list in the app assets. */
    const val FILE_NAME: String = "bots.json"

    const val MIN_LEVEL: Int = 1
    const val MAX_LEVEL: Int = 20

    /** The longest bio the parser accepts, so a bio stays one short line. */
    const val MAX_BIO_LENGTH: Int = 120

    /** Reads the bots in file order. Throws [IllegalArgumentException] when a field is missing or bad. */
    fun parse(json: String): List<Bot> {
        val root = try {
            MessageJson.parse(json)
        } catch (error: Exception) {
            throw IllegalArgumentException("Bot file is not valid JSON", error)
        }
        val rootObject = root as? Map<*, *>
            ?: throw IllegalArgumentException("Bot file must be a JSON object")
        val array = rootObject["bots"] as? List<*>
            ?: throw IllegalArgumentException("Bot file has no bots list")
        return array.mapIndexed { index, value ->
            val botObject = value as? Map<*, *>
                ?: throw IllegalArgumentException("Bot $index must be a JSON object")
            bot(botObject, index)
        }
    }

    private fun bot(json: Map<*, *>, index: Int): Bot {
        val id = text(json, "id", index)
        val name = text(json, "name", index)
        val avatar = text(json, "avatar", index)
        if (!BotAvatars.exists(avatar)) {
            throw IllegalArgumentException("Bot $id has an unknown avatar: $avatar")
        }
        val bio = text(json, "bio", index)
        if (bio.length > MAX_BIO_LENGTH) {
            throw IllegalArgumentException("Bot $id has a bio longer than $MAX_BIO_LENGTH")
        }
        if ('\n' in bio || '\r' in bio) {
            throw IllegalArgumentException("Bot $id has a bio with more than one line")
        }
        val styleId = text(json, "style", index)
        val style = BotStyle.fromId(styleId)
            ?: throw IllegalArgumentException("Bot $id has an unknown style: $styleId")
        val level = integer(json["level"]) ?: -1
        if (level !in MIN_LEVEL..MAX_LEVEL) {
            throw IllegalArgumentException("Bot $id has a level outside $MIN_LEVEL to $MAX_LEVEL: $level")
        }
        return Bot(id, name, avatar, bio, style, level, openings(json, id))
    }

    /**
     * Reads the opening list of bot [botId]. A bot must either have at least one opening
     * line or an explicit "noBook": true, so a missing field is never taken as no book.
     */
    private fun openings(json: Map<*, *>, botId: String): List<List<String>> {
        val hasKey = json.containsKey("openings")
        val noBook = json["noBook"] == true
        if (!hasKey && !noBook) {
            throw IllegalArgumentException("Bot $botId has no openings and no explicit noBook")
        }
        if (hasKey && noBook) {
            throw IllegalArgumentException("Bot $botId has both openings and noBook")
        }
        if (!hasKey) return emptyList()
        val array = json["openings"] as? List<*>
            ?: throw IllegalArgumentException("Bot $botId openings must be a list")
        if (array.isEmpty()) {
            throw IllegalArgumentException("Bot $botId openings is empty; use noBook for no book")
        }
        return array.mapIndexed { index, value ->
            val lineValue = value as? List<*>
                ?: throw IllegalArgumentException("Bot $botId opening $index is not a move list")
            if (lineValue.isEmpty()) {
                throw IllegalArgumentException("Bot $botId opening $index is empty")
            }
            val moves = lineValue.mapIndexed { moveIndex, item ->
                val move = (item as? String)?.trim()?.lowercase().orEmpty()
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

    private fun text(json: Map<*, *>, key: String, index: Int): String {
        val value = (json[key] as? String)?.trim().orEmpty()
        if (value.isEmpty()) throw IllegalArgumentException("Bot $index has no $key")
        return value
    }

    private fun integer(value: Any?): Int? = when (value) {
        is Long -> if (value in Int.MIN_VALUE..Int.MAX_VALUE) value.toInt() else null
        is Int -> value
        is Double -> if (value == value.toLong().toDouble()) value.toInt() else null
        else -> null
    }
}
