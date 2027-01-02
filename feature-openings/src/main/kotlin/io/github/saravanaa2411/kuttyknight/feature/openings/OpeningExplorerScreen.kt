package io.github.saravanaa2411.kuttyknight.feature.openings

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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.saravanaa2411.kuttyknight.core.data.settings.AppMode
import io.github.saravanaa2411.kuttyknight.ui.board.ChessBoard
import io.github.saravanaa2411.kuttyknight.ui.board.PieceMode
import io.github.saravanaa2411.kuttyknight.ui.theme.EmptyState
import io.github.saravanaa2411.kuttyknight.ui.theme.KuttyIcon

/**
 * The offline opening explorer: the board, the opening name of the shown position and the
 * known opening moves from it. Tapping a move plays it. Back one move and Start again step
 * back through the shown moves. Portrait puts the board above the controls; landscape puts
 * the board on the left and scrolling controls on the right. Big text wraps and scrolls.
 * [mode] picks the Kids or Adult words and piece size. The book data comes from `core-data`.
 * There is no engine here.
 *
 * [viewModel] is owned by the caller, so the shown position survives rotation.
 */
@Composable
fun OpeningExplorerScreen(
    viewModel: OpeningExplorerViewModel,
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
                text = stringResource(
                    if (kids) {
                        R.string.openings_explorer_title_kids
                    } else {
                        R.string.openings_explorer_title_adult
                    },
                ),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onBack) {
                Text(stringResource(R.string.openings_back))
            }
        }
        val openingText = state.opening?.let { "${it.eco} · ${it.name}" }
            ?: stringResource(R.string.openings_explorer_start)
        Text(
            text = openingText,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.fillMaxWidth(),
        )
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            if (state.loading || state.board == null) {
                val loadingDescription = stringResource(R.string.openings_explorer_loading)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 240.dp)
                        .clearAndSetSemantics { contentDescription = loadingDescription },
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            } else if (maxWidth > maxHeight) {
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
                        ExplorerBoard(
                            state = state,
                            kids = kids,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ExplorerControls(state = state, viewModel = viewModel, kids = kids)
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ExplorerBoard(
                        state = state,
                        kids = kids,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f),
                    )
                    ExplorerControls(state = state, viewModel = viewModel, kids = kids)
                }
            }
        }
    }
}

@Composable
private fun ExplorerBoard(state: OpeningExplorerUiState, kids: Boolean, modifier: Modifier = Modifier) {
    val board = state.board ?: return
    ChessBoard(
        state = board.copy(selected = null),
        onSquareTap = {},
        onDrop = { _, _ -> },
        onPromotionChoice = {},
        onPromotionCancel = {},
        modifier = modifier,
        mode = if (kids) PieceMode.KIDS else PieceMode.ADULT,
        showCoordinates = true,
    )
}

@Composable
private fun ExplorerControls(
    state: OpeningExplorerUiState,
    viewModel: OpeningExplorerViewModel,
    kids: Boolean,
) {
    val pathText = if (state.path.isEmpty()) {
        stringResource(R.string.openings_explorer_path_empty)
    } else {
        state.path.joinToString(" ")
    }
    Text(
        text = pathText,
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier.fillMaxWidth(),
    )
    OutlinedButton(
        onClick = viewModel::onBackMove,
        enabled = state.canGoBack,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            stringResource(
                if (kids) {
                    R.string.openings_explorer_back_move_kids
                } else {
                    R.string.openings_explorer_back_move_adult
                },
            ),
        )
    }
    OutlinedButton(
        onClick = viewModel::onStartAgain,
        enabled = !state.atStart,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            stringResource(
                if (kids) {
                    R.string.openings_explorer_start_again_kids
                } else {
                    R.string.openings_explorer_start_again_adult
                },
            ),
        )
    }
    if (state.moves.isEmpty()) {
        EmptyState(
            icon = KuttyIcon.OPENINGS,
            title = stringResource(
                if (kids) {
                    R.string.openings_explorer_no_moves_kids
                } else {
                    R.string.openings_explorer_no_moves_adult
                },
            ),
        )
        return
    }
    for (move in state.moves) {
        val description = stringResource(
            R.string.openings_explorer_move_description,
            move.san,
            move.opening.name,
            move.opening.eco,
        )
        OutlinedButton(
            onClick = { viewModel.onMoveClick(move.uci) },
            modifier = Modifier
                .fillMaxWidth()
                .semantics { contentDescription = description },
        ) {
            Text(
                text = "${move.san} · ${move.opening.name} (${move.opening.eco})",
                style = MaterialTheme.typography.bodyLarge,
            )
        }
    }
}
