package io.github.saravanaa2411.chessteacher.feature.play

import io.github.saravanaa2411.chessteacher.core.data.messages.BotMessages
import io.github.saravanaa2411.chessteacher.core.data.messages.EventLines
import io.github.saravanaa2411.chessteacher.core.data.messages.ReactionEvent
import io.github.saravanaa2411.chessteacher.core.data.messages.ReactionMistakeKind
import io.github.saravanaa2411.chessteacher.core.data.messages.ReactionTone
import io.github.saravanaa2411.chessteacher.core.data.messages.ToneLines

/** Helpers for reaction message tests. No Android and no sleeps. */
fun toneLines(prefix: String): ToneLines = ToneLines(
    mapOf(
        ReactionTone.FRIENDLY to mapOf(
            "en" to listOf("$prefix-f1", "$prefix-f2", "$prefix-f3"),
        ),
        ReactionTone.PLAIN to mapOf(
            "en" to listOf("$prefix-p1", "$prefix-p2", "$prefix-p3"),
        ),
    ),
)

fun eventLines(prefix: String, withKinds: Boolean = false): EventLines {
    val kindLines = if (!withKinds) {
        emptyMap()
    } else {
        ReactionMistakeKind.entries.associateWith { kind -> toneLines("$prefix-${kind.id}") }
    }
    return EventLines(toneLines(prefix), kindLines)
}

/** A bot with a line for every event in both tones. */
fun allEventMessages(botId: String = "pip"): BotMessages {
    val botEvents = ReactionEvent.entries.associateWith { event ->
        eventLines("$botId-${event.id}", withKinds = event == ReactionEvent.BOT_MADE_MISTAKE)
    }
    return BotMessages(
        version = 1,
        defaults = emptyMap(),
        bots = mapOf(botId to botEvents),
    )
}

/** A bot with no lines at all, and default lines for the given events. */
fun fallbackMessages(
    botId: String = "pip",
    defaultEvents: Set<ReactionEvent>,
): BotMessages = BotMessages(
    version = 1,
    defaults = defaultEvents.associateWith { event -> eventLines("default-${event.id}") },
    bots = mapOf(botId to emptyMap()),
)

/** A bot with only the given events and no default section. */
fun onlyEventMessages(
    botId: String = "pip",
    events: Set<ReactionEvent>,
): BotMessages = BotMessages(
    version = 1,
    defaults = emptyMap(),
    bots = mapOf(botId to events.associateWith { event -> eventLines("$botId-${event.id}") }),
)
