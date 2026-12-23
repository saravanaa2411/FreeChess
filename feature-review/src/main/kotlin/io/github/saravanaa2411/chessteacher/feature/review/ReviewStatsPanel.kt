package io.github.saravanaa2411.chessteacher.feature.review

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.saravanaa2411.chessteacher.core.chess.Color

/**
 * The game review numbers: accuracy % of each side, the eval graph, and the key moments
 * list. A tap on a key moment calls [onKeyMomentClick] with its 1-based ply.
 */
@Composable
internal fun ReviewStatsPanel(
    state: ReviewUiState,
    kids: Boolean,
    onKeyMomentClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val game = state.game ?: return
    val accuracy = state.accuracy
    val graph = state.evalGraph
    val moments = state.keyMoments
    val hasData = accuracy.white != null || accuracy.black != null || graph != null
    if (!hasData) {
        Text(
            text = stringResource(R.string.review_stats_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier,
        )
        return
    }
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.review_accuracy_title),
                style = MaterialTheme.typography.titleSmall,
            )
            accuracy.white?.let { value ->
                Text(
                    text = stringResource(R.string.review_accuracy_white, value),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            accuracy.black?.let { value ->
                Text(
                    text = stringResource(R.string.review_accuracy_black, value),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        if (graph != null) {
            val whiteWord = stringResource(R.string.review_side_white)
            val blackWord = stringResource(R.string.review_side_black)
            val labelWords = MoveLabel.entries.associateWith { label ->
                stringResource(moveLabelText(label, kids))
            }
            val description = evalGraphDescription(graph.summary, whiteWord, blackWord) { label ->
                labelWords.getValue(label)
            }
            EvalGraphChart(
                graph = graph,
                currentIndex = state.currentIndex,
                description = description,
            )
        }
        Text(
            text = stringResource(R.string.review_key_moments_title),
            style = MaterialTheme.typography.titleSmall,
        )
        if (moments.isEmpty()) {
            Text(
                text = stringResource(R.string.review_key_moments_none),
                style = MaterialTheme.typography.bodyMedium,
            )
        } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(moments, key = { it.ply }) { moment ->
                    TextButton(onClick = { onKeyMomentClick(moment.ply) }) {
                        Text(
                            text = keyMomentText(moment, game.moves, kids),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
        }
    }
}

/** "3... Nf6 · Blunder · loss 54%" in Adult words, or the Kids words. */
@Composable
private fun keyMomentText(moment: KeyMoment, moves: List<String>, kids: Boolean): String {
    val san = moves.getOrNull(moment.ply - 1).orEmpty()
    val number = (moment.ply + 1) / 2
    val moveText = if (moment.side == Color.WHITE) {
        stringResource(R.string.review_move_number, number, san)
    } else {
        stringResource(R.string.review_move_number_black, number, san)
    }
    val note = moveNote(moment.label, moment.lossPercent, kids)
    return stringResource(R.string.review_move_note, moveText, note)
}
