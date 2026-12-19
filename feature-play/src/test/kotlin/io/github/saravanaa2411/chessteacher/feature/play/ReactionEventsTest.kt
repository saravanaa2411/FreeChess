package io.github.saravanaa2411.chessteacher.feature.play

import io.github.saravanaa2411.chessteacher.core.chess.Color
import io.github.saravanaa2411.chessteacher.core.chess.GameResult
import io.github.saravanaa2411.chessteacher.core.chess.GameState
import io.github.saravanaa2411.chessteacher.core.chess.Move
import io.github.saravanaa2411.chessteacher.core.data.messages.ReactionEvent
import io.github.saravanaa2411.chessteacher.core.data.messages.ReactionMistakeKind
import io.github.saravanaa2411.chessteacher.core.engine.MistakeKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Detection of each reaction event on fake positions and moves. No Android, no engine. */
class ReactionEventsTest {

    private class Position(val before: GameState, val move: Move, val after: GameState)

    private fun position(fen: String, uci: String): Position {
        val before = GameState.fromFen(fen)!!
        val move = before.legalMoves().firstOrNull { it.toUci() == uci }
            ?: error("Move $uci is not legal in $fen")
        val after = GameState.fromFen(fen)!!
        assertTrue(after.makeMoveUci(uci).isPlayed)
        return Position(before, move, after)
    }

    private fun events(list: List<ReactionMoment>): List<ReactionEvent> = list.map { it.event }

    private fun botMove(
        events: ReactionEvents,
        pos: Position,
        picked: PickedMove? = null,
        score: Int? = null,
    ): List<ReactionMoment> = events.onBotMove(pos.before, pos.move, pos.after, picked, score)

    private val quietBotMove = position(
        "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq - 0 1",
        "e7e6",
    )

    @Test
    fun aNewGameStartsWithGameStartAndHumanPlaysBlackOnlyForBlack() {
        val white = events(ReactionEvents(Color.WHITE).newGameEvents())
        assertEquals(listOf(ReactionEvent.GAME_START), white)

        val black = events(ReactionEvents(Color.BLACK).newGameEvents())
        assertEquals(listOf(ReactionEvent.HUMAN_PLAYS_BLACK, ReactionEvent.GAME_START), black)
    }

    @Test
    fun humanCaptureAndCheckAreDetectedFromTheMoveFeatures() {
        val detector = ReactionEvents(Color.WHITE)
        val capture = position(
            "rnbqkbnr/ppp1pppp/8/3p4/4P3/8/PPPP1PPP/RNBQKBNR w KQkq - 0 2",
            "e4d5",
        )
        val captureEvents = events(detector.onHumanMove(capture.before, capture.move, capture.after))
        assertTrue(ReactionEvent.HUMAN_CAPTURES in captureEvents)
        assertFalse(ReactionEvent.HUMAN_GIVES_CHECK in captureEvents)

        val check = position("4k3/8/8/8/8/8/8/R3K3 w - - 0 1", "a1a8")
        val checkEvents = events(detector.onHumanMove(check.before, check.move, check.after))
        assertTrue(ReactionEvent.HUMAN_GIVES_CHECK in checkEvents)
        assertFalse(ReactionEvent.HUMAN_CAPTURES in checkEvents)
    }

    @Test
    fun botMistakeCarriesItsKindAndBotFeaturesAreDetected() {
        val detector = ReactionEvents(Color.WHITE)
        val capture = position(
            "rnbqkbnr/ppp1pppp/8/3p4/4P3/8/PPPP1PPP/RNBQKBNR b KQkq - 0 2",
            "d5e4",
        )
        val picked = PickedMove("d5e4", MoveSource.MISTAKE, wasMistake = true, kind = MistakeKind.HUNG_A_PIECE)
        val moments = botMove(detector, capture, picked, score = 20)
        val mistake = moments.first { it.event == ReactionEvent.BOT_MADE_MISTAKE }
        assertEquals(ReactionMistakeKind.HUNG_PIECE, mistake.mistakeKind)
        assertTrue(ReactionEvent.BOT_CAPTURES in events(moments))

        val check = position("4kr2/8/8/8/8/8/8/4K3 b - - 0 1", "f8f1")
        assertTrue(ReactionEvent.BOT_GIVES_CHECK in events(botMove(detector, check)))
        assertFalse(ReactionEvent.BOT_CAPTURES in events(botMove(detector, check)))
    }

    @Test
    fun gameEndResultsFollowTheResultAndTheHumanColor() {
        val mate = position("7k/5K2/8/8/8/8/8/6Q1 w - - 0 1", "g1g7")
        assertEquals(GameResult.WhiteWins, mate.after.result)

        val humanWins = ReactionEvents(Color.WHITE).onHumanMove(mate.before, mate.move, mate.after)
        assertTrue(ReactionEvent.GAME_WON_BY_HUMAN in events(humanWins))

        val botWins = ReactionEvents(Color.BLACK).onHumanMove(mate.before, mate.move, mate.after)
        assertTrue(ReactionEvent.GAME_WON_BY_BOT in events(botWins))

        val draw = position("7k/8/8/8/8/8/7P/6K1 w - - 99 1", "g1f2")
        assertTrue(draw.after.result is GameResult.Draw)
        val drawEvents = ReactionEvents(Color.WHITE).onHumanMove(draw.before, draw.move, draw.after)
        assertTrue(ReactionEvent.GAME_DRAWN in events(drawEvents))
    }

    @Test
    fun hintTakeBackAndResignAreDetected() {
        val detector = ReactionEvents(Color.WHITE)
        assertEquals(listOf(ReactionEvent.HUMAN_USED_HINT), events(detector.onHint()))
        assertEquals(listOf(ReactionEvent.HUMAN_TOOK_BACK), events(detector.onTakeBack()))
        assertEquals(listOf(ReactionEvent.HUMAN_RESIGNED), events(detector.onResign()))
    }

    @Test
    fun botWinningAndBotLosingFireOncePerStateChange() {
        val detector = ReactionEvents(Color.WHITE)

        // The first high score starts a streak but does not fire.
        assertFalse(ReactionEvent.BOT_WINNING in events(botMove(detector, quietBotMove, score = 600)))
        // The second high score fires.
        assertTrue(ReactionEvent.BOT_WINNING in events(botMove(detector, quietBotMove, score = 700)))
        // Still winning: no new event on every move.
        assertFalse(ReactionEvent.BOT_WINNING in events(botMove(detector, quietBotMove, score = 800)))
        // A neutral score changes the state.
        assertFalse(ReactionEvent.BOT_WINNING in events(botMove(detector, quietBotMove, score = 0)))
        // Winning again after the change fires again.
        assertFalse(ReactionEvent.BOT_WINNING in events(botMove(detector, quietBotMove, score = 600)))
        assertTrue(ReactionEvent.BOT_WINNING in events(botMove(detector, quietBotMove, score = 600)))

        // The same for losing.
        val losing = ReactionEvents(Color.WHITE)
        assertFalse(ReactionEvent.BOT_LOSING in events(botMove(losing, quietBotMove, score = -700)))
        assertTrue(ReactionEvent.BOT_LOSING in events(botMove(losing, quietBotMove, score = -700)))
        assertFalse(ReactionEvent.BOT_LOSING in events(botMove(losing, quietBotMove, score = -900)))
    }

    @Test
    fun aBookMoveWithoutScoreFiresNoScoreEventsAndStartsTheHistoryAgain() {
        val detector = ReactionEvents(Color.WHITE)
        assertFalse(ReactionEvent.BOT_WINNING in events(botMove(detector, quietBotMove, score = 600)))
        // A book move has no score and fires nothing, also no human blunder.
        val book = botMove(detector, quietBotMove, score = null)
        assertTrue(events(book).isEmpty())
        // The streak starts again: one high score is not enough.
        assertFalse(ReactionEvent.BOT_WINNING in events(botMove(detector, quietBotMove, score = 600)))
        assertTrue(ReactionEvent.BOT_WINNING in events(botMove(detector, quietBotMove, score = 600)))
    }

    @Test
    fun humanBlunderNeedsAScoreJumpOfAtLeast300Cp() {
        val detector = ReactionEvents(Color.WHITE)
        botMove(detector, quietBotMove, score = 50)
        val small = botMove(detector, quietBotMove, score = 349)
        assertFalse(ReactionEvent.HUMAN_BLUNDER in events(small))
        val jump = botMove(detector, quietBotMove, score = 650)
        assertTrue(ReactionEvent.HUMAN_BLUNDER in events(jump))
    }
}
