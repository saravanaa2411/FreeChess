package io.github.saravanaa2411.chessteacher.ui.board

import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import io.github.saravanaa2411.chessteacher.core.chess.Color as ChessColor
import io.github.saravanaa2411.chessteacher.core.chess.Piece
import io.github.saravanaa2411.chessteacher.core.chess.PieceType
import io.github.saravanaa2411.chessteacher.ui.theme.LocalPieceColors

/**
 * Outline constants for the pieces. The stroke width follows the piece size.
 */
internal object PieceOutline {
    /** Outline width as a fraction of the piece size. Keep it between 4 and 6 percent. */
    const val FRACTION_OF_SIZE = 0.06f

    /** The outline is never thinner than this, so small pieces stay readable. */
    const val MIN_WIDTH_DP = 1f

    /** Stroke width in dp for a piece whose glyph size is [pieceSizeDp] dp. */
    fun widthDp(pieceSizeDp: Float): Float = maxOf(MIN_WIDTH_DP, pieceSizeDp * FRACTION_OF_SIZE)
}

/**
 * The piece size per mode. The fraction is of the square side.
 *
 * The fractions are the single constants table for the piece size. Adult pieces are about
 * 0.80 of the square, Kids pieces about 0.88.
 */
enum class PieceMode(internal val fractionOfSquare: Float) {
    ADULT(0.80f),
    KIDS(0.88f),
}

/**
 * Piece size in dp for a square of side [squareSizeDp] dp. The size comes only from the
 * square and the mode. It does not use the font scale or the text size setting.
 */
internal fun pieceSize(squareSizeDp: Float, mode: PieceMode): Float =
    squareSizeDp * mode.fractionOfSquare

/**
 * Top-left draw origin for a glyph whose ink [glyphBounds] are measured from its text
 * origin, so that the visual box is centered in a square of side [squareSize].
 */
internal fun glyphOffset(glyphBounds: Rect, squareSize: Float): Offset = Offset(
    x = (squareSize - glyphBounds.width) / 2f - glyphBounds.left,
    y = (squareSize - glyphBounds.height) / 2f - glyphBounds.top,
)

/**
 * Font size in px after shrinking, if needed, so the glyph ink and half the outline on
 * each side fit inside a square of [squarePx] px.
 *
 * [glyphExtentRatio] is the larger ink side divided by the font size. [density] converts
 * px to dp, because the outline has a minimum in dp.
 */
internal fun fittedGlyphPx(
    desiredPx: Float,
    squarePx: Float,
    glyphExtentRatio: Float,
    density: Float,
): Float {
    if (glyphExtentRatio <= 0f) return desiredPx
    var px = desiredPx
    repeat(3) {
        val outlinePx = PieceOutline.widthDp(px / density) * density
        val limitPx = ((squarePx - outlinePx) / glyphExtentRatio).coerceAtLeast(0f)
        px = minOf(desiredPx, limitPx)
    }
    return px
}

/** Asks the font to show the plain text glyph, not a colored emoji glyph. */
private const val TEXT_VARIATION_SELECTOR = "\uFE0E"

/**
 * Pieces are Unicode chess glyphs. They come with the system font, so there is no
 * third-party artwork and no license to record. A later milestone can swap in SVG pieces.
 *
 * Both colors use the solid (filled) glyph set U+265A..U+265F. The color of a piece comes
 * from its fill and outline, not from the glyph. [TEXT_VARIATION_SELECTOR] stops Android
 * from replacing the glyph with a colored emoji.
 */
internal fun glyphOf(piece: Piece): String = when (piece.type) {
    PieceType.KING -> "\u265A"
    PieceType.QUEEN -> "\u265B"
    PieceType.ROOK -> "\u265C"
    PieceType.BISHOP -> "\u265D"
    PieceType.KNIGHT -> "\u265E"
    PieceType.PAWN -> "\u265F"
} + TEXT_VARIATION_SELECTOR

/** Reference text size in px for the cached glyph path. */
private const val GLYPH_REFERENCE_PX = 100f

/** The outline of one glyph at [GLYPH_REFERENCE_PX], with its tight ink bounds. */
private class GlyphGeometry(val path: Path, val bounds: Rect)

private fun loadGlyphGeometry(glyph: String): GlyphGeometry {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = GLYPH_REFERENCE_PX
        typeface = Typeface.DEFAULT
    }
    val path = Path()
    paint.getTextPath(glyph, 0, glyph.length, 0f, 0f, path)
    val rect = RectF()
    path.computeBounds(rect, true)
    val bounds = if (rect.width() > 0f && rect.height() > 0f) {
        Rect(rect.left, rect.top, rect.right, rect.bottom)
    } else {
        // If the font gives no path, use an em box so the piece still has a size.
        Rect(0f, -GLYPH_REFERENCE_PX * 0.8f, GLYPH_REFERENCE_PX * 0.8f, GLYPH_REFERENCE_PX * 0.2f)
    }
    return GlyphGeometry(path, bounds)
}

/**
 * The inputs that decide the drawn size and position of one piece. The glyph path and
 * the ink bounds are keyed on the glyph, and this key covers the placement values, so
 * they are computed once per piece, color, square size and density.
 */
internal data class PieceCacheKey(
    val piece: Piece,
    val squareSizeDp: Float,
    val mode: PieceMode,
    val density: Float,
)

/** Where to draw the glyph path in the square, after fitting and centering. */
private class PieceDrawing(
    val fontPx: Float,
    val outlinePx: Float,
    val scale: Float,
    val origin: Offset,
)

/**
 * Draws one piece centered in its square: a stroke pass in the outline color, then the
 * fill pass on top. The size comes from [squareSize] and [mode] only, so the board looks
 * the same at every text size. The glyph ink is centered, not the text line box. The
 * colors come from [LocalPieceColors].
 */
@Composable
internal fun ChessPiece(
    piece: Piece,
    squareSize: Dp,
    mode: PieceMode,
    modifier: Modifier = Modifier,
) {
    val colors = LocalPieceColors.current
    val fill = if (piece.color == ChessColor.WHITE) colors.lightFill else colors.darkFill
    val outline = if (piece.color == ChessColor.WHITE) colors.lightOutline else colors.darkOutline
    val glyph = glyphOf(piece)
    val geometry = remember(glyph) { loadGlyphGeometry(glyph) }
    val density = LocalDensity.current
    val densityValue = density.density
    val cacheKey = remember(piece, squareSize.value, mode, densityValue) {
        PieceCacheKey(piece, squareSize.value, mode, densityValue)
    }
    // Keyed on the geometry and the cache key: recomposition and drag positions do not
    // recompute the path, the ink bounds or the placement.
    val drawing = remember(geometry, cacheKey) {
        val squarePx = squareSize.value * densityValue
        val desiredPx = pieceSize(squareSize.value, mode) * densityValue
        val extentRatio = maxOf(geometry.bounds.width, geometry.bounds.height) / GLYPH_REFERENCE_PX
        val fontPx = fittedGlyphPx(desiredPx, squarePx, extentRatio, densityValue)
        val scale = fontPx / GLYPH_REFERENCE_PX
        val outlinePx = PieceOutline.widthDp(fontPx / densityValue) * densityValue
        val ink = Rect(
            geometry.bounds.left * scale,
            geometry.bounds.top * scale,
            geometry.bounds.right * scale,
            geometry.bounds.bottom * scale,
        )
        PieceDrawing(fontPx, outlinePx, scale, glyphOffset(ink, squarePx))
    }
    val strokePaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
        }
    }
    val fillPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    }

    Box(modifier = modifier.semantics { contentDescription = glyph }) {
        Canvas(Modifier.fillMaxSize()) {
            if (drawing.fontPx <= 0f) return@Canvas
            drawIntoCanvas { canvas ->
                val native = canvas.nativeCanvas
                native.save()
                native.translate(drawing.origin.x, drawing.origin.y)
                native.scale(drawing.scale, drawing.scale)
                strokePaint.color = outline.toArgb()
                strokePaint.strokeWidth = drawing.outlinePx / drawing.scale
                native.drawPath(geometry.path, strokePaint)
                fillPaint.color = fill.toArgb()
                native.drawPath(geometry.path, fillPaint)
                native.restore()
            }
        }
    }
}
