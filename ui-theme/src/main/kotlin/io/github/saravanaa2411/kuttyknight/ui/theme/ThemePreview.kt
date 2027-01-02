package io.github.saravanaa2411.kuttyknight.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * A small preview of one theme: a mini board with two pieces, a button and a card.
 * It reads only the palette tokens, so it never has colors of its own.
 */
@Composable
fun ThemePreview(
    style: ThemeStyle,
    darkTheme: Boolean,
    boardStyle: BoardStyle = BoardStyle.CLASSIC,
    modifier: Modifier = Modifier,
) {
    val colors = themeColors(style, darkTheme)
    val board = boardColors(boardStyle)
    val corner = if (style == ThemeStyle.KIDS) 14.dp else 6.dp
    val shape = RoundedCornerShape(corner)
    val inner = RoundedCornerShape(if (style == ThemeStyle.KIDS) 8.dp else 3.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(colors.background)
            .border(1.dp, colors.outlineVariant, shape)
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // A 2 by 2 mini board with one highlighted square and two pieces.
            Column(Modifier.clip(inner).size(36.dp)) {
                Row(Modifier.weight(1f)) {
                    PreviewSquare(
                        background = board.light,
                        pieceFill = colors.pieceLightFill,
                        pieceOutline = colors.pieceLightOutline,
                        highlight = null,
                    )
                    PreviewSquare(
                        background = board.dark,
                        pieceFill = null,
                        pieceOutline = null,
                        highlight = null,
                    )
                }
                Row(Modifier.weight(1f)) {
                    PreviewSquare(
                        background = board.dark,
                        pieceFill = null,
                        pieceOutline = null,
                        highlight = null,
                    )
                    PreviewSquare(
                        background = board.light,
                        pieceFill = colors.pieceDarkFill,
                        pieceOutline = colors.pieceDarkOutline,
                        highlight = board.selected,
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(inner)
                        .background(colors.primary),
                )
                Box(
                    Modifier
                        .fillMaxWidth(0.72f)
                        .height(10.dp)
                        .clip(inner)
                        .background(colors.bubbleBackground),
                )
                Box(
                    Modifier
                        .fillMaxWidth(0.5f)
                        .height(7.dp)
                        .clip(inner)
                        .background(colors.surfaceVariant),
                )
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(12.dp)
                .clip(inner)
                .background(colors.card)
                .border(1.dp, colors.cardBorder, inner),
        )
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.PreviewSquare(
    background: Color,
    pieceFill: Color?,
    pieceOutline: Color?,
    highlight: Color?,
) {
    Box(
        modifier = Modifier
            .weight(1f)
            .height(18.dp)
            .background(background)
            .then(
                if (highlight != null) {
                    Modifier.border(1.5.dp, highlight)
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (pieceFill != null && pieceOutline != null) {
            Canvas(Modifier.fillMaxSize()) {
                val radius = size.minDimension * 0.30f
                val center = Offset(size.width / 2f, size.height / 2f)
                drawCircle(pieceOutline, radius + 1.2.dp.toPx(), center)
                drawCircle(pieceFill, radius, center)
            }
        }
    }
}
