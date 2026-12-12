package io.github.saravanaa2411.chessteacher

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import io.github.saravanaa2411.chessteacher.core.engine.EngineManager
import io.github.saravanaa2411.chessteacher.feature.play.PlayViewModel

/** The screens the app shows during M1. */
enum class AppScreen { PLAY, ENGINE_TEST }

/**
 * Holds the screen choice and the game. Both live in the activity view model store, so they
 * survive a rotation and a switch to the engine test screen and back.
 *
 * [createEngine] gives the play screen its Stockfish process. The app passes the real one; a
 * test passes a factory that it never uses.
 */
class MainViewModel(createEngine: () -> EngineManager) : ViewModel() {

    /** The game against the engine. It is never recreated when the screen changes. */
    val play: PlayViewModel = PlayViewModel(createEngine = createEngine)

    var screen by mutableStateOf(AppScreen.PLAY)
        private set

    fun openEngineTest() {
        screen = AppScreen.ENGINE_TEST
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
    }
}
