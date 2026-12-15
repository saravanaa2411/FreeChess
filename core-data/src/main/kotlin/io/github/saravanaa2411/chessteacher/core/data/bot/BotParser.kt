package io.github.saravanaa2411.chessteacher.core.data.bot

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
        return Bot(id, name, avatar, bio, style, elo, level)
    }

    private fun text(json: JSONObject, key: String, index: Int): String {
        val value = json.optString(key, "").trim()
        if (value.isEmpty()) throw IllegalArgumentException("Bot $index has no $key")
        return value
    }
}
