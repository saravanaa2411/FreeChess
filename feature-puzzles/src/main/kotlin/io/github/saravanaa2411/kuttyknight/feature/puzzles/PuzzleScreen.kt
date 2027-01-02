package io.github.saravanaa2411.kuttyknight.feature.puzzles

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.saravanaa2411.kuttyknight.core.data.puzzle.PuzzleMode
import io.github.saravanaa2411.kuttyknight.core.data.puzzle.PuzzleTheme
import io.github.saravanaa2411.kuttyknight.core.data.puzzle.PuzzleThemeSummary
import io.github.saravanaa2411.kuttyknight.core.data.settings.AppMode
import io.github.saravanaa2411.kuttyknight.ui.board.ChessBoard
import io.github.saravanaa2411.kuttyknight.ui.board.PieceMode
import io.github.saravanaa2411.kuttyknight.ui.theme.EmptyState
import io.github.saravanaa2411.kuttyknight.ui.theme.KuttyIcon

/**
 * The puzzle screen: normal trainer, theme list with solved counts, theme practice and the
 * daily puzzle.
 *
 * The board faces the solver, the opponent's setup move is shown as the last move when the
 * data has it, and the opponent replies by itself after a right move. Buttons: Hint (piece,
 * then arrow), Show solution and Next. Theme practice uses the same rating rules as normal.
 * The daily puzzle shows a daily streak and never changes the rating.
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
    onOpenReview: (gameId: Long, ply: Int) -> Unit = { _, _ -> },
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
        ModeTabs(state = state, viewModel = viewModel)
        when (state.section) {
            PuzzleSection.THEME_LIST -> ThemeList(state = state, viewModel = viewModel, kids = kids)
            PuzzleSection.MISTAKES -> MistakeArea(
                state = state,
                viewModel = viewModel,
                kids = kids,
                onOpenReview = onOpenReview,
            )
            PuzzleSection.TRAINER -> TrainerArea(state = state, viewModel = viewModel, kids = kids)
        }
    }
}

@Composable
private fun ModeTabs(state: PuzzleUiState, viewModel: PuzzleViewModel) {
    val activeTab = when {
        state.section == PuzzleSection.THEME_LIST -> PuzzleTab.THEMES
        state.section == PuzzleSection.MISTAKES -> PuzzleTab.MISTAKES
        state.mode == PuzzleMode.DAILY -> PuzzleTab.DAILY
        state.mode == PuzzleMode.THEME -> PuzzleTab.THEMES
        else -> PuzzleTab.NORMAL
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TabButton(
            text = stringResource(R.string.puzzles_tab_normal),
            selected = activeTab == PuzzleTab.NORMAL,
            onClick = { viewModel.onSelectTab(PuzzleTab.NORMAL) },
        )
        TabButton(
            text = stringResource(R.string.puzzles_tab_themes),
            selected = activeTab == PuzzleTab.THEMES,
            onClick = { viewModel.onSelectTab(PuzzleTab.THEMES) },
        )
        TabButton(
            text = stringResource(R.string.puzzles_tab_daily),
            selected = activeTab == PuzzleTab.DAILY,
            onClick = { viewModel.onSelectTab(PuzzleTab.DAILY) },
        )
        TabButton(
            text = stringResource(R.string.puzzles_tab_mistakes, state.mistakesCount),
            selected = activeTab == PuzzleTab.MISTAKES,
            onClick = { viewModel.onSelectTab(PuzzleTab.MISTAKES) },
        )
    }
}

@Composable
private fun TabButton(text: String, selected: Boolean, onClick: () -> Unit) {
    if (selected) {
        Button(
            onClick = onClick,
            modifier = Modifier.semantics { this.selected = true },
        ) {
            Text(text)
        }
    } else {
        OutlinedButton(
            onClick = onClick,
            modifier = Modifier.semantics { this.selected = false },
        ) {
            Text(text)
        }
    }
}

@Composable
private fun ColumnScope.ThemeList(state: PuzzleUiState, viewModel: PuzzleViewModel, kids: Boolean) {
    if (state.loading) {
        val loadingDescription = stringResource(R.string.puzzles_loading)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 240.dp)
                .clearAndSetSemantics { contentDescription = loadingDescription },
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator()
        }
        return
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for (summary in state.themes) {
            ThemeRow(
                summary = summary,
                kids = kids,
                onClick = { viewModel.onSelectTheme(summary.theme.key) },
            )
        }
    }
}

@Composable
private fun ThemeRow(summary: PuzzleThemeSummary, kids: Boolean, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {},
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = themeName(summary.theme),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = themeExplanation(summary.theme, kids),
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                text = stringResource(
                    if (kids) R.string.themes_solved_kids else R.string.themes_solved_adult,
                    summary.solved,
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun ColumnScope.MistakeArea(
    state: PuzzleUiState,
    viewModel: PuzzleViewModel,
    kids: Boolean,
    onOpenReview: (gameId: Long, ply: Int) -> Unit,
) {
    if (state.mistakeChecking) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            CircularProgressIndicator()
            Text(
                text = stringResource(
                    if (kids) R.string.puzzles_mistake_checking_kids else R.string.puzzles_mistake_checking_adult,
                    state.mistakeDone,
                    state.mistakeTotal,
                ),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier
                    .padding(top = 12.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
            val cancelDescription = stringResource(R.string.puzzles_mistake_cancel_description)
            OutlinedButton(
                onClick = viewModel::onCancelMistakeCheck,
                modifier = Modifier
                    .padding(top = 8.dp)
                    .semantics { contentDescription = cancelDescription },
            ) {
                Text(stringResource(R.string.puzzles_mistake_cancel))
            }
        }
        return
    }
    if (state.loading) {
        val loadingDescription = stringResource(R.string.puzzles_loading)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 240.dp)
                .clearAndSetSemantics { contentDescription = loadingDescription },
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator()
        }
        return
    }
    val mistake = state.mistakePuzzle
    if (mistake == null) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            EmptyState(
                icon = KuttyIcon.PUZZLES,
                title = stringResource(
                    if (kids) R.string.puzzles_mistake_empty_kids else R.string.puzzles_mistake_empty_adult,
                ),
                body = stringResource(R.string.puzzles_mistake_empty_body),
            )
            if (state.mistakeCheckFailed) {
                Text(
                    text = stringResource(
                        if (kids) {
                            R.string.puzzles_mistake_check_failed_kids
                        } else {
                            R.string.puzzles_mistake_check_failed_adult
                        },
                    ),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
            if (state.mistakeHasPending) {
                val checkAgainDescription = stringResource(R.string.puzzles_mistake_check_again_description)
                Button(
                    onClick = viewModel::onCheckMistakesAgain,
                    modifier = Modifier.semantics { contentDescription = checkAgainDescription },
                ) {
                    Text(stringResource(R.string.puzzles_mistake_check_again))
                }
            }
        }
        return
    }
    Text(
        text = stringResource(
            if (kids) {
                R.string.puzzles_mistake_you_played_kids
            } else {
                R.string.puzzles_mistake_you_played_adult
            },
            mistake.playedSan,
        ),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
    )
    if (state.mistakeCheckFailed) {
        Text(
            text = stringResource(
                if (kids) {
                    R.string.puzzles_mistake_check_failed_kids
                } else {
                    R.string.puzzles_mistake_check_failed_adult
                },
            ),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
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
                    MessageAndControls(
                        state = state,
                        viewModel = viewModel,
                        kids = kids,
                        onOpenReview = { onOpenReview(mistake.gameId, mistake.ply) },
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (state.board == null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 240.dp),
                        contentAlignment = Alignment.Center,
                    ) { CircularProgressIndicator() }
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
                MessageAndControls(
                    state = state,
                    viewModel = viewModel,
                    kids = kids,
                    onOpenReview = { onOpenReview(mistake.gameId, mistake.ply) },
                )
            }
        }
    }
}

@Composable
private fun ColumnScope.TrainerArea(state: PuzzleUiState, viewModel: PuzzleViewModel, kids: Boolean) {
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
private fun ThemeTitle(key: String?) {
    val theme = key?.let { PuzzleTheme.fromKey(it) } ?: return
    Text(
        text = themeName(theme),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
    )
}

@Composable
private fun StatsRow(state: PuzzleUiState, kids: Boolean) {
    if (state.mode == PuzzleMode.DAILY) {
        DailyStatsRow(state = state, kids = kids)
        return
    }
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
        if (state.mode == PuzzleMode.THEME) {
            ThemeTitle(state.selectedTheme)
        }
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
private fun DailyStatsRow(state: PuzzleUiState, kids: Boolean) {
    val streakText = stringResource(
        if (kids) R.string.puzzles_daily_streak_kids else R.string.puzzles_daily_streak_adult,
        state.dailyStreak,
    )
    val bestText = stringResource(
        if (kids) R.string.puzzles_daily_best_streak_kids else R.string.puzzles_daily_best_streak_adult,
        state.dailyBestStreak,
    )
    val description = stringResource(
        R.string.puzzles_daily_stats_description,
        state.dailyStreak,
        state.dailyBestStreak,
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clearAndSetSemantics { contentDescription = description },
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = stringResource(if (kids) R.string.puzzles_daily_title_kids else R.string.puzzles_daily_title_adult),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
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
    onOpenReview: (() -> Unit)? = null,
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
        if (state.section == PuzzleSection.MISTAKES && state.mistakeHasPending) {
            val checkAgainDescription = stringResource(R.string.puzzles_mistake_check_again_description)
            OutlinedButton(
                onClick = viewModel::onCheckMistakesAgain,
                modifier = Modifier.semantics { contentDescription = checkAgainDescription },
            ) {
                Text(stringResource(R.string.puzzles_mistake_check_again))
            }
        }
        if (onOpenReview != null) {
            val reviewDescription = stringResource(R.string.puzzles_mistake_open_review_description)
            OutlinedButton(
                onClick = onOpenReview,
                modifier = Modifier.semantics { contentDescription = reviewDescription },
            ) {
                Text(stringResource(R.string.puzzles_mistake_open_review))
            }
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

@Composable
private fun themeName(theme: PuzzleTheme): String = stringResource(
    when (theme) {
        PuzzleTheme.FORK -> R.string.themes_name_fork
        PuzzleTheme.PIN -> R.string.themes_name_pin
        PuzzleTheme.SKEWER -> R.string.themes_name_skewer
        PuzzleTheme.MATE_IN_1 -> R.string.themes_name_mate_in_1
        PuzzleTheme.MATE_IN_2 -> R.string.themes_name_mate_in_2
        PuzzleTheme.BACK_RANK -> R.string.themes_name_back_rank
        PuzzleTheme.ENDGAME -> R.string.themes_name_endgame
    },
)

@Composable
private fun themeExplanation(theme: PuzzleTheme, kids: Boolean): String = stringResource(
    if (kids) {
        when (theme) {
            PuzzleTheme.FORK -> R.string.themes_explain_fork_kids
            PuzzleTheme.PIN -> R.string.themes_explain_pin_kids
            PuzzleTheme.SKEWER -> R.string.themes_explain_skewer_kids
            PuzzleTheme.MATE_IN_1 -> R.string.themes_explain_mate_in_1_kids
            PuzzleTheme.MATE_IN_2 -> R.string.themes_explain_mate_in_2_kids
            PuzzleTheme.BACK_RANK -> R.string.themes_explain_back_rank_kids
            PuzzleTheme.ENDGAME -> R.string.themes_explain_endgame_kids
        }
    } else {
        when (theme) {
            PuzzleTheme.FORK -> R.string.themes_explain_fork_adult
            PuzzleTheme.PIN -> R.string.themes_explain_pin_adult
            PuzzleTheme.SKEWER -> R.string.themes_explain_skewer_adult
            PuzzleTheme.MATE_IN_1 -> R.string.themes_explain_mate_in_1_adult
            PuzzleTheme.MATE_IN_2 -> R.string.themes_explain_mate_in_2_adult
            PuzzleTheme.BACK_RANK -> R.string.themes_explain_back_rank_adult
            PuzzleTheme.ENDGAME -> R.string.themes_explain_endgame_adult
        }
    },
)
