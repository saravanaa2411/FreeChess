package io.github.saravanaa2411.chessteacher.feature.play

import io.github.saravanaa2411.chessteacher.core.chess.DrawReason
import io.github.saravanaa2411.chessteacher.core.chess.GameResult
import io.github.saravanaa2411.chessteacher.core.chess.Move
import io.github.saravanaa2411.chessteacher.core.chess.PieceType
import io.github.saravanaa2411.chessteacher.core.chess.Square
import org.junit.Assert.assertEquals
import org.junit.Test

/** The one sound of a move, for every combination of events. */
class SoundChoiceTest {

    private fun move(from: String, to: String, promotion: PieceType? = null) =
        Move(Square.of(from)!!, Square.of(to)!!, promotion)

    private val quiet = move("g1", "f3")
    private val capture = move("d4", "e5")
    private val castle = move("e1", "g1")
    private val promotion = move("e7", "e8", PieceType.QUEEN)

    @Test
    fun aQuietMoveIsAMoveSound() {
        assertEquals(SoundEvent.MOVE, soundFor(quiet, "Nf3", GameResult.Ongoing))
    }

    @Test
    fun aCaptureIsACaptureSound() {
        assertEquals(SoundEvent.CAPTURE, soundFor(capture, "dxe5", GameResult.Ongoing))
    }

    @Test
    fun aCheckIsACheckSound() {
        assertEquals(SoundEvent.CHECK, soundFor(quiet, "Nf3+", GameResult.Ongoing))
    }

    @Test
    fun aCaptureThatGivesCheckIsACheckSound() {
        assertEquals(SoundEvent.CHECK, soundFor(capture, "dxe5+", GameResult.Ongoing))
    }

    @Test
    fun castlingIsACastleSound() {
        assertEquals(SoundEvent.CASTLE, soundFor(castle, "O-O", GameResult.Ongoing))
    }

    @Test
    fun longCastlingIsACastleSound() {
        assertEquals(SoundEvent.CASTLE, soundFor(move("e1", "c1"), "O-O-O", GameResult.Ongoing))
    }

    @Test
    fun castlingThatGivesCheckIsACheckSound() {
        assertEquals(SoundEvent.CHECK, soundFor(castle, "O-O+", GameResult.Ongoing))
    }

    @Test
    fun aPromotionIsAPromotionSound() {
        assertEquals(SoundEvent.PROMOTION, soundFor(promotion, "e8=Q", GameResult.Ongoing))
    }

    @Test
    fun aPromotionWithCheckIsACheckSound() {
        assertEquals(SoundEvent.CHECK, soundFor(promotion, "e8=Q+", GameResult.Ongoing))
    }

    @Test
    fun aCaptureThatPromotesIsAPromotionSound() {
        assertEquals(
            SoundEvent.PROMOTION,
            soundFor(move("d7", "e8", PieceType.KNIGHT), "dxe8=N", GameResult.Ongoing),
        )
    }

    @Test
    fun aPromotionWithMateIsAGameOverSound() {
        assertEquals(SoundEvent.GAME_OVER, soundFor(promotion, "e8=Q#", GameResult.WhiteWins))
    }

    @Test
    fun aMateIsAGameOverSound() {
        assertEquals(SoundEvent.GAME_OVER, soundFor(quiet, "Qh7#", GameResult.WhiteWins))
    }

    @Test
    fun aStalemateIsAGameOverSound() {
        assertEquals(
            SoundEvent.GAME_OVER,
            soundFor(quiet, "Kh1", GameResult.Draw(DrawReason.Stalemate)),
        )
    }

    @Test
    fun aDrawIsAGameOverSound() {
        assertEquals(
            SoundEvent.GAME_OVER,
            soundFor(quiet, "Kf3", GameResult.Draw(DrawReason.ThreefoldRepetition)),
        )
    }
}
