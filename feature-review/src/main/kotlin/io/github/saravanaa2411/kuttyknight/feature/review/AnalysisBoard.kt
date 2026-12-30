package io.github.saravanaa2411.kuttyknight.feature.review

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.saravanaa2411.kuttyknight.core.chess.Color
import io.github.saravanaa2411.kuttyknight.core.chess.PieceType
import io.github.saravanaa2411.kuttyknight.core.chess.Square
import io.github.saravanaa2411.kuttyknight.core.data.game.GameOutcome
import io.github.saravanaa2411.kuttyknight.core.engine.AnalysisLine
import io.github.saravanaa2411.kuttyknight.core.engine.PositionFlag
import io.github.saravanaa2411.kuttyknight.ui.board.ChessBoard

/**
 * The analysis board: the eval bar, the board with arrows, the engine lines and, during a
 * what-if move, the Back to game button.
 *
 * The board is read-only once a what-if move is on it: a review keeps to one level of
 * variation. [state] is a snapshot; the caller gives the actions.
 */
@Composable
fun AnalysisBoard(
    state: ReviewUiState,
    onSquareTap: (Square) -> Unit,
    onDrop: (Square, Square) -> Unit,
    onPromotionChoice: (PieceType) -> Unit,
    onPromotionCancel: () -> Unit,
    onLineClick: (Int) -> Unit,
    onBackToGame: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val game = state.game ?: return
    val board = state.board ?: game.board
    val orientation = board.orientation
    // The board shows a what-if move or a pasted FEN position, not a game position.
    val showingOther = state.inVariation || state.pastedFen
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val whiteWord = stringResource(R.string.review_side_white)
        val blackWord = stringResource(R.string.review_side_black)
        state.eval?.let { display ->
            EvalBar(
                display = display,
                orientation = orientation,
                description = evalBarDescription(state.evalScore, whiteWord, blackWord) ?: display.text,
            )
        }
        ChessBoard(
            state = board,
            onSquareTap = onSquareTap,
            onDrop = onDrop,
            onPromotionChoice = onPromotionChoice,
            onPromotionCancel = onPromotionCancel,
            arrows = spokenArrows(state.arrows, stringResource(R.string.review_best_move)),
            // The board is always a square as wide as the screen, so it never changes
            // size when the content under it changes.
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f),
        )
        val opening = state.opening
        if (opening != null) {
            Text(
                text = stringResource(R.string.review_opening, opening.name),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = turnText(board.sideToMove),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            if (state.inVariation) {
                Text(
                    text = stringResource(R.string.review_what_if),
                    style = MaterialTheme.typography.bodyMedium,
                )
            } else if (state.pastedFen) {
                Text(
                    text = stringResource(R.string.review_pasted_position),
                    style = MaterialTheme.typography.bodyMedium,
                )
            } else {
                Text(
                    text = resultText(game.outcome),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        if (showingOther) {
            TextButton(onClick = onBackToGame) {
                Text(stringResource(R.string.review_back_to_game))
            }
        }
        when {
            state.lines.isNotEmpty() -> Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                state.lines.forEach { line ->
                    LineRow(
                        line = line,
                        orientation = orientation,
                        selected = line.rank == state.selectedRank,
                        onClick = { onLineClick(line.rank) },
                    )
                }
            }

            state.busy -> Text(
                text = stringResource(R.string.review_analysing),
                style = MaterialTheme.typography.bodyMedium,
            )

            state.analysisFailed -> Text(
                text = stringResource(R.string.review_analysis_failed),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )

            state.flag == PositionFlag.MATED -> Text(
                text = stringResource(R.string.review_mated),
                style = MaterialTheme.typography.bodyMedium,
            )

            state.flag == PositionFlag.STALEMATE -> Text(
                text = stringResource(R.string.review_stalemate),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

/** One engine line. A tap shows or hides its first move as an arrow on the board. */
@Composable
private fun LineRow(
    line: AnalysisLine,
    orientation: Color,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val score = scoreText(line.score, orientation)
    val text = buildString {
        append(line.rank)
        append(". ")
        if (score != null) {
            append(score)
            append("  ")
        }
        append(line.pv.joinToString(" "))
    }
    TextButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun turnText(turn: Color): String = stringResource(
    if (turn == Color.WHITE) R.string.review_turn_white else R.string.review_turn_black,
)

@Composable
private fun resultText(outcome: GameOutcome): String = stringResource(
    when (outcome) {
        GameOutcome.ONGOING -> R.string.review_result_ongoing
        GameOutcome.ABANDONED -> R.string.review_result_abandoned
        GameOutcome.WHITE_WINS -> R.string.review_result_white_wins
        GameOutcome.BLACK_WINS -> R.string.review_result_black_wins
        GameOutcome.DRAW -> R.string.review_result_draw
        GameOutcome.NO_RESULT -> R.string.review_result_no_result
    },
)
