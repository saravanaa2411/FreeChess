package io.github.saravanaa2411.chessteacher.ui.board

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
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
        // Kids board piece of about 34.5 dp.
        assertEquals(2.07f, PieceOutline.widthDp(34.5f), 0.0001f)
        // Large: a bigger board, about 60 dp.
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

    @Test
    fun pieceSizeUsesTheAdultAndKidsFractionsOfTheSquare() {
        // Fractions in the constants table: Adult 0.80, Kids 0.88.
        assertEquals(0.80f, pieceSize(100f, PieceMode.ADULT) / 100f, 0.0001f)
        assertEquals(0.88f, pieceSize(100f, PieceMode.KIDS) / 100f, 0.0001f)
    }

    @Test
    fun kidsPiecesAreBiggerThanAdultPieces() {
        for (square in listOf(30f, 48f, 64f, 96f, 120f)) {
            assertTrue(
                "Kids piece at $square dp",
                pieceSize(square, PieceMode.KIDS) > pieceSize(square, PieceMode.ADULT),
            )
        }
    }

    @Test
    fun pieceSizeFitsBelowTheSquareMinusTheOutlineMargin() {
        for (mode in PieceMode.entries) {
            for (square in 30..120) {
                val size = pieceSize(square.toFloat(), mode)
                val outlineMargin = PieceOutline.widthDp(size)
                assertTrue(
                    "$mode at $square dp: piece $size, margin $outlineMargin",
                    size < square - outlineMargin,
                )
            }
        }
    }

    @Test
    fun pieceSizeDoesNotChangeWithTheFontScale() {
        val square = 64f
        val normal = Density(density = 2f, fontScale = 1f)
        val large = Density(density = 2f, fontScale = 2f)
        for (mode in PieceMode.entries) {
            val normalPx = with(normal) { pieceSize(square, mode).dp.toPx() }
            val largePx = with(large) { pieceSize(square, mode).dp.toPx() }
            assertEquals("$mode", normalPx, largePx, 0f)
        }
    }

    @Test
    fun glyphOffsetCentersTheVisualBounds() {
        // Fake ink bounds: a glyph with its origin outside the ink box.
        val bounds = Rect(left = 10f, top = 20f, right = 60f, bottom = 80f)
        val square = 200f
        val offset = glyphOffset(bounds, square)
        assertEquals(65f, offset.x, 0f)
        assertEquals(50f, offset.y, 0f)
        // The ink box center lands on the square center both ways.
        val centerX = offset.x + (bounds.left + bounds.right) / 2f
        val centerY = offset.y + (bounds.top + bounds.bottom) / 2f
        assertEquals(square / 2f, centerX, 0f)
        assertEquals(square / 2f, centerY, 0f)
    }

    @Test
    fun glyphOffsetWorksForBoundsAboveTheBaseline() {
        // A glyph sits above the baseline, so its top is negative.
        val bounds = Rect(left = -5f, top = -70f, right = 45f, bottom = 0f)
        val square = 100f
        val offset = glyphOffset(bounds, square)
        val centerX = offset.x + (bounds.left + bounds.right) / 2f
        val centerY = offset.y + (bounds.top + bounds.bottom) / 2f
        assertEquals(square / 2f, centerX, 0f)
        assertEquals(square / 2f, centerY, 0f)
    }

    @Test
    fun pieceCacheKeyMatchesOnlyTheSamePieceDrawInputs() {
        val knight = Piece(ChessColor.WHITE, PieceType.KNIGHT)
        val key = PieceCacheKey(knight, squareSizeDp = 64f, PieceMode.ADULT, density = 2f)
        // Same inputs hit the cache.
        assertEquals(key, PieceCacheKey(knight, 64f, PieceMode.ADULT, 2f))
        // A different piece type or color misses.
        assertTrue(key != PieceCacheKey(Piece(ChessColor.WHITE, PieceType.PAWN), 64f, PieceMode.ADULT, 2f))
        assertTrue(key != PieceCacheKey(Piece(ChessColor.BLACK, PieceType.KNIGHT), 64f, PieceMode.ADULT, 2f))
        // A different square size, mode or density misses.
        assertTrue(key != PieceCacheKey(knight, 48f, PieceMode.ADULT, 2f))
        assertTrue(key != PieceCacheKey(knight, 64f, PieceMode.KIDS, 2f))
        assertTrue(key != PieceCacheKey(knight, 64f, PieceMode.ADULT, 3f))
    }

    @Test
    fun glyphFitsInsideTheSquareWithHalfTheOutlineOnEachSide() {
        // A normal glyph stays at the desired size.
        assertEquals(50f, fittedGlyphPx(50f, 100f, 0.8f, 1f), 0.001f)
        // A very tall glyph shrinks so its ink plus the outline fit in 100 px.
        val fitted = fittedGlyphPx(90f, 100f, 1.2f, 1f)
        assertTrue("fitted $fitted", fitted < 90f)
        val outline = PieceOutline.widthDp(fitted)
        assertTrue("ink ${fitted * 1.2f} + outline $outline", fitted * 1.2f + outline <= 100.01f)
    }
}
