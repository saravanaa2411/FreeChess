package io.github.saravanaa2411.chessteacher.feature.review

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.saravanaa2411.chessteacher.core.chess.Color
import io.github.saravanaa2411.chessteacher.core.data.game.GameOutcome
import io.github.saravanaa2411.chessteacher.ui.board.ChessBoard

/**
 * The analysis board: the board of the game, who moves next and the result.
 *
 * The board is read-only for now. The eval bar and the engine lines come later.
 */
@Composable
fun AnalysisBoard(game: ReviewGame, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ChessBoard(
            state = game.board,
            onSquareTap = {},
            onDrop = { _, _ -> },
            onPromotionChoice = {},
            onPromotionCancel = {},
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = turnText(game.turn),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = resultText(game.outcome),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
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
    },
)
