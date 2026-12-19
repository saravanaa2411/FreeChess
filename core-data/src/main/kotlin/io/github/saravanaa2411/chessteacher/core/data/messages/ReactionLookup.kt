package io.github.saravanaa2411.chessteacher.core.data.messages

/**
 * Finds the lines for a bot moment. Pure Kotlin, no Android imports.
 *
 * Fallback order: bot+kind -> bot+event -> default+kind -> default+event -> empty list.
 * A missing language falls back to English. An empty list is the normal "no line" result.
 */
class ReactionLookup(private val messages: BotMessages) {

    fun variants(
        botId: String,
        event: ReactionEvent,
        kind: ReactionMistakeKind?,
        tone: ReactionTone,
        language: String = BotMessagesParser.FALLBACK_LANGUAGE,
    ): List<String> {
        val botEvent = messages.bots[botId]?.get(event)
        val defaultEvent = messages.defaults[event]
        val candidates = buildList {
            if (kind != null) botEvent?.kindLines?.get(kind)?.let { add(it) }
            if (botEvent != null) add(botEvent.eventLines)
            if (kind != null) defaultEvent?.kindLines?.get(kind)?.let { add(it) }
            if (defaultEvent != null) add(defaultEvent.eventLines)
        }
        for (toneLines in candidates) {
            for (code in languageOrder(language)) {
                val lines = toneLines.forTone(tone, code)
                if (lines.isNotEmpty()) return lines
            }
        }
        return emptyList()
    }

    private fun languageOrder(language: String): List<String> {
        val fallback = BotMessagesParser.FALLBACK_LANGUAGE
        return if (language == fallback) listOf(fallback) else listOf(language, fallback)
    }
}
