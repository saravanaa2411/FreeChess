package io.github.saravanaa2411.chessteacher.feature.play

import io.github.saravanaa2411.chessteacher.core.chess.Color
import io.github.saravanaa2411.chessteacher.core.chess.GameResult
import io.github.saravanaa2411.chessteacher.core.chess.GameState
import io.github.saravanaa2411.chessteacher.core.chess.Move
import io.github.saravanaa2411.chessteacher.core.chess.MoveFeatures
import io.github.saravanaa2411.chessteacher.core.data.messages.ReactionEvent
import io.github.saravanaa2411.chessteacher.core.data.messages.ReactionMistakeKind
import io.github.saravanaa2411.chessteacher.core.engine.MistakeKind

/** One event of a move, with the mistake kind when the event is a bot mistake. */
data class ReactionMoment(
    val event: ReactionEvent,
    val mistakeKind: ReactionMistakeKind? = null,
)

/**
 * Finds the reaction moments of one game from facts the game already has.
 * Pure Kotlin, no Android. It runs no engine search.
 *
 * Score events need the bot's own score in centipawns from the bot's side. When a move has no
 * score (a book move, a plain engine move, a mate score), the score events stay silent and
 * the score history starts again.
 */
class ReactionEvents(private val humanColor: Color) {

    private val botColor: Color = humanColor.opposite()
    private var previousBotScoreCp: Int? = null
    private var winningStreak = 0
    private var losingStreak = 0
    private var scoreState = ScoreState.NONE

    private enum class ScoreState { NONE, NEUTRAL, WINNING, LOSING }

    /** The events at the start of a new game. Never called on resume. */
    fun newGameEvents(): List<ReactionMoment> {
        reset()
        val moments = mutableListOf<ReactionMoment>()
        if (humanColor == Color.BLACK) moments += ReactionMoment(ReactionEvent.HUMAN_PLAYS_BLACK)
        moments += ReactionMoment(ReactionEvent.GAME_START)
        return moments
    }

    /** Starts the score history again, for a new game or a resume. */
    fun reset() {
        previousBotScoreCp = null
        winningStreak = 0
        losingStreak = 0
        scoreState = ScoreState.NONE
    }

    /** The events of a move of the human. */
    fun onHumanMove(before: GameState, move: Move, after: GameState): List<ReactionMoment> {
        val moments = mutableListOf<ReactionMoment>()
        val features = MoveFeatures.of(before, move)
        if (features.isCapture) moments += ReactionMoment(ReactionEvent.HUMAN_CAPTURES)
        if (features.givesCheck) moments += ReactionMoment(ReactionEvent.HUMAN_GIVES_CHECK)
        addGameEnd(after.result, moments)
        return moments
    }

    /**
     * The events of a move of the bot. [picked] gives the mistake facts and [botScoreCp] is
     * the score of the bot's search in centipawns from the bot's side, or null when unknown.
     */
    fun onBotMove(
        before: GameState,
        move: Move,
        after: GameState,
        picked: PickedMove?,
        botScoreCp: Int?,
    ): List<ReactionMoment> {
        val moments = mutableListOf<ReactionMoment>()
        val features = MoveFeatures.of(before, move)
        if (picked?.wasMistake == true) {
            moments += ReactionMoment(
                event = ReactionEvent.BOT_MADE_MISTAKE,
                mistakeKind = picked.kind?.let(::reactionKindOf),
            )
        }
        if (features.isCapture) moments += ReactionMoment(ReactionEvent.BOT_CAPTURES)
        if (features.givesCheck) moments += ReactionMoment(ReactionEvent.BOT_GIVES_CHECK)
        addScoreEvents(botScoreCp, moments)
        addGameEnd(after.result, moments)
        return moments
    }

    /** The human asked for and saw a hint. */
    fun onHint(): List<ReactionMoment> = listOf(ReactionMoment(ReactionEvent.HUMAN_USED_HINT))

    /** The human took back a move. */
    fun onTakeBack(): List<ReactionMoment> = listOf(ReactionMoment(ReactionEvent.HUMAN_TOOK_BACK))

    /** The human resigned the game. */
    fun onResign(): List<ReactionMoment> = listOf(ReactionMoment(ReactionEvent.HUMAN_RESIGNED))

    private fun addScoreEvents(botScoreCp: Int?, moments: MutableList<ReactionMoment>) {
        if (botScoreCp == null) {
            // No score for this move: do not fire score events and start the history again.
            previousBotScoreCp = null
            winningStreak = 0
            losingStreak = 0
            return
        }
        val previous = previousBotScoreCp
        if (previous != null && botScoreCp - previous >= ReactionConstants.HUMAN_BLUNDER_JUMP_CP) {
            moments += ReactionMoment(ReactionEvent.HUMAN_BLUNDER)
        }
        previousBotScoreCp = botScoreCp
        when {
            botScoreCp > ReactionConstants.WINNING_SCORE_CP -> {
                losingStreak = 0
                winningStreak++
                if (winningStreak >= ReactionConstants.SCORE_STREAK_MOVES && scoreState != ScoreState.WINNING) {
                    scoreState = ScoreState.WINNING
                    moments += ReactionMoment(ReactionEvent.BOT_WINNING)
                }
            }

            botScoreCp < ReactionConstants.LOSING_SCORE_CP -> {
                winningStreak = 0
                losingStreak++
                if (losingStreak >= ReactionConstants.SCORE_STREAK_MOVES && scoreState != ScoreState.LOSING) {
                    scoreState = ScoreState.LOSING
                    moments += ReactionMoment(ReactionEvent.BOT_LOSING)
                }
            }

            else -> {
                winningStreak = 0
                losingStreak = 0
                scoreState = ScoreState.NEUTRAL
            }
        }
    }

    private fun addGameEnd(result: GameResult, moments: MutableList<ReactionMoment>) {
        val event = when (result) {
            GameResult.Ongoing -> return
            is GameResult.Draw -> ReactionEvent.GAME_DRAWN
            GameResult.WhiteWins, GameResult.BlackWins -> {
                val winner = if (result == GameResult.WhiteWins) Color.WHITE else Color.BLACK
                if (winner == humanColor) ReactionEvent.GAME_WON_BY_HUMAN else ReactionEvent.GAME_WON_BY_BOT
            }
        }
        moments += ReactionMoment(event)
    }

    private fun reactionKindOf(kind: MistakeKind): ReactionMistakeKind = when (kind) {
        MistakeKind.MISSED_TACTIC -> ReactionMistakeKind.MISSED_TACTIC
        MistakeKind.HUNG_A_PIECE -> ReactionMistakeKind.HUNG_PIECE
        MistakeKind.PASSIVE_MOVE -> ReactionMistakeKind.PASSIVE_MOVE
        MistakeKind.MISSED_MATE -> ReactionMistakeKind.MISSED_MATE
        MistakeKind.MISSED_FREE_CAPTURE -> ReactionMistakeKind.MISSED_FREE_CAPTURE
    }
}
