package io.github.saravanaa2411.kuttyknight.feature.openings

import androidx.lifecycle.ViewModel
import io.github.saravanaa2411.kuttyknight.core.chess.Color
import io.github.saravanaa2411.kuttyknight.core.chess.GameState
import io.github.saravanaa2411.kuttyknight.core.chess.Move
import io.github.saravanaa2411.kuttyknight.core.chess.MoveResult
import io.github.saravanaa2411.kuttyknight.core.chess.PieceType
import io.github.saravanaa2411.kuttyknight.core.chess.Square
import io.github.saravanaa2411.kuttyknight.core.data.opening.OpeningBook
import io.github.saravanaa2411.kuttyknight.core.data.opening.OpeningLine
import io.github.saravanaa2411.kuttyknight.core.data.opening.OpeningLineRepository
import io.github.saravanaa2411.kuttyknight.core.data.opening.OpeningProgress
import io.github.saravanaa2411.kuttyknight.core.data.opening.OpeningProgressRepository
import io.github.saravanaa2411.kuttyknight.core.data.opening.OpeningSchedule
import io.github.saravanaa2411.kuttyknight.ui.board.ArrowStyle
import io.github.saravanaa2411.kuttyknight.ui.board.BoardArrow
import io.github.saravanaa2411.kuttyknight.ui.board.BoardUiState
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The opening trainer: a list of short lines, a Learn mode and a Practice mode.
 *
 * Learn mode shows the line move by move with an arrow for each move. Practice mode asks
 * the learner for their moves from memory; the app plays the other side and the board faces
 * the learner. A wrong move is taken back at once with a gentle message. A move that is a
 * known opening move but not in this line gets its own message. A hint shows the arrow.
 * Only a completed line with no hint, wrong move or book move outside the line counts as
 * remembered. Spaced repetition keeps the stored progress in the database. There is no
 * engine here.
 */
class OpeningsViewModel(
    private val linesRepository: OpeningLineRepository,
    private val progressRepository: OpeningProgressRepository,
    private val book: OpeningBook,
    dispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {

    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private val mutex = Mutex()

    private val _uiState = MutableStateFlow(OpeningUiState())
    val uiState: StateFlow<OpeningUiState> = _uiState.asStateFlow()

    private var started = false
    private var loading = true
    private var tab = OpeningTab.LEARN
    private var allLines: List<OpeningLine> = emptyList()
    private var progressById: Map<String, OpeningProgress> = emptyMap()
    private var items: List<OpeningLineItem> = emptyList()
    private var dueToday = 0
    private var today = 0L

    private var active: OpeningLine? = null
    private var activeMode: OpeningTab? = null
    private var game: GameState? = null
    private var learnerColor: Color = Color.WHITE
    private var lastMove: Move? = null
    private var selected: Square? = null
    private var pendingPromotion: BoardUiState.PromotionRequest? = null
    private var arrows: List<BoardArrow> = emptyList()
    private var message = OpeningMessage.NONE
    private var learnStep = 0
    private var practicePly = 0
    private var assisted = false
    private var hintUsed = false
    private var completed = false
    private var remembered: Boolean? = null

    // A wrong practice move shows on the board for a moment, then is taken back.
    private var wrongMoveJob: Job? = null
    private var wrongMoveToken = 0
    private var wrongMovePending = false
    private var lastMoveBeforeWrong: Move? = null

    /** Loads the lines and stored progress once. */
    fun start() {
        scope.launch {
            mutex.withLock {
                if (started) return@withLock
                started = true
                loadAll()
            }
        }
    }

    /** Frees the coroutines when the app goes away for good. */
    fun closeAll() {
        cancelWrongMove()
        scope.cancel()
    }

    /** Switches between Learn and Practice. An open line reopens in the new mode. */
    fun onSelectTab(newTab: OpeningTab) {
        scope.launch {
            mutex.withLock {
                tab = newTab
                val line = active
                if (line != null) openLine(line, newTab) else publish()
            }
        }
    }

    /** Opens a line in the selected tab: Learn shows arrows, Practice asks from memory. */
    fun onLineClick(lineId: String) {
        scope.launch {
            mutex.withLock {
                val line = allLines.firstOrNull { it.id == lineId } ?: return@withLock
                openLine(line, tab)
            }
        }
    }

    /** Goes from an open line back to the list with fresh due counts. */
    fun onBackToLines() {
        scope.launch {
            mutex.withLock {
                cancelWrongMove()
                lastMoveBeforeWrong = null
                active = null
                activeMode = null
                game = null
                learnerColor = Color.WHITE
                lastMove = null
                selected = null
                pendingPromotion = null
                arrows = emptyList()
                message = OpeningMessage.NONE
                learnStep = 0
                practicePly = 0
                assisted = false
                hintUsed = false
                completed = false
                remembered = null
                loadProgress()
                publish()
            }
        }
    }

    /** Learn mode: shows the next move and the arrow of the move after it. */
    fun onLearnNext() {
        scope.launch {
            mutex.withLock {
                val line = active ?: return@withLock
                if (activeMode != OpeningTab.LEARN || completed || learnStep >= line.moves.size) {
                    return@withLock
                }
                val current = game ?: return@withLock
                val uci = line.moves[learnStep]
                if (current.makeMoveUci(uci) !is MoveResult.Played) return@withLock
                lastMove = parseUci(uci)
                learnStep++
                arrowForNext(line)
                publish()
            }
        }
    }

    /** Learn mode: goes back one move. */
    fun onLearnPrevious() {
        scope.launch {
            mutex.withLock {
                val line = active ?: return@withLock
                if (activeMode != OpeningTab.LEARN || learnStep <= 0) return@withLock
                learnStep--
                val rebuilt = GameState.startPosition()
                for (index in 0 until learnStep) {
                    if (rebuilt.makeMoveUci(line.moves[index]) !is MoveResult.Played) break
                }
                game = rebuilt
                lastMove = if (learnStep > 0) parseUci(line.moves[learnStep - 1]) else null
                selected = null
                pendingPromotion = null
                completed = false
                message = OpeningMessage.NONE
                arrowForNext(line)
                publish()
            }
        }
    }

    /** Practice mode: starts the line again from the first move. */
    fun onPracticeAgain() {
        scope.launch {
            mutex.withLock {
                val line = active ?: return@withLock
                if (activeMode != OpeningTab.PRACTICE) return@withLock
                openLine(line, OpeningTab.PRACTICE)
            }
        }
    }

    /** Practice mode: shows the arrow of the expected move. The attempt is not remembered. */
    fun onHint() {
        scope.launch {
            mutex.withLock {
                val line = active ?: return@withLock
                if (activeMode != OpeningTab.PRACTICE || completed) return@withLock
                if (wrongMovePending) return@withLock
                val expected = parseUci(line.moves.getOrNull(practicePly)) ?: return@withLock
                selected = null
                pendingPromotion = null
                arrows = listOf(BoardArrow(expected.from, expected.to, ArrowStyle.HINT))
                assisted = true
                hintUsed = true
                message = OpeningMessage.HINT
                publish()
            }
        }
    }

    fun onSquareTap(square: Square) {
        scope.launch {
            mutex.withLock {
                if (!canPracticeMove()) return@withLock
                val current = game ?: return@withLock
                val from = selected
                if (from == null) {
                    selected = if (current.pieceAt(square)?.color == current.sideToMove) square else null
                    publish()
                    return@withLock
                }
                if (square == from) {
                    selected = null
                    publish()
                    return@withLock
                }
                val candidate = current.legalMovesFrom(from).firstOrNull { it.to == square }
                if (candidate == null) {
                    selected = if (current.pieceAt(square)?.color == current.sideToMove) square else null
                    publish()
                    return@withLock
                }
                if (candidate.promotion != null) {
                    selected = from
                    pendingPromotion = BoardUiState.PromotionRequest(from, square, current.sideToMove)
                    publish()
                    return@withLock
                }
                selected = null
                playCandidate(candidate)
            }
        }
    }

    fun onDrop(from: Square, to: Square) {
        scope.launch {
            mutex.withLock {
                if (!canPracticeMove()) return@withLock
                val current = game ?: return@withLock
                val moving = current.pieceAt(from) ?: return@withLock
                if (moving.color != current.sideToMove) return@withLock
                if (from == to) {
                    selected = from
                    publish()
                    return@withLock
                }
                val candidate = current.legalMovesFrom(from).firstOrNull { it.to == to }
                if (candidate == null) {
                    selected = null
                    publish()
                    return@withLock
                }
                if (candidate.promotion != null) {
                    selected = from
                    pendingPromotion = BoardUiState.PromotionRequest(from, to, current.sideToMove)
                    publish()
                    return@withLock
                }
                selected = null
                playCandidate(candidate)
            }
        }
    }

    fun onPromotionChoice(type: PieceType) {
        scope.launch {
            mutex.withLock {
                if (wrongMovePending) {
                    pendingPromotion = null
                    publish()
                    return@withLock
                }
                val request = pendingPromotion ?: return@withLock
                pendingPromotion = null
                if (type !in PROMOTION_TYPES) {
                    publish()
                    return@withLock
                }
                playCandidate(Move(request.from, request.to, type))
            }
        }
    }

    fun onPromotionCancel() {
        scope.launch {
            mutex.withLock {
                pendingPromotion = null
                publish()
            }
        }
    }

    private fun canPracticeMove(): Boolean {
        if (activeMode != OpeningTab.PRACTICE || completed) return false
        if (pendingPromotion != null || wrongMovePending) return false
        val current = game ?: return false
        return current.sideToMove == learnerColor
    }

    /** Applies a learner move or takes a wrong move back at once. */
    private suspend fun playCandidate(candidate: Move) {
        val line = active ?: return
        val current = game ?: return
        val expected = line.moves.getOrNull(practicePly)?.lowercase()
        if (candidate.toUci() != expected) {
            // A wrong move shows on the board for about one second, then is taken back.
            // Input is blocked meanwhile. A known book move outside the line gets its own
            // message. Either way this attempt is not remembered.
            var bookMove = false
            val probe = GameState.fromFen(current.toFen())
            if (probe != null && probe.makeMove(candidate) is MoveResult.Played) {
                bookMove = runCatching { book.lookup(probe.positionKey()) }.getOrNull() != null
            }
            if (current.makeMove(candidate) !is MoveResult.Played) {
                selected = null
                pendingPromotion = null
                publish()
                return
            }
            assisted = true
            lastMoveBeforeWrong = lastMove
            lastMove = candidate
            selected = null
            pendingPromotion = null
            arrows = emptyList()
            wrongMovePending = true
            message = if (bookMove) OpeningMessage.BOOK_OUTSIDE else OpeningMessage.WRONG
            val token = ++wrongMoveToken
            wrongMoveJob?.cancel()
            wrongMoveJob = scope.launch {
                delay(WRONG_MOVE_DELAY_MILLIS)
                mutex.withLock {
                    if (token != wrongMoveToken) return@withLock
                    if (!wrongMovePending || activeMode != OpeningTab.PRACTICE || completed) {
                        return@withLock
                    }
                    val shown = game ?: return@withLock
                    shown.undo()
                    lastMove = lastMoveBeforeWrong
                    lastMoveBeforeWrong = null
                    wrongMovePending = false
                    wrongMoveJob = null
                    publish()
                }
            }
            publish()
            return
        }
        if (current.makeMove(candidate) !is MoveResult.Played) {
            selected = null
            pendingPromotion = null
            publish()
            return
        }
        selected = null
        pendingPromotion = null
        arrows = emptyList()
        lastMove = candidate
        practicePly++
        advanceOpponent(line)
        publish()
    }

    /** Plays the app's side until it is the learner's turn or the line ends. */
    private suspend fun advanceOpponent(line: OpeningLine) {
        val current = game ?: return
        while (practicePly < line.moves.size && current.sideToMove != learnerColor) {
            val uci = line.moves[practicePly]
            if (current.makeMoveUci(uci) !is MoveResult.Played) break
            lastMove = parseUci(uci)
            practicePly++
        }
        if (practicePly >= line.moves.size) {
            finishPractice(line)
        } else {
            message = OpeningMessage.YOUR_MOVE
        }
    }

    private suspend fun finishPractice(line: OpeningLine) {
        completed = true
        arrows = emptyList()
        selected = null
        pendingPromotion = null
        val result = !assisted
        remembered = result
        runCatching { progressRepository.record(line.id, result) }
        loadProgress()
        message = if (result) OpeningMessage.REMEMBERED else OpeningMessage.NOT_REMEMBERED
    }

    private suspend fun openLine(line: OpeningLine, mode: OpeningTab) {
        cancelWrongMove()
        lastMoveBeforeWrong = null
        active = line
        activeMode = mode
        learnerColor = line.learnerColor
        game = GameState.startPosition()
        lastMove = null
        selected = null
        pendingPromotion = null
        arrows = emptyList()
        message = OpeningMessage.NONE
        learnStep = 0
        practicePly = 0
        assisted = false
        hintUsed = false
        completed = false
        remembered = null
        when (mode) {
            OpeningTab.LEARN -> {
                arrowForNext(line)
                publish()
            }
            OpeningTab.PRACTICE -> {
                advanceOpponent(line)
                publish()
            }
        }
    }

    private fun arrowForNext(line: OpeningLine) {
        val next = parseUci(line.moves.getOrNull(learnStep))
        arrows = if (next == null) {
            emptyList()
        } else {
            listOf(BoardArrow(next.from, next.to, ArrowStyle.HINT))
        }
        if (learnStep >= line.moves.size) {
            completed = true
            message = OpeningMessage.LEARN_DONE
        }
    }

    private suspend fun loadAll() {
        allLines = runCatching { linesRepository.lines() }.getOrDefault(emptyList())
        loading = false
        loadProgress()
        publish()
    }

    private suspend fun loadProgress() {
        today = runCatching { progressRepository.today() }.getOrDefault(0L)
        val stored = runCatching { progressRepository.all() }.getOrDefault(emptyList())
        progressById = stored.associateBy { it.lineId }
        items = allLines.map { line ->
            val progress = progressById[line.id]
            OpeningLineItem(
                line = line,
                progress = progress,
                dueToday = OpeningSchedule.isDue(progress, today),
            )
        }
        dueToday = items.count { it.dueToday }
    }

    private fun publish() {
        val snapshot = game?.let { current ->
            BoardUiState.fromGame(
                game = current,
                orientation = learnerColor,
                selected = selected,
                lastMove = lastMove,
                pendingPromotion = pendingPromotion,
            )
        }
        _uiState.value = OpeningUiState(
            loading = loading,
            tab = tab,
            items = items,
            dueToday = dueToday,
            today = today,
            active = active,
            activeMode = activeMode,
            board = if (active == null) null else snapshot,
            arrows = arrows,
            message = message,
            learnStep = learnStep,
            learnTotal = active?.moves?.size ?: 0,
            completed = completed,
            hintUsed = hintUsed,
            wrongMovePending = wrongMovePending,
            remembered = remembered,
        )
    }

    private fun cancelWrongMove() {
        wrongMoveToken++
        wrongMoveJob?.cancel()
        wrongMoveJob = null
        wrongMovePending = false
    }

    private companion object {
        /** How long a wrong practice move stays on the board before it is taken back. */
        const val WRONG_MOVE_DELAY_MILLIS: Long = 1_000L

        val PROMOTION_TYPES = listOf(
            PieceType.QUEEN,
            PieceType.ROOK,
            PieceType.BISHOP,
            PieceType.KNIGHT,
        )
    }
}

/** Reads UCI text like `e2e4` or `a7a8q`, or null when it is not a move. */
internal fun parseUci(uci: String?): Move? {
    val text = uci?.trim()?.lowercase() ?: return null
    if (text.length !in 4..5) return null
    val from = Square.of(text.substring(0, 2)) ?: return null
    val to = Square.of(text.substring(2, 4)) ?: return null
    val promotion = if (text.length == 5) PieceType.fromLetter(text[4]) else null
    if (text.length == 5 && promotion == null) return null
    return Move(from, to, promotion)
}
