package io.github.saravanaa2411.kuttyknight

import androidx.compose.ui.graphics.Color
import io.github.saravanaa2411.kuttyknight.ui.theme.BoardStyle
import io.github.saravanaa2411.kuttyknight.ui.theme.ClassicBoardColors
import io.github.saravanaa2411.kuttyknight.ui.theme.allBoardColors
import io.github.saravanaa2411.kuttyknight.ui.theme.allThemeColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

/**
 * Checks the contrast of the four theme palettes and the four board styles.
 * Text needs at least 4.5 to 1. Pieces, buttons and the other controls need at least 3 to 1.
 */
class ThemeContrastTest {

    private fun luminance(color: Color): Double {
        fun channel(value: Float): Double {
            val c = value.toDouble()
            return if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(color.red) + 0.7152 * channel(color.green) + 0.0722 * channel(color.blue)
    }

    private fun contrast(a: Color, b: Color): Double {
        val la = luminance(a)
        val lb = luminance(b)
        val high = maxOf(la, lb)
        val low = minOf(la, lb)
        return (high + 0.05) / (low + 0.05)
    }

    private fun assertAtLeast(
        theme: String,
        ratio: Double,
        minimum: Double,
        first: String,
        firstColor: Color,
        second: String,
        secondColor: Color,
    ) {
        assertTrue(
            "$theme: $first on $second is ${"%.2f".format(ratio)}, needs $minimum",
            ratio >= minimum,
        )
    }

    @Test
    fun textHasAtLeastFourPointFiveToOneInAllFourThemes() {
        for ((name, colors) in allThemeColors()) {
            val pairs = listOf(
                Triple("onBackground", colors.onBackground, colors.background),
                Triple("onSurface", colors.onSurface, colors.surface),
                Triple("onSurface", colors.onSurface, colors.card),
                Triple("onSurfaceVariant", colors.onSurfaceVariant, colors.surface),
                Triple("onSurfaceVariant", colors.onSurfaceVariant, colors.surfaceVariant),
                Triple("onPrimary", colors.onPrimary, colors.primary),
                Triple("onPrimaryContainer", colors.onPrimaryContainer, colors.primaryContainer),
                Triple("onSecondaryContainer", colors.onSecondaryContainer, colors.secondaryContainer),
                Triple("onTertiaryContainer", colors.onTertiaryContainer, colors.tertiaryContainer),
                Triple("error", colors.error, colors.surface),
                Triple("onError", colors.onError, colors.error),
                Triple("bubbleContent", colors.bubbleContent, colors.bubbleBackground),
                Triple("splashContent", colors.splashContent, colors.splashBackground),
                Triple("systemBarContent", colors.systemBarContent, colors.systemBarBackground),
            )
            for ((first, firstColor, secondColor) in pairs) {
                assertAtLeast(name, contrast(firstColor, secondColor), 4.5, first, firstColor, "background", secondColor)
            }
        }
    }

    @Test
    fun labelsHaveAtLeastFourPointFiveToOneOnAllFourBoardStyles() {
        for ((style, board) in allBoardColors()) {
            val pairs = listOf(
                Triple("labelOnLight", board.labelOnLight, board.light),
                Triple("labelOnDark", board.labelOnDark, board.dark),
            )
            for ((first, firstColor, secondColor) in pairs) {
                assertAtLeast("$style board", contrast(firstColor, secondColor), 4.5, first, firstColor, "square", secondColor)
            }
        }
    }

    @Test
    fun piecesAndControlsHaveAtLeastThreeToOneInAllFourThemes() {
        val board = ClassicBoardColors
        for ((name, colors) in allThemeColors()) {
            val boardSquares = listOf("boardLight" to board.light, "boardDark" to board.dark)
            val piecePairs = listOf(
                "pieceLightFill" to colors.pieceLightFill,
                "pieceDarkFill" to colors.pieceDarkFill,
                "pieceLightOutline" to colors.pieceLightOutline,
                "pieceDarkOutline" to colors.pieceDarkOutline,
            )
            for ((pieceName, pieceColor) in piecePairs) {
                for ((squareName, squareColor) in boardSquares) {
                    assertAtLeast(name, contrast(pieceColor, squareColor), 3.0, pieceName, pieceColor, squareName, squareColor)
                }
            }
            assertAtLeast(
                name,
                contrast(colors.pieceLightFill, colors.pieceLightOutline),
                3.0,
                "pieceLightFill",
                colors.pieceLightFill,
                "pieceLightOutline",
                colors.pieceLightOutline,
            )
            assertAtLeast(
                name,
                contrast(colors.pieceDarkFill, colors.pieceDarkOutline),
                3.0,
                "pieceDarkFill",
                colors.pieceDarkFill,
                "pieceDarkOutline",
                colors.pieceDarkOutline,
            )

            val controlPairs = listOf(
                Triple("primary", colors.primary, colors.background),
                Triple("primary", colors.primary, colors.surface),
                Triple("outline", colors.outline, colors.surface),
                Triple("outline", colors.outline, colors.background),
                Triple("evalBarFill", colors.evalBarFill, colors.evalBarTrack),
                Triple("evalGraphLine", colors.evalGraphLine, colors.evalGraphBackground),
                Triple("evalGraphMid", colors.evalGraphMid, colors.evalGraphBackground),
                Triple("evalGraphRing", colors.evalGraphRing, colors.evalGraphBackground),
                Triple("evalLightDot", colors.evalLightDot, colors.evalDarkDot),
                Triple("systemBarContent", colors.systemBarContent, colors.systemBarBackground),
            )
            for ((first, firstColor, secondColor) in controlPairs) {
                assertAtLeast(name, contrast(firstColor, secondColor), 3.0, first, firstColor, "control background", secondColor)
            }
        }
    }

    @Test
    fun boardHighlightsAndArrowsHaveAtLeastThreeToOneOnAllFourBoardStyles() {
        for ((style, board) in allBoardColors()) {
            val squares = listOf("light" to board.light, "dark" to board.dark)
            val tokens = listOf(
                "selected" to board.selected,
                "lastMove" to board.lastMove,
                "check" to board.check,
                "legalMoveDot" to board.legalMoveDot,
                "legalMoveRing" to board.legalMoveRing,
                "arrowHint" to board.arrowHint,
                "arrowAlternative" to board.arrowAlternative,
            )
            for ((tokenName, tokenColor) in tokens) {
                for ((squareName, squareColor) in squares) {
                    assertAtLeast("$style board", contrast(tokenColor, squareColor), 3.0, tokenName, tokenColor, squareName, squareColor)
                }
            }
        }
    }

    @Test
    fun everyPieceIsVisibleOnAllFourBoardStyles() {
        for ((style, board) in allBoardColors()) {
            val strict = style != BoardStyle.HIGH_CONTRAST
            val squares = listOf("light" to board.light, "dark" to board.dark)
            for ((name, colors) in allThemeColors()) {
                for ((squareName, squareColor) in squares) {
                    // White pieces: fill or outline must stand out from the square.
                    val whiteFill = contrast(colors.pieceLightFill, squareColor)
                    val whiteOutline = contrast(colors.pieceLightOutline, squareColor)
                    assertTrue(
                        "$style board, $name: white piece on $squareName is fill $whiteFill, outline $whiteOutline",
                        whiteFill >= 3.0 || whiteOutline >= 3.0,
                    )
                    val darkFill = contrast(colors.pieceDarkFill, squareColor)
                    val darkOutline = contrast(colors.pieceDarkOutline, squareColor)
                    assertTrue(
                        "$style board, $name: black piece on $squareName is fill $darkFill, outline $darkOutline",
                        darkFill >= 3.0 || darkOutline >= 3.0,
                    )
                    if (strict) {
                        assertAtLeast("$style board, $name", whiteFill, 3.0, "pieceLightFill", colors.pieceLightFill, squareName, squareColor)
                        assertAtLeast("$style board, $name", whiteOutline, 3.0, "pieceLightOutline", colors.pieceLightOutline, squareName, squareColor)
                        assertAtLeast("$style board, $name", darkFill, 3.0, "pieceDarkFill", colors.pieceDarkFill, squareName, squareColor)
                        assertAtLeast("$style board, $name", darkOutline, 3.0, "pieceDarkOutline", colors.pieceDarkOutline, squareName, squareColor)
                    }
                }
                assertAtLeast("$style board, $name", contrast(colors.pieceLightFill, colors.pieceLightOutline), 3.0, "pieceLightFill", colors.pieceLightFill, "pieceLightOutline", colors.pieceLightOutline)
                assertAtLeast("$style board, $name", contrast(colors.pieceDarkFill, colors.pieceDarkOutline), 3.0, "pieceDarkFill", colors.pieceDarkFill, "pieceDarkOutline", colors.pieceDarkOutline)
            }
        }
    }

    @Test
    fun theHighContrastBoardHasHighSquareContrast() {
        val board = allBoardColors().first { it.first == BoardStyle.HIGH_CONTRAST }.second
        assertAtLeast("high contrast board", contrast(board.light, board.dark), 7.0, "light", board.light, "dark", board.dark)
    }

    @Test
    fun theFourThemesAreDifferent() {
        val themes = allThemeColors()
        assertEquals(4, themes.size)
        assertEquals(4, themes.map { it.second.background }.toSet().size)
        assertEquals(4, themes.map { it.second.primary }.toSet().size)
    }

    @Test
    fun theFourBoardStylesAreDifferent() {
        val boards = allBoardColors()
        assertEquals(4, boards.size)
        assertEquals(4, boards.map { it.second.light to it.second.dark }.toSet().size)
    }
}
