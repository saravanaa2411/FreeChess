package io.github.saravanaa2411.chessteacher

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import io.github.saravanaa2411.chessteacher.core.data.game.GameRepository
import io.github.saravanaa2411.chessteacher.core.engine.EngineManager
import io.github.saravanaa2411.chessteacher.feature.play.GamesViewModel
import io.github.saravanaa2411.chessteacher.feature.play.PlayViewModel

/** The screens the app shows during M1. */
enum class AppScreen { PLAY, GAMES, ENGINE_TEST }

/**
 * Holds the screen choice, the game and the saved games. All of it lives in the activity view
 * model store, so it survives a rotation and a screen switch.
 *
 * [createEngine] gives the play screen its Stockfish process. The app passes the real one; a
 * test passes a factory that it never uses.
 */
class MainViewModel(
    createEngine: () -> EngineManager,
    repository: GameRepository,
) : ViewModel() {

    /** The game against the engine. It is never recreated when the screen changes. */
    val play: PlayViewModel = PlayViewModel(createEngine = createEngine, repository = repository)

    /** The list of saved games and the review of one game. */
    val games: GamesViewModel = GamesViewModel(repository = repository)

    var screen by mutableStateOf(AppScreen.PLAY)
        private set

    fun openEngineTest() {
        screen = AppScreen.ENGINE_TEST
    }

    fun openGames() {
        screen = AppScreen.GAMES
    }

    fun showPlay() {
        screen = AppScreen.PLAY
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
        play.close()
        games.close()
    }
}
