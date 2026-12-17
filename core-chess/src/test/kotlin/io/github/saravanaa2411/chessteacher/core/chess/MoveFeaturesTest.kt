package io.github.saravanaa2411.chessteacher.core.chess

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MoveFeaturesTest {

    private fun features(fen: String, uci: String): MoveFeatures {
        val result = MoveFeatures.of(fen, uci)
        assertNotNull(result, "No features for $uci in $fen")
        return result
    }

    @Test
    fun aPawnCaptureIsACaptureAndNotAPush() {
        val fen = "rnbqkbnr/ppp1pppp/8/3p4/4P3/8/PPPP1PPP/RNBQKBNR w KQkq - 0 2"
        val capture = features(fen, "e4d5")
        assertTrue(capture.isCapture)
        assertFalse(capture.isPawnPush)
        assertFalse(capture.givesCheck)

        val push = features(GameState.START_FEN, "e2e4")
        assertTrue(push.isPawnPush)
        assertFalse(push.isCapture)
        assertFalse(push.isPromotion)
    }

    @Test
    fun aMoveThatChecksTheKingGivesCheck() {
        val fen = "r1bqkb1r/pppp1ppp/2n2n2/4p2Q/2B1P3/8/PPPP1PPP/RNB1K1NR w KQkq - 4 4"
        assertTrue(features(fen, "h5f7").givesCheck)
        assertFalse(features(fen, "h5h4").givesCheck)
    }

    @Test
    fun aKingMoveOfTwoSquaresIsACastle() {
        val fen = "r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1"
        val castle = features(fen, "e1g1")
        assertTrue(castle.isCastle)
        assertTrue(castle.isQuietDevelopingMove.not())
        assertFalse(features(fen, "e1e2").isCastle)
    }

    @Test
    fun aPawnToTheLastRankIsAPromotion() {
        val promotion = features("4k3/P7/8/8/8/8/8/4K3 w - - 0 1", "a7a8q")
        assertTrue(promotion.isPromotion)
        assertTrue(promotion.isPawnPush)
    }

    @Test
    fun aMinorPieceFromItsStartSquareIsQuietDevelopment() {
        val knight = features(GameState.START_FEN, "g1f3")
        assertTrue(knight.isQuietDevelopingMove)
        assertFalse(knight.isCapture)
        assertFalse(knight.givesCheck)

        val bishop = features("rnbqkbnr/pppp1ppp/8/4p3/4P3/8/PPPP1PPP/RNBQKBNR b KQkq - 0 2", "f8c5")
        assertTrue(bishop.isQuietDevelopingMove)
        assertFalse(bishop.isCapture)
    }

    @Test
    fun aDevelopingCaptureIsNotQuiet() {
        val fen = "rnbqkbnr/pppppppp/8/8/8/5p2/PPPPPPPP/RNBQKBNR w KQkq - 0 1"
        val capture = features(fen, "g1f3")
        assertTrue(capture.isCapture)
        assertFalse(capture.isQuietDevelopingMove)
    }

    @Test
    fun aMoveTowardTheEnemyKingShrinksTheDistance() {
        val fen = "k7/8/8/8/8/8/8/R3K3 w - - 0 1"
        assertTrue(features(fen, "a1a2").movesPieceTowardEnemyKing)
        assertFalse(features(fen, "a1b1").movesPieceTowardEnemyKing)
    }

    @Test
    fun aQueenTakeOrAQueenOfferTradesQueens() {
        val fen = "3qk3/8/8/8/8/8/8/3QK3 w - - 0 1"
        assertTrue(features(fen, "d1d8").tradesQueens)
        assertFalse(features(fen, "d1e2").tradesQueens)
    }

    @Test
    fun aQueenMovingWhereTheEnemyQueenCanTakeItTradesQueens() {
        val fen = "3qk3/8/8/8/8/8/8/3QK3 w - - 0 1"
        assertTrue(features(fen, "d1d2").tradesQueens)
    }

    @Test
    fun aPieceMovingToItsOwnBackRankRetreats() {
        val fen = "4k3/8/8/8/8/6N1/8/4K3 w - - 0 1"
        assertTrue(features(fen, "g3f1").retreatsPiece)
        assertFalse(features(fen, "g3e4").retreatsPiece)
        // A king move is never a retreat in this sense.
        assertFalse(features(fen, "e1e2").retreatsPiece)
    }

    @Test
    fun aBadFenOrMoveGivesNoFeatures() {
        assertNull(MoveFeatures.of("not a fen", "e2e4"))
        assertNull(MoveFeatures.of(GameState.START_FEN, "e2"))
        assertNull(MoveFeatures.of(GameState.START_FEN, "e2e9"))
    }

    @Test
    fun aSimplePawnPushHasOnlyThePushAndTheKingDistance() {
        val push = features(GameState.START_FEN, "e2e4")
        assertEquals(
            MoveFeatures(isPawnPush = true, movesPieceTowardEnemyKing = true),
            push,
        )
    }
}
