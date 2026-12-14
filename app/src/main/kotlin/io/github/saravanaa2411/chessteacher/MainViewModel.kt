package io.github.saravanaa2411.chessteacher

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import io.github.saravanaa2411.chessteacher.core.data.game.GameRepository
import io.github.saravanaa2411.chessteacher.core.data.settings.SettingsRepository
import io.github.saravanaa2411.chessteacher.core.engine.EngineManager
import io.github.saravanaa2411.chessteacher.core.engine.EngineOptions
import io.github.saravanaa2411.chessteacher.feature.play.GamesViewModel
import io.github.saravanaa2411.chessteacher.feature.play.Haptics
import io.github.saravanaa2411.chessteacher.feature.play.PlayViewModel
import io.github.saravanaa2411.chessteacher.feature.play.SoundPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** The screens the app shows during M1. */
enum class AppScreen { PLAY, GAMES, ENGINE_TEST }

/**
 * Holds the screen choice, the game and the saved games. All of it lives in the activity view
 * model store, so it survives a rotation and a screen switch.
 *
 * [createEngine] gives the play screen its Stockfish process. The app passes the real one; a
 * test passes a fake. Only one engine runs at a time: the Engine test screen stops the play
 * engine before it starts its own.
 */
class MainViewModel(
    private val createEngine: () -> EngineManager,
    repository: GameRepository,
    settings: SettingsRepository,
    engineOptions: EngineOptions = EngineOptions(),
    debugLog: ((String) -> Unit)? = null,
    private val soundPlayer: SoundPlayer = SoundPlayer.None,
    haptics: Haptics = Haptics.None,
) : ViewModel() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** The game against the engine. It is never recreated when the screen changes. */
    val play: PlayViewModel = PlayViewModel(
        createEngine = createEngine,
        repository = repository,
        settingsRepository = settings,
        engineOptions = engineOptions,
        debugLog = debugLog,
        soundPlayer = soundPlayer,
        haptics = haptics,
    )

    /** The list of saved games and the review of one game. */
    val games: GamesViewModel = GamesViewModel(repository = repository)

    /** The engine of the Engine test screen, or null while that screen is closed. */
    var engineTestManager: EngineManager? = null
        private set

    var screen by mutableStateOf(AppScreen.PLAY)
        private set

    /** Opens the Engine test screen. The play engine stops first, so two engines never run. */
    fun openEngineTest() {
        if (screen == AppScreen.ENGINE_TEST) return
        scope.launch {
            play.stopSessionAndWait()
            engineTestManager = runCatching { createEngine() }.getOrNull()
            screen = AppScreen.ENGINE_TEST
        }
    }

    fun openGames() {
        screen = AppScreen.GAMES
    }

    /** Returns to the play screen. The test engine stops first. */
    fun showPlay() {
        if (screen == AppScreen.PLAY) return
        val manager = engineTestManager
        engineTestManager = null
        scope.launch {
            if (manager != null) runCatching { manager.stop() }
            screen = AppScreen.PLAY
        }
    }

    /**
     * Handles the system back. Returns true when this screen used it.
     * On the play screen it returns false, so the system exits the app as usual.
     */
    fun onBack(): Boolean {
        if (screen == AppScreen.PLAY) return false
        showPlay()
        return true
    }

    /** Stops the engine and its search when the activity goes away for good. */
    override fun onCleared() {
        val testEngine = engineTestManager
        engineTestManager = null
        play.close()
        games.close()
        soundPlayer.release()
        scope.cancel()
        if (testEngine != null) {
            // A new scope: the one above is cancelled, but the process must still stop.
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                runCatching { testEngine.stop() }
            }
        }
    }
}
