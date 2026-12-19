package io.github.saravanaa2411.chessteacher.feature.play

import io.github.saravanaa2411.chessteacher.core.data.messages.ReactionEvent
import io.github.saravanaa2411.chessteacher.core.data.messages.ReactionLookup
import io.github.saravanaa2411.chessteacher.core.data.messages.ReactionPicker
import io.github.saravanaa2411.chessteacher.core.data.messages.ReactionTone
import io.github.saravanaa2411.chessteacher.core.data.settings.AppMode
import kotlin.random.Random

/** All numbers of the reaction messages in one place. Plies are half moves. */
object ReactionConstants {
    /** The shortest gap between two normal messages, in plies. */
    const val COOLDOWN_PLIES: Int = 3

    /** An event does not show again within this many plies. */
    const val EVENT_REPEAT_PLIES: Int = 6

    /** One message per 4 full moves on average: one new message token per 8 plies. */
    const val AVERAGE_GAP_PLIES: Int = 8

    /** A small burst of messages at the start of a game, so the first moments can show. */
    const val MESSAGE_BURST: Int = 2

    /** Bot score above this value counts as winning, in centipawns. */
    const val WINNING_SCORE_CP: Int = 500

    /** Bot score below this value counts as losing, in centipawns. */
    const val LOSING_SCORE_CP: Int = -500

    /** How many bot moves in a row the score must stay high or low. */
    const val SCORE_STREAK_MOVES: Int = 2

    /** The bot score jump after a human move that counts as a human blunder, in centipawns. */
    const val HUMAN_BLUNDER_JUMP_CP: Int = 300

    /** The only language of the messages for now. */
    const val LANGUAGE: String = "en"

    /** How long the speech bubble stays on the screen. */
    const val BUBBLE_DURATION_MS: Long = 4_000L

    /** The height always kept for the bot row and bubble above the board, in dp. */
    const val BOT_BAND_HEIGHT_DP: Int = 112
}

/** The event and the line the coordinator chose for one move. */
data class ReactionReply(val event: ReactionEvent, val text: String)

/**
 * Picks which reaction message to show, and when. Pure Kotlin, no Android.
 *
 * Time is counted in plies, not wall time: the caller passes the number of plies of the game.
 * Game-end messages always show. Other messages keep a gap of [ReactionConstants.COOLDOWN_PLIES]
 * and use a token bucket that adds one message per
 * [ReactionConstants.AVERAGE_GAP_PLIES] plies, so the bot stays quiet on average.
 */
class ReactionCoordinator(
    private val lookup: ReactionLookup,
    private val random: Random = Random.Default,
) {

    private var lastMessagePly: Int? = null
    private val lastEventPly = mutableMapOf<ReactionEvent, Int>()
    private var tokens = ReactionConstants.MESSAGE_BURST.toDouble()
    private var lastRefillPly = 0
    private var lastShownLine: String? = null

    /** The line shown last, so the bot never repeats it. */
    val lastShown: String? get() = lastShownLine

    /** Starts a fresh game: no history, no cooldown and a full burst. */
    fun reset() {
        lastMessagePly = null
        lastEventPly.clear()
        tokens = ReactionConstants.MESSAGE_BURST.toDouble()
        lastRefillPly = 0
        lastShownLine = null
    }

    /**
     * Returns the text to show for [moments] at [ply], or null for silence.
     * [botId] picks the lines of the bot, with the P2.8 fallback to the default lines.
     */
    fun onMoments(
        moments: List<ReactionMoment>,
        ply: Int,
        botId: String,
        mode: AppMode,
    ): ReactionReply? {
        if (moments.isEmpty()) return null
        refill(ply)
        val ordered = moments.sortedByDescending { priorityOf(it.event) }
        val tone = ReactionTone.of(mode)

        val gameEnd = ordered.firstOrNull { isGameEnd(it.event) }
        if (gameEnd != null) {
            return show(gameEnd, ply, botId, tone, always = true)
        }

        if (!canShowNormal(ply)) return null
        for (moment in ordered) {
            val previous = lastEventPly[moment.event]
            if (previous != null && ply - previous < ReactionConstants.EVENT_REPEAT_PLIES) continue
            val text = pickText(moment, botId, tone) ?: continue
            tokens = (tokens - 1.0).coerceAtLeast(0.0)
            record(moment.event, ply, text)
            return ReactionReply(moment.event, text)
        }
        return null
    }

    private fun show(
        moment: ReactionMoment,
        ply: Int,
        botId: String,
        tone: ReactionTone,
        always: Boolean,
    ): ReactionReply? {
        val previous = lastEventPly[moment.event]
        if (!always && previous != null && ply - previous < ReactionConstants.EVENT_REPEAT_PLIES) {
            return null
        }
        val text = pickText(moment, botId, tone) ?: return null
        if (!always) tokens = (tokens - 1.0).coerceAtLeast(0.0)
        record(moment.event, ply, text)
        return ReactionReply(moment.event, text)
    }

    private fun pickText(moment: ReactionMoment, botId: String, tone: ReactionTone): String? {
        val variants = lookup.variants(
            botId = botId,
            event = moment.event,
            kind = moment.mistakeKind,
            tone = tone,
            language = ReactionConstants.LANGUAGE,
        )
        return ReactionPicker.pick(variants, random, lastShownLine)
    }

    private fun record(event: ReactionEvent, ply: Int, text: String) {
        lastMessagePly = ply
        lastEventPly[event] = ply
        lastShownLine = text
    }

    private fun canShowNormal(ply: Int): Boolean {
        val last = lastMessagePly
        if (last != null && ply - last < ReactionConstants.COOLDOWN_PLIES) return false
        return tokens >= 1.0
    }

    private fun refill(ply: Int) {
        if (ply < lastRefillPly) {
            // An undo went back in time. Do not give tokens for the backward jump.
            lastRefillPly = ply
            return
        }
        val delta = ply - lastRefillPly
        if (delta > 0) {
            tokens = minOf(
                ReactionConstants.MESSAGE_BURST.toDouble(),
                tokens + delta.toDouble() / ReactionConstants.AVERAGE_GAP_PLIES,
            )
            lastRefillPly = ply
        }
    }

    private fun isGameEnd(event: ReactionEvent): Boolean = event in GAME_END_EVENTS

    private fun priorityOf(event: ReactionEvent): Int = when (event) {
        in GAME_END_EVENTS -> 5
        ReactionEvent.BOT_MADE_MISTAKE -> 4
        ReactionEvent.HUMAN_BLUNDER -> 3
        ReactionEvent.HUMAN_GIVES_CHECK, ReactionEvent.BOT_GIVES_CHECK -> 2
        ReactionEvent.HUMAN_CAPTURES, ReactionEvent.BOT_CAPTURES -> 1
        else -> 0
    }

    private companion object {
        val GAME_END_EVENTS = setOf(
            ReactionEvent.GAME_WON_BY_BOT,
            ReactionEvent.GAME_WON_BY_HUMAN,
            ReactionEvent.GAME_DRAWN,
            ReactionEvent.HUMAN_RESIGNED,
        )
    }
}
