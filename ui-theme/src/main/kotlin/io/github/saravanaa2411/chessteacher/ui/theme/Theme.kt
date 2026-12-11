package io.github.saravanaa2411.chessteacher.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Color(0xFF2E5E4E),
    secondary = Color(0xFF8A6A3B),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF9CCFB9),
    secondary = Color(0xFFD9B98A),
)

@Composable
fun ChessTeacherTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content,
    )
}
