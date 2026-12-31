package io.github.saravanaa2411.kuttyknight.feature.puzzles

import androidx.lifecycle.ViewModel
import io.github.saravanaa2411.kuttyknight.core.chess.Color
import io.github.saravanaa2411.kuttyknight.core.chess.GameResult
import io.github.saravanaa2411.kuttyknight.core.chess.GameState
import io.github.saravanaa2411.kuttyknight.core.chess.Move
import io.github.saravanaa2411.kuttyknight.core.chess.MoveResult
import io.github.saravanaa2411.kuttyknight.core.chess.PieceType
import io.github.saravanaa2411.kuttyknight.core.chess.Square
import io.github.saravanaa2411.kuttyknight.core.data.puzzle.Puzzle
import io.github.saravanaa2411.kuttyknight.core.data.puzzle.PuzzleAttemptOutcome
import io.github.saravanaa2411.kuttyknight.core.data.puzzle.PuzzleMode
import io.github.saravanaa2411.kuttyknight.core.data.puzzle.PuzzlePlayer
import io.github.saravanaa2411.kuttyknight.core.data.puzzle.PuzzleProgressRepository
import io.github.saravanaa2411.kuttyknight.core.data.puzzle.PuzzleRating
import io.github.saravanaa2411.kuttyknight.core.data.puzzle.PuzzleRepository
import io.github.saravanaa2411.kuttyknight.core.data.puzzle.PuzzleTheme
import io.github.saravanaa2411.kuttyknight.core.data.puzzle.PuzzleThemeSummary
import io.github.saravanaa2411.kuttyknight.core.data.puzzle.PuzzleTrainer
import io.github.saravanaa2411.kuttyknight.core.data.puzzle.dailyStreakOn
import io.github.saravanaa2411.kuttyknight.core.data.mistake.EmptyMistakeRepository
import io.github.saravanaa2411.kuttyknight.core.data.mistake.MistakePuzzle
import io.github.saravanaa2411.kuttyknight.core.data.mistake.MistakeRepository
import io.github.saravanaa2411.kuttyknight.core.data.mistake.MistakeSchedule
import io.github.saravanaa2411.kuttyknight.core.engine.AnalysisRequest
import io.github.saravanaa2411.kuttyknight.core.engine.AnalysisUpdate
import io.github.saravanaa2411.kuttyknight.core.engine.EngineManager
import io.github.saravanaa2411.kuttyknight.core.engine.EngineOptions
import io.github.saravanaa2411.kuttyknight.core.engine.PositionFlag
import io.github.saravanaa2411.kuttyknight.core.engine.SearchLimits
import io.github.saravanaa2411.kuttyknight.ui.board.ArrowStyle
import io.github.saravanaa2411.kuttyknight.ui.board.BoardArrow
import io.github.saravanaa2411.kuttyknight.ui.board.BoardUiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.random.Random

/**
 * The puzzle trainer: normal, theme practice and the daily puzzle.
 *
 * The stored position is already after the opponent's setup move, so the board faces the
 * solver and the setup move is shown as the last move when the puzzle data has it. A right
 * move gets the opponent's reply by itself. A wrong move gives a gentle message and resets
 * the board for a retry; the first wrong move records a rated fail at once. Any move that
 * gives checkmate solves the puzzle, whatever its theme.
 *
 * Normal and theme practice use the same rating rules. The daily puzzle never changes the
 * rating and keeps its own daily streak. Each mode has its own stored attempt, so switching
 * modes keeps a failed or hinted puzzle, and no attempt is rated twice. There is no engine
 * here.
 */
class PuzzleViewModel(
    puzzles: PuzzleRepository,
    private val progress: PuzzleProgressRepository,
    random: Random = Random.Default,
    dispatcher: CoroutineDispatcher = Dispatchers.IO,
    /** Mistake puzzles from my reviewed games. Empty in tests that do not use them. */
    private val mistakes: MistakeRepository = EmptyMistakeRepository,
    /** Makes the engine for the mistake check; null means no check can run. */
    private val createEngine: (() -> EngineManager)? = null,
    private val engineOptions: EngineOptions = EngineOptions(),
    /** Stops other engines before the mistake check starts, so only one engine runs. */
    private val stopOtherEngines: suspend () -> Unit = {},
) : ViewModel() {

    private val trainer = PuzzleTrainer(puzzles, progress, random)
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private val mutex = Mutex()

    private val _uiState = MutableStateFlow(PuzzleUiState())
    val uiState: StateFlow<PuzzleUiState> = _uiState.asStateFlow()

    private var started = false
    private var loading = true
    private var puzzle: Puzzle? = null
    private var game: GameState? = null
    private var solverColor: Color = Color.WHITE
    private var lastMove: Move? = null
    private var selected: Square? = null
    private var pendingPromotion: BoardUiState.PromotionRequest? = null
    private var moveIndex = 0
    private var arrows: List<BoardArrow> = emptyList()
    private var hintStage = PuzzleHintStage.NONE
    private var solved = false
    private var failed = false
    private var solutionShown = false
    private var message = PuzzleMessage.YOUR_MOVE
    private var mode = PuzzleMode.NORMAL
    private var section = PuzzleSection.TRAINER
    private var selectedTheme: PuzzleTheme? = null
    private var themes: List<PuzzleThemeSummary> = emptyList()
    private var rating = PuzzleRating.START_RATING
    private var ratingChange: Int? = null
    private var ratingCounted: Boolean? = null
    private var streak = 0
    private var bestStreak = 0
    private var dailyStreak = 0
    private var dailyBestStreak = 0
    private var day = 0L
    // My mistakes state
    private var mistakePuzzle: MistakePuzzle? = null
    private var mistakeGame: GameState? = null
    private var mistakesCount = 0
    private var mistakeChecking = false
    private var mistakeDone = 0
    private var mistakeTotal = 0
    private var mistakeHasPending = false
    private var mistakeCheckFailed = false
    private var mistakeCheckJob: Job? = null
    @Volatile
    private var mistakeEngine: EngineManager? = null

    /** Loads the first puzzle once. The screen calls this when it opens. */
    fun start() {
        if (started) return
        started = true
        scope.launch { mutex.withLock { loadNext() } }
    }

    /** Frees the coroutines when the app goes away for good. */
    fun closeAll() {
        cancelMistakeCheck(stopEngine = true)
        scope.cancel()
    }

    /** Stops the mistake check when the screen is left. Pending positions stay for later. */
    fun stopMistakeCheck() {
        cancelMistakeCheck(stopEngine = true)
        if (section == PuzzleSection.MISTAKES) {
            mistakeChecking = false
            mistakeCheckFailed = false
            publish()
        }
    }

    /** Stops the mistake check and waits for its engine to end, before another engine starts. */
    suspend fun stopMistakeCheckAndWait() {
        val job = mistakeCheckJob
        cancelMistakeCheck(stopEngine = false)
        job?.cancel()
        job?.join()
        val manager = mistakeEngine
        mistakeEngine = null
        if (manager != null) {
            withContext(NonCancellable + Dispatchers.IO) { runCatching { manager.stop() } }
        }
        mistakeChecking = false
    }

    /** Stops the check when the app goes to the background. */
    fun onAppBackgrounded() {
        stopMistakeCheck()
    }

    /** Switches the top tab: normal trainer, theme list or daily puzzle. */
    fun onSelectTab(tab: PuzzleTab) {
        scope.launch {
            mutex.withLock {
                when (tab) {
                    PuzzleTab.NORMAL -> {
                        leaveMistakes()
                        mode = PuzzleMode.NORMAL
                        selectedTheme = null
                        section = PuzzleSection.TRAINER
                        loadNext()
                    }
                    PuzzleTab.DAILY -> {
                        leaveMistakes()
                        mode = PuzzleMode.DAILY
                        selectedTheme = null
                        section = PuzzleSection.TRAINER
                        loadNext()
                    }
                    PuzzleTab.THEMES -> {
                        leaveMistakes()
                        section = PuzzleSection.THEME_LIST
                        loadThemes()
                    }
                    PuzzleTab.MISTAKES -> {
                        selectedTheme = null
                        section = PuzzleSection.MISTAKES
                        loadMistakes(autoStart = true)
                    }
                }
            }
        }
    }

    /** Starts or resumes theme practice for the theme with [key]. */
    fun onSelectTheme(key: String) {
        val theme = PuzzleTheme.fromKey(key) ?: return
        scope.launch {
            mutex.withLock {
                mode = PuzzleMode.THEME
                selectedTheme = theme
                section = PuzzleSection.TRAINER
                loadNext()
            }
        }
    }

    fun onSquareTap(square: Square) {
        if (loading || solved || solutionShown || pendingPromotion != null) return
        val current = activeGame() ?: return
        val from = selected
        if (from == null) {
            selected = if (current.pieceAt(square)?.color == current.sideToMove) square else null
            publish()
            return
        }
        if (square == from) {
            selected = null
            publish()
            return
        }
        val candidate = current.legalMovesFrom(from).firstOrNull { it.to == square }
        if (candidate == null) {
            selected = if (current.pieceAt(square)?.color == current.sideToMove) square else null
            publish()
            return
        }
        if (candidate.promotion != null) {
            selected = from
            pendingPromotion = BoardUiState.PromotionRequest(from, square, current.sideToMove)
            publish()
            return
        }
        selected = null
        playMove(candidate)
    }

    fun onDrop(from: Square, to: Square) {
        if (loading || solved || solutionShown || pendingPromotion != null) return
        val current = activeGame() ?: return
        val moving = current.pieceAt(from) ?: return
        if (moving.color != current.sideToMove) return
        if (from == to) {
            selected = from
            publish()
            return
        }
        val candidate = current.legalMovesFrom(from).firstOrNull { it.to == to }
        if (candidate == null) {
            selected = null
            publish()
            return
        }
        if (candidate.promotion != null) {
            selected = from
            pendingPromotion = BoardUiState.PromotionRequest(from, to, current.sideToMove)
            publish()
            return
        }
        selected = null
        playMove(candidate)
    }

    fun onPromotionChoice(type: PieceType) {
        val request = pendingPromotion ?: return
        pendingPromotion = null
        if (type !in PROMOTION_TYPES) {
            publish()
            return
        }
        playMove(Move(request.from, request.to, type))
    }

    fun onPromotionCancel() {
        pendingPromotion = null
        publish()
    }

    /** The two-step hint: first the piece to move, then the arrow of the move. */
    fun onHint() {
        scope.launch {
            mutex.withLock {
                if (solved || solutionShown) return@withLock
                if (section == PuzzleSection.MISTAKES) {
                    val current = mistakePuzzle ?: return@withLock
                    val expected = parseMove(current.acceptedMoves.firstOrNull() ?: current.bestMove)
                        ?: return@withLock
                    if (hintStage == PuzzleHintStage.NONE) {
                        selected = expected.from
                        hintStage = PuzzleHintStage.PIECE
                        message = PuzzleMessage.HINT_PIECE
                    } else {
                        selected = expected.from
                        arrows = listOf(BoardArrow(expected.from, expected.to, ArrowStyle.HINT))
                        hintStage = PuzzleHintStage.ARROW
                        message = PuzzleMessage.HINT_ARROW
                    }
                    publish()
                    return@withLock
                }
                val current = puzzle ?: return@withLock
                val expected = parseMove(current.moves.getOrNull(moveIndex)) ?: return@withLock
                if (hintStage == PuzzleHintStage.NONE) {
                    val session = runCatching { trainer.markHinted(current, mode) }.getOrNull()
                    if (session?.hinted == true) {
                        val player = runCatching { progress.player() }.getOrNull()
                        if (player != null) applyPlayer(player)
                        if (!failed) ratingCounted = false
                    }
                    selected = expected.from
                    hintStage = PuzzleHintStage.PIECE
                    message = PuzzleMessage.HINT_PIECE
                } else {
                    selected = expected.from
                    arrows = listOf(BoardArrow(expected.from, expected.to, ArrowStyle.HINT))
                    hintStage = PuzzleHintStage.ARROW
                    message = PuzzleMessage.HINT_ARROW
                }
                publish()
            }
        }
    }

    /** Shows the solution. Before any wrong move, this records a rated fail and ends the attempt. */
    fun onShowSolution() {
        scope.launch {
            mutex.withLock {
                if (solved || solutionShown) return@withLock
                if (section == PuzzleSection.MISTAKES) {
                    val current = mistakePuzzle ?: return@withLock
                    val best = parseMove(current.acceptedMoves.firstOrNull() ?: current.bestMove)
                        ?: return@withLock
                    val state = GameState.fromFen(current.fen) ?: return@withLock
                    if (state.makeMove(best) is MoveResult.Played) {
                        mistakeGame = state
                        lastMove = best
                    }
                    selected = null
                    pendingPromotion = null
                    arrows = emptyList()
                    hintStage = PuzzleHintStage.NONE
                    failed = true
                    solutionShown = true
                    message = PuzzleMessage.SOLUTION_SHOWN
                    ratingChange = 0
                    ratingCounted = false
                    runCatching { mistakes.record(current.id, solved = false) }
                    publish()
                    return@withLock
                }
                val current = puzzle ?: return@withLock
                val outcome = runCatching { trainer.showSolution(current, mode) }.getOrNull()
                applyOutcome(outcome)
                replaySolution(current)
                lastMove = lastSolutionMove(current)
                selected = null
                pendingPromotion = null
                arrows = emptyList()
                hintStage = PuzzleHintStage.NONE
                moveIndex = current.moves.size
                failed = true
                solutionShown = true
                message = PuzzleMessage.SOLUTION_SHOWN
                publish()
            }
        }
    }

    /** Goes to the next puzzle in the current mode after a solved puzzle or a shown solution. */
    fun onNext() {
        scope.launch {
            mutex.withLock {
                if (!solved && !solutionShown) return@withLock
                if (section == PuzzleSection.MISTAKES) {
                    val current = mistakePuzzle ?: return@withLock
                    loadNextMistake(excludeId = current.id)
                    return@withLock
                }
                val current = puzzle ?: return@withLock
                runCatching { trainer.finishPuzzle(current, mode) }
                loadNext()
            }
        }
    }

    /** Cancels a running mistake check. Pending positions stay stored and are not lost. */
    fun onCancelMistakeCheck() {
        scope.launch {
            mutex.withLock {
                cancelMistakeCheck(stopEngine = true)
                mistakeChecking = false
                mistakeCheckFailed = false
                refreshMistakesList()
                if (mistakePuzzle == null) loadNextMistake()
                publish()
            }
        }
    }

    /** Starts the check again for positions that are still pending. */
    fun onCheckMistakesAgain() {
        scope.launch {
            mutex.withLock {
                if (mistakeChecking) return@withLock
                mistakeCheckFailed = false
                startMistakeCheck()
                publish()
            }
        }
    }

    private fun playMove(move: Move) {
        scope.launch {
            mutex.withLock { applyMove(move) }
        }
    }

    private suspend fun applyMove(move: Move) {
        if (section == PuzzleSection.MISTAKES) {
            applyMistakeMove(move)
            return
        }
        val current = puzzle ?: return
        val state = game ?: return
        if (solved || solutionShown) return
        val expected = current.moves.getOrNull(moveIndex)
        val isExpected = expected == move.toUci()
        // Any move that gives checkmate solves the puzzle, whatever its theme.
        val isCheckmate = !isExpected && givesCheckmate(state, move)
        if (!isExpected && !isCheckmate) {
            handleWrongMove(current)
            return
        }
        val played = state.makeMove(move)
        if (played !is MoveResult.Played) {
            handleWrongMove(current)
            return
        }
        lastMove = move
        selected = null
        pendingPromotion = null
        arrows = emptyList()
        hintStage = PuzzleHintStage.NONE
        if (isCheckmate) {
            finishSolved(current)
            return
        }
        if (state.result.isOver || moveIndex >= current.moves.lastIndex) {
            finishSolved(current)
            return
        }
        // The opponent's reply is played by itself from the stored line.
        val replyUci = current.moves.getOrNull(moveIndex + 1)
        val reply = replyUci?.let { state.makeMoveUci(it) }
        if (reply is MoveResult.Played) {
            lastMove = reply.move
            moveIndex += 2
            message = PuzzleMessage.YOUR_MOVE
            publish()
        } else {
            finishSolved(current)
        }
    }

    private suspend fun handleWrongMove(current: Puzzle) {
        resetBoard(current)
        arrows = emptyList()
        hintStage = PuzzleHintStage.NONE
        failed = true
        message = PuzzleMessage.WRONG
        val outcome = runCatching { trainer.recordWrongMove(current, mode) }.getOrNull()
        applyOutcome(outcome)
        publish()
    }

    private suspend fun finishSolved(current: Puzzle) {
        solved = true
        message = PuzzleMessage.SOLVED
        val outcome = runCatching { trainer.recordSolve(current, mode) }.getOrNull()
        applyOutcome(outcome)
        publish()
    }

    private fun resetBoard(current: Puzzle) {
        game = GameState.fromFen(current.fen)
        lastMove = parseMove(current.setupMove)
        selected = null
        pendingPromotion = null
        moveIndex = 0
    }

    /** One move on a mistake puzzle: an accepted move or any checkmate solves it. */
    private suspend fun applyMistakeMove(move: Move) {
        val current = mistakePuzzle ?: return
        val state = mistakeGame ?: return
        if (solved || solutionShown) return
        val uci = move.toUci()
        val isAccepted = uci in current.acceptedMoves
        val isCheckmate = !isAccepted && givesCheckmate(state, move)
        if (!isAccepted && !isCheckmate) {
            resetMistakeBoard(current)
            arrows = emptyList()
            hintStage = PuzzleHintStage.NONE
            failed = true
            message = PuzzleMessage.WRONG
            ratingChange = 0
            ratingCounted = false
            runCatching { mistakes.record(current.id, solved = false) }
            publish()
            return
        }
        val played = state.makeMove(move)
        if (played !is MoveResult.Played) {
            resetMistakeBoard(current)
            message = PuzzleMessage.WRONG
            publish()
            return
        }
        lastMove = move
        selected = null
        pendingPromotion = null
        arrows = emptyList()
        hintStage = PuzzleHintStage.NONE
        solved = true
        message = PuzzleMessage.SOLVED
        ratingChange = 0
        ratingCounted = false
        runCatching { mistakes.record(current.id, solved = true) }
        publish()
    }

    private fun resetMistakeBoard(current: MistakePuzzle) {
        mistakeGame = GameState.fromFen(current.fen)
        lastMove = null
        selected = null
        pendingPromotion = null
        moveIndex = 0
    }

    private fun activeGame(): GameState? =
        if (section == PuzzleSection.MISTAKES) mistakeGame else game

    private suspend fun loadMistakes(autoStart: Boolean) {
        loading = true
        mistakeCheckFailed = false
        publish()
        runCatching { mistakes.syncCandidates() }
        refreshMistakesList()
        if (mistakeHasPending && autoStart && !mistakeChecking) startMistakeCheck()
        if (!mistakeChecking) {
            if (mistakePuzzle == null) loadNextMistake() else publish()
        }
        loading = false
        publish()
    }

    /** Reads accepted mistakes and pending count, and picks a due mistake if needed. */
    private suspend fun refreshMistakesList() {
        val accepted = runCatching { mistakes.accepted() }.getOrDefault(emptyList())
        val pending = runCatching { mistakes.pending() }.getOrDefault(emptyList())
        mistakesCount = accepted.size
        mistakeHasPending = pending.isNotEmpty()
    }

    private suspend fun loadNextMistake(excludeId: String? = null) {
        val today = runCatching { mistakes.today() }.getOrDefault(0L)
        val accepted = runCatching { mistakes.accepted() }.getOrDefault(emptyList())
        val progress = runCatching { mistakes.allProgress() }.getOrDefault(emptyList())
            .associateBy { it.mistakeId }
        mistakesCount = accepted.size
        val due = accepted.filter { MistakeSchedule.isDue(progress[it.id], today) }
        val next = due.firstOrNull { it.id != excludeId } ?: due.firstOrNull()
        if (next == null) {
            mistakePuzzle = null
            mistakeGame = null
            lastMove = null
            solverColor = Color.WHITE
            selected = null
            pendingPromotion = null
            moveIndex = 0
            arrows = emptyList()
            hintStage = PuzzleHintStage.NONE
            solved = false
            failed = false
            solutionShown = false
            publish()
            return
        }
        mistakePuzzle = next
        mistakeGame = GameState.fromFen(next.fen)
        solverColor = mistakeGame?.sideToMove ?: Color.WHITE
        lastMove = null
        selected = null
        pendingPromotion = null
        moveIndex = 0
        arrows = emptyList()
        hintStage = PuzzleHintStage.NONE
        solved = false
        failed = false
        solutionShown = false
        message = PuzzleMessage.YOUR_MOVE
        publish()
    }

    private fun leaveMistakes() {
        if (section != PuzzleSection.MISTAKES) return
        cancelMistakeCheck(stopEngine = true)
        mistakeChecking = false
        mistakePuzzle = null
        mistakeGame = null
    }

    private suspend fun startMistakeCheck() {
        if (mistakeChecking) return
        val factory = createEngine
        if (factory == null) {
            mistakeCheckFailed = true
            return
        }
        val pending = runCatching { mistakes.pending() }.getOrDefault(emptyList())
        mistakeHasPending = pending.isNotEmpty()
        if (pending.isEmpty()) return
        mistakeChecking = true
        mistakeDone = 0
        mistakeTotal = pending.size
        mistakeCheckFailed = false
        publish()
        mistakeCheckJob = scope.launch {
            var manager: EngineManager? = null
            var failed = false
            var cancelled = false
            try {
                stopOtherEngines()
                val created = factory()
                manager = created
                mistakeEngine = created
                created.start()
                runCatching { created.applyOptions(engineOptions) }
                for ((index, puzzle) in pending.withIndex()) {
                    currentCoroutineContext().ensureActive()
                    val decision = checkMistake(created, puzzle)
                    when (decision) {
                        is MistakeCheck.Accepted ->
                            runCatching { mistakes.saveAccepted(puzzle.id, decision.moves, decision.bestMove) }
                        MistakeCheck.Skipped ->
                            runCatching { mistakes.saveSkipped(puzzle.id) }
                    }
                    mutex.withLock {
                        mistakeDone = index + 1
                        publish()
                    }
                }
            } catch (e: CancellationException) {
                cancelled = true
                throw e
            } catch (e: Exception) {
                failed = true
            } finally {
                withContext(NonCancellable + Dispatchers.IO) {
                    runCatching { manager?.stop() }
                    if (mistakeEngine === manager) mistakeEngine = null
                }
                if (!cancelled && !failed) {
                    runCatching {
                        mutex.withLock {
                            if (section == PuzzleSection.MISTAKES) {
                                mistakeChecking = false
                                mistakeDone = mistakeTotal
                                refreshMistakesList()
                                loadNextMistake()
                                publish()
                            }
                            mistakeCheckJob = null
                        }
                    }
                } else if (!cancelled) {
                    runCatching {
                        mutex.withLock {
                            mistakeChecking = false
                            mistakeCheckFailed = true
                            mistakeCheckJob = null
                            publish()
                        }
                    }
                }
            }
        }
    }

    private suspend fun checkMistake(engine: EngineManager, puzzle: MistakePuzzle): MistakeCheck {
        val state = GameState.fromFen(puzzle.fen) ?: return MistakeCheck.Skipped
        val legal = state.legalMoves().size
        if (legal <= 1) return MistakeCheck.Skipped
        val request = AnalysisRequest(
            fen = puzzle.fen,
            limits = SearchLimits(depth = CHECK_DEPTH, moveTimeMs = CHECK_MOVE_TIME_MS),
            lines = 3,
        )
        var done: AnalysisUpdate.Done? = null
        engine.analyzePosition(request).collect { update ->
            when (update) {
                is AnalysisUpdate.Progress -> Unit
                is AnalysisUpdate.Done -> done = update
                is AnalysisUpdate.Failed -> throw IllegalStateException(update.message)
            }
        }
        val finished = done ?: throw IllegalStateException("The engine sent no result.")
        if (finished.flag == PositionFlag.FORCED) return MistakeCheck.Skipped
        return evaluateMistakeCheck(puzzle.fen, puzzle.playedMove, finished.lines, legal)
    }

    private fun cancelMistakeCheck(stopEngine: Boolean) {
        val job = mistakeCheckJob
        if (job != null) {
            mistakeCheckJob = null
            job.cancel()
        }
        if (stopEngine) {
            val manager = mistakeEngine
            mistakeEngine = null
            if (manager != null) {
                CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                    runCatching { manager.stop() }
                }
            }
        }
        mistakeChecking = false
    }

    private fun replaySolution(current: Puzzle) {
        val replay = GameState.fromFen(current.fen) ?: return
        for (uci in current.moves) {
            if (replay.makeMoveUci(uci) !is MoveResult.Played) break
        }
        game = replay
    }

    private fun lastSolutionMove(current: Puzzle): Move? {
        var last: Move? = parseMove(current.setupMove)
        val probe = GameState.fromFen(current.fen) ?: return last
        for (uci in current.moves) {
            val result = probe.makeMoveUci(uci)
            if (result is MoveResult.Played) last = result.move else break
        }
        return last
    }

    private suspend fun loadThemes() {
        loading = true
        publish()
        themes = runCatching { trainer.themeSummaries() }.getOrDefault(emptyList())
        loading = false
        publish()
    }

    private suspend fun loadNext() {
        loading = true
        publish()
        day = runCatching { progress.today() }.getOrDefault(day)
        val player = runCatching { progress.player() }.getOrNull()
        if (player != null) applyPlayer(player)
        val next = runCatching { trainer.nextPuzzle(mode, selectedTheme) }.getOrNull()
        val session = runCatching { progress.session(mode) }.getOrNull()
        val start = next?.let { GameState.fromFen(it.fen) }
        if (next == null || start == null) {
            puzzle = null
            game = null
            lastMove = null
            solverColor = Color.WHITE
            selected = null
            pendingPromotion = null
            moveIndex = 0
            arrows = emptyList()
            hintStage = PuzzleHintStage.NONE
            solved = false
            failed = false
            solutionShown = false
            ratingChange = null
            ratingCounted = null
            loading = false
            message = PuzzleMessage.NO_PUZZLE
            publish()
            return
        }
        puzzle = next
        game = start
        solverColor = start.sideToMove
        lastMove = parseMove(next.setupMove)
        selected = null
        pendingPromotion = null
        moveIndex = 0
        arrows = emptyList()
        hintStage = PuzzleHintStage.NONE
        solved = false
        solutionShown = false
        failed = false
        ratingChange = null
        ratingCounted = null
        val active = session?.takeIf { it.puzzleId == next.id }
        if (active != null) {
            if (active.finished) {
                if (active.solved) {
                    solved = true
                    message = PuzzleMessage.SOLVED
                } else {
                    failed = true
                    solutionShown = true
                    replaySolution(next)
                    lastMove = lastSolutionMove(next)
                    moveIndex = next.moves.size
                    message = PuzzleMessage.SOLUTION_SHOWN
                }
            } else {
                failed = active.failed
                if (active.hinted && !active.failed) ratingCounted = false
                message = PuzzleMessage.YOUR_MOVE
            }
        } else {
            message = PuzzleMessage.YOUR_MOVE
        }
        loading = false
        publish()
    }

    private fun applyPlayer(player: PuzzlePlayer) {
        rating = player.rating
        streak = player.streak
        bestStreak = player.bestStreak
        dailyStreak = player.dailyStreakOn(day)
        dailyBestStreak = player.dailyBestStreak
    }

    private fun applyOutcome(outcome: PuzzleAttemptOutcome?) {
        if (outcome == null) return
        rating = outcome.ratingAfter
        ratingChange = outcome.ratingAfter - outcome.ratingBefore
        ratingCounted = outcome.ratingCounted
        streak = outcome.player.streak
        bestStreak = outcome.player.bestStreak
        dailyStreak = outcome.player.dailyStreakOn(day)
        dailyBestStreak = outcome.player.dailyBestStreak
    }

    private fun publish() {
        _uiState.value = PuzzleUiState(
            loading = loading,
            puzzle = puzzle,
            board = snapshot(),
            arrows = arrows,
            mode = mode,
            section = section,
            selectedTheme = selectedTheme?.key,
            themes = themes,
            rating = rating,
            ratingChange = ratingChange,
            ratingCounted = ratingCounted,
            streak = streak,
            bestStreak = bestStreak,
            dailyStreak = dailyStreak,
            dailyBestStreak = dailyBestStreak,
            message = message,
            hintStage = hintStage,
            solved = solved,
            failed = failed,
            solutionShown = solutionShown,
            mistakesCount = mistakesCount,
            mistakePuzzle = mistakePuzzle,
            mistakeChecking = mistakeChecking,
            mistakeDone = mistakeDone,
            mistakeTotal = mistakeTotal,
            mistakeHasPending = mistakeHasPending,
            mistakeCheckFailed = mistakeCheckFailed,
        )
    }

    private fun snapshot(): BoardUiState? {
        val current = activeGame() ?: return null
        return BoardUiState.fromGame(
            game = current,
            orientation = solverColor,
            selected = selected,
            lastMove = lastMove,
            pendingPromotion = pendingPromotion,
        )
    }

    /** True when [move] gives checkmate. Any mating move solves any puzzle. */
    private fun givesCheckmate(state: GameState, move: Move): Boolean {
        val clone = GameState.fromFen(state.toFen()) ?: return false
        val mover = state.sideToMove
        if (clone.makeMove(move) !is MoveResult.Played) return false
        return when (clone.result) {
            GameResult.WhiteWins -> mover == Color.WHITE
            GameResult.BlackWins -> mover == Color.BLACK
            else -> false
        }
    }

    private companion object {
        /** Mistake check: full strength is set by analyzePosition; these limits are like Deep. */
        const val CHECK_DEPTH = 16
        const val CHECK_MOVE_TIME_MS = 2_000L

        val PROMOTION_TYPES = listOf(
            PieceType.QUEEN,
            PieceType.ROOK,
            PieceType.BISHOP,
            PieceType.KNIGHT,
        )
    }
}

/** Reads UCI text like `e2e4` or `a7a8q`, or null when it is not a move. */
internal fun parseMove(uci: String?): Move? {
    val text = uci?.trim()?.lowercase() ?: return null
    if (text.length !in 4..5) return null
    val from = Square.of(text.substring(0, 2)) ?: return null
    val to = Square.of(text.substring(2, 4)) ?: return null
    val promotion = if (text.length == 5) PieceType.fromLetter(text[4]) else null
    if (text.length == 5 && promotion == null) return null
    return Move(from, to, promotion)
}
