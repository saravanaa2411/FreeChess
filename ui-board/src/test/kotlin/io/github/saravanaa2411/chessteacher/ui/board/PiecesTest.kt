package io.github.saravanaa2411.chessteacher.ui.board

import io.github.saravanaa2411.chessteacher.core.chess.Color as ChessColor
import io.github.saravanaa2411.chessteacher.core.chess.Piece
import io.github.saravanaa2411.chessteacher.core.chess.PieceType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PiecesTest {
    @Test
    fun outlineWidthNeverGoesBelowOneDp() {
        assertEquals(1f, PieceOutline.widthDp(0f), 0f)
        assertEquals(1f, PieceOutline.widthDp(4f), 0f)
        assertEquals(1f, PieceOutline.widthDp(10f), 0f)
        assertEquals(1f, PieceOutline.widthDp(16f), 0f)
    }

    @Test
    fun outlineWidthIsFourToSixPercentOfThePieceSize() {
        val fraction = PieceOutline.widthDp(100f) / 100f
        assertTrue("fraction $fraction", fraction in 0.04f..0.06f)
    }

    @Test
    fun outlineWidthForSmallNormalAndLargePieces() {
        // Small: the 1 dp minimum wins (0.06 * 16 = 0.96 dp).
        assertEquals(1f, PieceOutline.widthDp(16f), 0.0001f)
        // Normal: adult board piece of about 30 dp.
        assertEquals(1.8f, PieceOutline.widthDp(30f), 0.0001f)
        // Kids scale, 1.15 times the normal piece.
        assertEquals(2.07f, PieceOutline.widthDp(34.5f), 0.0001f)
        // Large: extra large text size and a bigger board, about 60 dp.
        assertEquals(3.6f, PieceOutline.widthDp(60f), 0.0001f)
    }

    @Test
    fun outlineWidthGrowsWithThePieceSize() {
        val sizes = listOf(16f, 24f, 30f, 34.5f, 48f, 60f, 96f)
        val widths = sizes.map(PieceOutline::widthDp)
        for (i in 1 until widths.size) {
            assertTrue("width at ${sizes[i]}", widths[i] >= widths[i - 1])
        }
        assertTrue(PieceOutline.widthDp(60f) > PieceOutline.widthDp(30f))
    }

    @Test
    fun everyPieceUsesTheSolidGlyphWithTextVariationSelector() {
        val solid = mapOf(
            PieceType.KING to '\u265A',
            PieceType.QUEEN to '\u265B',
            PieceType.ROOK to '\u265C',
            PieceType.BISHOP to '\u265D',
            PieceType.KNIGHT to '\u265E',
            PieceType.PAWN to '\u265F',
        )
        for (color in ChessColor.entries) {
            for (type in PieceType.entries) {
                val glyph = glyphOf(Piece(color, type))
                assertEquals(
                    "glyph for $color $type",
                    "${solid.getValue(type)}\uFE0E",
                    glyph,
                )
            }
        }
    }

    @Test
    fun whiteAndBlackUseTheSameSolidGlyphSet() {
        for (type in PieceType.entries) {
            assertEquals(
                "glyph for $type",
                glyphOf(Piece(ChessColor.WHITE, type)),
                glyphOf(Piece(ChessColor.BLACK, type)),
            )
        }
    }
}
