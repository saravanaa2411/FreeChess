package io.github.saravanaa2411.chessteacher

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import io.github.saravanaa2411.chessteacher.core.data.ChessDatabase
import io.github.saravanaa2411.chessteacher.core.data.game.RoomGameRepository
import io.github.saravanaa2411.chessteacher.core.engine.EngineManager
import io.github.saravanaa2411.chessteacher.feature.play.EngineTestScreen
import io.github.saravanaa2411.chessteacher.feature.play.GamesScreen
import io.github.saravanaa2411.chessteacher.feature.play.PlayScreen
import io.github.saravanaa2411.chessteacher.ui.theme.ChessTeacherTheme

class MainActivity : ComponentActivity() {

    private lateinit var viewModel: MainViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The engine binary is packaged as libstockfish.so and run from nativeLibraryDir.
        val enginePath = applicationInfo.nativeLibraryDir + "/libstockfish.so"
        val database = ChessDatabase.create(applicationContext)
        val repository = RoomGameRepository(database.savedGameDao())
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                MainViewModel(
                    createEngine = { EngineManager(enginePath) },
                    repository = repository,
                ) as T
        }
        viewModel = ViewModelProvider(this, factory)[MainViewModel::class.java]

        setContent {
            ChessTeacherTheme {
                when (viewModel.screen) {
                    AppScreen.ENGINE_TEST -> {
                        // Back on the engine test screen returns to the game. The engine test
                        // screen stops its engine when it leaves the screen.
                        BackHandler { viewModel.onBack() }
                        Column(Modifier.fillMaxSize()) {
                            TextButton(onClick = viewModel::showPlay) {
                                Text("Back to play")
                            }
                            EngineTestScreen(Modifier.weight(1f))
                        }
                    }

                    AppScreen.GAMES -> {
                        BackHandler { viewModel.onBack() }
                        GamesScreen(
                            viewModel = viewModel.games,
                            onBack = viewModel::showPlay,
                        )
                    }

                    AppScreen.PLAY -> PlayScreen(
                        viewModel = viewModel.play,
                        onOpenEngineTest = viewModel::openEngineTest,
                        onOpenGames = viewModel::openGames,
                    )
                }
            }
        }
    }
}
