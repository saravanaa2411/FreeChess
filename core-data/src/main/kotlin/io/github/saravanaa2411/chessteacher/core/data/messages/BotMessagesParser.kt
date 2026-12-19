package io.github.saravanaa2411.chessteacher.core.data.messages

/** The result of reading a message file: the usable messages and the list of problems. */
data class BotMessagesParseResult(
    val messages: BotMessages,
    val errors: List<String>,
)

/**
 * Reads and validates the bot message data file. Pure Kotlin, no Android imports.
 *
 * Never throws. Bad entries are skipped and reported in [BotMessagesParseResult.errors], so
 * the lookup falls back to the default section. A bad file never crashes the app.
 */
object BotMessagesParser {

    const val FILE_NAME: String = "bot_messages.json"

    /** The longest text the parser accepts in the data file. */
    const val MAX_TEXT_LENGTH: Int = 80

    /** The language used when the asked language has no line. */
    const val FALLBACK_LANGUAGE: String = "en"

    private const val KINDS_KEY = "kinds"

    fun parse(json: String, knownBotIds: Set<String>): BotMessagesParseResult {
        val rootValue = try {
            MessageJson.parse(json)
        } catch (error: Exception) {
            return BotMessagesParseResult(
                BotMessages(0, emptyMap(), emptyMap()),
                listOf("Bot messages file is not valid JSON: ${error.message}"),
            )
        }
        val root = rootValue as? Map<*, *>
            ?: return BotMessagesParseResult(
                BotMessages(0, emptyMap(), emptyMap()),
                listOf("Bot messages file must be a JSON object"),
            )
        val errors = mutableListOf<String>()

        val version = parseInt(root["version"])
        if (version == null || version <= 0) errors += "Missing or bad version field"

        val defaultsObject = root["default"] as? Map<*, *>
        val defaults = if (defaultsObject == null) {
            errors += "File has no default section"
            emptyMap()
        } else {
            parseEvents(defaultsObject, "default", errors)
        }

        val bots = mutableMapOf<String, Map<ReactionEvent, EventLines>>()
        val botsObject = root["bots"] as? Map<*, *>
        if (botsObject != null) {
            for ((key, value) in botsObject) {
                val botId = key as? String ?: continue
                if (botId !in knownBotIds) {
                    errors += "Unknown bot id '$botId'"
                    continue
                }
                val botObject = value as? Map<*, *>
                if (botObject == null) {
                    errors += "Bot '$botId' must be an object"
                    continue
                }
                bots[botId] = parseEvents(botObject, botId, errors)
            }
        }

        return BotMessagesParseResult(
            BotMessages(version ?: 0, defaults, bots),
            errors,
        )
    }

    private fun parseInt(value: Any?): Int? {
        val number = value as? Number ?: return null
        return if (number.toDouble() == number.toLong().toDouble()) number.toInt() else null
    }

    private fun parseEvents(
        obj: Map<*, *>,
        place: String,
        errors: MutableList<String>,
    ): Map<ReactionEvent, EventLines> {
        val result = LinkedHashMap<ReactionEvent, EventLines>()
        for ((key, value) in obj) {
            val eventId = key as? String ?: continue
            val event = ReactionEvent.fromId(eventId)
            if (event == null) {
                errors += "Unknown event '$eventId' in $place"
                continue
            }
            val eventObject = value as? Map<*, *>
            if (eventObject == null) {
                errors += "Event '$eventId' in $place must be an object"
                continue
            }
            val where = "$place.$eventId"
            val eventLines = parseToneLines(eventObject, where, errors)
            val kindLines = parseKinds(eventObject, where, errors)
            result[event] = EventLines(eventLines, kindLines)
        }
        return result
    }

    private fun parseKinds(
        eventObject: Map<*, *>,
        where: String,
        errors: MutableList<String>,
    ): Map<ReactionMistakeKind, ToneLines> {
        val kindsValue = eventObject[KINDS_KEY] ?: return emptyMap()
        val kindsObject = kindsValue as? Map<*, *>
        if (kindsObject == null) {
            errors += "Kinds of $where must be an object"
            return emptyMap()
        }
        val result = LinkedHashMap<ReactionMistakeKind, ToneLines>()
        for ((key, value) in kindsObject) {
            val kindId = key as? String ?: continue
            val kind = ReactionMistakeKind.fromId(kindId)
            if (kind == null) {
                errors += "Unknown mistake kind '$kindId' in $where"
                continue
            }
            val kindObject = value as? Map<*, *>
            if (kindObject == null) {
                errors += "Kind '$kindId' in $where must be an object"
                continue
            }
            result[kind] = parseToneLines(kindObject, "$where.$KINDS_KEY.$kindId", errors)
        }
        return result
    }

    private fun parseToneLines(
        obj: Map<*, *>,
        where: String,
        errors: MutableList<String>,
    ): ToneLines {
        val result = LinkedHashMap<ReactionTone, Map<String, List<String>>>()
        for ((key, value) in obj) {
            val toneId = key as? String ?: continue
            if (toneId == KINDS_KEY) continue
            val tone = ReactionTone.fromId(toneId)
            if (tone == null) {
                errors += "Unknown tone '$toneId' in $where"
                continue
            }
            val toneObject = value as? Map<*, *>
            if (toneObject == null) {
                errors += "Tone '$toneId' in $where must be an object"
                continue
            }
            val perLanguage = LinkedHashMap<String, List<String>>()
            for ((languageKey, listValue) in toneObject) {
                val language = languageKey as? String ?: continue
                val list = listValue as? List<*>
                if (list == null) {
                    errors += "Language '$language' in $where.$toneId must be a list"
                    continue
                }
                val lines = parseVariants(list, "$where.$toneId.$language", errors)
                if (lines.isNotEmpty()) perLanguage[language] = lines
            }
            if (perLanguage.isNotEmpty()) result[tone] = perLanguage
        }
        return ToneLines(result)
    }

    private fun parseVariants(
        list: List<*>,
        where: String,
        errors: MutableList<String>,
    ): List<String> {
        if (list.isEmpty()) {
            errors += "Empty list in $where"
            return emptyList()
        }
        val lines = ArrayList<String>()
        for (item in list) {
            val text = item as? String
            if (text == null) {
                errors += "Text in $where must be a string"
                continue
            }
            if (text.isBlank()) {
                errors += "Empty text in $where"
                continue
            }
            if (text.length > MAX_TEXT_LENGTH) {
                errors += "Text too long (${text.length} over $MAX_TEXT_LENGTH) in $where: $text"
                continue
            }
            if (text in lines) {
                errors += "Duplicate variant in $where: $text"
                continue
            }
            lines += text
        }
        return lines
    }
}
