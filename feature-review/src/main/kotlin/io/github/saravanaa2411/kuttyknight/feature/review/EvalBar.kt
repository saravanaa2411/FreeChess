package io.github.saravanaa2411.kuttyknight.feature.review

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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import io.github.saravanaa2411.kuttyknight.core.chess.Color
import io.github.saravanaa2411.kuttyknight.ui.theme.LocalKuttyColors

/**
 * The eval bar: a bar filled for the side at the bottom of the board, and the score as text.
 * The text is a number like "+0.35", or "M3" / "-M3" for a mate, so it does not rely on color.
 *
 * The screen reader reads [description] (for example "Eval bar: White ahead by 0.35") as one
 * item in place of the bar and the raw score text.
 */
@Composable
fun EvalBar(
    display: EvalDisplay,
    orientation: Color,
    modifier: Modifier = Modifier,
    description: String = display.text,
) {
    val colors = LocalKuttyColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clearAndSetSemantics { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .height(10.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(colors.evalBarTrack),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(display.bottomShare.coerceIn(0.0, 1.0).toFloat())
                    .fillMaxHeight()
                    .align(
                        if (orientation == Color.WHITE) Alignment.CenterStart else Alignment.CenterEnd,
                    )
                    .background(colors.evalBarFill),
            )
        }
        Text(
            text = display.text,
            style = MaterialTheme.typography.labelLarge,
        )
    }
}
