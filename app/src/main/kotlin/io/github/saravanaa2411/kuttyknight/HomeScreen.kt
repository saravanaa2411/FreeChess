package io.github.saravanaa2411.kuttyknight

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import io.github.saravanaa2411.kuttyknight.ui.theme.HomeCard
import io.github.saravanaa2411.kuttyknight.ui.theme.KuttyIcon

/** One card of the Home screen. */
private data class HomeCardItem(
    val icon: KuttyIcon,
    val title: String,
    val body: String,
    val onClick: () -> Unit,
)

/** The width from which the Home cards sit in two columns. */
private val TWO_COLUMNS_FROM = 640.dp

/**
 * The home screen: large cards with icons for Play, Puzzles, Openings, My games and Settings.
 * The Engine test card shows only in debug builds. One column in portrait, two columns when
 * there is room (landscape or a wide screen). The column scrolls, so large text and landscape
 * still show every card. Back on this screen leaves the app.
 *
 * [mode] is kept for the caller: Kids and Adult use the same cards and differ in theme.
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
    BoxWithConstraints(modifier.fillMaxSize()) {
        val columns = if (maxWidth >= TWO_COLUMNS_FROM) 2 else 1
        val cards = buildList {
            add(
                HomeCardItem(
                    icon = KuttyIcon.PLAY,
                    title = stringResource(R.string.home_play),
                    body = stringResource(R.string.home_play_body),
                    onClick = onPlay,
                ),
            )
            add(
                HomeCardItem(
                    icon = KuttyIcon.PUZZLES,
                    title = stringResource(R.string.home_puzzles),
                    body = stringResource(R.string.home_puzzles_body),
                    onClick = onPuzzles,
                ),
            )
            add(
                HomeCardItem(
                    icon = KuttyIcon.OPENINGS,
                    title = stringResource(R.string.home_openings),
                    body = stringResource(R.string.home_openings_body),
                    onClick = onOpenings,
                ),
            )
            add(
                HomeCardItem(
                    icon = KuttyIcon.GAMES,
                    title = stringResource(R.string.home_my_games),
                    body = stringResource(R.string.home_my_games_body),
                    onClick = onMyGames,
                ),
            )
            add(
                HomeCardItem(
                    icon = KuttyIcon.SETTINGS,
                    title = stringResource(R.string.home_settings),
                    body = stringResource(R.string.home_settings_body),
                    onClick = onSettings,
                ),
            )
            if (showEngineTest) {
                add(
                    HomeCardItem(
                        icon = KuttyIcon.ENGINE,
                        title = stringResource(R.string.home_engine_test),
                        body = stringResource(R.string.home_engine_test_body),
                        onClick = onEngineTest,
                    ),
                )
            }
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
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
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                for (row in cards.chunked(columns)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        for (card in row) {
                            HomeCard(
                                icon = card.icon,
                                title = card.title,
                                body = card.body,
                                onClick = card.onClick,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        // Keep the last card in line with the columns above.
                        repeat(columns - row.size) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}
