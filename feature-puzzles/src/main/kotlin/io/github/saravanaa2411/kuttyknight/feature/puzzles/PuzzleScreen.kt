package io.github.saravanaa2411.kuttyknight.feature.puzzles

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.saravanaa2411.kuttyknight.core.data.settings.AppMode
import io.github.saravanaa2411.kuttyknight.ui.board.ChessBoard
import io.github.saravanaa2411.kuttyknight.ui.board.PieceMode

/**
 * The puzzle trainer screen: the board faces the solver, the opponent's setup move is shown
 * as the last move when the data has it, and the opponent replies by itself after a right
 * move. Buttons: Hint (piece, then arrow), Show solution and Next.
 *
 * Portrait puts the board above the controls; landscape puts the board on the left and the
 * controls on the right, where they scroll. Big text wraps and scrolls. [mode] picks the
 * Kids or Adult words and piece size. There is no engine here.
 *
 * [viewModel] is owned by the caller, so a puzzle and its rating state survive rotation and
 * screen switches.
 */
@Composable
fun PuzzleScreen(
    viewModel: PuzzleViewModel,
    modifier: Modifier = Modifier,
    mode: AppMode = AppMode.ADULT,
    onBack: () -> Unit = {},
) {
    val state by viewModel.uiState.collectAsState()
    val kids = mode == AppMode.KIDS
    LaunchedEffect(viewModel) { viewModel.start() }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.puzzles_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onBack) {
                Text(stringResource(R.string.puzzles_back))
            }
        }
        StatsRow(state = state, kids = kids)
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            if (maxWidth > maxHeight) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.Center,
                    ) {
                        BoardArea(state, viewModel, kids, Modifier.fillMaxSize())
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MessageAndControls(state, viewModel, kids)
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (state.loading || state.board == null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 240.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (state.loading) {
                                CircularProgressIndicator()
                            }
                        }
                    } else {
                        BoardArea(
                            state = state,
                            viewModel = viewModel,
                            kids = kids,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1f),
                        )
                    }
                    MessageAndControls(state, viewModel, kids)
                }
            }
        }
    }
}

@Composable
private fun BoardArea(
    state: PuzzleUiState,
    viewModel: PuzzleViewModel,
    kids: Boolean,
    modifier: Modifier = Modifier,
) {
    val board = state.board ?: return
    ChessBoard(
        state = board,
        onSquareTap = viewModel::onSquareTap,
        onDrop = viewModel::onDrop,
        onPromotionChoice = viewModel::onPromotionChoice,
        onPromotionCancel = viewModel::onPromotionCancel,
        modifier = modifier,
        arrows = state.arrows,
        mode = if (kids) PieceMode.KIDS else PieceMode.ADULT,
        showCoordinates = true,
    )
}

@Composable
private fun StatsRow(state: PuzzleUiState, kids: Boolean) {
    val ratingText = stringResource(
        if (kids) R.string.puzzles_rating_kids else R.string.puzzles_rating_adult,
        state.rating,
    )
    val streakText = stringResource(
        if (kids) R.string.puzzles_streak_kids else R.string.puzzles_streak_adult,
        state.streak,
    )
    val bestText = stringResource(
        if (kids) R.string.puzzles_best_streak_kids else R.string.puzzles_best_streak_adult,
        state.bestStreak,
    )
    val description = stringResource(
        R.string.puzzles_stats_description,
        state.rating,
        state.streak,
        state.bestStreak,
    )
    val changeText = when {
        state.ratingCounted == false ->
            stringResource(if (kids) R.string.puzzles_rating_same_kids else R.string.puzzles_rating_same)
        state.ratingChange != null && state.ratingChange > 0 ->
            stringResource(R.string.puzzles_rating_up, state.ratingChange)
        state.ratingChange != null && state.ratingChange < 0 ->
            stringResource(R.string.puzzles_rating_down, state.ratingChange)
        else -> null
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clearAndSetSemantics { contentDescription = description },
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = ratingText,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            if (changeText != null) {
                Text(
                    text = changeText,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = streakText,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = bestText,
                style = MaterialTheme.typography.bodyLarge,
            )
        }
    }
}

@Composable
private fun MessageAndControls(
    state: PuzzleUiState,
    viewModel: PuzzleViewModel,
    kids: Boolean,
) {
    val message = messageText(state, kids)
    Text(
        text = message,
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier
            .fillMaxWidth()
            .semantics { liveRegion = LiveRegionMode.Polite },
    )
    val hintDescription = stringResource(
        if (state.hintStage == PuzzleHintStage.NONE) {
            R.string.puzzles_hint_piece_action
        } else {
            R.string.puzzles_hint_arrow_action
        },
    )
    val solutionDescription = stringResource(R.string.puzzles_solution_description)
    val nextDescription = stringResource(R.string.puzzles_next_description)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedButton(
            onClick = viewModel::onHint,
            enabled = state.canHint,
            modifier = Modifier.semantics { contentDescription = hintDescription },
        ) {
            Text(stringResource(if (kids) R.string.puzzles_hint_kids else R.string.puzzles_hint_adult))
        }
        OutlinedButton(
            onClick = viewModel::onShowSolution,
            enabled = state.canShowSolution,
            modifier = Modifier.semantics { contentDescription = solutionDescription },
        ) {
            Text(stringResource(R.string.puzzles_show_solution))
        }
        Button(
            onClick = viewModel::onNext,
            enabled = state.canNext,
            modifier = Modifier.semantics { contentDescription = nextDescription },
        ) {
            Text(stringResource(R.string.puzzles_next))
        }
    }
}

@Composable
private fun messageText(state: PuzzleUiState, kids: Boolean): String = when {
    state.loading -> stringResource(R.string.puzzles_loading)
    else -> when (state.message) {
        PuzzleMessage.YOUR_MOVE -> stringResource(
            if (kids) R.string.puzzles_your_move_kids else R.string.puzzles_your_move_adult,
        )
        PuzzleMessage.WRONG -> stringResource(
            if (kids) R.string.puzzles_wrong_kids else R.string.puzzles_wrong_adult,
        )
        PuzzleMessage.HINT_PIECE -> stringResource(
            if (kids) R.string.puzzles_hint_piece_kids else R.string.puzzles_hint_piece_adult,
        )
        PuzzleMessage.HINT_ARROW -> stringResource(
            if (kids) R.string.puzzles_hint_arrow_kids else R.string.puzzles_hint_arrow_adult,
        )
        PuzzleMessage.SOLVED -> stringResource(
            if (kids) R.string.puzzles_solved_kids else R.string.puzzles_solved_adult,
        )
        PuzzleMessage.SOLUTION_SHOWN -> stringResource(
            if (kids) R.string.puzzles_failed_kids else R.string.puzzles_failed_adult,
        )
        PuzzleMessage.NO_PUZZLE -> stringResource(
            if (kids) R.string.puzzles_no_puzzle_kids else R.string.puzzles_no_puzzle_adult,
        )
    }
}
