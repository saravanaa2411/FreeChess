package io.github.saravanaa2411.chessteacher.core.chess

/** The two sides in a game. */
enum class Color {
    WHITE,
    BLACK;

    fun opposite(): Color = if (this == WHITE) BLACK else WHITE
}
