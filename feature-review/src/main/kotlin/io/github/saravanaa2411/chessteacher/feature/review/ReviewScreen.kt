package io.github.saravanaa2411.chessteacher.feature.review

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

/**
 * The review screen: the title, Flip, Back and the analysis board of the opened game.
 *
 * [viewModel] is owned by the caller, so the game survives rotation and screen switches.
 */
@Composable
fun ReviewScreen(
    viewModel: ReviewViewModel,
    modifier: Modifier = Modifier,
    onBack: () -> Unit = {},
) {
    val state by viewModel.uiState.collectAsState()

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

            else -> AnalysisBoard(
                state = state,
                onSquareTap = viewModel::onSquareTap,
                onDrop = viewModel::onDrop,
                onPromotionChoice = viewModel::onPromotionChoice,
                onPromotionCancel = viewModel::onPromotionCancel,
                onLineClick = viewModel::onLineClick,
                onBackToGame = viewModel::backToGame,
                modifier = Modifier
                    .fillMaxSize()
                    .weight(1f),
            )
        }
    }
}
