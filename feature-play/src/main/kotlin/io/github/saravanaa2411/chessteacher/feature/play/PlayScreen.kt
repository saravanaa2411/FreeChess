package io.github.saravanaa2411.chessteacher.feature.play

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.saravanaa2411.chessteacher.ui.board.ChessBoard

/**
 * Two humans play on one phone.
 *
 * In portrait the board is on top and the controls follow below. In landscape the board is
 * on the left and the controls and move list are on the right, where they scroll. The board
 * is always square and takes the smaller side of its space.
 *
 * [viewModel] is owned by the caller, so the game survives rotation and screen switches.
 * [onOpenEngineTest] keeps the temporary engine test screen reachable during M1.
 */
@Composable
fun PlayScreen(
    viewModel: PlayViewModel,
    modifier: Modifier = Modifier,
    onOpenEngineTest: () -> Unit = {},
) {
    val state by viewModel.uiState.collectAsState()

    BoxWithConstraints(modifier.fillMaxSize()) {
        if (maxWidth > maxHeight) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.Center,
                ) {
                    ChessBoard(
                        state = state.board,
                        onSquareTap = viewModel::onSquareTap,
                        onDrop = viewModel::onDrop,
                        onPromotionChoice = viewModel::onPromotionChoice,
                        onPromotionCancel = viewModel::onPromotionCancel,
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
                    PlayHeader(onOpenEngineTest)
                    StatusAndControls(state, viewModel)
                    MoveList(state.moveHistory)
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PlayHeader(onOpenEngineTest)
                ChessBoard(
                    state = state.board,
                    onSquareTap = viewModel::onSquareTap,
                    onDrop = viewModel::onDrop,
                    onPromotionChoice = viewModel::onPromotionChoice,
                    onPromotionCancel = viewModel::onPromotionCancel,
                )
                StatusAndControls(state, viewModel)
                MoveList(state.moveHistory)
            }
        }
    }
}

@Composable
private fun PlayHeader(onOpenEngineTest: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "Two players",
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onOpenEngineTest) {
            Text("Engine test")
        }
    }
}

@Composable
private fun StatusAndControls(state: PlayUiState, viewModel: PlayViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = state.statusText,
            style = MaterialTheme.typography.titleMedium,
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = viewModel::newGame) {
                Text("New game")
            }
            OutlinedButton(
                onClick = viewModel::undo,
                enabled = state.canUndo,
            ) {
                Text("Undo")
            }
            OutlinedButton(onClick = viewModel::flip) {
                Text("Flip")
            }
        }
    }
}

@Composable
private fun MoveList(moveHistory: List<String>) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = "Moves",
            style = MaterialTheme.typography.titleMedium,
        )
        if (moveHistory.isEmpty()) {
            Text(
                text = "No moves yet",
                style = MaterialTheme.typography.bodyMedium,
            )
        } else {
            val lines = moveHistory.chunked(2).mapIndexed { index, pair ->
                val black = pair.getOrNull(1)?.let { " $it" } ?: ""
                "${index + 1}. ${pair[0]}$black"
            }
            Text(
                text = lines.joinToString("\n"),
                style = MaterialTheme.typography.bodyLarge,
            )
        }
    }
}
