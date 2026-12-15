package io.github.saravanaa2411.chessteacher.feature.play

import io.github.saravanaa2411.chessteacher.core.data.bot.Bot
import io.github.saravanaa2411.chessteacher.core.data.game.GameRepository
import io.github.saravanaa2411.chessteacher.core.data.game.SavedGame
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch

/**
 * The "My games" screen: the list, the review of one game, and delete.
 *
 * A game that cannot be read is left out of the list or shown as an error, never as a crash.
 */
class GamesViewModel(
    private val repository: GameRepository,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    /** The bots, so the screens can show the name and avatar of a game's bot. */
    private val bots: List<Bot> = emptyList(),
) {

    private val scope = CoroutineScope(SupervisorJob() + dispatcher)

    private var games: List<SavedGame> = emptyList()
    private var loading = true
    private var error: GamesError? = null
    private var review: GameReview? = null
    private var reviewSource: GameReviewSource? = null
    private var deleteTarget: SavedGame? = null
    private var observeJob: Job? = null

    private val _uiState = MutableStateFlow(snapshot())
    val uiState: StateFlow<GamesUiState> = _uiState.asStateFlow()

    /** Follows the saved games. Safe to call more than once. */
    fun start() {
        if (observeJob?.isActive == true) return
        observeJob = scope.launch {
            // The flow is built inside flow {}, so a failure while reading is caught below.
            flow { emitAll(repository.observeGames()) }
                .catch {
                    loading = false
                    error = GamesError.LIST
                    refresh()
                }
                .collect { list ->
                    games = list
                    loading = false
                    error = null
                    refresh()
                }
        }
    }

    /** Stops following the list. The screen can start again later. */
    fun stop() {
        observeJob?.cancel()
        observeJob = null
    }

    /** Frees everything. Call this when the view model is cleared. */
    fun close() {
        stop()
        scope.cancel()
    }

    /** Opens one game for review. A game that cannot be replay is reported, not shown. */
    fun open(id: Long) {
        scope.launch {
            val game = runCatching { repository.game(id) }.getOrNull()
            if (game == null) {
                error = GamesError.OPEN
                refresh()
                return@launch
            }
            val source = GameReviewSource.of(game)
            val last = source?.at(source.lastIndex())
            if (source == null || last == null) {
                error = GamesError.OPEN
                refresh()
                return@launch
            }
            reviewSource = source
            review = last
            refresh()
        }
    }

    fun closeReview() {
        review = null
        reviewSource = null
        refresh()
    }

    fun previousMove() {
        val source = reviewSource ?: return
        val index = (review?.index ?: return) - 1
        review = source.at(index) ?: return
        refresh()
    }

    fun nextMove() {
        val source = reviewSource ?: return
        val index = (review?.index ?: return) + 1
        review = source.at(index) ?: return
        refresh()
    }

    fun askDelete(game: SavedGame) {
        deleteTarget = game
        refresh()
    }

    fun cancelDelete() {
        deleteTarget = null
        refresh()
    }

    /** Deletes the game of the open confirmation. Its review closes when it was open. */
    fun confirmDelete() {
        val target = deleteTarget ?: return
        deleteTarget = null
        if (review?.gameId == target.id) {
            review = null
            reviewSource = null
        }
        refresh()
        scope.launch {
            if (runCatching { repository.delete(target.id) }.isFailure) {
                error = GamesError.DELETE
                refresh()
            }
        }
    }

    private fun refresh() {
        _uiState.value = snapshot()
    }

    private fun snapshot(): GamesUiState = GamesUiState(
        games = games,
        loading = loading,
        error = error,
        review = review,
        deleteTarget = deleteTarget,
        bots = bots,
    )
}
