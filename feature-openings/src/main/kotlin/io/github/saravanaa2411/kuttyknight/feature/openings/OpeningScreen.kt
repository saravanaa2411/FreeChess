package io.github.saravanaa2411.kuttyknight.feature.openings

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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.saravanaa2411.kuttyknight.core.chess.Color
import io.github.saravanaa2411.kuttyknight.core.data.opening.OpeningLine
import io.github.saravanaa2411.kuttyknight.core.data.settings.AppMode
import io.github.saravanaa2411.kuttyknight.ui.board.ChessBoard
import io.github.saravanaa2411.kuttyknight.ui.board.PieceMode

/**
 * The opening trainer: a list of short lines, Learn mode and Practice mode.
 *
 * Learn shows each move with an arrow. Practice asks for the learner's moves from memory,
 * plays the other side, and turns the board to face the learner. Portrait puts the board
 * above the controls; landscape puts the board on the left and scrolling controls on the
 * right. Big text wraps and scrolls. [mode] picks the Kids or Adult words and piece size.
 * There is no engine here.
 *
 * [viewModel] is owned by the caller, so the open line and progress survive rotation.
 */
@Composable
fun OpeningScreen(
    viewModel: OpeningsViewModel,
    modifier: Modifier = Modifier,
    mode: AppMode = AppMode.ADULT,
    onBack: () -> Unit = {},
    onExplore: () -> Unit = {},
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
                text = stringResource(R.string.openings_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = { if (state.inLine) viewModel.onBackToLines() else onBack() },
            ) {
                Text(
                    stringResource(
                        if (state.inLine) R.string.openings_back_to_lines else R.string.openings_back,
                    ),
                )
            }
        }
        ModeTabs(state = state, viewModel = viewModel, kids = kids)
        if (state.active == null) {
            LineList(state = state, viewModel = viewModel, kids = kids, onExplore = onExplore)
        } else {
            LineArea(state = state, viewModel = viewModel, kids = kids)
        }
    }
}

@Composable
private fun ModeTabs(state: OpeningUiState, viewModel: OpeningsViewModel, kids: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TabButton(
            text = stringResource(
                if (kids) R.string.openings_tab_learn_kids else R.string.openings_tab_learn_adult,
            ),
            selected = state.tab == OpeningTab.LEARN,
            onClick = { viewModel.onSelectTab(OpeningTab.LEARN) },
        )
        TabButton(
            text = stringResource(
                if (kids) R.string.openings_tab_practice_kids else R.string.openings_tab_practice_adult,
            ),
            selected = state.tab == OpeningTab.PRACTICE,
            onClick = { viewModel.onSelectTab(OpeningTab.PRACTICE) },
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
private fun ColumnScope.LineList(
    state: OpeningUiState,
    viewModel: OpeningsViewModel,
    kids: Boolean,
    onExplore: () -> Unit,
) {
    val dueText = stringResource(
        if (kids) R.string.openings_due_today_kids else R.string.openings_due_today_adult,
        state.dueToday,
    )
    val dueDescription = stringResource(R.string.openings_due_today_description, state.dueToday)
    Text(
        text = dueText,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier
            .fillMaxWidth()
            .clearAndSetSemantics { contentDescription = dueDescription },
    )
    if (state.loading) {
        val loadingDescription = stringResource(R.string.openings_loading)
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
    OutlinedButton(
        onClick = onExplore,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            stringResource(
                if (kids) R.string.openings_explorer_open_kids else R.string.openings_explorer_open_adult,
            ),
        )
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for (item in state.items) {
            LineRow(
                item = item,
                tab = state.tab,
                today = state.today,
                kids = kids,
                onClick = { viewModel.onLineClick(item.line.id) },
            )
        }
    }
}

@Composable
private fun LineRow(
    item: OpeningLineItem,
    tab: OpeningTab,
    today: Long,
    kids: Boolean,
    onClick: () -> Unit,
) {
    val line = item.line
    val side = stringResource(sideText(line.learnerColor, kids))
    val status = statusText(item, today, kids)
    val action = when (tab) {
        OpeningTab.LEARN -> stringResource(
            if (kids) R.string.openings_action_learn_kids else R.string.openings_action_learn_adult,
        )
        OpeningTab.PRACTICE -> stringResource(
            if (kids) R.string.openings_action_practice_kids else R.string.openings_action_practice_adult,
        )
    }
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
                text = line.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = line.sentence,
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                text = side,
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                text = status,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = action,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun sideText(color: Color, kids: Boolean): Int = when (color) {
    Color.WHITE -> if (kids) R.string.openings_side_white_kids else R.string.openings_side_white_adult
    Color.BLACK -> if (kids) R.string.openings_side_black_kids else R.string.openings_side_black_adult
}

@Composable
private fun statusText(item: OpeningLineItem, today: Long, kids: Boolean): String {
    val progress = item.progress
    return when {
        progress == null -> stringResource(
            if (kids) R.string.openings_status_new_kids else R.string.openings_status_new_adult,
        )
        item.dueToday -> stringResource(
            if (kids) R.string.openings_status_due_kids else R.string.openings_status_due_adult,
        )
        else -> {
            val days = (progress.dueDay - today).coerceAtLeast(1L).toInt()
            if (progress.learned) {
                pluralStringResource(
                    if (kids) {
                        R.plurals.openings_status_learned_kids
                    } else {
                        R.plurals.openings_status_learned_adult
                    },
                    days,
                    days,
                )
            } else {
                pluralStringResource(
                    if (kids) R.plurals.openings_status_next_kids else R.plurals.openings_status_next_adult,
                    days,
                    days,
                )
            }
        }
    }
}

@Composable
private fun ColumnScope.LineArea(state: OpeningUiState, viewModel: OpeningsViewModel, kids: Boolean) {
    val line = state.active ?: return
    Text(
        text = line.name,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
    )
    Text(
        text = line.sentence,
        style = MaterialTheme.typography.bodyMedium,
    )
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
                    BoardArea(state = state, viewModel = viewModel, kids = kids, modifier = Modifier.fillMaxSize())
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    LineControls(state = state, viewModel = viewModel, kids = kids)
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
                    val loadingDescription = stringResource(R.string.openings_loading)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 240.dp)
                            .clearAndSetSemantics { contentDescription = loadingDescription },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (state.loading) CircularProgressIndicator()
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
                LineControls(state = state, viewModel = viewModel, kids = kids)
            }
        }
    }
}

@Composable
private fun BoardArea(
    state: OpeningUiState,
    viewModel: OpeningsViewModel,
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
private fun LineControls(state: OpeningUiState, viewModel: OpeningsViewModel, kids: Boolean) {
    Text(
        text = messageText(state, kids),
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier
            .fillMaxWidth()
            .semantics { liveRegion = LiveRegionMode.Polite },
    )
    when (state.activeMode) {
        OpeningTab.LEARN -> LearnControls(state, viewModel, kids)
        OpeningTab.PRACTICE -> PracticeControls(state, viewModel, kids)
        null -> Unit
    }
}

@Composable
private fun LearnControls(state: OpeningUiState, viewModel: OpeningsViewModel, kids: Boolean) {
    if (!state.completed) {
        Text(
            text = stringResource(R.string.openings_learn_step, state.learnStep + 1, state.learnTotal),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
    val previousDescription = stringResource(R.string.openings_previous_description)
    OutlinedButton(
        onClick = viewModel::onLearnPrevious,
        enabled = state.canLearnPrevious,
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentDescription = previousDescription },
    ) {
        Text(
            stringResource(
                if (kids) R.string.openings_previous_kids else R.string.openings_previous_adult,
            ),
        )
    }
    val nextDescription = stringResource(R.string.openings_next_description)
    Button(
        onClick = viewModel::onLearnNext,
        enabled = state.canLearnNext,
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentDescription = nextDescription },
    ) {
        Text(
            stringResource(
                if (kids) R.string.openings_next_kids else R.string.openings_next_adult,
            ),
        )
    }
    val practiceDescription = stringResource(R.string.openings_practice_this_line_description)
    OutlinedButton(
        onClick = { viewModel.onSelectTab(OpeningTab.PRACTICE) },
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentDescription = practiceDescription },
    ) {
        Text(
            stringResource(
                if (kids) {
                    R.string.openings_practice_this_line_kids
                } else {
                    R.string.openings_practice_this_line_adult
                },
            ),
        )
    }
}

@Composable
private fun PracticeControls(state: OpeningUiState, viewModel: OpeningsViewModel, kids: Boolean) {
    if (!state.completed) {
        val hintDescription = stringResource(R.string.openings_hint_description)
        OutlinedButton(
            onClick = viewModel::onHint,
            enabled = state.canHint,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { contentDescription = hintDescription },
        ) {
            Text(
                stringResource(if (kids) R.string.openings_hint_kids else R.string.openings_hint_adult),
            )
        }
    }
    if (state.canPracticeAgain) {
        val againDescription = stringResource(R.string.openings_practice_again_description)
        Button(
            onClick = viewModel::onPracticeAgain,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { contentDescription = againDescription },
        ) {
            Text(
                stringResource(
                    if (kids) {
                        R.string.openings_practice_again_kids
                    } else {
                        R.string.openings_practice_again_adult
                    },
                ),
            )
        }
    }
}

@Composable
private fun messageText(state: OpeningUiState, kids: Boolean): String = when (state.message) {
    OpeningMessage.NONE -> if (state.activeMode == OpeningTab.LEARN) {
        stringResource(if (kids) R.string.openings_learn_hint_kids else R.string.openings_learn_hint_adult)
    } else {
        ""
    }
    OpeningMessage.YOUR_MOVE -> stringResource(
        if (kids) R.string.openings_message_your_move_kids else R.string.openings_message_your_move_adult,
    )
    OpeningMessage.WRONG -> stringResource(
        if (kids) R.string.openings_message_wrong_kids else R.string.openings_message_wrong_adult,
    )
    OpeningMessage.BOOK_OUTSIDE -> stringResource(
        if (kids) {
            R.string.openings_message_book_outside_kids
        } else {
            R.string.openings_message_book_outside_adult
        },
    )
    OpeningMessage.HINT -> stringResource(
        if (kids) R.string.openings_message_hint_kids else R.string.openings_message_hint_adult,
    )
    OpeningMessage.LEARN_DONE -> stringResource(
        if (kids) R.string.openings_message_learn_done_kids else R.string.openings_message_learn_done_adult,
    )
    OpeningMessage.REMEMBERED -> stringResource(
        if (kids) R.string.openings_message_remembered_kids else R.string.openings_message_remembered_adult,
    )
    OpeningMessage.NOT_REMEMBERED -> stringResource(
        if (kids) {
            R.string.openings_message_not_remembered_kids
        } else {
            R.string.openings_message_not_remembered_adult
        },
    )
}
