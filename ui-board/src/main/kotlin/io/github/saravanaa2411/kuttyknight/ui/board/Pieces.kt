package io.github.saravanaa2411.kuttyknight.ui.board

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import io.github.saravanaa2411.kuttyknight.core.chess.Color as ChessColor
import io.github.saravanaa2411.kuttyknight.core.chess.Piece
import io.github.saravanaa2411.kuttyknight.ui.theme.LocalPieceColors

/**
 * Outline constants for the pieces. The outline width follows the piece size.
 */
internal object PieceOutline {
    /** Outline width as a fraction of the piece size. Keep it between 4 and 6 percent. */
    const val FRACTION_OF_SIZE = 0.06f

    /** The outline is never thinner than this, so small pieces stay readable. */
    const val MIN_WIDTH_DP = 1f

    /** Outline width in dp for a piece whose size is [pieceSizeDp] dp. */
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

/** The drawing box of the cburnett artwork, in SVG units. */
private const val ARTWORK_SIZE = 45f

/** One parsed vector path of a piece, kept in the 45 by 45 box. */
private class ParsedPiecePath(val path: Path, val spec: PiecePath)

/**
 * Draws one piece centered in its square from the cburnett vector set (GPLv2+).
 *
 * The size comes from [squareSize] and [mode] only, so the board looks the same at every
 * text size. An outline pass in the piece outline color goes first, then the fill and the
 * inner lines. The colors come from [LocalPieceColors]. Both colors use the same paths.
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
    val density = LocalDensity.current
    val squarePx = squareSize.value * density.density
    val piecePx = pieceSize(squareSize.value, mode) * density.density
    val scale = if (squarePx > 0f) piecePx / ARTWORK_SIZE else 0f
    val margin = (squarePx - piecePx) / 2f
    val haloUnits = if (scale > 0f) {
        PieceOutline.widthDp(pieceSize(squareSize.value, mode)) * density.density / scale
    } else {
        0f
    }
    val paths = remember(piece.type) {
        piecePaths(piece.color, piece.type).map { spec ->
            val path = PathParser().parsePathString(spec.data).toPath()
            path.fillType = if (spec.evenOdd) PathFillType.EvenOdd else PathFillType.NonZero
            ParsedPiecePath(path, spec)
        }
    }
    val description = "${piece.color.name.lowercase()} ${piece.type.name.lowercase()}"

    Box(modifier = modifier.semantics { contentDescription = description }) {
        Canvas(Modifier.fillMaxSize()) {
            if (scale <= 0f) return@Canvas
            translate(margin, margin) {
                scale(scale, scale, pivot = Offset.Zero) {
                    drawPiecePaths(paths, fill, outline, haloUnits)
                }
            }
        }
    }
}

/**
 * First the outline pass, then the fill pass. The outline pass fills every path with the
 * outline color and widens its stroke, so a halo of the outline color stays around the
 * piece on any square color.
 */
private fun DrawScope.drawPiecePaths(
    paths: List<ParsedPiecePath>,
    fill: Color,
    outline: Color,
    haloUnits: Float,
) {
    for (item in paths) {
        val spec = item.spec
        if (spec.fill == PieceInk.NONE && spec.stroke == PieceInk.NONE) continue
        drawPath(
            path = item.path,
            color = outline,
            style = Fill,
        )
        drawPath(
            path = item.path,
            color = outline,
            style = Stroke(
                width = spec.strokeWidth + 2f * haloUnits,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            ),
        )
    }
    for (item in paths) {
        val spec = item.spec
        if (spec.fill != PieceInk.NONE) {
            drawPath(
                path = item.path,
                color = if (spec.fill == PieceInk.MAIN) fill else outline,
                style = Fill,
            )
        }
        if (spec.stroke != PieceInk.NONE) {
            drawPath(
                path = item.path,
                color = if (spec.stroke == PieceInk.MAIN) fill else outline,
                style = Stroke(
                    width = spec.strokeWidth,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                ),
            )
        }
    }
}
