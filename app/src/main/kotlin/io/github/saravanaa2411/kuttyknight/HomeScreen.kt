package io.github.saravanaa2411.kuttyknight

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.saravanaa2411.kuttyknight.core.data.settings.AppMode

/**
 * The home screen: big buttons for Play, Puzzles, Openings, My games and Settings. The
 * Engine test button shows only in debug builds. The column scrolls, so large text and landscape still
 * show every button. Back on this screen leaves the app.
 */
@Composable
fun HomeScreen(
    modifier: Modifier = Modifier,
    mode: AppMode = AppMode.ADULT,
    showEngineTest: Boolean = false,
    onPlay: () -> Unit = {},
    onPuzzles: () -> Unit = {},
    onOpenings: () -> Unit = {},
    onMyGames: () -> Unit = {},
    onSettings: () -> Unit = {},
    onEngineTest: () -> Unit = {},
) {
    val kids = mode == AppMode.KIDS
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
    ) {
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Text(
            text = stringResource(R.string.home_tagline),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
        HomeButton(
            text = stringResource(R.string.home_play),
            onClick = onPlay,
            kids = kids,
        )
        HomeButton(
            text = stringResource(R.string.home_puzzles),
            onClick = onPuzzles,
            kids = kids,
        )
        HomeButton(
            text = stringResource(R.string.home_openings),
            onClick = onOpenings,
            kids = kids,
        )
        HomeButton(
            text = stringResource(R.string.home_my_games),
            onClick = onMyGames,
            kids = kids,
        )
        HomeButton(
            text = stringResource(R.string.home_settings),
            onClick = onSettings,
            kids = kids,
        )
        if (showEngineTest) {
            HomeButton(
                text = stringResource(R.string.home_engine_test),
                onClick = onEngineTest,
                kids = kids,
            )
        }
    }
}

@Composable
private fun HomeButton(text: String, onClick: () -> Unit, kids: Boolean) {
    Button(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = if (kids) 72.dp else 64.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
        )
    }
}
