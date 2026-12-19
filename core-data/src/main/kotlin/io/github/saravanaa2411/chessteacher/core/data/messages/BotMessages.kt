package io.github.saravanaa2411.chessteacher.core.data.messages

import io.github.saravanaa2411.chessteacher.core.data.settings.AppMode

/** A moment in a game that can trigger a bot reaction. Only events the game can detect. */
enum class ReactionEvent(val id: String) {
    GAME_START("gameStart"),
    HUMAN_PLAYS_BLACK("humanPlaysBlack"),
    BOT_MADE_MISTAKE("botMadeMistake"),
    HUMAN_CAPTURES("humanCaptures"),
    HUMAN_GIVES_CHECK("humanGivesCheck"),
    BOT_GIVES_CHECK("botGivesCheck"),
    BOT_CAPTURES("botCaptures"),
    BOT_WINNING("botWinning"),
    BOT_LOSING("botLosing"),
    HUMAN_BLUNDER("humanBlunder"),
    HUMAN_USED_HINT("humanUsedHint"),
    GAME_WON_BY_BOT("gameWonByBot"),
    GAME_WON_BY_HUMAN("gameWonByHuman"),
    GAME_DRAWN("gameDrawn"),
    HUMAN_RESIGNED("humanResigned"),
    HUMAN_TOOK_BACK("humanTookBack");

    companion object {
        fun fromId(id: String): ReactionEvent? = entries.firstOrNull { it.id == id }
    }
}

/** How the bot speaks. Kids mode is friendly, Adult mode is plain. */
enum class ReactionTone(val id: String) {
    FRIENDLY("friendly"),
    PLAIN("plain");

    companion object {
        fun fromId(id: String): ReactionTone? = entries.firstOrNull { it.id == id }

        /** The one place that maps the app mode to a tone. */
        fun of(mode: AppMode): ReactionTone = when (mode) {
            AppMode.KIDS -> FRIENDLY
            AppMode.ADULT -> PLAIN
        }
    }
}

/** The optional kind of a bot mistake, for lines that fit one kind. */
enum class ReactionMistakeKind(val id: String) {
    MISSED_TACTIC("MissedTactic"),
    HUNG_PIECE("HungPiece"),
    PASSIVE_MOVE("PassiveMove"),
    MISSED_MATE("MissedMate"),
    MISSED_FREE_CAPTURE("MissedFreeCapture");

    companion object {
        fun fromId(id: String): ReactionMistakeKind? = entries.firstOrNull { it.id == id }
    }
}

/** Lines of one tone, per language code, in file order. */
class ToneLines(val lines: Map<ReactionTone, Map<String, List<String>>>) {
    fun forTone(tone: ReactionTone, language: String): List<String> =
        lines[tone]?.get(language).orEmpty()
}

/** The lines of one event: plain event lines and optional lines per mistake kind. */
class EventLines(
    val eventLines: ToneLines,
    val kindLines: Map<ReactionMistakeKind, ToneLines> = emptyMap(),
)

/** All bot messages: the default section and the lines of each bot id. */
data class BotMessages(
    val version: Int,
    val defaults: Map<ReactionEvent, EventLines>,
    val bots: Map<String, Map<ReactionEvent, EventLines>>,
)
