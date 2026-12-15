package io.github.saravanaa2411.chessteacher.core.data.bot

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.saravanaa2411.chessteacher.core.chess.GameState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Loads the bot file from the app assets and checks its content. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BotCatalogTest {

    private val bots: List<Bot> by lazy {
        BotCatalog.load(ApplicationProvider.getApplicationContext<Context>())
    }

    @Test
    fun theFileHasFifteenToTwentyBots() {
        assertTrue("Expected 15 to 20 bots, found ${bots.size}", bots.size in 15..20)
    }

    @Test
    fun everyBotHasNameAvatarBioStyleAndLevel() {
        for (bot in bots) {
            assertTrue("Blank id on ${bot.name}", bot.id.isNotBlank())
            assertTrue("Blank name on ${bot.id}", bot.name.isNotBlank())
            assertTrue("Blank avatar on ${bot.id}", bot.avatar.isNotBlank())
            assertTrue("Blank bio on ${bot.id}", bot.bio.isNotBlank())
            assertTrue("Level of ${bot.id} is ${bot.level}", bot.level in 1..20)
            assertTrue("Elo of ${bot.id} is ${bot.elo}", bot.elo in 400..3000)
        }
    }

    @Test
    fun idsAndNamesAreUnique() {
        assertEquals(bots.size, bots.map { it.id }.toSet().size)
        assertEquals(bots.size, bots.map { it.name }.toSet().size)
    }

    @Test
    fun theBotsCoverWeakToStrongInOrder() {
        val elos = bots.map { it.elo }
        assertEquals(elos.sorted(), elos)
        assertEquals(elos.size, elos.toSet().size)
        assertTrue("Weakest bot is ${elos.first()}", elos.first() <= 500)
        assertTrue("Strongest bot is ${elos.last()}", elos.last() >= 2800)
    }

    @Test
    fun theStrongerTheBotTheHigherItsLevel() {
        val levels = bots.map { it.level }
        assertEquals(levels.sorted(), levels)
        assertEquals(1, levels.first())
        assertEquals(20, levels.last())
    }

    @Test
    fun everyStyleIsUsed() {
        assertEquals(BotStyle.entries.toSet(), bots.map { it.style }.toSet())
    }

    @Test
    fun someBotsHaveOpeningLinesAndSomeHaveNone() {
        assertTrue("Expected bots with openings", bots.any { it.openings.isNotEmpty() })
        assertTrue("Expected bots with no openings", bots.any { it.openings.isEmpty() })
    }

    @Test
    fun everyOpeningLineIsLegalAndEndsInAGoodFen() {
        for (bot in bots) {
            for ((index, line) in bot.openings.withIndex()) {
                assertTrue("${bot.id} opening $index is empty", line.isNotEmpty())
                val state = GameState.startPosition()
                for (move in line) {
                    assertTrue("${bot.id} opening $index has a non-UCI move $move", Regex("[a-h][1-8][a-h][1-8][qrbn]?").matches(move))
                    assertTrue("${bot.id} opening $index has an illegal move $move", state.makeMoveUci(move).isPlayed)
                }
                assertTrue("${bot.id} opening $index has a bad FEN", GameState.fromFen(state.toFen()) != null)
            }
        }
    }

    @Test
    fun parserReadsOpeningLines() {
        val json = """{"bots":[{"id":"x","name":"X","avatar":"X","bio":"b","style":"balanced","elo":900,"level":3,"openings":[["E2E4","e7e5"]]}]}"""
        val bot = BotParser.parse(json).single()
        assertEquals(listOf(listOf("e2e4", "e7e5")), bot.openings)
    }

    @Test
    fun parserRejectsABadOpeningMove() {
        val badText = """{"bots":[{"id":"x","name":"X","avatar":"X","bio":"b","style":"balanced","elo":900,"level":3,"openings":[["e2e4","e7e5","z9z9"]]}]}"""
        try {
            BotParser.parse(badText)
            fail("A bad UCI move must be rejected")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message!!.contains("bad move"))
        }

        val illegal = """{"bots":[{"id":"x","name":"X","avatar":"X","bio":"b","style":"balanced","elo":900,"level":3,"openings":[["e2e4","e7e5","e2e4"]]}]}"""
        try {
            BotParser.parse(illegal)
            fail("An illegal opening move must be rejected")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message!!.contains("bad move"))
            assertTrue("The error should show the FEN of the position", expected.message!!.contains("in rnbqkbnr"))
        }

        val emptyLine = """{"bots":[{"id":"x","name":"X","avatar":"X","bio":"b","style":"balanced","elo":900,"level":3,"openings":[[]]}]}"""
        try {
            BotParser.parse(emptyLine)
            fail("An empty opening line must be rejected")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message!!.contains("empty"))
        }
    }

    @Test
    fun aBotWithABadFieldIsRejected() {
        val badLevel = """{"bots":[{"id":"x","name":"X","avatar":"X","bio":"b","style":"balanced","elo":900,"level":21}]}"""
        try {
            BotParser.parse(badLevel)
            fail("A level of 21 must be rejected")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message!!.contains("level"))
        }

        val badStyle = """{"bots":[{"id":"x","name":"X","avatar":"X","bio":"b","style":"loud","elo":900,"level":3}]}"""
        try {
            BotParser.parse(badStyle)
            fail("An unknown style must be rejected")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message!!.contains("style"))
        }
    }
}
