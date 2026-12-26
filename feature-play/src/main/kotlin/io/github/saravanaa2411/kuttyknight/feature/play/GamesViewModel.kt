package io.github.saravanaa2411.kuttyknight.feature.play

import io.github.saravanaa2411.kuttyknight.core.chess.PgnGameEntry
import io.github.saravanaa2411.kuttyknight.core.chess.PgnGameSummary
import io.github.saravanaa2411.kuttyknight.core.chess.PgnImport
import io.github.saravanaa2411.kuttyknight.core.chess.PgnImportResult
import io.github.saravanaa2411.kuttyknight.core.chess.PgnReadError
import io.github.saravanaa2411.kuttyknight.core.data.bot.Bot
import io.github.saravanaa2411.kuttyknight.core.data.game.GameOutcome
import io.github.saravanaa2411.kuttyknight.core.data.game.GameRecord
import io.github.saravanaa2411.kuttyknight.core.data.game.GameRepository
import io.github.saravanaa2411.kuttyknight.core.data.game.SavedGame
import java.text.SimpleDateFormat
import java.util.Locale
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
 * The "My games" screen: the list, the review of one game, delete, and PGN import.
 *
 * A game that cannot be read is left out of the list or shown as an error, never as a crash.
 * Imported games are stored as normal games but marked as imported; they never become the
 * unfinished game.
 */
class GamesViewModel(
    private val repository: GameRepository,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    /** The bots, so the screens can show the name and avatar of a game's bot. */
    private val bots: List<Bot> = emptyList(),
    private val clock: () -> Long = System::currentTimeMillis,
) {

    private val scope = CoroutineScope(SupervisorJob() + dispatcher)

    private var games: List<SavedGame> = emptyList()
    private var loading = true
    private var error: GamesError? = null
    private var review: GameReview? = null
    private var reviewSource: GameReviewSource? = null
    private var deleteTarget: SavedGame? = null
    private var observeJob: Job? = null
    private var importChoices: List<PgnGameSummary> = emptyList()
    private var pendingEntries: List<PgnGameEntry> = emptyList()
    private var importError: GamesImportError? = null
    private var importBusy = false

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

    /** Opens one game for review. A game that cannot be replayed is reported, not shown. */
    fun open(id: Long) {
        scope.launch {
            val game = runCatching { repository.game(id) }.getOrNull()
            if (game == null) {
                error = GamesError.OPEN
                refresh()
                return@launch
            }
            val botName = game.botId?.let { botId -> bots.firstOrNull { it.id == botId }?.name }
            val source = GameReviewSource.of(game, botName)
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

    // PGN import. All parsing and saving runs on the view model's background dispatcher.

    /** Reads PGN text from a file or from the clipboard. */
    fun importBytes(bytes: ByteArray) {
        if (bytes.size > PgnImport.MAX_BYTES) {
            showImportError(GamesImportError.TooLarge)
            return
        }
        beginImport()
        scope.launch {
            handleParsed(runCatching { PgnImport.parseBytes(bytes) }.getOrNull())
        }
    }

    /** Reads pasted PGN text. */
    fun importText(text: String) {
        beginImport()
        scope.launch {
            if (text.toByteArray(Charsets.UTF_8).size > PgnImport.MAX_BYTES) {
                importBusy = false
                showImportError(GamesImportError.TooLarge)
                return@launch
            }
            handleParsed(runCatching { PgnImport.parse(text) }.getOrNull())
        }
    }

    /** Reports a file that could not be read from the picker. */
    fun reportImportError(problem: GamesImportError) {
        showImportError(problem)
    }

    /** Picks one game of a file with several games. */
    fun chooseImport(index: Int) {
        val entry = pendingEntries.getOrNull(index) ?: return
        importChoices = emptyList()
        importError = null
        refresh()
        saveEntry(entry)
    }

    /** Closes the list of games of a file. Nothing is saved. */
    fun cancelImport() {
        importChoices = emptyList()
        pendingEntries = emptyList()
        importBusy = false
        refresh()
    }

    /** Hides the import message. */
    fun clearImportError() {
        if (importError == null) return
        importError = null
        refresh()
    }

    private fun beginImport() {
        importError = null
        importChoices = emptyList()
        pendingEntries = emptyList()
        importBusy = true
        refresh()
    }

    private fun showImportError(problem: GamesImportError) {
        importBusy = false
        importChoices = emptyList()
        pendingEntries = emptyList()
        importError = problem
        refresh()
    }

    private fun handleParsed(result: PgnImportResult?) {
        importBusy = false
        when (result) {
            null -> showImportError(GamesImportError.NotPgn)
            is PgnImportResult.Unreadable -> showImportError(mapError(result.error))
            is PgnImportResult.Games -> {
                pendingEntries = result.games
                if (result.games.size == 1) {
                    saveEntry(result.games[0])
                } else {
                    importChoices = result.games.map { it.summary }
                    importError = null
                    refresh()
                }
            }
        }
    }

    private fun saveEntry(entry: PgnGameEntry) {
        when (entry) {
            is PgnGameEntry.Invalid -> showImportError(mapError(entry.error))
            is PgnGameEntry.Valid -> {
                importError = null
                importBusy = true
                refresh()
                val record = GameRecord(
                    startedAt = parseDate(entry.summary.date) ?: clock(),
                    pgn = entry.pgn,
                    fen = entry.finalFen,
                    humanColor = null,
                    level = null,
                    outcome = outcomeOf(entry.result),
                    title = null,
                    botId = null,
                    imported = true,
                )
                scope.launch {
                    val saved = runCatching { repository.importGame(record) }.isSuccess
                    importBusy = false
                    pendingEntries = emptyList()
                    if (!saved) importError = GamesImportError.SaveFailed
                    refresh()
                }
            }
        }
    }

    private fun mapError(error: PgnReadError): GamesImportError = when (error) {
        PgnReadError.NotPgn -> GamesImportError.NotPgn
        PgnReadError.BadFen -> GamesImportError.BadFen
        is PgnReadError.IllegalMove -> GamesImportError.IllegalMove(error.move, error.moveNumber, error.black)
    }

    private fun outcomeOf(result: String): GameOutcome = when (result) {
        "1-0" -> GameOutcome.WHITE_WINS
        "0-1" -> GameOutcome.BLACK_WINS
        "1/2-1/2" -> GameOutcome.DRAW
        else -> GameOutcome.NO_RESULT
    }

    /** The time of a PGN Date tag such as "2024.01.15", or null when it is not a date. */
    private fun parseDate(date: String?): Long? {
        if (date == null) return null
        val format = SimpleDateFormat("yyyy.MM.dd", Locale.US)
        format.isLenient = false
        return runCatching { format.parse(date)?.time }.getOrNull()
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
        importChoices = importChoices,
        importError = importError,
        importBusy = importBusy,
    )
}
