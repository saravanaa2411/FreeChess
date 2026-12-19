package io.github.saravanaa2411.chessteacher.core.data.messages

import io.github.saravanaa2411.chessteacher.core.data.settings.AppMode
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Parser validation, lookup fallback, picker and tone mapping with no Android and no sleeps. */
class BotMessagesParserTest {

    private val defaultEvents = """
        "gameStart": {"friendly":{"en":["df1","df2","df3"]},"plain":{"en":["dp1","dp2","dp3"]}},
        "botMadeMistake": {
            "friendly":{"en":["dmf1","dmf2","dmf3"]},
            "plain":{"en":["dmp1","dmp2","dmp3"]},
            "kinds":{
                "HungPiece": {"friendly":{"en":["dkhf1","dkhf2","dkhf3"]},"plain":{"en":["dkhp1","dkhp2","dkhp3"]}}
            }
        },
        "gameDrawn": {"friendly":{"en":["dd1","dd2","dd3"]},"plain":{"en":["ddp1","ddp2","ddp3"]}}
    """.trimIndent()

    private val bot1Events = """
        "gameStart": {"friendly":{"en":["b1f1","b1f2","b1f3"]},"plain":{"en":["b1p1","b1p2","b1p3"]}},
        "botMadeMistake": {
            "friendly":{"en":["bmf1","bmf2","bmf3"]},
            "plain":{"en":["bmp1","bmp2","bmp3"]},
            "kinds":{
                "HungPiece": {"friendly":{"en":["bkhf1","bkhf2","bkhf3"]},"plain":{"en":["bkhp1","bkhp2","bkhp3"]}}
            }
        }
    """.trimIndent()

    private fun file(
        bot1: String = bot1Events,
        extraBots: String = "",
        withDefault: Boolean = true,
        defaultEventsText: String = defaultEvents,
    ): String {
        val def = if (withDefault) "\"default\":{$defaultEventsText}," else ""
        val extra = if (extraBots.isBlank()) "" else ",$extraBots"
        return """{"version":1,$def"bots":{"bot1":{$bot1}$extra}}"""
    }

    private fun parse(json: String, known: Set<String> = setOf("bot1")): BotMessagesParseResult =
        BotMessagesParser.parse(json, known)

    @Test
    fun aValidFilePassesWithZeroErrors() {
        val parsed = parse(file())
        assertEquals("Unexpected errors: ${parsed.errors}", emptyList<String>(), parsed.errors)
        assertEquals(1, parsed.messages.version)
        assertTrue(parsed.messages.bots.containsKey("bot1"))
    }

    @Test
    fun unknownBotIdIsReportedAndSkipped() {
        val ghost = """"ghost":{"gameStart":{"friendly":{"en":["g1","g2","g3"]},"plain":{"en":["gp1","gp2","gp3"]}}}"""
        val parsed = parse(file(extraBots = ghost))
        assertTrue(parsed.errors.any { it.contains("Unknown bot id") && it.contains("ghost") })
        assertEquals(setOf("bot1"), parsed.messages.bots.keys)
    }

    @Test
    fun unknownEventIsReportedAndSkipped() {
        val badEvent = """"danceParty":{"friendly":{"en":["x1","x2","x3"]},"plain":{"en":["y1","y2","y3"]}}"""
        val parsed = parse(file(bot1 = "$bot1Events,\"unused\":0".replace("\"unused\":0", badEvent)))
        assertTrue(parsed.errors.any { it.contains("Unknown event") && it.contains("danceParty") })
        assertTrue(parsed.messages.bots.getValue("bot1").containsKey(ReactionEvent.GAME_START))
        assertTrue(parsed.messages.bots.getValue("bot1").keys.none { it.id == "danceParty" })
    }

    @Test
    fun anEmptyListIsReported() {
        val empty = """"gameStart":{"friendly":{"en":[]},"plain":{"en":["p1","p2","p3"]}}"""
        val parsed = parse(
            file(defaultEventsText = defaultEvents.replace(
                """"gameStart": {"friendly":{"en":["df1","df2","df3"]},"plain":{"en":["dp1","dp2","dp3"]}}""",
                empty,
            )),
        )
        assertTrue(parsed.errors.any { it.contains("Empty list") })
    }

    @Test
    fun tooLongTextIsReportedAndDropped() {
        val longText = "x".repeat(BotMessagesParser.MAX_TEXT_LENGTH + 1)
        val longEvent = """"gameStart":{"friendly":{"en":["short1","$longText","short2"]},"plain":{"en":["p1","p2","p3"]}}"""
        val parsed = parse(
            file(defaultEventsText = defaultEvents.replace(
                """"gameStart": {"friendly":{"en":["df1","df2","df3"]},"plain":{"en":["dp1","dp2","dp3"]}}""",
                longEvent,
            )),
        )
        assertTrue(parsed.errors.any { it.contains("too long") })
        val lookup = ReactionLookup(parsed.messages)
        assertEquals(
            listOf("short1", "short2"),
            lookup.variants("other-bot", ReactionEvent.GAME_START, null, ReactionTone.FRIENDLY, "en"),
        )
    }

    @Test
    fun duplicateVariantsAreReported() {
        val dup = """"gameStart":{"friendly":{"en":["same","same","other"]},"plain":{"en":["p1","p2","p3"]}}"""
        val parsed = parse(
            file(bot1 = bot1Events.replace(
                """"gameStart": {"friendly":{"en":["b1f1","b1f2","b1f3"]},"plain":{"en":["b1p1","b1p2","b1p3"]}}""",
                dup,
            )),
        )
        assertTrue(parsed.errors.any { it.contains("Duplicate variant") })
        val lookup = ReactionLookup(parsed.messages)
        assertEquals(
            listOf("same", "other"),
            lookup.variants("bot1", ReactionEvent.GAME_START, null, ReactionTone.FRIENDLY, "en"),
        )
    }

    @Test
    fun missingDefaultSectionIsReported() {
        val parsed = parse(file(withDefault = false))
        assertTrue(parsed.errors.any { it.contains("default") })
        assertTrue(parsed.messages.defaults.isEmpty())
        assertEquals(setOf("bot1"), parsed.messages.bots.keys)
    }

    @Test
    fun badJsonDoesNotThrowAndReturnsEmptyMessages() {
        val parsed = parse("{not valid json")
        assertTrue(parsed.errors.isNotEmpty())
        assertTrue(parsed.messages.defaults.isEmpty())
        assertTrue(parsed.messages.bots.isEmpty())

        val listRoot = parse("[]")
        assertTrue(listRoot.errors.isNotEmpty())
        assertTrue(listRoot.messages.defaults.isEmpty())
    }

    @Test
    fun lookupFollowsTheFallbackOrder() {
        val parsed = parse(file())
        val lookup = ReactionLookup(parsed.messages)

        // bot+kind wins over bot+event.
        assertEquals(
            listOf("bkhf1", "bkhf2", "bkhf3"),
            lookup.variants(
                "bot1", ReactionEvent.BOT_MADE_MISTAKE, ReactionMistakeKind.HUNG_PIECE,
                ReactionTone.FRIENDLY, "en",
            ),
        )
        // Missing bot kind uses the bot event line.
        assertEquals(
            listOf("bmf1", "bmf2", "bmf3"),
            lookup.variants(
                "bot1", ReactionEvent.BOT_MADE_MISTAKE, ReactionMistakeKind.MISSED_MATE,
                ReactionTone.FRIENDLY, "en",
            ),
        )
        // Missing bot line uses the default event line.
        assertEquals(
            listOf("dd1", "dd2", "dd3"),
            lookup.variants("bot1", ReactionEvent.GAME_DRAWN, null, ReactionTone.FRIENDLY, "en"),
        )
        // Missing bot kind line and event line falls to default+kind.
        assertEquals(
            listOf("dkhp1", "dkhp2", "dkhp3"),
            lookup.variants(
                "other-bot", ReactionEvent.BOT_MADE_MISTAKE, ReactionMistakeKind.HUNG_PIECE,
                ReactionTone.PLAIN, "en",
            ),
        )
        // Unknown language falls back to English.
        assertEquals(
            listOf("b1f1", "b1f2", "b1f3"),
            lookup.variants("bot1", ReactionEvent.GAME_START, null, ReactionTone.FRIENDLY, "ta"),
        )
        // No line at all gives an empty list.
        assertEquals(
            emptyList<String>(),
            lookup.variants("bot1", ReactionEvent.HUMAN_RESIGNED, null, ReactionTone.PLAIN, "en"),
        )
    }

    @Test
    fun pickerNeverRepeatsTheLastLineWhenAnotherExists() {
        val variants = listOf("one", "two", "three")
        val rng = Random(42)
        var last: String? = null
        repeat(300) {
            val picked = ReactionPicker.pick(variants, rng, last)
            assertTrue(picked in variants)
            if (last != null) assertNotEquals("The picker repeated '$last'", last, picked)
            last = picked
        }
    }

    @Test
    fun pickerIsDeterministicWithASeed() {
        val variants = listOf("one", "two", "three", "four")
        val first = List(20) { ReactionPicker.pick(variants, Random(7), "two") }
        val second = List(20) { ReactionPicker.pick(variants, Random(7), "two") }
        assertEquals(first, second)
        assertTrue(first.none { it == "two" })
    }

    @Test
    fun pickerHandlesEmptyAndSingleLists() {
        assertNull(ReactionPicker.pick(emptyList(), Random(1), null))
        assertEquals("only", ReactionPicker.pick(listOf("only"), Random(1), "other"))
        assertEquals("only", ReactionPicker.pick(listOf("only"), Random(1), "only"))
        assertEquals("only", ReactionPicker.pick(listOf("only"), Random(1), null))
    }

    @Test
    fun appModeMapsToToneInOnePlace() {
        assertEquals(ReactionTone.FRIENDLY, ReactionTone.of(AppMode.KIDS))
        assertEquals(ReactionTone.PLAIN, ReactionTone.of(AppMode.ADULT))
    }
}
