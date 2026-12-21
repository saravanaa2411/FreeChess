package io.github.saravanaa2411.chessteacher.feature.review

import io.github.saravanaa2411.chessteacher.core.data.game.GameRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * The review screen: loads one saved game and shows it on the analysis board.
 *
 * It starts no engine yet, so the engine stays off while this screen is open.
 */
class ReviewViewModel(
    private val repository: GameRepository,
    dispatcher: CoroutineDispatcher = Dispatchers.IO,
) {

    private val scope = CoroutineScope(SupervisorJob() + dispatcher)

    private var gameId: Long? = null
    private var loading = false
    private var failed = false
    private var game: ReviewGame? = null

    private val _uiState = MutableStateFlow(ReviewUiState())
    val uiState: StateFlow<ReviewUiState> = _uiState.asStateFlow()

    /** Loads the game with [gameId]. A game that cannot be read becomes an error, not a crash. */
    fun open(gameId: Long) {
        this.gameId = gameId
        loading = true
        failed = false
        game = null
        refresh()
        scope.launch {
            val saved = runCatching { repository.game(gameId) }.getOrNull()
            if (this@ReviewViewModel.gameId != gameId) return@launch
            val loaded = saved?.let(::loadReviewGame)
            loading = false
            failed = loaded == null
            game = loaded
            refresh()
        }
    }

    /** Clears the screen before leaving it. */
    fun close() {
        gameId = null
        loading = false
        failed = false
        game = null
        refresh()
    }

    /** Frees the view model for good. */
    fun closeAll() {
        close()
        scope.cancel()
    }

    private fun refresh() {
        _uiState.value = ReviewUiState(loading = loading, failed = failed, game = game)
    }
}
