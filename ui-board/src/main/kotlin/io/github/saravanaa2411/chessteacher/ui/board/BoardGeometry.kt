package io.github.saravanaa2411.chessteacher.ui.board

import io.github.saravanaa2411.chessteacher.core.chess.Square
import kotlin.math.min

/**
 * The side of a square board that fits the available space. The smaller side wins.
 * A side that is not limited is ignored. The result is 0 when there is no room.
 */
fun boardSidePx(availableWidthPx: Float, availableHeightPx: Float): Float {
    val width = if (availableWidthPx.isFinite()) maxOf(availableWidthPx, 0f) else Float.POSITIVE_INFINITY
    val height = if (availableHeightPx.isFinite()) maxOf(availableHeightPx, 0f) else Float.POSITIVE_INFINITY
    return when {
        !width.isFinite() && !height.isFinite() -> 0f
        !width.isFinite() -> height
        !height.isFinite() -> width
        else -> min(width, height)
    }
}

/**
 * The square under a pointer at ([xPx], [yPx]) on a square board of [boardSidePx] pixels.
 * The pointer offset is measured from the top left corner of the board.
 * [flipped] is true when the board is seen from Black's side.
 *
 * Returns null when the pointer is outside the board.
 */
fun squareAtOffset(boardSidePx: Float, xPx: Float, yPx: Float, flipped: Boolean): Square? {
    if (boardSidePx <= 0f) return null
    if (xPx < 0f || yPx < 0f || xPx >= boardSidePx || yPx >= boardSidePx) return null
    val cell = boardSidePx / 8f
    val col = (xPx / cell).toInt().coerceIn(0, 7)
    val row = (yPx / cell).toInt().coerceIn(0, 7)
    return if (flipped) Square(7 - col, row) else Square(col, 7 - row)
}
