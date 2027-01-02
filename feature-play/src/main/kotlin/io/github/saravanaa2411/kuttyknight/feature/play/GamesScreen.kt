package io.github.saravanaa2411.kuttyknight.feature.play

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import io.github.saravanaa2411.kuttyknight.core.chess.PgnGameSummary
import io.github.saravanaa2411.kuttyknight.core.chess.PgnImport
import io.github.saravanaa2411.kuttyknight.core.data.bot.Bot
import io.github.saravanaa2411.kuttyknight.core.data.game.GameOutcome
import io.github.saravanaa2411.kuttyknight.core.data.game.SavedGame
import io.github.saravanaa2411.kuttyknight.core.data.settings.AppMode
import io.github.saravanaa2411.kuttyknight.core.engine.StrengthLabels
import io.github.saravanaa2411.kuttyknight.ui.theme.EmptyState
import io.github.saravanaa2411.kuttyknight.ui.theme.KuttyIcon
import io.github.saravanaa2411.kuttyknight.ui.theme.LocalKuttyColors
import io.github.saravanaa2411.kuttyknight.ui.board.ChessBoard
import io.github.saravanaa2411.kuttyknight.ui.board.MoveStrip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The saved games: a list of dates, levels and results. A tap opens the game on a board that
 * cannot be changed, with Previous and Next move buttons. Imported games show their players
 * and are marked as imported.
 *
 * The screen also imports PGN files and pasted PGN text, and exports the open game as PGN or
 * the shown position as FEN. It uses only the system file picker, the share sheet and the
 * clipboard: no storage permission and no INTERNET permission.
 *
 * [onSettings] opens the Settings screen, which is also reachable from here.
 * [onOpenReview] opens the review screen of a game.
 */
@Composable
fun GamesScreen(
    viewModel: GamesViewModel,
    modifier: Modifier = Modifier,
    mode: AppMode = AppMode.ADULT,
    onBack: () -> Unit = {},
    onSettings: () -> Unit = {},
    onOpenReview: (Long) -> Unit = {},
) {
    val state by viewModel.uiState.collectAsState()
    val kids = mode == AppMode.KIDS
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showImportMenu by remember { mutableStateOf(false) }
    var showPaste by remember { mutableStateOf(false) }
    val fileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val bytes = readDocument(context, uri, PgnImport.MAX_BYTES)
                when {
                    bytes == null -> viewModel.reportImportError(GamesImportError.ReadFailed)
                    bytes.size > PgnImport.MAX_BYTES -> viewModel.reportImportError(GamesImportError.TooLarge)
                    else -> viewModel.importBytes(bytes)
                }
            }
        }
    }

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
            GamesList(state, kids, viewModel, onBack, onSettings, onImport = { showImportMenu = true })
        }
    }

    state.deleteTarget?.let { game ->
        DeleteDialog(game, viewModel)
    }

    if (showImportMenu) {
        ImportMenuDialog(
            onPickFile = {
                showImportMenu = false
                fileLauncher.launch(arrayOf("*/*"))
            },
            onPaste = {
                showImportMenu = false
                showPaste = true
            },
            onDismiss = { showImportMenu = false },
        )
    }

    if (showPaste) {
        PastePgnDialog(
            onDismiss = { showPaste = false },
            onImport = { text ->
                showPaste = false
                viewModel.importText(text)
            },
        )
    }

    if (state.importChoices.isNotEmpty()) {
        ImportChoiceDialog(
            choices = state.importChoices,
            onChoose = viewModel::chooseImport,
            onDismiss = viewModel::cancelImport,
        )
    }
}

@Composable
private fun GamesList(
    state: GamesUiState,
    kids: Boolean,
    viewModel: GamesViewModel,
    onBack: () -> Unit,
    onSettings: () -> Unit,
    onImport: () -> Unit,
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
            TextButton(onClick = onImport) {
                Text(stringResource(R.string.import_pgn))
            }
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

        state.importError?.let { error ->
            ImportErrorText(error, kids)
        }

        if (state.importBusy) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp))
                Text(
                    text = stringResource(R.string.import_busy),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }

        when {
            state.loading -> CircularProgressIndicator()
            state.isEmpty -> EmptyState(
                icon = KuttyIcon.GAMES,
                title = stringResource(R.string.no_saved_games),
                body = stringResource(R.string.no_saved_games_body),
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

@Composable
private fun ImportErrorText(error: GamesImportError, kids: Boolean) {
    val text = when (error) {
        GamesImportError.TooLarge -> stringResource(
            if (kids) R.string.import_error_too_large_kids else R.string.import_error_too_large,
        )

        GamesImportError.NotPgn -> stringResource(
            if (kids) R.string.import_error_not_pgn_kids else R.string.import_error_not_pgn,
        )

        GamesImportError.BadFen -> stringResource(
            if (kids) R.string.import_error_bad_fen_kids else R.string.import_error_bad_fen,
        )

        GamesImportError.ReadFailed -> stringResource(R.string.import_error_read_failed)
        GamesImportError.SaveFailed -> stringResource(R.string.import_error_save_failed)
        is GamesImportError.IllegalMove -> stringResource(
            if (kids) R.string.import_error_illegal_move_kids else R.string.import_error_illegal_move,
            error.move,
            error.moveNumber,
            if (error.black) "..." else ".",
        )
    }
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.error,
    )
}

private fun GamesError.messageRes(): Int = when (this) {
    GamesError.LIST -> R.string.error_games_read
    GamesError.OPEN -> R.string.error_game_read
    GamesError.DELETE -> R.string.error_game_delete
}

@Composable
private fun GameRow(game: SavedGame, bot: Bot?, onOpen: () -> Unit, onDelete: () -> Unit) {
    val palette = LocalKuttyColors.current
    Card(
        onClick = onOpen,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = palette.card,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
    ) {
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
                if (game.imported) {
                    Text(
                        text = playersText(game.whiteName, game.blackName),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        text = stringResource(
                            R.string.imported_row_detail,
                            stringResource(R.string.imported_mark),
                            moveCount(game.moveCount),
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (bot != null) {
                            BotAvatar(bot.avatar, size = 24.dp)
                        }
                        val level = game.level
                        Text(
                            text = if (bot != null) {
                                stringResource(
                                    R.string.bot_game_detail,
                                    bot.name,
                                    botEloLabel(bot),
                                    moveCount(game.moveCount),
                                )
                            } else if (level != null) {
                                stringResource(
                                    R.string.level_game_detail,
                                    level,
                                    eloLabel(StrengthLabels.levelElo(level)),
                                    moveCount(game.moveCount),
                                )
                            } else {
                                moveCount(game.moveCount)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
                Text(
                    text = outcomeText(game.outcome),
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
private fun playersText(white: String?, black: String?): String {
    val unknown = stringResource(R.string.unknown_player)
    return stringResource(R.string.players_pair, white ?: unknown, black ?: unknown)
}

@Composable
private fun importResultText(token: String): String = stringResource(
    when (token) {
        "1-0" -> R.string.result_white_wins
        "0-1" -> R.string.result_black_wins
        "1/2-1/2" -> R.string.result_draw
        else -> R.string.result_no_result
    },
)

@Composable
private fun outcomeText(outcome: GameOutcome): String = stringResource(
    when (outcome) {
        GameOutcome.ONGOING -> R.string.in_progress
        GameOutcome.ABANDONED -> R.string.result_abandoned
        GameOutcome.WHITE_WINS -> R.string.result_white_wins
        GameOutcome.BLACK_WINS -> R.string.result_black_wins
        GameOutcome.DRAW -> R.string.result_draw
        GameOutcome.NO_RESULT -> R.string.result_no_result
    },
)

@Composable
private fun ImportMenuDialog(onPickFile: () -> Unit, onPaste: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.import_pgn)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onPickFile, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.import_pick_file))
                }
                Button(onClick = onPaste, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.import_paste))
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}

@Composable
private fun PastePgnDialog(onDismiss: () -> Unit, onImport: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.import_paste_title)) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text(stringResource(R.string.import_paste_label)) },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 120.dp),
            )
        },
        confirmButton = {
            Button(onClick = { onImport(text) }, enabled = text.isNotBlank()) {
                Text(stringResource(R.string.import_paste_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}

@Composable
private fun ImportChoiceDialog(
    choices: List<PgnGameSummary>,
    onChoose: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.import_choose_title)) },
        text = {
            LazyColumn(
                modifier = Modifier.heightIn(max = 360.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                itemsIndexed(choices) { index, summary ->
                    val palette = LocalKuttyColors.current
                    Card(
                        onClick = { onChoose(index) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = palette.card,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        ),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = playersText(summary.white, summary.black),
                                style = MaterialTheme.typography.titleSmall,
                            )
                            val date = summary.date
                            Text(
                                text = if (date != null) {
                                    stringResource(R.string.import_choice_detail, date, importResultText(summary.result))
                                } else {
                                    importResultText(summary.result)
                                },
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}

@Composable
private fun ReviewArea(
    review: GameReview,
    bot: Bot?,
    viewModel: GamesViewModel,
    onBack: () -> Unit,
    onOpenReview: (Long) -> Unit,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var pendingSave by remember { mutableStateOf<String?>(null) }
    val saveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/x-chess-pgn"),
    ) { uri ->
        val text = pendingSave
        pendingSave = null
        if (uri != null && text != null) {
            scope.launch {
                val saved = writeDocument(context, uri, text)
                Toast.makeText(
                    context,
                    context.getString(if (saved) R.string.pgn_saved else R.string.pgn_save_failed),
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }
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
                val title = if (review.imported) {
                    if (review.whiteName != null || review.blackName != null) {
                        playersText(review.whiteName, review.blackName)
                    } else {
                        stringResource(R.string.imported_no_players)
                    }
                } else {
                    review.title ?: stringResource(R.string.game_default_title)
                }
                Text(
                    text = title,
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
            } else if (review.imported) {
                stringResource(
                    R.string.imported_game_detail,
                    stringResource(R.string.imported_mark),
                    formatGameDate(review.startedAt),
                    moveCount(review.moveCount),
                )
            } else {
                val level = review.level ?: 1
                stringResource(
                    R.string.level_game_detail,
                    level,
                    eloLabel(StrengthLabels.levelElo(level)),
                    formatGameDate(review.startedAt),
                )
            },
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            text = outcomeText(review.outcome),
            style = MaterialTheme.typography.bodyMedium,
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(
                onClick = {
                    val pgn = review.exportPgn ?: return@TextButton
                    sharePgn(context, pgn)
                },
                enabled = review.exportPgn != null,
            ) {
                Text(stringResource(R.string.share_pgn))
            }
            TextButton(
                onClick = {
                    val pgn = review.exportPgn ?: return@TextButton
                    pendingSave = pgn
                    saveLauncher.launch(context.getString(R.string.pgn_file_name))
                },
                enabled = review.exportPgn != null,
            ) {
                Text(stringResource(R.string.save_pgn))
            }
            TextButton(
                onClick = {
                    clipboard.setText(AnnotatedString(review.fen))
                    Toast.makeText(context, context.getString(R.string.fen_copied), Toast.LENGTH_SHORT).show()
                },
            ) {
                Text(stringResource(R.string.copy_fen))
            }
        }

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

private fun sharePgn(context: Context, pgn: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, pgn)
        putExtra(Intent.EXTRA_SUBJECT, context.getString(R.string.share_pgn))
    }
    val chooser = Intent.createChooser(send, context.getString(R.string.share_pgn))
    if (context !is Activity) chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(chooser)
}

/** Reads at most [maxBytes] plus a little; a bigger result tells the caller the file is too large. */
private suspend fun readDocument(context: Context, uri: Uri, maxBytes: Int): ByteArray? =
    withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val chunk = ByteArray(8 * 1024)
                while (true) {
                    val read = input.read(chunk)
                    if (read < 0) break
                    out.write(chunk, 0, read)
                    if (out.size() > maxBytes) return@use out.toByteArray()
                }
                out.toByteArray()
            }
        }.getOrNull()
    }

private suspend fun writeDocument(context: Context, uri: Uri, text: String): Boolean =
    withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(text.toByteArray(Charsets.UTF_8))
                true
            } ?: false
        }.getOrDefault(false)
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
