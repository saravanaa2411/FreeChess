package io.github.saravanaa2411.chessteacher.feature.review

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import io.github.saravanaa2411.chessteacher.core.chess.Color

/**
 * The eval bar: a bar filled for the side at the bottom of the board, and the score as text.
 * The text is a number like "+0.35", or "M3" / "-M3" for a mate, so it does not rely on color.
 */
@Composable
fun EvalBar(display: EvalDisplay, orientation: Color, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .height(10.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(display.bottomShare.coerceIn(0.0, 1.0).toFloat())
                    .fillMaxHeight()
                    .align(
                        if (orientation == Color.WHITE) Alignment.CenterStart else Alignment.CenterEnd,
                    )
                    .background(MaterialTheme.colorScheme.primary),
            )
        }
        Text(
            text = display.text,
            style = MaterialTheme.typography.labelLarge,
        )
    }
}
