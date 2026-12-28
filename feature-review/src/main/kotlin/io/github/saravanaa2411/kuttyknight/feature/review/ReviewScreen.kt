package io.github.saravanaa2411.kuttyknight.feature.review

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.saravanaa2411.kuttyknight.core.chess.Color
import io.github.saravanaa2411.kuttyknight.core.data.settings.AppMode
import io.github.saravanaa2411.kuttyknight.ui.board.MoveStrip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The review screen: the title, Flip, Back, the analysis board, PGN/FEN actions, the game
 * review controls and the moves of the game as the sideways move strip. A tap on a move jumps
 * to that position. [mode] picks the Kids or Adult words of the move labels.
 *
 * [viewModel] is owned by the caller, so the game survives rotation and screen switches.
 */
@Composable
fun ReviewScreen(
    viewModel: ReviewViewModel,
    modifier: Modifier = Modifier,
    mode: AppMode = AppMode.ADULT,
    onBack: () -> Unit = {},
) {
    val state by viewModel.uiState.collectAsState()
    KeepScreenOn(state.keepScreenOn)
    val kids = mode == AppMode.KIDS
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var showPaste by remember { mutableStateOf(false) }
    var pasteInitial by remember { mutableStateOf("") }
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
                    context.getString(if (saved) R.string.review_pgn_saved else R.string.review_pgn_save_failed),
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.review_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = viewModel::flip) {
                Text(stringResource(R.string.review_flip))
            }
            TextButton(onClick = onBack) {
                Text(stringResource(R.string.review_back))
            }
        }

        val game = state.game
        when {
            state.loading -> CircularProgressIndicator()
            state.failed || game == null -> Text(
                text = stringResource(R.string.review_error_read),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )

            else -> Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ReviewActions(
                    state = state,
                    onPasteFen = {
                        pasteInitial = clipboard.getText()?.text.orEmpty()
                        showPaste = true
                    },
                    onCopyFen = {
                        val fen = state.boardFen ?: return@ReviewActions
                        clipboard.setText(AnnotatedString(fen))
                        Toast.makeText(context, context.getString(R.string.review_fen_copied), Toast.LENGTH_SHORT).show()
                    },
                    onSharePgn = {
                        val pgn = state.exportPgn ?: return@ReviewActions
                        sharePgn(context, pgn)
                    },
                    onSavePgn = {
                        val pgn = state.exportPgn ?: return@ReviewActions
                        pendingSave = pgn
                        saveLauncher.launch(context.getString(R.string.review_pgn_file_name))
                    },
                )
                AnalysisBoard(
                    state = state,
                    onSquareTap = viewModel::onSquareTap,
                    onDrop = viewModel::onDrop,
                    onPromotionChoice = viewModel::onPromotionChoice,
                    onPromotionCancel = viewModel::onPromotionCancel,
                    onLineClick = viewModel::onLineClick,
                    onBackToGame = viewModel::backToGame,
                    modifier = Modifier.fillMaxWidth(),
                )
                StepRow(
                    currentIndex = state.currentIndex,
                    moveCount = game.moves.size,
                    onPrevious = { viewModel.jumpToMove(state.currentIndex - 1) },
                    onNext = { viewModel.jumpToMove(state.currentIndex + 1) },
                    modifier = Modifier.fillMaxWidth(),
                )
                val moveNotes = ArrayList<String?>(game.moves.size)
                game.moves.indices.forEach { index ->
                    moveNotes += state.moveVerdicts.getOrNull(index)?.let { verdict ->
                        moveNote(verdict.label, verdict.lossPercent, kids)
                    }
                }
                MoveStrip(
                    moves = game.moves,
                    currentIndex = state.currentIndex,
                    review = true,
                    onMoveClick = { index -> viewModel.jumpToMove(index + 1) },
                    notes = moveNotes,
                    modifier = Modifier.fillMaxWidth(),
                )
                VariationsPanel(
                    state = state,
                    onVariationClick = viewModel::onVariationClick,
                    onCloseVariation = viewModel::closeVariation,
                    modifier = Modifier.fillMaxWidth(),
                )
                CurrentMoveInfo(state = state, kids = kids)
                ReviewStatsPanel(
                    state = state,
                    kids = kids,
                    onKeyMomentClick = viewModel::jumpToMove,
                    modifier = Modifier.fillMaxWidth(),
                )
                ReviewPanel(
                    state = state,
                    onSelectSpeed = viewModel::selectSpeed,
                    onStart = viewModel::startReview,
                    onCancel = viewModel::cancelReview,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    if (showPaste) {
        PasteFenDialog(
            initial = pasteInitial,
            kids = kids,
            onDismiss = { showPaste = false },
            onOpen = { text ->
                val opened = viewModel.pasteFen(text)
                if (opened) showPaste = false
                opened
            },
        )
    }
}

/**
 * Previous and Next move the board one half move back or forward. A button is off at the
 * first or the last move.
 */
@Composable
private fun StepRow(
    currentIndex: Int,
    moveCount: Int,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(onClick = onPrevious, enabled = currentIndex > 0) {
            Text(stringResource(R.string.review_prev))
        }
        TextButton(onClick = onNext, enabled = currentIndex < moveCount) {
            Text(stringResource(R.string.review_next))
        }
    }
}

/** Paste FEN, Copy FEN, Share PGN and Save PGN. The row scrolls sideways on small screens. */
@Composable
private fun ReviewActions(
    state: ReviewUiState,
    onPasteFen: () -> Unit,
    onCopyFen: () -> Unit,
    onSharePgn: () -> Unit,
    onSavePgn: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(onClick = onPasteFen) {
            Text(stringResource(R.string.review_paste_fen))
        }
        TextButton(onClick = onCopyFen, enabled = state.boardFen != null) {
            Text(stringResource(R.string.review_copy_fen))
        }
        TextButton(onClick = onSharePgn, enabled = state.exportPgn != null) {
            Text(stringResource(R.string.review_share_pgn))
        }
        TextButton(onClick = onSavePgn, enabled = state.exportPgn != null) {
            Text(stringResource(R.string.review_save_pgn))
        }
    }
}

/** Asks for a FEN text and opens it on the analysis board. Nothing is saved. */
@Composable
private fun PasteFenDialog(
    initial: String,
    kids: Boolean,
    onDismiss: () -> Unit,
    onOpen: (String) -> Boolean,
) {
    var text by remember { mutableStateOf(initial) }
    var bad by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.review_paste_fen_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = {
                        text = it
                        bad = false
                    },
                    label = { Text(stringResource(R.string.review_paste_fen_label)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (bad) {
                    Text(
                        text = stringResource(
                            if (kids) R.string.review_paste_fen_bad_kids else R.string.review_paste_fen_bad,
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = { if (!onOpen(text.trim())) bad = true }) {
                Text(stringResource(R.string.review_paste_fen_open))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.review_cancel))
            }
        },
    )
}

private fun sharePgn(context: Context, pgn: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, pgn)
        putExtra(Intent.EXTRA_SUBJECT, context.getString(R.string.review_share_pgn))
    }
    val chooser = Intent.createChooser(send, context.getString(R.string.review_share_pgn))
    if (context !is Activity) chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(chooser)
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

/**
 * The game review controls: speed choice, Start/Resume, a progress bar and Cancel. A speed
 * with a saved review shows a tick; a tap on a speed with a saved review shows that review.
 */
@Composable
private fun ReviewPanel(
    state: ReviewUiState,
    onSelectSpeed: (ReviewSpeed) -> Unit,
    onStart: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (!state.reviewRunning) {
            SpeedRow(state = state, onSelectSpeed = onSelectSpeed)
        }
        when {
            state.reviewRunning -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val total = state.reviewTotal.coerceAtLeast(1)
                    LinearProgressIndicator(
                        progress = { (state.reviewDone.toFloat() / total).coerceIn(0f, 1f) },
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onCancel) {
                        Text(stringResource(R.string.review_cancel))
                    }
                }
                Text(
                    text = stringResource(R.string.review_progress, state.reviewDone, state.reviewTotal),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }

            state.reviewCompleted -> Text(
                text = stringResource(
                    if (state.reviewCompletedSpeeds.size == ReviewSpeed.entries.size) {
                        R.string.review_all_done
                    } else {
                        R.string.review_done
                    },
                ),
                style = MaterialTheme.typography.bodyMedium,
            )

            else -> {
                if (state.reviewDone > 0) {
                    Text(
                        text = stringResource(R.string.review_paused, state.reviewDone, state.reviewTotal),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    val total = state.reviewTotal.coerceAtLeast(1)
                    LinearProgressIndicator(
                        progress = { (state.reviewDone.toFloat() / total).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onStart) {
                        Text(
                            stringResource(
                                if (state.reviewDone > 0) R.string.review_resume else R.string.review_start,
                            ),
                        )
                    }
                }
                if (state.reviewFailed) {
                    Text(
                        text = stringResource(R.string.review_run_failed),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
        state.reviewReport?.let { report ->
            TimingReportCard(report, Modifier.fillMaxWidth())
        }
    }
}

/** Quick, Normal and Deep. A speed with a saved review gets a tick after its name. */
@Composable
private fun SpeedRow(state: ReviewUiState, onSelectSpeed: (ReviewSpeed) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        ReviewSpeed.entries.forEach { speed ->
            val selected = speed == state.reviewSpeed
            val done = speed in state.reviewCompletedSpeeds
            val name = stringResource(speedLabel(speed))
            TextButton(onClick = { onSelectSpeed(speed) }) {
                Text(
                    text = if (done) stringResource(R.string.review_speed_done, name) else name,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                    color = if (selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                )
            }
        }
    }
}

private fun speedLabel(speed: ReviewSpeed): Int = when (speed) {
    ReviewSpeed.QUICK -> R.string.review_quick
    ReviewSpeed.NORMAL -> R.string.review_normal
    ReviewSpeed.DEEP -> R.string.review_deep
}

/** The label and eval of the shown move, each only when it exists. */
@Composable
private fun CurrentMoveInfo(state: ReviewUiState, kids: Boolean) {
    val orientation = state.board?.orientation ?: Color.WHITE
    val evalText = scoreText(state.moveEval, orientation)
    val label = state.moveLabel
    if (label == null && evalText == null) return
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (label != null) {
            Text(
                text = moveNote(label, state.moveLoss, kids),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        evalText?.let { eval ->
            val whiteWord = stringResource(R.string.review_side_white)
            val blackWord = stringResource(R.string.review_side_black)
            val description = evalBarDescription(state.moveEval, whiteWord, blackWord) ?: eval
            Text(
                text = eval,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.clearAndSetSemantics { contentDescription = description },
            )
        }
    }
}

/** "Mistake · loss 24%" in Adult words, or the Kids words; the loss only when it is not zero. */
@Composable
internal fun moveNote(label: MoveLabel, lossPercent: Int?, kids: Boolean): String {
    val name = stringResource(moveLabelText(label, kids))
    return if (lossPercent != null && lossPercent > 0) {
        stringResource(R.string.review_move_note, name, stringResource(R.string.review_loss, lossPercent))
    } else {
        name
    }
}
