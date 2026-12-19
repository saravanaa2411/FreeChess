package io.github.saravanaa2411.chessteacher.core.data.bot

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.saravanaa2411.chessteacher.core.chess.GameState
import io.github.saravanaa2411.chessteacher.core.engine.StrengthLabels
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Loads the bot file from the app assets and checks the real data. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BotCatalogTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private val raw: String by lazy {
        context.assets.open(BotParser.FILE_NAME)
            .bufferedReader(Charsets.UTF_8)
            .use { it.readText() }
    }

    private val bots: List<Bot> by lazy { BotParser.parse(raw) }

    @Test
    fun theFileHasFifteenToTwentyBots() {
        assertTrue("Expected 15 to 20 bots, found ${bots.size}", bots.size in 15..20)
    }

    @Test
    fun everyBotHasNameAvatarBioStyleAndLevel() {
        for (bot in bots) {
            assertTrue("Blank id on ${bot.name}", bot.id.isNotBlank())
            assertTrue("Blank name on ${bot.id}", bot.name.isNotBlank())
            assertTrue("Unknown avatar '${bot.avatar}' on ${bot.id}", BotAvatars.exists(bot.avatar))
            assertTrue("Blank bio on ${bot.id}", bot.bio.isNotBlank())
            assertTrue("Bio of ${bot.id} has a line break", '\n' !in bot.bio && '\r' !in bot.bio)
            assertTrue("Bio of ${bot.id} is too long", bot.bio.length <= BotParser.MAX_BIO_LENGTH)
            assertTrue("Level of ${bot.id} is ${bot.level}", bot.level in 1..20)
        }
    }

    @Test
    fun idsAndNamesAreUnique() {
        assertEquals(bots.size, bots.map { it.id }.toSet().size)
        assertEquals(bots.size, bots.map { it.name }.toSet().size)
    }

    @Test
    fun botsAreOrderedWeakToStrongByLevelAndLabel() {
        val levels = bots.map { it.level }
        assertEquals("The picker must list bots in file order, weak first", levels.sorted(), levels)
        assertEquals(levels.size, levels.toSet().size)
        assertEquals(1, levels.first())
        assertEquals(20, levels.last())

        val labels = bots.map { bot ->
            val elo = StrengthLabels.botElo(bot.id)
            assertNotNull("Bot ${bot.id} has no label in the single table", elo)
            elo!!
        }
        assertEquals("Bot labels must grow from weak to strong", labels.sorted(), labels)
        assertEquals(labels.size, labels.toSet().size)
        assertTrue("Weakest bot is ${labels.first()}", labels.first() <= 500)
        assertTrue("Strongest bot is ${labels.last()}", labels.last() >= 2800)
    }

    @Test
    fun noBotCopiesARealPersonBrandOrChessComBot() {
        val blocked = listOf(
            "chess.com", "lichess", "stockfish", "magnus", "carlsen", "kasparov", "fischer",
            "nakamura", "hikaru", "anand", "karpov", "tal", "botvinnik", "alphazero", "leela",
            "martin", "nelson", "isabel", "emir", "elena", "danny", "daniel", "maria", "mika",
            "reya", "zoe", "linda", "jade", "miguel", "fabiano",
        )
        val brandWords = listOf("chess.com", "google", "apple", "samsung", "nike", "pokemon", "marvel", "disney")
        for (bot in bots) {
            val text = "${bot.name} ${bot.bio}".lowercase()
            for (word in (blocked + brandWords).distinct()) {
                val pattern = Regex("(?<![a-z0-9])${Regex.escape(word.replace("?", ""))}(?![a-z0-9])")
                assertTrue(
                    "Bot ${bot.id} name or bio copies '$word': ${bot.name}: ${bot.bio}",
                    !pattern.containsMatchIn(text),
                )
            }
        }
    }

    @Test
    fun everyStyleIsUsed() {
        assertEquals(BotStyle.entries.toSet(), bots.map { it.style }.toSet())
    }

    @Test
    fun everyBotHasAnOpeningLineOrAnExplicitNoBook() {
        val root = JSONObject(raw)
        val array = root.getJSONArray("bots")
        var withBook = 0
        var withoutBook = 0
        for (index in 0 until array.length()) {
            val json = array.getJSONObject(index)
            val id = json.getString("id")
            val hasOpenings = json.has("openings")
            val noBook = json.optBoolean("noBook", false)
            assertTrue(
                "Bot $id must have openings or an explicit noBook",
                hasOpenings xor noBook,
            )
            if (hasOpenings) withBook++ else withoutBook++
        }
        assertTrue("Expected bots with opening lines", withBook > 0)
        assertTrue("Expected bots with an explicit noBook", withoutBook > 0)
        for (bot in bots) {
            assertTrue("${bot.id} must not have an empty opening line", bot.openings.all { it.isNotEmpty() })
        }
    }

    @Test
    fun everyOpeningLineIsLegalAndEndsInAGoodFen() {
        for (bot in bots) {
            for ((index, line) in bot.openings.withIndex()) {
                assertTrue("${bot.id} opening $index is empty", line.isNotEmpty())
                val state = GameState.startPosition()
                for (move in line) {
                    assertTrue(
                        "${bot.id} opening $index has a non-UCI move $move",
                        Regex("[a-h][1-8][a-h][1-8][qrbn]?").matches(move),
                    )
                    assertTrue(
                        "${bot.id} opening $index has an illegal move $move",
                        state.makeMoveUci(move).isPlayed,
                    )
                }
                assertTrue("${bot.id} opening $index has a bad FEN", GameState.fromFen(state.toFen()) != null)
            }
        }
    }

    @Test
    fun parserReadsOpeningLines() {
        val json = """{"bots":[{"id":"x","name":"X","avatar":"robot","bio":"b","style":"balanced","level":3,"openings":[["E2E4","e7e5"]]}]}"""
        val bot = BotParser.parse(json).single()
        assertEquals(listOf(listOf("e2e4", "e7e5")), bot.openings)
    }

    @Test
    fun parserReadsExplicitNoBook() {
        val json = """{"bots":[{"id":"x","name":"X","avatar":"robot","bio":"b","style":"balanced","level":3,"noBook":true}]}"""
        val bot = BotParser.parse(json).single()
        assertTrue(bot.openings.isEmpty())
    }

    @Test
    fun parserRejectsAMissingBookChoiceAndAConflict() {
        val missing = """{"bots":[{"id":"x","name":"X","avatar":"robot","bio":"b","style":"balanced","level":3}]}"""
        try {
            BotParser.parse(missing)
            fail("A bot with no openings and no noBook must be rejected")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message!!.contains("noBook"))
        }
        val both = """{"bots":[{"id":"x","name":"X","avatar":"robot","bio":"b","style":"balanced","level":3,"noBook":true,"openings":[["e2e4"]]}]}"""
        try {
            BotParser.parse(both)
            fail("A bot with both openings and noBook must be rejected")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message!!.contains("both"))
        }
    }

    @Test
    fun parserRejectsABadAvatarAndAMultiLineBio() {
        val badAvatar = """{"bots":[{"id":"x","name":"X","avatar":"unknown","bio":"b","style":"balanced","level":3,"noBook":true}]}"""
        try {
            BotParser.parse(badAvatar)
            fail("An unknown avatar must be rejected")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message!!.contains("avatar"))
        }
        val multiLine = """{"bots":[{"id":"x","name":"X","avatar":"robot","bio":"line one\nline two","style":"balanced","level":3,"noBook":true}]}"""
        try {
            BotParser.parse(multiLine)
            fail("A multi-line bio must be rejected")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message!!.contains("bio"))
        }
    }

    @Test
    fun parserRejectsABadOpeningMove() {
        val badText = """{"bots":[{"id":"x","name":"X","avatar":"robot","bio":"b","style":"balanced","level":3,"openings":[["e2e4","e7e5","z9z9"]]}]}"""
        try {
            BotParser.parse(badText)
            fail("A bad UCI move must be rejected")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message!!.contains("bad move"))
        }

        val illegal = """{"bots":[{"id":"x","name":"X","avatar":"robot","bio":"b","style":"balanced","level":3,"openings":[["e2e4","e7e5","e2e4"]]}]}"""
        try {
            BotParser.parse(illegal)
            fail("An illegal opening move must be rejected")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message!!.contains("bad move"))
            assertTrue("The error should show the FEN of the position", expected.message!!.contains("in rnbqkbnr"))
        }

        val emptyLine = """{"bots":[{"id":"x","name":"X","avatar":"robot","bio":"b","style":"balanced","level":3,"openings":[[]]}]}"""
        try {
            BotParser.parse(emptyLine)
            fail("An empty opening line must be rejected")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message!!.contains("empty"))
        }
    }

    @Test
    fun aBotWithABadFieldIsRejected() {
        val badLevel = """{"bots":[{"id":"x","name":"X","avatar":"robot","bio":"b","style":"balanced","level":21,"noBook":true}]}"""
        try {
            BotParser.parse(badLevel)
            fail("A level of 21 must be rejected")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message!!.contains("level"))
        }

        val badStyle = """{"bots":[{"id":"x","name":"X","avatar":"robot","bio":"b","style":"loud","level":3,"noBook":true}]}"""
        try {
            BotParser.parse(badStyle)
            fail("An unknown style must be rejected")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message!!.contains("style"))
        }
    }
}
