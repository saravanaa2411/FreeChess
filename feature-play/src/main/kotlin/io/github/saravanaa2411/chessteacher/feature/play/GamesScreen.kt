package io.github.saravanaa2411.chessteacher.feature.play

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import io.github.saravanaa2411.chessteacher.core.data.bot.Bot
import io.github.saravanaa2411.chessteacher.core.data.game.SavedGame
import io.github.saravanaa2411.chessteacher.core.engine.StrengthLabels
import io.github.saravanaa2411.chessteacher.ui.board.ChessBoard
import io.github.saravanaa2411.chessteacher.ui.board.MoveStrip

/**
 * The saved games: a list of dates, levels and results. A tap opens the game on a board that
 * cannot be changed, with Previous and Next move buttons.
 *
 * [onSettings] opens the Settings screen, which is also reachable from here.
 * [onOpenReview] opens the review screen of a game.
 */
@Composable
fun GamesScreen(
    viewModel: GamesViewModel,
    modifier: Modifier = Modifier,
    onBack: () -> Unit = {},
    onSettings: () -> Unit = {},
    onOpenReview: (Long) -> Unit = {},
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
            val bot = state.bots.firstOrNull { it.id == review.botId }
            ReviewArea(review, bot, viewModel, onBack = viewModel::closeReview, onOpenReview = onOpenReview)
        } else {
            GamesList(state, viewModel, onBack, onSettings)
        }
    }

    state.deleteTarget?.let { game ->
        DeleteDialog(game, viewModel)
    }
}

@Composable
private fun GamesList(
    state: GamesUiState,
    viewModel: GamesViewModel,
    onBack: () -> Unit,
    onSettings: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.my_games),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onSettings) {
                Text(stringResource(R.string.settings))
            }
            TextButton(onClick = onBack) {
                Text(stringResource(R.string.back_to_play))
            }
        }

        state.error?.let { error ->
            Text(
                text = stringResource(error.messageRes()),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }

        when {
            state.loading -> CircularProgressIndicator()
            state.isEmpty -> Text(
                text = stringResource(R.string.no_saved_games),
                style = MaterialTheme.typography.bodyMedium,
            )

            else -> LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(state.games, key = { it.id }) { game ->
                    GameRow(
                        game = game,
                        bot = state.bots.firstOrNull { it.id == game.botId },
                        onOpen = { viewModel.open(game.id) },
                        onDelete = { viewModel.askDelete(game) },
                    )
                }
            }
        }
    }
}

private fun GamesError.messageRes(): Int = when (this) {
    GamesError.LIST -> R.string.error_games_read
    GamesError.OPEN -> R.string.error_game_read
    GamesError.DELETE -> R.string.error_game_delete
}

@Composable
private fun GameRow(game: SavedGame, bot: Bot?, onOpen: () -> Unit, onDelete: () -> Unit) {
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (bot != null) {
                        BotAvatar(bot.avatar, size = 24.dp)
                    }
                    Text(
                        text = if (bot != null) {
                            stringResource(
                                R.string.bot_game_detail,
                                bot.name,
                                botEloLabel(bot),
                                moveCount(game.moveCount),
                            )
                        } else {
                            stringResource(
                                R.string.level_game_detail,
                                game.level,
                                eloLabel(StrengthLabels.levelElo(game.level)),
                                moveCount(game.moveCount),
                            )
                        },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                Text(
                    text = game.resultText ?: stringResource(R.string.in_progress),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            TextButton(onClick = onDelete) {
                Text(stringResource(R.string.delete))
            }
        }
    }
}

/** "1 move" or "40 moves". */
@Composable
private fun moveCount(count: Int): String =
    if (count == 1) {
        stringResource(R.string.moves_one, count)
    } else {
        stringResource(R.string.moves_many, count)
    }

@Composable
private fun ReviewArea(
    review: GameReview,
    bot: Bot?,
    viewModel: GamesViewModel,
    onBack: () -> Unit,
    onOpenReview: (Long) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (bot != null) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    BotAvatar(bot.avatar, size = 32.dp)
                    Text(
                        text = stringResource(R.string.bot_name_elo, bot.name, botEloLabel(bot)),
                        style = MaterialTheme.typography.titleLarge,
                    )
                }
            } else {
                Text(
                    text = review.title ?: stringResource(R.string.game_default_title),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                )
            }
            TextButton(onClick = { onOpenReview(review.gameId) }) {
                Text(stringResource(R.string.review_game))
            }
            TextButton(onClick = onBack) {
                Text(stringResource(R.string.back_to_list))
            }
        }
        Text(
            text = if (bot != null) {
                stringResource(
                    R.string.bot_detail,
                    formatGameDate(review.startedAt),
                    moveCount(review.moveCount),
                )
            } else {
                stringResource(
                    R.string.level_game_detail,
                    review.level,
                    eloLabel(StrengthLabels.levelElo(review.level)),
                    formatGameDate(review.startedAt),
                )
            },
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            text = review.resultText ?: stringResource(R.string.in_progress),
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

        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedButton(
                onClick = viewModel::previousMove,
                enabled = review.canGoPrevious,
            ) {
                Text(stringResource(R.string.previous))
            }
            OutlinedButton(
                onClick = viewModel::nextMove,
                enabled = review.canGoNext,
            ) {
                Text(stringResource(R.string.next))
            }
            Text(
                text = if (review.index == 0) {
                    stringResource(R.string.review_position_start)
                } else {
                    stringResource(R.string.review_position, review.index, review.moveCount)
                },
                style = MaterialTheme.typography.bodyMedium,
            )
        }

        MoveStrip(
            moves = review.moves,
            currentIndex = review.index,
            review = true,
        )
    }
}

@Composable
private fun DeleteDialog(game: SavedGame, viewModel: GamesViewModel) {
    AlertDialog(
        onDismissRequest = viewModel::cancelDelete,
        properties = DialogProperties(dismissOnBackPress = false),
        title = { Text(stringResource(R.string.delete_title)) },
        text = {
            Text(
                stringResource(
                    R.string.delete_body,
                    formatGameDate(game.startedAt),
                    moveCount(game.moveCount),
                ),
            )
        },
        confirmButton = {
            Button(onClick = viewModel::confirmDelete) {
                Text(stringResource(R.string.delete))
            }
        },
        dismissButton = {
            TextButton(onClick = viewModel::cancelDelete) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}
