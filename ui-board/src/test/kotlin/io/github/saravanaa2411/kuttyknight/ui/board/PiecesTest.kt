package io.github.saravanaa2411.kuttyknight.ui.board

import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.saravanaa2411.kuttyknight.core.chess.Color as ChessColor
import io.github.saravanaa2411.kuttyknight.core.chess.PieceType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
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
    fun everyColorAndTypeHasVectorPaths() {
        for (color in ChessColor.entries) {
            for (type in PieceType.entries) {
                val paths = piecePaths(color, type)
                assertTrue("$color $type has no paths", paths.isNotEmpty())
                assertTrue(
                    "$color $type has no filled or stroked part",
                    paths.any { it.fill != PieceInk.NONE || it.stroke != PieceInk.NONE },
                )
            }
        }
    }

    @Test
    fun everyVectorPathUsesOnlySvgPathCommands() {
        val allowed = Regex("^[MmLlHhVvCcSsQqTtAaZz0-9eE.,\\-\\s]+$")
        for (color in ChessColor.entries) {
            for (type in PieceType.entries) {
                for (path in piecePaths(color, type)) {
                    assertTrue(
                        "$color $type has a bad path: ${path.data.take(20)}",
                        allowed.matches(path.data),
                    )
                    assertTrue("$color $type has an empty path", path.data.isNotBlank())
                    assertTrue("$color $type has a bad stroke width", path.strokeWidth > 0f)
                }
            }
        }
    }

    @Test
    fun whiteAndBlackUseTheSamePieceGeometry() {
        for (type in PieceType.entries) {
            val white = piecePaths(ChessColor.WHITE, type)
            val black = piecePaths(ChessColor.BLACK, type)
            assertEquals("path count for $type", white.size, black.size)
            assertEquals(
                "path data for $type",
                white.map { it.data },
                black.map { it.data },
            )
        }
    }

    @Test
    fun theSixPieceTypesHaveDifferentShapes() {
        val geometries = PieceType.entries.map { type ->
            piecePaths(ChessColor.WHITE, type).map { it.data }
        }
        for (i in geometries.indices) {
            for (j in i + 1 until geometries.size) {
                assertNotEquals("piece types $i and $j", geometries[i], geometries[j])
            }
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
}
