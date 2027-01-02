package io.github.saravanaa2411.kuttyknight.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** The four flat board styles. Each one is a pair of solid square colors with no texture. */
enum class BoardStyle {
    CLASSIC,
    WARM,
    OCEAN,
    HIGH_CONTRAST,
}

/**
 * The colors of one board style: the two square colors, the coordinate labels, the
 * highlight tokens and the arrow colors. Highlights also have their own shape on the board,
 * so color is never the only signal.
 */
data class BoardColors(
    val light: Color,
    val dark: Color,
    val labelOnLight: Color,
    val labelOnDark: Color,
    val selected: Color,
    val lastMove: Color,
    val check: Color,
    val legalMoveDot: Color,
    val legalMoveRing: Color,
    val arrowHint: Color,
    val arrowAlternative: Color,
    val previewGuide: Color,
)

/** Muted warm wood tones, calm and plain. The default. */
val ClassicBoardColors = BoardColors(
    light = Color(0xFF918978),
    dark = Color(0xFF6E6758),
    labelOnLight = Color(0xFF12120F),
    labelOnDark = Color(0xFFFFFFFF),
    selected = Color(0xFFFFF6C9),
    lastMove = Color(0xFFFFFBE8),
    check = Color(0xFFFFEDED),
    legalMoveDot = Color(0xFF0B0B0B),
    legalMoveRing = Color(0xFF0B0B0B),
    arrowHint = Color(0xFFFFF1A8),
    arrowAlternative = Color(0xFF101010),
    previewGuide = Color(0xFF5C665F),
)

/** Bright warm tan tones for Kids mode. */
val WarmBoardColors = BoardColors(
    light = Color(0xFF9E8452),
    dark = Color(0xFF7A623C),
    labelOnLight = Color(0xFF1A1207),
    labelOnDark = Color(0xFFFFFDF7),
    selected = Color(0xFFFFF4B8),
    lastMove = Color(0xFFFFFCEB),
    check = Color(0xFFFFEDED),
    legalMoveDot = Color(0xFF140F08),
    legalMoveRing = Color(0xFF140F08),
    arrowHint = Color(0xFFFFF0A0),
    arrowAlternative = Color(0xFF140F08),
    previewGuide = Color(0xFF140F08),
)

/** Cool blue-gray tones. */
val OceanBoardColors = BoardColors(
    light = Color(0xFF7892A4),
    dark = Color(0xFF4F6B80),
    labelOnLight = Color(0xFF0B1218),
    labelOnDark = Color(0xFFFFFFFF),
    selected = Color(0xFFFFFFFF),
    lastMove = Color(0xFF0B0B0B),
    check = Color(0xFFFFFFFF),
    legalMoveDot = Color(0xFF0B0B0B),
    legalMoveRing = Color(0xFF0B0B0B),
    arrowHint = Color(0xFFFFFFFF),
    arrowAlternative = Color(0xFF0B0B0B),
    previewGuide = Color(0xFF0B1218),
)

/**
 * Near-white and near-black squares with strong colored highlight shapes. The light and
 * dark squares are far apart, and the pieces stand out through their outline.
 */
val HighContrastBoardColors = BoardColors(
    light = Color(0xFFF2F2F2),
    dark = Color(0xFF181818),
    labelOnLight = Color(0xFF000000),
    labelOnDark = Color(0xFFFFFFFF),
    selected = Color(0xFF1565C0),
    lastMove = Color(0xFF2E7D32),
    check = Color(0xFFC62828),
    legalMoveDot = Color(0xFFD84315),
    legalMoveRing = Color(0xFFD84315),
    arrowHint = Color(0xFFD84315),
    arrowAlternative = Color(0xFF1565C0),
    previewGuide = Color(0xFF1565C0),
)

/** The colors of a board style. */
fun boardColors(style: BoardStyle): BoardColors = when (style) {
    BoardStyle.CLASSIC -> ClassicBoardColors
    BoardStyle.WARM -> WarmBoardColors
    BoardStyle.OCEAN -> OceanBoardColors
    BoardStyle.HIGH_CONTRAST -> HighContrastBoardColors
}

/** All four board styles, for tests and previews. */
fun allBoardColors(): List<Pair<BoardStyle, BoardColors>> =
    BoardStyle.entries.map { it to boardColors(it) }

/** The board colors of the current board style. */
val LocalBoardColors = staticCompositionLocalOf { ClassicBoardColors }
