package io.github.saravanaa2411.kuttyknight.feature.openings

import androidx.lifecycle.ViewModel
import io.github.saravanaa2411.kuttyknight.core.chess.Color
import io.github.saravanaa2411.kuttyknight.core.chess.GameState
import io.github.saravanaa2411.kuttyknight.core.chess.Move
import io.github.saravanaa2411.kuttyknight.core.chess.MoveResult
import io.github.saravanaa2411.kuttyknight.core.data.opening.Opening
import io.github.saravanaa2411.kuttyknight.core.data.opening.OpeningBook
import io.github.saravanaa2411.kuttyknight.ui.board.BoardUiState
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The offline opening explorer: a board and the known opening moves from the shown position.
 *
 * It uses only the bundled [OpeningBook]. From the shown position it tries every legal move and
 * keeps the moves whose new position is in the book, so transpositions work and no extra data is
 * needed. Tapping a move plays it and shows its opening name. Back one move and Start again
 * replay the stored move list. The book is read on a background thread. There is no engine here.
 */
class OpeningExplorerViewModel(
    private val book: OpeningBook,
    dispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {

    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private val mutex = Mutex()

    private val _uiState = MutableStateFlow(OpeningExplorerUiState())
    val uiState: StateFlow<OpeningExplorerUiState> = _uiState.asStateFlow()

    private var started = false
    private var loading = true
    private var game = GameState.startPosition()
    private var lastMove: Move? = null
    private val pathUci = mutableListOf<String>()
    private val pathSan = mutableListOf<String>()

    /** Loads the start position and its known opening moves once. */
    fun start() {
        scope.launch {
            mutex.withLock {
                if (started) return@withLock
                started = true
                refresh()
            }
        }
    }

    /** Frees the coroutines when the app goes away for good. */
    fun closeAll() {
        scope.cancel()
    }

    /** Plays a known opening move from the shown position. Unknown moves do nothing. */
    fun onMoveClick(uci: String) {
        scope.launch {
            mutex.withLock {
                val target = uci.trim().lowercase()
                val result = game.makeMoveUci(target)
                if (result !is MoveResult.Played) return@withLock
                if (safeLookup(game.positionKey()) == null) {
                    game.undo()
                    return@withLock
                }
                pathUci += target
                pathSan += result.san
                lastMove = result.move
                refresh()
            }
        }
    }

    /** Goes back one move. Does nothing at the start position. */
    fun onBackMove() {
        scope.launch {
            mutex.withLock {
                if (pathUci.isEmpty()) return@withLock
                rebuild(pathUci.dropLast(1))
                refresh()
            }
        }
    }

    /** Goes back to the start position. */
    fun onStartAgain() {
        scope.launch {
            mutex.withLock {
                if (pathUci.isEmpty()) return@withLock
                rebuild(emptyList())
                refresh()
            }
        }
    }

    /** Replays [ucis] from the start position and sets the board to the last legal position. */
    private fun rebuild(ucis: List<String>) {
        val rebuilt = GameState.startPosition()
        var last: Move? = null
        val sans = mutableListOf<String>()
        for (uci in ucis) {
            val result = rebuilt.makeMoveUci(uci)
            if (result !is MoveResult.Played) break
            last = result.move
            sans += result.san
        }
        game = rebuilt
        lastMove = last
        pathUci.clear()
        pathUci += ucis.take(sans.size)
        pathSan.clear()
        pathSan += sans
    }

    private suspend fun refresh() {
        val opening = safeLookup(game.positionKey())
        val moves = mutableListOf<ExplorerMove>()
        for (move in game.legalMoves()) {
            val probe = GameState.fromFen(game.toFen()) ?: continue
            val result = probe.makeMove(move)
            if (result !is MoveResult.Played) continue
            val reached = safeLookup(probe.positionKey()) ?: continue
            moves += ExplorerMove(uci = move.toUci(), san = result.san, opening = reached)
        }
        moves.sortWith(compareBy<ExplorerMove>({ it.san.lowercase() }, { it.uci }))
        loading = false
        _uiState.value = OpeningExplorerUiState(
            loading = loading,
            opening = opening,
            moves = moves,
            path = pathSan.toList(),
            board = BoardUiState.fromGame(game, orientation = Color.WHITE, lastMove = lastMove),
            canGoBack = pathUci.isNotEmpty(),
        )
    }

    private suspend fun safeLookup(positionKey: String): Opening? =
        runCatching { book.lookup(positionKey) }.getOrNull()
}
