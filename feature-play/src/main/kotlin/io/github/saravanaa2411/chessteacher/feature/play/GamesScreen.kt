package io.github.saravanaa2411.chessteacher.feature.play

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import io.github.saravanaa2411.chessteacher.core.data.game.SavedGame
import io.github.saravanaa2411.chessteacher.ui.board.ChessBoard

/**
 * The saved games: a list of dates, levels and results. A tap opens the game on a board that
 * cannot be changed, with Previous and Next move buttons.
 */
@Composable
fun GamesScreen(
    viewModel: GamesViewModel,
    modifier: Modifier = Modifier,
    onBack: () -> Unit = {},
) {
    val state by viewModel.uiState.collectAsState()

    DisposableEffect(viewModel) {
        viewModel.start()
        onDispose {
            viewModel.stop()
            // Leaving the screen shows the list the next time it opens.
            viewModel.closeReview()
        }
    }

    Box(modifier.fillMaxSize().padding(8.dp)) {
        val review = state.review
        if (review != null) {
            ReviewArea(review, viewModel, onBack = viewModel::closeReview)
        } else {
            GamesList(state, viewModel, onBack)
        }
    }

    state.deleteTarget?.let { game ->
        DeleteDialog(game, viewModel)
    }
}

@Composable
private fun GamesList(state: GamesUiState, viewModel: GamesViewModel, onBack: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "My games",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onBack) {
                Text("Back to play")
            }
        }

        state.error?.let { message ->
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }

        when {
            state.loading -> CircularProgressIndicator()
            state.isEmpty -> Text(
                text = "No saved games yet.",
                style = MaterialTheme.typography.bodyMedium,
            )

            else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(state.games, key = { it.id }) { game ->
                    GameRow(game, onOpen = { viewModel.open(game.id) }, onDelete = { viewModel.askDelete(game) })
                }
            }
        }
    }
}

@Composable
private fun GameRow(game: SavedGame, onOpen: () -> Unit, onDelete: () -> Unit) {
    Card(onClick = onOpen, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = formatGameDate(game.startedAt),
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = "Level ${game.level} - ${moveCountText(game.moveCount)}",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text = game.resultText ?: "In progress",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            TextButton(onClick = onDelete) {
                Text("Delete")
            }
        }
    }
}

@Composable
private fun ReviewArea(review: GameReview, viewModel: GamesViewModel, onBack: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = review.title,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onBack) {
                Text("Back to list")
            }
        }
        Text(
            text = "${formatGameDate(review.startedAt)} - Level ${review.level} - ${review.resultText}",
            style = MaterialTheme.typography.bodyMedium,
        )

        ChessBoard(
            state = review.board,
            onSquareTap = {},
            onDrop = { _, _ -> },
            onPromotionChoice = {},
            onPromotionCancel = {},
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(
                onClick = viewModel::previousMove,
                enabled = review.canGoPrevious,
            ) {
                Text("Previous")
            }
            OutlinedButton(
                onClick = viewModel::nextMove,
                enabled = review.canGoNext,
            ) {
                Text("Next")
            }
            Text(text = review.moveLabel, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun DeleteDialog(game: SavedGame, viewModel: GamesViewModel) {
    AlertDialog(
        onDismissRequest = viewModel::cancelDelete,
        properties = DialogProperties(dismissOnBackPress = false),
        title = { Text("Delete this game?") },
        text = {
            Text("${formatGameDate(game.startedAt)}, ${moveCountText(game.moveCount)}. This cannot be undone.")
        },
        confirmButton = {
            Button(onClick = viewModel::confirmDelete) {
                Text("Delete")
            }
        },
        dismissButton = {
            TextButton(onClick = viewModel::cancelDelete) {
                Text("Cancel")
            }
        },
    )
}
