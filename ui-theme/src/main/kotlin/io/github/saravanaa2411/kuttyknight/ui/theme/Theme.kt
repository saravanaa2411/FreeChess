package io.github.saravanaa2411.kuttyknight.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp

/**
 * The theme of the app.
 *
 * [style] selects the Kids or Adult palette. [darkTheme] selects Light or Dark.
 * [fontScale] multiplies the font scale of the system, so it adds to the size the user
 * already chose in the phone settings. 1 means "as the system says".
 *
 * [boardStyle] selects one of the four flat board styles.
 *
 * [pieceColors] overrides the piece fills and outlines. When it is null, they come from
 * the same palette as the rest of the screen.
 */
@Composable
fun KuttyKnightTheme(
    style: ThemeStyle = ThemeStyle.ADULT,
    darkTheme: Boolean = isSystemInDarkTheme(),
    fontScale: Float = 1f,
    boardStyle: BoardStyle = BoardStyle.CLASSIC,
    pieceColors: PieceColors? = null,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val scaled = Density(density = density.density, fontScale = density.fontScale * fontScale)
    val colors = themeColors(style, darkTheme)
    val typography = appTypography(style)
    val shapes = if (style == ThemeStyle.KIDS) {
        Shapes(
            small = RoundedCornerShape(10.dp),
            medium = RoundedCornerShape(16.dp),
            large = RoundedCornerShape(24.dp),
        )
    } else {
        Shapes(
            small = RoundedCornerShape(4.dp),
            medium = RoundedCornerShape(8.dp),
            large = RoundedCornerShape(12.dp),
        )
    }
    CompositionLocalProvider(
        LocalDensity provides scaled,
        LocalPieceColors provides (pieceColors ?: colors.pieceColors()),
        LocalKuttyColors provides colors,
        LocalBoardColors provides boardColors(boardStyle),
    ) {
        MaterialTheme(
            colorScheme = colors.toColorScheme(darkTheme),
            typography = typography,
            shapes = shapes,
            content = content,
        )
    }
}
