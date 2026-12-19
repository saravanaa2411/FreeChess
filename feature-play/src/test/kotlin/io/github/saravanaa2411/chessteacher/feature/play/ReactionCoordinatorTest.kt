package io.github.saravanaa2411.chessteacher.feature.play

import io.github.saravanaa2411.chessteacher.core.data.messages.BotMessages
import io.github.saravanaa2411.chessteacher.core.data.messages.ReactionEvent
import io.github.saravanaa2411.chessteacher.core.data.messages.ReactionLookup
import io.github.saravanaa2411.chessteacher.core.data.settings.AppMode
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The coordinator: cooldown, repeat limit, priority, fallback, tones and silence. */
class ReactionCoordinatorTest {

    private fun coordinator(messages: BotMessages = allEventMessages(), seed: Int = 1) =
        ReactionCoordinator(ReactionLookup(messages), Random(seed))

    private fun moment(event: ReactionEvent) = listOf(ReactionMoment(event))

    @Test
    fun oneMessageAtMostEveryThreePliesWithTheBurst() {
        val coordinator = coordinator()
        // Ply 0 uses the first burst token.
        assertNotNull(coordinator.onMoments(moment(ReactionEvent.GAME_START), 0, "pip", AppMode.ADULT))
        // Plies 1 and 2 are inside the 3-ply cooldown.
        assertNull(coordinator.onMoments(moment(ReactionEvent.HUMAN_CAPTURES), 1, "pip", AppMode.ADULT))
        assertNull(coordinator.onMoments(moment(ReactionEvent.BOT_CAPTURES), 2, "pip", AppMode.ADULT))
        // Ply 3 is allowed by the cooldown and the second burst token.
        assertNotNull(coordinator.onMoments(moment(ReactionEvent.HUMAN_CAPTURES), 3, "pip", AppMode.ADULT))
    }

    @Test
    fun gameEndAlwaysShowsEvenDuringCooldown() {
        val coordinator = coordinator()
        assertNotNull(coordinator.onMoments(moment(ReactionEvent.GAME_START), 0, "pip", AppMode.ADULT))
        val reply = coordinator.onMoments(moment(ReactionEvent.GAME_WON_BY_HUMAN), 1, "pip", AppMode.ADULT)
        assertNotNull("A game end must show even inside the cooldown", reply)
        assertEquals(ReactionEvent.GAME_WON_BY_HUMAN, reply!!.event)
    }

    @Test
    fun anEventDoesNotRepeatWithinSixPlies() {
        val messages = onlyEventMessages(events = setOf(ReactionEvent.GAME_START))
        val coordinator = coordinator(messages)
        assertNotNull(coordinator.onMoments(moment(ReactionEvent.GAME_START), 0, "pip", AppMode.ADULT))
        assertNull(coordinator.onMoments(moment(ReactionEvent.GAME_START), 3, "pip", AppMode.ADULT))
        // Seven plies later the same event may show again.
        assertNotNull(coordinator.onMoments(moment(ReactionEvent.GAME_START), 7, "pip", AppMode.ADULT))
    }

    @Test
    fun priorityChoosesGameEndThenMistakeThenBlunderThenCheckThenCapture() {
        val messages = allEventMessages()
        val cases = listOf(
            listOf(ReactionEvent.BOT_CAPTURES, ReactionEvent.BOT_GIVES_CHECK) to ReactionEvent.BOT_GIVES_CHECK,
            listOf(ReactionEvent.HUMAN_GIVES_CHECK, ReactionEvent.HUMAN_BLUNDER) to ReactionEvent.HUMAN_BLUNDER,
            listOf(ReactionEvent.HUMAN_BLUNDER, ReactionEvent.BOT_MADE_MISTAKE) to ReactionEvent.BOT_MADE_MISTAKE,
            listOf(
                ReactionEvent.BOT_MADE_MISTAKE,
                ReactionEvent.GAME_DRAWN,
            ) to ReactionEvent.GAME_DRAWN,
            listOf(ReactionEvent.BOT_CAPTURES, ReactionEvent.BOT_GIVES_CHECK, ReactionEvent.HUMAN_CAPTURES) to
                ReactionEvent.BOT_GIVES_CHECK,
        )
        for ((events, expected) in cases) {
            val coordinator = coordinator(messages)
            val reply = coordinator.onMoments(events.map { ReactionMoment(it) }, 0, "pip", AppMode.ADULT)
            assertEquals("Wrong priority for $events", expected, reply?.event)
        }
    }

    @Test
    fun aBotWithoutALineIsSilentAndFallsBackToTheDefaultLines() {
        val silent = coordinator(fallbackMessages(defaultEvents = emptySet()))
        assertNull(silent.onMoments(moment(ReactionEvent.GAME_START), 0, "pip", AppMode.ADULT))

        val fallback = coordinator(fallbackMessages(defaultEvents = setOf(ReactionEvent.GAME_START)))
        val reply = fallback.onMoments(moment(ReactionEvent.GAME_START), 0, "pip", AppMode.ADULT)
        assertNotNull("The default lines must work", reply)
        assertTrue(reply!!.text.startsWith("default-gameStart-"))
    }

    @Test
    fun kidsModePicksFriendlyLinesAndAdultModePicksPlainLines() {
        val messages = allEventMessages()
        val kids = coordinator(messages, seed = 7)
            .onMoments(moment(ReactionEvent.BOT_CAPTURES), 0, "pip", AppMode.KIDS)
        val adult = coordinator(messages, seed = 7)
            .onMoments(moment(ReactionEvent.BOT_CAPTURES), 0, "pip", AppMode.ADULT)
        assertNotNull(kids)
        assertNotNull(adult)
        assertTrue("Kids must use friendly lines: ${kids!!.text}", kids.text.contains("-f"))
        assertTrue("Adult must use plain lines: ${adult!!.text}", adult.text.contains("-p"))
    }

    @Test
    fun theBotDoesNotRepeatItsLastLine() {
        val messages = onlyEventMessages(events = ReactionEvent.entries.toSet())
        val coordinator = coordinator(messages, seed = 11)
        var last: String? = null
        var ply = 0
        // Different events, spaced out enough for the cooldown and the token bucket.
        val events = ReactionEvent.entries
        var shown = 0
        for (event in events) {
            val reply = coordinator.onMoments(moment(event), ply, "pip", AppMode.ADULT)
            if (reply != null) {
                if (last != null) assertNotEquals("Repeated line", last, reply.text)
                last = reply.text
                shown++
            }
            ply += 9
        }
        assertTrue("Need some messages: $shown", shown >= 5)
        assertEquals(coordinator.lastShown, last)
    }

    @Test
    fun theLongRunAverageStaysNearOneMessagePerFourMoves() {
        val messages = onlyEventMessages(events = ReactionEvent.entries.toSet())
        val coordinator = coordinator(messages)
        // A game ends only once, so the average test uses normal events only.
        val events = ReactionEvent.entries.filter {
            it !in setOf(
                ReactionEvent.GAME_WON_BY_BOT,
                ReactionEvent.GAME_WON_BY_HUMAN,
                ReactionEvent.GAME_DRAWN,
                ReactionEvent.HUMAN_RESIGNED,
            )
        }
        var messagesShown = 0
        // 160 half moves = 80 full moves. The cap is about one message per 4 moves.
        for (ply in 0..160) {
            // Choose an event that did not show in the last 6 plies.
            val event = events[(ply / 8) % events.size]
            val reply = coordinator.onMoments(moment(event), ply, "pip", AppMode.ADULT)
            if (reply != null) messagesShown++
        }
        val maxMessages = 2 + (160 - 8) / ReactionConstants.AVERAGE_GAP_PLIES + 1
        assertTrue(
            "Too chatty: $messagesShown messages in 80 moves",
            messagesShown <= maxMessages,
        )
        assertTrue("The bot must still speak sometimes: $messagesShown", messagesShown >= 10)
    }

    @Test
    fun resetStartsAFreshGame() {
        val coordinator = coordinator()
        assertNotNull(coordinator.onMoments(moment(ReactionEvent.GAME_START), 0, "pip", AppMode.ADULT))
        assertNull(coordinator.onMoments(moment(ReactionEvent.HUMAN_CAPTURES), 1, "pip", AppMode.ADULT))
        coordinator.reset()
        assertNull(coordinator.lastShown)
        assertNotNull(coordinator.onMoments(moment(ReactionEvent.HUMAN_CAPTURES), 1, "pip", AppMode.ADULT))
    }

    @Test
    fun allNumbersLiveInTheConstantsTable() {
        assertEquals(3, ReactionConstants.COOLDOWN_PLIES)
        assertEquals(6, ReactionConstants.EVENT_REPEAT_PLIES)
        assertEquals(8, ReactionConstants.AVERAGE_GAP_PLIES)
        assertEquals(500, ReactionConstants.WINNING_SCORE_CP)
        assertEquals(-500, ReactionConstants.LOSING_SCORE_CP)
        assertEquals(2, ReactionConstants.SCORE_STREAK_MOVES)
        assertEquals(300, ReactionConstants.HUMAN_BLUNDER_JUMP_CP)
        assertEquals(4000L, ReactionConstants.BUBBLE_DURATION_MS)
        assertFalse(ReactionConstants.BOT_BAND_HEIGHT_DP <= 0)
    }
}
