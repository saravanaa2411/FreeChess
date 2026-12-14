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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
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
import io.github.saravanaa2411.chessteacher.core.engine.LevelMapping
import io.github.saravanaa2411.chessteacher.ui.board.ChessBoard
import kotlin.math.roundToInt

/**
 * The human plays against Stockfish.
 *
 * In portrait the board is on top and the controls follow below. In landscape the board is
 * on the left and the controls and move list are on the right, where they scroll. The board
 * is always square and takes the smaller side of its space.
 *
 * [viewModel] is owned by the caller, so the game survives rotation and screen switches.
 * The engine starts when this screen opens and stops when it goes away.
 * An unfinished game from an earlier session asks "Resume game / New game" first.
 * [onOpenEngineTest] keeps the temporary engine test screen reachable during M1.
 * [onOpenGames] shows the saved games.
 */
@Composable
fun PlayScreen(
    viewModel: PlayViewModel,
    modifier: Modifier = Modifier,
    onOpenEngineTest: () -> Unit = {},
    onOpenGames: () -> Unit = {},
) {
    val state by viewModel.uiState.collectAsState()

    DisposableEffect(viewModel) {
        viewModel.startSession()
        viewModel.loadSavedGame()
        onDispose { viewModel.stopSession() }
    }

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
                    BoardArea(state, viewModel, Modifier.fillMaxSize())
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PlayHeader(state, onOpenEngineTest, onOpenGames)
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
                PlayHeader(state, onOpenEngineTest, onOpenGames)
                BoardArea(state, viewModel)
                StatusAndControls(state, viewModel)
                MoveList(state.moveHistory)
            }
        }

        if (state.showSetup) {
            StartGameDialog(state, viewModel)
        }

        if (state.resumeGame != null) {
            ResumeGameDialog(state, viewModel)
        }
    }
}

@Composable
private fun BoardArea(state: PlayUiState, viewModel: PlayViewModel, modifier: Modifier = Modifier) {
    ChessBoard(
        state = state.board,
        onSquareTap = viewModel::onSquareTap,
        onDrop = viewModel::onDrop,
        onPromotionChoice = viewModel::onPromotionChoice,
        onPromotionCancel = viewModel::onPromotionCancel,
        modifier = modifier,
        arrows = state.arrows,
    )
}

@Composable
private fun PlayHeader(
    state: PlayUiState,
    onOpenEngineTest: () -> Unit,
    onOpenGames: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "Play",
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onOpenGames) {
            Text("My games")
        }
        TextButton(onClick = onOpenEngineTest) {
            Text("Engine test")
        }
    }
    Text(
        text = "${state.colorLabel} - ${state.levelLabel}",
        style = MaterialTheme.typography.bodyMedium,
    )
}

@Composable
private fun StatusAndControls(state: PlayUiState, viewModel: PlayViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = state.statusText,
            style = MaterialTheme.typography.titleMedium,
        )

        if (state.thinking) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                Text("Thinking...", style = MaterialTheme.typography.bodyMedium)
            }
        }

        if (state.hintBusy) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                Text("Looking for a hint...", style = MaterialTheme.typography.bodyMedium)
            }
        }

        state.hintError?.let { message ->
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }

        state.engineError?.let { message ->
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
            Button(onClick = viewModel::retryEngine) {
                Text("Retry")
            }
        }

        state.saveError?.let { message ->
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }

        state.resultText?.let { text ->
            Text(
                text = text,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }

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
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = viewModel::onHint,
                enabled = state.canHint,
            ) {
                Text(state.hintButtonText)
            }
            OutlinedButton(onClick = viewModel::flip) {
                Text("Flip")
            }
            OutlinedButton(
                onClick = viewModel::resign,
                enabled = state.canResign,
            ) {
                Text("Resign")
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Hints", style = MaterialTheme.typography.bodyMedium)
            Switch(
                checked = state.hintsEnabled,
                onCheckedChange = viewModel::onHintsEnabledChange,
            )
            if (state.hintsUsed > 0) {
                Text(
                    text = "Used: ${state.hintsUsed}",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Sound", style = MaterialTheme.typography.bodyMedium)
            Switch(
                checked = state.soundEnabled,
                onCheckedChange = viewModel::onSoundEnabledChange,
            )
            Text("Vibration", style = MaterialTheme.typography.bodyMedium)
            Switch(
                checked = state.hapticsEnabled,
                onCheckedChange = viewModel::onHapticsEnabledChange,
            )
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

/**
 * The resume prompt: the human has a game from an earlier session.
 *
 * "Resume game" puts the game back. "New game" keeps the old game in the list as abandoned
 * and asks for a color and a level.
 */
@Composable
private fun ResumeGameDialog(state: PlayUiState, viewModel: PlayViewModel) {
    AlertDialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
        title = { Text("Resume game?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = state.resumeText ?: "You have an unfinished game.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (!state.engineReady && state.engineError == null) {
                    Text(
                        text = "The engine is starting...",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = viewModel::resumeSavedGame) {
                Text("Resume game")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = viewModel::discardSavedGame) {
                Text("New game")
            }
        },
    )
}

/**
 * The start dialog: pick a color and a level.
 *
 * It stays open until the human presses Start, because there is no game to go back to yet.
 */
@Composable
private fun StartGameDialog(state: PlayUiState, viewModel: PlayViewModel) {
    AlertDialog(
        onDismissRequest = {},
        // Back on the play screen leaves the app, as it does on the board.
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
        title = { Text("New game") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Your color", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (choice in ColorChoice.entries) {
                        if (choice == state.setup.colorChoice) {
                            Button(onClick = { viewModel.onColorChoice(choice) }) {
                                Text(choice.label)
                            }
                        } else {
                            OutlinedButton(onClick = { viewModel.onColorChoice(choice) }) {
                                Text(choice.label)
                            }
                        }
                    }
                }

                Text(
                    text = state.setup.levelLabel,
                    style = MaterialTheme.typography.titleSmall,
                )
                Slider(
                    value = state.setup.level.toFloat(),
                    onValueChange = { viewModel.onLevelChange(it.roundToInt()) },
                    valueRange = 1f..LevelMapping.MAX_LEVEL.toFloat(),
                    steps = LevelMapping.MAX_LEVEL - 2,
                )
                Text(
                    text = "The Elo is about right, not exact.",
                    style = MaterialTheme.typography.bodySmall,
                )
                if (!state.engineReady && state.engineError == null) {
                    Text(
                        text = "The engine is starting...",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = viewModel::startGame) {
                Text("Start")
            }
        },
    )
}
