package io.github.saravanaa2411.chessteacher.feature.play

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.saravanaa2411.chessteacher.core.chess.Color
import io.github.saravanaa2411.chessteacher.core.chess.DrawReason
import io.github.saravanaa2411.chessteacher.core.chess.GameResult
import io.github.saravanaa2411.chessteacher.core.data.bot.Bot
import io.github.saravanaa2411.chessteacher.core.data.bot.BotStyle
import io.github.saravanaa2411.chessteacher.core.data.settings.AppMode
import io.github.saravanaa2411.chessteacher.core.engine.LevelMapping
import io.github.saravanaa2411.chessteacher.core.engine.StrengthLabels
import io.github.saravanaa2411.chessteacher.ui.board.ChessBoard
import io.github.saravanaa2411.chessteacher.ui.board.PieceMode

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
 * [onOpenGames] shows the saved games and [onOpenSettings] the settings.
 */
@Composable
fun PlayScreen(
    viewModel: PlayViewModel,
    modifier: Modifier = Modifier,
    onOpenEngineTest: () -> Unit = {},
    onOpenGames: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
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
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                ) {
                    BotChatArea(state, viewModel, Modifier.fillMaxWidth())
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        BoardArea(state, viewModel, Modifier.fillMaxSize())
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PlayHeader(state, viewModel, onOpenEngineTest, onOpenGames, onOpenSettings)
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
                PlayHeader(state, viewModel, onOpenEngineTest, onOpenGames, onOpenSettings)
                BotChatArea(state, viewModel, Modifier.fillMaxWidth())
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

/**
 * The bot avatar and name above the board, with its speech bubble next to them.
 *
 * The whole row keeps its height even when the bubble is empty, so the board never moves
 * or resizes when a message appears. A game without a bot shows nothing.
 */
@Composable
private fun BotChatArea(state: PlayUiState, viewModel: PlayViewModel, modifier: Modifier = Modifier) {
    val bot = state.setup.bot
    if (!state.gameStarted || bot == null) return
    Row(
        modifier = modifier.height(ReactionConstants.BOT_BAND_HEIGHT_DP.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        BotAvatar(bot.avatar, size = 40.dp)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = bot.name,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            BotBubble(state, viewModel, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun BotBubble(state: PlayUiState, viewModel: PlayViewModel, modifier: Modifier = Modifier) {
    val message = state.botMessage
    var displayed by remember { mutableStateOf(message) }
    LaunchedEffect(message) {
        if (message != null) displayed = message
    }
    LaunchedEffect(message?.id) {
        val current = message ?: return@LaunchedEffect
        delay(ReactionConstants.BUBBLE_DURATION_MS)
        viewModel.dismissBotMessage(current.id)
    }
    Box(
        modifier = modifier.heightIn(min = 40.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        AnimatedVisibility(
            visible = message != null,
            enter = fadeIn(tween(BUBBLE_FADE_MS)),
            exit = fadeOut(tween(BUBBLE_FADE_MS)),
        ) {
            displayed?.let { shown ->
                val kids = state.mode == AppMode.KIDS
                val says = stringResource(R.string.bot_says, shown.botName, shown.text)
                Surface(
                    onClick = { viewModel.dismissBotMessage(shown.id) },
                    shape = RoundedCornerShape(12.dp),
                    color = if (kids) {
                        MaterialTheme.colorScheme.tertiaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                    contentColor = if (kids) {
                        MaterialTheme.colorScheme.onTertiaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.clearAndSetSemantics {
                        contentDescription = says
                        liveRegion = LiveRegionMode.Polite
                    },
                ) {
                    Text(
                        text = shown.text,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
}

private const val BUBBLE_FADE_MS = 180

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
        mode = pieceModeOf(state.mode),
        showCoordinates = state.showCoordinates,
    )
}

/** Bigger pieces in Kids mode. The full look of each mode comes in M6. */
internal fun pieceModeOf(mode: AppMode): PieceMode =
    if (mode == AppMode.KIDS) PieceMode.KIDS else PieceMode.ADULT

@Composable
private fun PlayHeader(
    state: PlayUiState,
    viewModel: PlayViewModel,
    onOpenEngineTest: () -> Unit,
    onOpenGames: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.play),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = viewModel::onSoundToggle) {
            Text(
                stringResource(if (state.soundEnabled) R.string.sound_on else R.string.sound_off),
            )
        }
        TextButton(onClick = onOpenSettings) {
            Text(stringResource(R.string.settings))
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val bot = state.setup.bot
        val strength = if (bot != null) {
            stringResource(R.string.bot_name_elo, bot.name, botEloLabel(bot))
        } else {
            levelLabel(state.level)
        }
        Text(
            text = "${colorLabel(state.humanColor)} · $strength",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onOpenGames) {
            Text(stringResource(R.string.my_games))
        }
        TextButton(onClick = onOpenEngineTest) {
            Text(stringResource(R.string.engine_test))
        }
    }
}

@Composable
private fun colorLabel(color: Color): String =
    stringResource(if (color == Color.WHITE) R.string.you_play_white else R.string.you_play_black)

/** "Level 5 (about 1100)", or the full-strength text for level 20. */
@Composable
private fun levelLabel(level: Int): String {
    val settings = LevelMapping.settingsFor(level)
    return if (settings.fullStrength) {
        stringResource(R.string.level_full_strength, settings.level)
    } else {
        stringResource(R.string.level_about_elo, settings.level, settings.approxElo)
    }
}

/** The one approximate words for a strength label from the single table. */
@Composable
internal fun eloLabel(elo: Int): String = stringResource(R.string.elo_about, elo)

/** The approximate Elo of [bot] from the single table. */
@Composable
internal fun botEloLabel(bot: Bot): String {
    val elo = StrengthLabels.botElo(bot.id)
    return if (elo != null) eloLabel(elo) else stringResource(R.string.elo_unknown)
}

@Composable
private fun StatusAndControls(state: PlayUiState, viewModel: PlayViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = statusText(state),
            style = MaterialTheme.typography.titleMedium,
        )

        state.botDebug?.let { debug ->
            val bot = state.setup.bot
            Text(
                text = stringResource(
                    R.string.bot_debug_line,
                    bot?.name.orEmpty(),
                    bot?.let { botEloLabel(it) }.orEmpty(),
                    debug.sourceText,
                    botDebugLossText(debug),
                    debug.mistakes,
                    debug.botMoves,
                ),
                style = MaterialTheme.typography.bodySmall,
            )
        }

        if (state.thinking) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                Text(statusThinking(state.mode), style = MaterialTheme.typography.bodyMedium)
            }
        }

        if (state.hintBusy) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                Text(stringResource(R.string.looking_for_hint), style = MaterialTheme.typography.bodyMedium)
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
                Text(stringResource(R.string.retry))
            }
        }

        state.saveError?.let { message ->
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = viewModel::newGame) {
                Text(stringResource(R.string.new_game))
            }
            OutlinedButton(
                onClick = viewModel::undo,
                enabled = state.canUndo,
            ) {
                Text(stringResource(R.string.undo))
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HintButton(state, viewModel)
            OutlinedButton(onClick = viewModel::flip) {
                Text(stringResource(R.string.flip))
            }
            OutlinedButton(
                onClick = viewModel::resign,
                enabled = state.canResign,
            ) {
                Text(stringResource(R.string.resign))
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(stringResource(R.string.hints_label), style = MaterialTheme.typography.bodyMedium)
            if (state.hintsUsed > 0) {
                Text(
                    text = stringResource(R.string.hints_used, state.hintsUsed),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

/** A filled button in Kids mode, a plain one for adults. Both open the same hint. */
@Composable
private fun HintButton(state: PlayUiState, viewModel: PlayViewModel) {
    val text = if (state.showArrowNext) {
        stringResource(R.string.show_arrow)
    } else {
        modeString(state.mode, R.string.hint_kids, R.string.hint_adult)
    }
    if (state.mode == AppMode.KIDS) {
        Button(onClick = viewModel::onHint, enabled = state.canHint) { Text(text) }
    } else {
        OutlinedButton(onClick = viewModel::onHint, enabled = state.canHint) { Text(text) }
    }
}

@Composable
private fun statusText(state: PlayUiState): String = when (state.status) {
    PlayStatus.WhiteToMove -> stringResource(R.string.status_white_to_move)
    PlayStatus.BlackToMove -> stringResource(R.string.status_black_to_move)
    is PlayStatus.Check -> modeString(state.mode, R.string.status_check_kids, R.string.status_check_adult)
    PlayStatus.Thinking -> statusThinking(state.mode)
    PlayStatus.EngineProblem -> stringResource(R.string.status_engine_problem)
    is PlayStatus.Finished -> resultText(state)
}

@Composable
private fun statusThinking(mode: AppMode): String =
    modeString(mode, R.string.status_thinking_kids, R.string.status_thinking_adult)

/** "You win.", or the friendly words of Kids mode. */
@Composable
private fun resultText(state: PlayUiState): String {
    val result = state.result
    val kids = state.mode == AppMode.KIDS
    if (state.resigned) {
        return modeString(state.mode, R.string.result_you_resigned_kids, R.string.result_you_resigned_adult)
    }
    if (result is GameResult.Draw) {
        val reason = result.reason
        val draw = when (reason) {
            DrawReason.Stalemate -> R.string.result_draw_stalemate
            DrawReason.FiftyMove -> R.string.result_draw_fifty_move
            DrawReason.ThreefoldRepetition -> R.string.result_draw_threefold
            DrawReason.InsufficientMaterial -> R.string.result_draw_insufficient_material
        }
        return if (kids) {
            "${stringResource(draw)} ${stringResource(R.string.result_draw_kids)}"
        } else {
            stringResource(draw)
        }
    }
    val botName = state.setup.bot?.name
    val humanWon = state.winner == state.humanColor
    if (botName != null) {
        return if (humanWon) {
            modeString(
                state.mode,
                R.string.result_you_win_bot_kids,
                R.string.result_you_win_bot_adult,
                botName,
            )
        } else {
            modeString(
                state.mode,
                R.string.result_you_lose_bot_kids,
                R.string.result_you_lose_bot_adult,
                botName,
            )
        }
    }
    return if (humanWon) {
        modeString(state.mode, R.string.result_you_win_kids, R.string.result_you_win_adult)
    } else {
        modeString(state.mode, R.string.result_you_lose_kids, R.string.result_you_lose_adult)
    }
}

/** The string of Kids mode or the string of Adult mode, with optional format arguments. */
@Composable
internal fun modeString(mode: AppMode, kids: Int, adult: Int, vararg args: Any): String =
    stringResource(if (mode == AppMode.KIDS) kids else adult, *args)

@Composable
private fun MoveList(moveHistory: List<String>) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = stringResource(R.string.moves),
            style = MaterialTheme.typography.titleMedium,
        )
        if (moveHistory.isEmpty()) {
            Text(
                text = stringResource(R.string.no_moves_yet),
                style = MaterialTheme.typography.bodyMedium,
            )
        } else {
            val lines = moveHistory.chunked(2).mapIndexed { index, pair ->
                val black = pair.getOrNull(1)?.let { " $it" } ?: ""
                stringResource(R.string.move_number, index + 1, "${pair[0]}$black")
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                for (line in lines) {
                    Text(
                        text = line,
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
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
        title = { Text(stringResource(R.string.resume_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val saved = state.resumeGame
                state.resumeBot?.let { bot ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        BotAvatar(bot.avatar, size = 32.dp)
                        Text(
                            text = stringResource(R.string.bot_name_elo, bot.name, botEloLabel(bot)),
                            style = MaterialTheme.typography.titleSmall,
                        )
                    }
                }
                Text(
                    text = when {
                        saved == null -> stringResource(R.string.resume_unfinished)
                        saved.moveCount == 1 ->
                            stringResource(R.string.resume_unfinished_one, saved.level)

                        else -> stringResource(R.string.resume_unfinished_many, saved.moveCount, saved.level)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (!state.engineReady && state.engineError == null) {
                    Text(
                        text = stringResource(R.string.engine_starting),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = viewModel::resumeSavedGame) {
                Text(stringResource(R.string.resume_game))
            }
        },
        dismissButton = {
            OutlinedButton(onClick = viewModel::discardSavedGame) {
                Text(stringResource(R.string.new_game))
            }
        },
    )
}

/**
 * The start dialog: pick a color and a bot.
 *
 * It stays open until the human presses Start, because there is no game to go back to yet.
 */
@Composable
private fun StartGameDialog(state: PlayUiState, viewModel: PlayViewModel) {
    Dialog(
        onDismissRequest = {},
        // Back on the play screen leaves the app, as it does on the board.
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
        ),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            val maxDialogHeight = maxHeight
            Surface(
                shape = RoundedCornerShape(24.dp),
                tonalElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = maxDialogHeight),
            ) {
                LazyColumn(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item(key = "title") {
                        Text(
                            text = stringResource(R.string.new_game),
                            style = MaterialTheme.typography.headlineSmall,
                        )
                    }
                    item(key = "color-title") {
                        Text(stringResource(R.string.your_color), style = MaterialTheme.typography.titleSmall)
                    }
                    item(key = "colors") {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            for (choice in ColorChoice.entries) {
                                val label = stringResource(
                                    when (choice) {
                                        ColorChoice.WHITE -> R.string.color_white
                                        ColorChoice.BLACK -> R.string.color_black
                                        ColorChoice.RANDOM -> R.string.color_random
                                    },
                                )
                                if (choice == state.setup.colorChoice) {
                                    Button(onClick = { viewModel.onColorChoice(choice) }) {
                                        Text(label)
                                    }
                                } else {
                                    OutlinedButton(onClick = { viewModel.onColorChoice(choice) }) {
                                        Text(label)
                                    }
                                }
                            }
                        }
                    }
                    item(key = "bot-title") {
                        Text(stringResource(R.string.choose_bot), style = MaterialTheme.typography.titleSmall)
                    }
                    if (state.setup.bot == null) {
                        item(key = "level") { LevelRow(state, viewModel) }
                    }
                    item(key = "random") {
                        OutlinedButton(
                            onClick = viewModel::onRandomBotChoice,
                            enabled = state.bots.isNotEmpty(),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(R.string.random_bot))
                        }
                    }
                    item(key = "no-bot") {
                        if (state.setup.bot == null) {
                            Button(
                                onClick = viewModel::onNoBotChoice,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(stringResource(R.string.choose_level_without_bot))
                            }
                        } else {
                            OutlinedButton(
                                onClick = viewModel::onNoBotChoice,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(stringResource(R.string.choose_level_without_bot))
                            }
                        }
                    }
                    items(state.bots, key = { it.id }) { bot ->
                        if (bot == state.setup.bot) {
                            Button(
                                onClick = { viewModel.onBotChoice(bot) },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                BotInfo(bot, state.mode)
                            }
                        } else {
                            OutlinedButton(
                                onClick = { viewModel.onBotChoice(bot) },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                BotInfo(bot, state.mode)
                            }
                        }
                    }
                    if (!state.engineReady && state.engineError == null) {
                        item(key = "engine") {
                            Text(
                                text = stringResource(R.string.engine_starting),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                    item(key = "start") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            Button(onClick = viewModel::startGame) {
                                Text(stringResource(R.string.start))
                            }
                        }
                    }
                }
            }
        }
    }
}

/** The plain Level row for a game without a bot. */
@Composable
private fun LevelRow(state: PlayUiState, viewModel: PlayViewModel) {
    val level = state.setup.level
    val decrease = stringResource(R.string.decrease_level)
    val increase = stringResource(R.string.increase_level)
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedButton(
            onClick = { viewModel.onLevelChange(level - 1) },
            enabled = level > LevelMapping.MIN_LEVEL,
            modifier = Modifier.semantics { contentDescription = decrease },
        ) {
            Text("−")
        }
        Text(
            text = levelLabel(level),
            style = MaterialTheme.typography.bodyMedium,
        )
        OutlinedButton(
            onClick = { viewModel.onLevelChange(level + 1) },
            enabled = level < LevelMapping.MAX_LEVEL,
            modifier = Modifier.semantics { contentDescription = increase },
        ) {
            Text("+")
        }
    }
}

/** The avatar, name, style, approximate Elo and bio of one bot in the picker. */
@Composable
private fun BotInfo(bot: Bot, mode: AppMode) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BotAvatar(bot.avatar, size = 32.dp)
            Text(text = bot.name, style = MaterialTheme.typography.titleSmall)
        }
        Text(
            text = "${botStyleLabel(bot.style, mode)} · ${botEloLabel(bot)}",
            style = MaterialTheme.typography.bodySmall,
        )
        Text(
            text = bot.bio,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun botStyleLabel(style: BotStyle, mode: AppMode): String = modeString(
    mode,
    kids = when (style) {
        BotStyle.AGGRESSIVE -> R.string.style_aggressive_kids
        BotStyle.DEFENSIVE -> R.string.style_defensive_kids
        BotStyle.BALANCED -> R.string.style_balanced_kids
        BotStyle.TACTICAL -> R.string.style_tactical_kids
        BotStyle.POSITIONAL -> R.string.style_positional_kids
    },
    adult = when (style) {
        BotStyle.AGGRESSIVE -> R.string.style_aggressive_adult
        BotStyle.DEFENSIVE -> R.string.style_defensive_adult
        BotStyle.BALANCED -> R.string.style_balanced_adult
        BotStyle.TACTICAL -> R.string.style_tactical_adult
        BotStyle.POSITIONAL -> R.string.style_positional_adult
    },
)
