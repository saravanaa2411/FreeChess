package io.github.saravanaa2411.chessteacher.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density

private val LightColors = lightColorScheme(
    primary = Color(0xFF2E5E4E),
    secondary = Color(0xFF8A6A3B),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF9CCFB9),
    secondary = Color(0xFFD9B98A),
)

/**
 * The theme of the app.
 *
 * [fontScale] multiplies the font scale of the system, so it adds to the size the user
 * already chose in the phone settings. 1 means "as the system says".
 *
 * [pieceColors] sets the fill and outline of the pieces on the board.
 */
@Composable
fun ChessTeacherTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    fontScale: Float = 1f,
    pieceColors: PieceColors = DefaultPieceColors,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val scaled = Density(density = density.density, fontScale = density.fontScale * fontScale)
    CompositionLocalProvider(
        LocalDensity provides scaled,
        LocalPieceColors provides pieceColors,
    ) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColors else LightColors,
            content = content,
        )
    }
}
