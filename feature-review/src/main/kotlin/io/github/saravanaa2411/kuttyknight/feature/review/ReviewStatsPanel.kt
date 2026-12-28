package io.github.saravanaa2411.kuttyknight.feature.review

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.saravanaa2411.kuttyknight.core.chess.Color

/**
 * The game review numbers: accuracy % of each side, the selected-move details in a fixed
 * area, the eval graph, and the key moments list. [onJumpToMove] gets a 1-based ply when the
 * user taps the graph or a key moment.
 */
@Composable
internal fun ReviewStatsPanel(
    state: ReviewUiState,
    kids: Boolean,
    onJumpToMove: (Int) -> Unit,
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
            EvalDetailsArea(state = state, kids = kids)
            EvalGraphChart(
                graph = graph,
                currentIndex = state.currentIndex,
                verdicts = state.moveVerdicts,
                description = description,
                onSelectMove = onJumpToMove,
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
                    TextButton(onClick = { onJumpToMove(moment.ply) }) {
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

/**
 * The label and eval of the selected move in a fixed-height area, so the graph and the list
 * below never move when the selection changes. The texts cut at one line with an ellipsis.
 */
@Composable
private fun EvalDetailsArea(state: ReviewUiState, kids: Boolean) {
    val orientation = state.board?.orientation ?: Color.WHITE
    val evalText = scoreText(state.moveEval, orientation)
    val label = state.moveLabel
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(EVAL_DETAILS_HEIGHT_DP.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (label != null || evalText != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (label != null) {
                    Text(
                        text = moveNote(label, state.moveLoss, kids),
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }
                if (evalText != null) {
                    val whiteWord = stringResource(R.string.review_side_white)
                    val blackWord = stringResource(R.string.review_side_black)
                    val description = evalBarDescription(state.moveEval, whiteWord, blackWord) ?: evalText
                    Text(
                        text = evalText,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clearAndSetSemantics { contentDescription = description },
                    )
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
