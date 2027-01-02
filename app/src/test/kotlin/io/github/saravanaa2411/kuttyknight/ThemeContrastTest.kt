package io.github.saravanaa2411.kuttyknight

import androidx.compose.ui.graphics.Color
import io.github.saravanaa2411.kuttyknight.ui.theme.ThemeColors
import io.github.saravanaa2411.kuttyknight.ui.theme.allThemeColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

/**
 * Checks the contrast of the four palettes. Text needs at least 4.5 to 1.
 * Pieces, buttons and the other controls need at least 3 to 1.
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
                Triple("boardLabelOnLight", colors.boardLabelOnLight, colors.boardLight),
                Triple("boardLabelOnDark", colors.boardLabelOnDark, colors.boardDark),
            )
            for ((first, firstColor, secondColor) in pairs) {
                assertAtLeast(name, contrast(firstColor, secondColor), 4.5, first, firstColor, "background", secondColor)
            }
        }
    }

    @Test
    fun piecesAndControlsHaveAtLeastThreeToOneInAllFourThemes() {
        for ((name, colors) in allThemeColors()) {
            val boardSquares = listOf("boardLight" to colors.boardLight, "boardDark" to colors.boardDark)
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
                Triple("selectedSquare", colors.selectedSquare, colors.boardLight),
                Triple("selectedSquare", colors.selectedSquare, colors.boardDark),
                Triple("lastMoveSquare", colors.lastMoveSquare, colors.boardLight),
                Triple("lastMoveSquare", colors.lastMoveSquare, colors.boardDark),
                Triple("checkSquare", colors.checkSquare, colors.boardLight),
                Triple("checkSquare", colors.checkSquare, colors.boardDark),
                Triple("legalMoveDot", colors.legalMoveDot, colors.boardLight),
                Triple("legalMoveDot", colors.legalMoveDot, colors.boardDark),
                Triple("arrowHint", colors.arrowHint, colors.boardLight),
                Triple("arrowHint", colors.arrowHint, colors.boardDark),
                Triple("arrowAlternative", colors.arrowAlternative, colors.boardLight),
                Triple("arrowAlternative", colors.arrowAlternative, colors.boardDark),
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
    fun theFourThemesAreDifferent() {
        val themes = allThemeColors()
        assertEquals(4, themes.size)
        assertEquals(4, themes.map { it.second.background }.toSet().size)
        assertEquals(4, themes.map { it.second.primary }.toSet().size)
        assertEquals(4, themes.map { it.second.boardLight to it.second.boardDark }.toSet().size)
    }
}
