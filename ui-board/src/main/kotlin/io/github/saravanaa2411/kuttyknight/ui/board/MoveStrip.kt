package io.github.saravanaa2411.kuttyknight.ui.board

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * The index of the move item that must be in view, or -1 when there is no move.
 *
 * [moveCount] is the number of half moves in the game. [currentIndex] is the number of half
 * moves played up to the shown position: the latest move during play, or the review position.
 * In review at the start position (index 0) the first move stays in view, never the last.
 */
internal fun moveScrollTarget(moveCount: Int, currentIndex: Int, review: Boolean): Int {
    if (moveCount <= 0) return -1
    if (review) return currentIndex.coerceIn(1, moveCount) - 1
    return moveCount - 1
}

/** The index of the highlighted move, or -1 when no move is highlighted. */
internal fun moveHighlightIndex(moveCount: Int, currentIndex: Int, review: Boolean): Int {
    if (moveCount <= 0) return -1
    if (review) return currentIndex.coerceIn(0, moveCount) - 1
    return moveCount - 1
}

/**
 * The moves of a game as one sideways strip.
 *
 * The newest move (or the current review move) stays visible at the end and is marked with
 * bold text and a tinted background. Each move is a separate item, so TalkBack reads them
 * in order and the last move is never cut off by the screen edge.
 *
 * When [onMoveClick] is set, a tap on a move calls it with the zero-based move item index,
 * and TalkBack can tap a move too. The review screen uses this to jump to that position.
 *
 * [notes] are optional short texts under each move, by move item index, for example the
 * review label and loss. A missing or null entry shows no note.
 */
@Composable
fun MoveStrip(
    moves: List<String>,
    currentIndex: Int,
    review: Boolean,
    modifier: Modifier = Modifier,
    onMoveClick: ((Int) -> Unit)? = null,
    notes: List<String?> = emptyList(),
) {
    val listState = rememberLazyListState()
    val highlight = moveHighlightIndex(moves.size, currentIndex, review)

    LaunchedEffect(moves, currentIndex, review) {
        val target = moveScrollTarget(moves.size, currentIndex, review)
        if (target >= 0) listState.animateScrollToItem(target)
    }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = stringResource(R.string.moves),
            style = MaterialTheme.typography.titleMedium,
        )
        if (moves.isEmpty()) {
            Text(
                text = stringResource(R.string.no_moves_yet),
                style = MaterialTheme.typography.bodyMedium,
            )
        } else {
            LazyRow(
                state = listState,
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(end = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                itemsIndexed(moves) { index, san ->
                    val text = if (index % 2 == 0) {
                        stringResource(R.string.move_number, index / 2 + 1, san)
                    } else {
                        san
                    }
                    val note = notes.getOrNull(index)
                    val current = index == highlight
                    Box(
                        modifier = Modifier
                            .background(
                                color = if (current) {
                                    MaterialTheme.colorScheme.secondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surface.copy(alpha = 0f)
                                },
                                shape = MaterialTheme.shapes.small,
                            )
                            .then(
                                if (onMoveClick != null) {
                                    Modifier
                                        .clickable { onMoveClick(index) }
                                        .semantics { selected = current }
                                } else {
                                    Modifier.semantics { selected = current }
                                },
                            )
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        Column {
                            Text(
                                text = text,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (current) FontWeight.Bold else FontWeight.Normal,
                                maxLines = 1,
                                softWrap = false,
                            )
                            if (note != null) {
                                Text(
                                    text = note,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
