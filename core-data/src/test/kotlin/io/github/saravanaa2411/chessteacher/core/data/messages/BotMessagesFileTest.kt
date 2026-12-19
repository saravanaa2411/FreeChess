package io.github.saravanaa2411.chessteacher.core.data.messages

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.saravanaa2411.chessteacher.core.data.bot.Bot
import io.github.saravanaa2411.chessteacher.core.data.bot.BotCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Loads bots.json and bot_messages.json together and checks the real data file. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BotMessagesFileTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private val bots: List<Bot> by lazy { BotCatalog.load(context) }

    private val rawMessages: String by lazy {
        context.assets.open(BotMessagesParser.FILE_NAME)
            .bufferedReader(Charsets.UTF_8)
            .use { it.readText() }
    }

    private val result: BotMessagesParseResult by lazy {
        BotMessagesParser.parse(rawMessages, bots.map { it.id }.toSet())
    }

    private val lookup: ReactionLookup by lazy { ReactionLookup(result.messages) }

    private fun everyToneList(messages: BotMessages): List<Pair<String, List<String>>> {
        val out = mutableListOf<Pair<String, List<String>>>()
        fun addToneLines(name: String, toneLines: ToneLines) {
            for ((tone, languages) in toneLines.lines) {
                for ((language, lines) in languages) {
                    out += "$name/${tone.id}/$language" to lines
                }
            }
        }
        fun addEvents(prefix: String, events: Map<ReactionEvent, EventLines>) {
            for ((event, lines) in events) {
                addToneLines("$prefix/${event.id}", lines.eventLines)
                for ((kind, kindLines) in lines.kindLines) {
                    addToneLines("$prefix/${event.id}/${kind.id}", kindLines)
                }
            }
        }
        addEvents("default", messages.defaults)
        for ((botId, events) in messages.bots) addEvents(botId, events)
        return out
    }

    @Test
    fun theRealFilePassesTheParserWithZeroErrors() {
        assertEquals("Parser errors: ${result.errors}", emptyList<String>(), result.errors)
        assertEquals(1, result.messages.version)
        assertEquals(
            ReactionEvent.entries.toSet(),
            result.messages.defaults.keys,
        )
    }

    @Test
    fun everyBotHasAtLeastThreeVariantsForEachEventInBothTones() {
        assertTrue("Expected bots in bots.json", bots.isNotEmpty())
        assertTrue(
            "The message file must cover every bot of bots.json",
            result.messages.bots.keys.containsAll(bots.map { it.id }),
        )
        for (bot in bots) {
            for (event in ReactionEvent.entries) {
                for (tone in ReactionTone.entries) {
                    for (language in listOf("en")) {
                        val lines = lookup.variants(bot.id, event, null, tone, language)
                        assertTrue(
                            "${bot.id} $event $tone/$language has ${lines.size} variants",
                            lines.size >= 3,
                        )
                    }
                }
            }
        }
    }

    @Test
    fun everyLineIsShortNotEmptyAndUnique() {
        val all = everyToneList(result.messages)
        assertTrue("Expected lines in the file", all.isNotEmpty())
        for ((where, lines) in all) {
            assertTrue("Empty list at $where", lines.isNotEmpty())
            assertEquals("Duplicate lines at $where: $lines", lines.size, lines.toSet().size)
            for (line in lines) {
                assertTrue("Empty line at $where", line.isNotBlank())
                assertTrue("Line is ${line.length} characters at $where: $line", line.length < 60)
                assertTrue("Line has a line break at $where: $line", '\n' !in line && '\r' !in line)
            }
        }
    }

    @Test
    fun friendlyLinesUseNoBlockWords() {
        val blockList = listOf(
            "stupid", "dumb", "idiot", "fool", "loser", "shut up", "hate",
            "kill", "destroy", "smash", "crush", "dead", "die", "scary",
            "monster", "ugly", "fat", "cry", "bad", "terrible", "awful", "worst",
        )
        val patterns = blockList.map { Regex("\\b${Regex.escape(it)}\\b", RegexOption.IGNORE_CASE) }
        val friendly = everyToneList(result.messages)
            .filter { (where, _) -> where.contains("/${ReactionTone.FRIENDLY.id}/") }
        assertTrue("Expected friendly lines", friendly.isNotEmpty())
        for ((where, lines) in friendly) {
            for (line in lines) {
                for (pattern in patterns) {
                    assertTrue(
                        "Blocked word '${pattern.pattern}' in friendly line at $where: $line",
                        !pattern.containsMatchIn(line),
                    )
                }
            }
        }
    }

    @Test
    fun theDefaultSectionHasEveryEventInBothTones() {
        for (event in ReactionEvent.entries) {
            for (tone in ReactionTone.entries) {
                val lines = lookup.variants("unknown-bot", event, null, tone, "en")
                assertTrue("No default lines for $event $tone", lines.size >= 3)
            }
        }
    }
}
