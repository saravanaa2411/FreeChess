package io.github.saravanaa2411.chessteacher.feature.play

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.saravanaa2411.chessteacher.ui.board.ChessBoard

/**
 * Two humans play on one phone. The board is on top, the controls and the move list below.
 * [onOpenEngineTest] keeps the temporary engine test screen reachable during M1.
 */
@Composable
fun PlayScreen(
    modifier: Modifier = Modifier,
    viewModel: PlayViewModel = remember { PlayViewModel() },
    onOpenEngineTest: () -> Unit = {},
) {
    val state by viewModel.uiState.collectAsState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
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

        ChessBoard(
            state = state.board,
            onSquareTap = viewModel::onSquareTap,
            onDrop = viewModel::onDrop,
            onPromotionChoice = viewModel::onPromotionChoice,
            onPromotionCancel = viewModel::onPromotionCancel,
        )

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

        Text(
            text = "Moves",
            style = MaterialTheme.typography.titleMedium,
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false),
        ) {
            if (state.moveHistory.isEmpty()) {
                Text(
                    text = "No moves yet",
                    style = MaterialTheme.typography.bodyMedium,
                )
            } else {
                val lines = state.moveHistory.chunked(2).mapIndexed { index, pair ->
                    val black = pair.getOrNull(1)?.let { " $it" } ?: ""
                    "${index + 1}. ${pair[0]}$black"
                }
                Text(
                    text = lines.joinToString("\n"),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                )
            }
        }
    }
}
