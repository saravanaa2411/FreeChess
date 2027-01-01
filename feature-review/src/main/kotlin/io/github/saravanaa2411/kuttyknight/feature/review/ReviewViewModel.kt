package io.github.saravanaa2411.kuttyknight.feature.review

import io.github.saravanaa2411.kuttyknight.core.chess.Color
import io.github.saravanaa2411.kuttyknight.core.chess.GameState
import io.github.saravanaa2411.kuttyknight.core.chess.MoveResult
import io.github.saravanaa2411.kuttyknight.core.chess.PieceType
import io.github.saravanaa2411.kuttyknight.core.chess.Square
import io.github.saravanaa2411.kuttyknight.core.data.bot.Bot
import io.github.saravanaa2411.kuttyknight.core.data.game.GameExport
import io.github.saravanaa2411.kuttyknight.core.data.game.GameRepository
import io.github.saravanaa2411.kuttyknight.core.data.opening.EmptyOpeningBook
import io.github.saravanaa2411.kuttyknight.core.data.opening.Opening
import io.github.saravanaa2411.kuttyknight.core.data.opening.OpeningBook
import io.github.saravanaa2411.kuttyknight.core.data.opening.OpeningMatcher
import io.github.saravanaa2411.kuttyknight.core.data.review.GameReview
import io.github.saravanaa2411.kuttyknight.core.data.review.ReviewPly
import io.github.saravanaa2411.kuttyknight.core.data.review.ReviewRepository
import io.github.saravanaa2411.kuttyknight.core.engine.AnalysisLine
import io.github.saravanaa2411.kuttyknight.core.engine.AnalysisRequest
import io.github.saravanaa2411.kuttyknight.core.engine.AnalysisUpdate
import io.github.saravanaa2411.kuttyknight.core.engine.EngineManager
import io.github.saravanaa2411.kuttyknight.core.engine.EngineMemory
import io.github.saravanaa2411.kuttyknight.core.engine.EngineOptions
import io.github.saravanaa2411.kuttyknight.core.engine.EngineProcessCounter
import io.github.saravanaa2411.kuttyknight.core.engine.PositionFlag
import io.github.saravanaa2411.kuttyknight.core.engine.SearchLimits
import io.github.saravanaa2411.kuttyknight.ui.board.ArrowStyle
import io.github.saravanaa2411.kuttyknight.ui.board.BoardArrow
import io.github.saravanaa2411.kuttyknight.ui.board.BoardController
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * The review screen: loads one saved game, analyses the shown position, lets the user try
 * one what-if move, and runs the game review.
 *
 * The engine starts only when a game is loaded and stops when the screen closes. One search
 * runs at a time, on the engine manager's background dispatcher. A what-if move starts a new
 * search for the new position; "Back to game" restores the game position and analyses it
 * again. Only one level of variation is allowed.
 *
 * The game review runs N+1 searches for N plies with MultiPV 1 and saves each result in
 * [reviewRepository] per game and speed, so a finished review is never run again. A game can
 * have a Quick, a Normal and a Deep review, and the user chooses which one to view. When the
 * app goes to the background the run is cancelled and the engine stops; the saved plies stay,
 * and the run continues from them when the app comes back. When a review is viewed, the board
 * starts at the first move.
 */
class ReviewViewModel(
    private val repository: GameRepository,
    private val reviewRepository: ReviewRepository,
    private val createEngine: () -> EngineManager,
    private val engineOptions: EngineOptions = EngineOptions(),
    dispatcher: CoroutineDispatcher = Dispatchers.IO,
    /** Cores of the device; a review uses up to half of them as engine threads. */
    private val cores: Int = Runtime.getRuntime().availableProcessors(),
    /** Receiver of the review log lines (nodes per second and time per search and run). */
    private val logger: (String) -> Unit = {},
    /** The bots, so PGN export can name the bot the human played. */
    private val bots: List<Bot> = emptyList(),
    /** Device and app facts for the debug timing report; null in release builds (no report). */
    private val reportEnvironment: ReviewReportEnvironment? = null,
    /** Monotonic clock in nanoseconds; tests pass a fake clock. */
    private val clockNanos: () -> Long = System::nanoTime,
    /** Makes the monitor that finds main-thread stalls over 700 ms. */
    private val newStallMonitor: () -> StallMonitor = { NoStallMonitor },
    /** Reads the resident memory of the engine process, in bytes. */
    private val engineMemoryReader: (Long?) -> Long? = { pid -> pid?.let(EngineMemory::residentBytes) },
    /** Keeps the stored result of the one-time calibration search; null in tests (Normal). */
    private val calibration: ReviewCalibrationStore? = null,
    /** Opening names by position. Empty in tests that do not use openings. */
    private val openingBook: OpeningBook = EmptyOpeningBook,
) {

    private val cleanupDispatcher = dispatcher
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private val engineLock = Mutex()
    private var engine: EngineManager? = null

    private var gameId: Long? = null
    private var loading = false
    private var failed = false
    private var game: ReviewGame? = null

    /** The board of the shown position; input goes through it. */
    private var controller: BoardController? = null

    /** The saved PGN, used to rebuild the position of any move. */
    private var basePgn: String? = null

    /** The game move index shown on the board, 0 to moveCount. */
    private var baseIndex = 0

    /** The game position to return to after a what-if move. */
    private var baseFen: String? = null

    /** The what-if moves tried at the shown game position, in the order they were played. */
    private var whatIfs: List<WhatIf> = emptyList()

    /** The what-if on the board, or null when the board shows a game position. */
    private var activeWhatIf: WhatIf? = null

    /** True while the board shows a pasted FEN position instead of a game position. */
    private var pastedFen = false

    /** The latest known opening after every half move; empty for a custom start. */
    private var openingNames: List<Opening?> = emptyList()

    /** The PGN of the whole game for Share PGN and Save PGN. */
    private var exportPgn: String? = null

    /** True while the board shows one what-if move instead of a game position. */
    private val inVariation: Boolean get() = activeWhatIf != null

    /** True while the board shows a position that is not a game position. */
    private val boardOverride: Boolean get() = inVariation || pastedFen

    private var lines: List<AnalysisLine> = emptyList()
    private var selectedRank: Int? = null
    private var busy = false
    private var analysisFailed = false
    private var flag = PositionFlag.NONE
    private var analysisJob: Job? = null
    private var analysisRunId = 0

    /** Speed of the main Review game button: Normal, or Quick on a slow phone. */
    private var mainSpeed = ReviewSpeed.NORMAL
    /** Stored calibration speed in nodes per second, or null until the calibration ran. */
    private var calibrationNps: Long? = null
    private var reviewSpeed = ReviewSpeed.NORMAL
    private var reviewRunning = false
    private var reviewCompleted = false
    private var reviewDone = 0
    private var reviewTotal = 0
    private var reviewFailed = false
    private var reviewJob: Job? = null
    private var reviewRunId = 0

    /** All saved reviews of the game by speed, with their plies. */
    private var reviews: Map<ReviewSpeed, GameReview> = emptyMap()

    /** The saved plies of the chosen speed by ply number, for the labels and the best-move arrow. */
    private var reviewPlies: Map<Int, ReviewPly> = emptyMap()

    /** True while the app is in the background; work waits until it comes back. */
    @Volatile
    private var backgrounded = false

    /** True when the app went to the background during a review run, so it resumes. */
    private var resumeReviewOnForeground = false

    /** Debug timing report text of the last review run; null in release builds. */
    @Volatile
    private var reportText: String? = null

    /** Timing of the run in progress; it stays across a background stop and resume. */
    @Volatile
    private var timingTracker: ReviewTimingTracker? = null

    /** Finds main-thread stalls while a review run is on. */
    @Volatile
    private var stallMonitor: StallMonitor? = null

    /** Speed and engine threads of the run that the report describes. */
    private var reportSpeed = ReviewSpeed.NORMAL
    private var reportThreads = engineOptions.threads

    private val _uiState = MutableStateFlow(ReviewUiState())
    val uiState: StateFlow<ReviewUiState> = _uiState.asStateFlow()

    /**
     * Loads the game with [gameId]. A game that cannot be read becomes an error, not a crash.
     * When [startPly] is given, the board opens at that half move (for example from My mistakes).
     */
    fun open(gameId: Long, startPly: Int? = null) {
        val oldJob = analysisJob
        analysisJob = null
        analysisRunId++
        oldJob?.cancel()
        val oldReview = reviewJob
        reviewJob = null
        reviewRunId++
        oldReview?.cancel()
        timingTracker = null
        stopStallMonitor()
        this.gameId = gameId
        loading = true
        failed = false
        game = null
        controller = null
        basePgn = null
        baseIndex = 0
        baseFen = null
        activeWhatIf = null
        pastedFen = false
        exportPgn = null
        whatIfs = emptyList()
        openingNames = emptyList()
        clearAnalysis()
        clearReview()
        busy = false
        refresh()
        scope.launch {
            val saved = runCatching { repository.game(gameId) }.getOrNull()
            if (this@ReviewViewModel.gameId != gameId) return@launch
            val loaded = saved?.let(::loadReviewGame)
            val base = saved?.let { GameState.fromPgn(it.pgn) }
            if (loaded == null || base == null) {
                loading = false
                failed = true
                refresh()
                return@launch
            }
            val savedReviews = runCatching { reviewRepository.list(gameId) }.getOrNull().orEmpty()
            // One stored calibration search decides the main speed; never the last review.
            val storedCalibration = calibration?.let { store ->
                runCatching { store.readNps() }.getOrNull()
            }
            if (this@ReviewViewModel.gameId != gameId) return@launch
            // Opening names by position, off the main thread. A custom start has none.
            val openings = if (loaded.startFen == GameState.START_FEN) {
                OpeningMatcher.byPly(openingBook, loaded.startFen, loaded.uciMoves).orEmpty()
            } else {
                emptyList()
            }
            if (this@ReviewViewModel.gameId != gameId) return@launch
            openingNames = openings
            val board = BoardController(base)
            board.setOrientation(loaded.humanColor ?: Color.WHITE)
            controller = board
            basePgn = saved.pgn
            baseIndex = loaded.moveCount
            baseFen = base.toFen()
            val botName = saved.botId?.let { id -> bots.firstOrNull { it.id == id }?.name }
            exportPgn = GameExport.exportPgn(saved, botName)
            game = loaded
            loading = false
            failed = false
            reviews = savedReviews.toSpeedMap(loaded.moveCount)
            if (storedCalibration != null) calibrationNps = storedCalibration
            mainSpeed = mainReviewSpeed(calibrationNps)
            reviewSpeed = pickSpeed()
            applyReview()
            // A viewed review starts at the first move of the game, or at startPly when asked.
            if (loaded.moveCount > 0 && (reviewPlies.isNotEmpty() || startPly != null)) {
                val target = startPly?.coerceIn(0, loaded.moveCount)
                    ?: 1
                restoreGamePosition(target)
            }
            refresh()
            if (calibration != null && storedCalibration == null) runCalibration()
            if (this@ReviewViewModel.gameId != gameId) return@launch
            startAnalysis()
        }
    }

    // Board input. In a what-if position the board takes no more moves.

    fun onSquareTap(square: Square) {
        if (boardOverride) return
        val current = controller ?: return
        current.tap(square)
        afterBoardInput()
    }

    fun onDrop(from: Square, to: Square) {
        if (boardOverride) return
        val current = controller ?: return
        current.drop(from, to)
        afterBoardInput()
    }

    fun onPromotionChoice(type: PieceType) {
        if (boardOverride) return
        val current = controller ?: return
        current.choosePromotion(type)
        afterBoardInput()
    }

    fun onPromotionCancel() {
        val current = controller ?: return
        current.cancelPromotion()
        refresh()
    }

    /** Turns the board around. The eval bar and the score texts follow the new bottom side. */
    fun flip() {
        val current = controller ?: return
        current.flip()
        refresh()
    }

    /** Shows or hides the first move of the line with [rank] as an arrow on the board. */
    fun onLineClick(rank: Int) {
        selectedRank = if (selectedRank == rank) null else rank
        refresh()
    }

    /**
     * Opens or closes a variation under the main line. The top engine line is shown as an
     * arrow on the board, and a what-if move is shown on the board with its arrow. A variation
     * never opens inside another variation.
     */
    fun onVariationClick(variation: ReviewVariation) {
        if (variation.engine) {
            onLineClick(1)
            return
        }
        val whatIf = whatIfs.getOrNull(variation.whatIfIndex) ?: return
        if (activeWhatIf == whatIf) {
            backToGame()
            return
        }
        if (openWhatIf(whatIf)) startAnalysis()
    }

    /** Closes the open variation: a what-if move leaves the board and its arrow goes away. */
    fun closeVariation() {
        if (boardOverride) {
            backToGame()
        } else if (selectedRank != null) {
            selectedRank = null
            refresh()
        }
    }

    /**
     * Shows a pasted FEN position on the analysis board without saving anything. The game and
     * its saved review stay as they are; Back to game returns to the game position. Returns
     * false when the text is not a position we can play.
     */
    fun pasteFen(text: String): Boolean {
        val current = controller ?: return false
        val state = GameState.fromFen(text) ?: return false
        current.restore(state)
        activeWhatIf = null
        whatIfs = emptyList()
        selectedRank = null
        pastedFen = true
        refresh()
        startAnalysis()
        return true
    }

    /**
     * Shows the game position after [index] half moves and analyses it. A what-if move is
     * left first. The move strip highlights the move at [index] and scrolls to it.
     */
    fun jumpToMove(index: Int) {
        val game = game ?: return
        val target = index.coerceIn(0, game.moveCount)
        if (target == baseIndex && !boardOverride) return
        if (restoreGamePosition(target)) startAnalysis()
    }

    /**
     * Shows the game position after [index] half moves and leaves a what-if move. Returns
     * false when the position cannot be rebuilt.
     */
    private fun restoreGamePosition(index: Int): Boolean {
        val game = game ?: return false
        val pgn = basePgn ?: return false
        val current = controller ?: return false
        val target = index.coerceIn(0, game.moveCount)
        if (target == baseIndex && !boardOverride) return true
        val state = stateAt(pgn, game.moveCount, target) ?: return false
        current.restore(state)
        baseIndex = target
        baseFen = state.toFen()
        activeWhatIf = null
        pastedFen = false
        whatIfs = emptyList()
        return true
    }

    /** Leaves the what-if or pasted-FEN position and analyses the game position again. */
    fun backToGame() {
        if (!boardOverride) return
        val fen = baseFen ?: return
        val current = controller ?: return
        val base = GameState.fromFen(fen) ?: return
        current.restore(base)
        activeWhatIf = null
        pastedFen = false
        startAnalysis()
    }

    /**
     * The main Review game button: runs the main speed (Normal, or Quick on a slow phone),
     * or shows that saved review when it is already complete. The Deep check button uses
     * [deepCheck].
     */
    fun reviewMain() = startAtSpeed(mainSpeed)

    /** The smaller Deep check button. Deep is never picked by the app itself. */
    fun deepCheck() = startAtSpeed(ReviewSpeed.DEEP)

    /** Runs [speed], or shows its saved review when it is already complete. */
    private fun startAtSpeed(speed: ReviewSpeed) {
        if (reviewRunning) return
        val moves = game?.moveCount ?: 0
        val saved = reviews[speed]
        if (saved != null && saved.completed && saved.pliesDone >= moves) {
            selectSpeed(speed)
            return
        }
        if (reviewSpeed != speed) {
            reviewSpeed = speed
            applyReview()
            refresh()
        }
        startReview()
    }

    /**
     * Shows the saved review of [speed] from the first move, or makes it the target of the
     * next run. Ignored while a run is on. The screen calls this only to show a saved review.
     */
    fun selectSpeed(speed: ReviewSpeed) {
        if (reviewRunning || reviewSpeed == speed) return
        reviewSpeed = speed
        applyReview()
        if (reviews.containsKey(speed)) {
            val before = baseIndex
            val wasOther = boardOverride
            restoreGamePosition(1)
            if (baseIndex != before || wasOther) startAnalysis() else refresh()
        } else {
            refresh()
        }
    }

    /**
     * Starts the game review, or continues a cancelled one from its saved plies.
     * Does nothing when the review is already done or running.
     */
    fun startReview() {
        val game = game ?: return
        val pgn = basePgn ?: return
        if (reviewRunning || reviewCompleted) return
        val runId = ++reviewRunId
        val oldAnalysis = analysisJob
        analysisJob = null
        analysisRunId++
        oldAnalysis?.cancel()
        busy = false
        reviewFailed = false
        reportText = null
        if (reportEnvironment != null) {
            if (timingTracker == null) {
                // New run. A resume after the background keeps the old tracker and its times.
                val positions = reviewPositions(pgn)?.let { it.moveCount + 1 } ?: 0
                timingTracker = ReviewTimingTracker(positions, reviewSpeed.moveTimeMs, clockNanos)
                reportSpeed = reviewSpeed
                reportThreads = engineOptions.threads
            }
            if (stallMonitor == null) stallMonitor = newStallMonitor().also { it.start() }
        }
        reviewRunning = true
        resumeReviewOnForeground = false
        refresh()
        reviewJob = scope.launch {
            val manager = ensureEngine()
            if (manager == null) {
                if (runId == reviewRunId) {
                    reviewRunning = false
                    reviewJob = null
                    reviewFailed = true
                    finishReport(STATUS_FAILED, null, "The engine could not start.")
                    refresh()
                    if (!backgrounded && this@ReviewViewModel.game != null) startAnalysis()
                }
                return@launch
            }
            var runError: String? = null
            try {
                // A review uses more threads than play; the old thread count comes back after.
                // A failure to set the threads is not fatal: the engine then keeps its threads.
                val threads = EngineMemory.reviewThreads(cores)
                withContext(NonCancellable) {
                    runCatching { manager.setThreads(threads) }.onSuccess { reportThreads = threads }
                }
                val runner = ReviewRunner(manager, reviewRepository, logger, clockNanos)
                val speed = reviewSpeed
                runner.run(game.gameId, pgn, speed, timingTracker) { done, total, _ ->
                    if (runId != reviewRunId) return@run
                    reviewDone = done
                    reviewTotal = total
                    refresh()
                }
                if (runId == reviewRunId) {
                    reviewCompleted = true
                    reviewDone = game.moveCount
                    reviewTotal = game.moveCount
                    // A finished review shows the game from the first move.
                    if (game.moveCount > 0) restoreGamePosition(1)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (runId == reviewRunId) reviewFailed = true
                runError = e.message
            } finally {
                withContext(NonCancellable) {
                    runCatching { manager.setThreads(engineOptions.threads) }
                }
                if (runId == reviewRunId) {
                    reviewRunning = false
                    reviewJob = null
                    finishReport(if (reviewFailed) STATUS_FAILED else STATUS_DONE, manager, runError)
                    loadReviews()
                    refresh()
                    if (!backgrounded && this@ReviewViewModel.game != null) startAnalysis()
                }
            }
        }
    }

    /** Stops the review run. The plies done so far stay saved for a later resume. */
    fun cancelReview() {
        if (!reviewRunning) return
        cancelReviewRun()
        resumeReviewOnForeground = false
        refresh()
        if (!backgrounded && game != null) {
            scope.launch {
                finishReport(STATUS_CANCELLED, engine)
                loadReviews()
                refresh()
                startAnalysis()
            }
        }
    }

    /** Stops the review run and the engine when the app goes to the background. */
    fun onAppBackgrounded() {
        backgrounded = true
        val runningReview = reviewJob
        val wasReviewRunning = reviewRunning
        resumeReviewOnForeground = wasReviewRunning
        if (wasReviewRunning) {
            // The run pauses: its time counts only while the app is in front.
            timingTracker?.pause()
            timingTracker?.addStallSummary(stopStallMonitor())
            cancelReviewRun()
        }
        analysisRunId++
        val analysis = analysisJob
        analysisJob = null
        analysis?.cancel()
        busy = false
        refresh()
        stopEngine(runningReview, analysis)
    }

    /** Comes back from the background: resumes the review run if it was on, else analyses. */
    fun onAppForegrounded() {
        if (!backgrounded) return
        backgrounded = false
        if (game == null) return
        if (resumeReviewOnForeground) {
            resumeReviewOnForeground = false
            timingTracker?.resume()
            startReview()
        } else {
            refresh()
            startAnalysis()
        }
    }

    /** Clears the screen before leaving it and stops the engine. */
    fun close() {
        gameId = null
        analysisRunId++
        reviewRunId++
        val analysis = analysisJob
        analysisJob = null
        analysis?.cancel()
        val review = reviewJob
        reviewJob = null
        review?.cancel()
        loading = false
        failed = false
        game = null
        controller = null
        basePgn = null
        baseIndex = 0
        baseFen = null
        activeWhatIf = null
        pastedFen = false
        exportPgn = null
        whatIfs = emptyList()
        backgrounded = false
        resumeReviewOnForeground = false
        timingTracker = null
        stopStallMonitor()
        openingNames = emptyList()
        clearAnalysis()
        clearReview()
        busy = false
        refresh()
        stopEngine(review, analysis)
    }

    /** Frees the view model for good. */
    fun closeAll() {
        close()
        scope.cancel()
    }

    private fun afterBoardInput() {
        val current = controller ?: return
        val played = current.takeLastResult() as? MoveResult.Played
        if (played == null) {
            refresh()
            return
        }
        // The played move is the last move of the board history at the shown game position.
        val uci = current.game.uciHistory.lastOrNull()
        val san = current.game.moveHistory.lastOrNull()
        if (uci != null && san != null) {
            val whatIf = WhatIf(startIndex = baseIndex, uci = uci, san = san)
            whatIfs = whatIfs.filterNot { it.startIndex == baseIndex && it.uci == uci } + whatIf
            activeWhatIf = whatIf
        }
        startAnalysis()
    }

    /** Shows [whatIf] on the board from the game position it starts at. */
    private fun openWhatIf(whatIf: WhatIf): Boolean {
        val game = game ?: return false
        val pgn = basePgn ?: return false
        val current = controller ?: return false
        if (whatIf.startIndex != baseIndex) return false
        val state = stateAt(pgn, game.moveCount, baseIndex) ?: return false
        if (state.makeMoveUci(whatIf.uci) !is MoveResult.Played) return false
        current.restore(state)
        activeWhatIf = whatIf
        return true
    }

    /** The small variations under the main line: the top engine line or the what-if moves. */
    private fun buildVariations(ordered: List<AnalysisLine>): List<ReviewVariation> {
        val variations = mutableListOf<ReviewVariation>()
        // Inside a what-if or a pasted FEN the engine lines belong to that position: they are
        // not a second level of the game.
        if (!boardOverride) {
            val top = ordered.firstOrNull { it.rank == 1 }
            val fen = baseFen
            if (top != null && fen != null && top.pv.isNotEmpty()) {
                val sans = variationSans(fen, top.pv)
                if (sans.isNotEmpty()) {
                    variations += ReviewVariation(
                        engine = true,
                        sans = sans,
                        startIndex = baseIndex,
                        firstMove = top.pv.first(),
                        open = selectedRank == top.rank,
                        truncated = top.pv.size > sans.size,
                    )
                }
            }
        }
        whatIfs.forEachIndexed { index, whatIf ->
            variations += ReviewVariation(
                engine = false,
                sans = listOf(whatIf.san),
                startIndex = whatIf.startIndex,
                firstMove = whatIf.uci,
                open = activeWhatIf == whatIf,
                whatIfIndex = index,
            )
        }
        return variations
    }

    private fun clearAnalysis() {
        lines = emptyList()
        selectedRank = null
        analysisFailed = false
        flag = PositionFlag.NONE
    }

    private fun clearReview() {
        mainSpeed = mainReviewSpeed(calibrationNps)
        reviewSpeed = mainSpeed
        reviewRunning = false
        reviewCompleted = false
        reviewDone = 0
        reviewTotal = 0
        reviewFailed = false
        backgrounded = false
        resumeReviewOnForeground = false
        reportText = null
        reviewPlies = emptyMap()
        reviews = emptyMap()
        whatIfs = emptyList()
        activeWhatIf = null
    }

    /** Reads the saved reviews of the game again, so done speeds and labels are up to date. */
    private suspend fun loadReviews() {
        val id = gameId ?: return
        val count = game?.moveCount ?: return
        val stored = runCatching { reviewRepository.list(id) }.getOrNull()
        if (gameId != id) return
        if (stored != null) reviews = stored.toSpeedMap(count)
        applyReview()
    }

    /** The saved reviews of the game by speed; reviews of another game length are left out. */
    private fun List<GameReview>.toSpeedMap(moveCount: Int): Map<ReviewSpeed, GameReview> {
        val map = mutableMapOf<ReviewSpeed, GameReview>()
        for (review in this) {
            val speed = ReviewSpeed.fromStored(review.speed) ?: continue
            if (review.moveCount != moveCount) continue
            map[speed] = review
        }
        return map
    }

    /** The speed to show on open: the deepest saved review, else the main speed. */
    private fun pickSpeed(): ReviewSpeed = deepestSavedSpeed(reviews.keys) ?: mainSpeed

    /**
     * The one fixed short calibration search. It runs only when no result is stored, and its
     * nodes per second are stored. A slow phone gets Quick for the main Review game button.
     */
    private suspend fun runCalibration() {
        val store = calibration ?: return
        if (backgrounded) return
        val manager = ensureEngine() ?: return
        val result = runCatching {
            reviewSearch(manager, GameState.START_FEN, CALIBRATION_LIMITS, clockNanos)
        }.getOrNull() ?: return
        val nps = result.nodesPerSecond
        if (nps <= 0L) return
        calibrationNps = nps
        runCatching { store.writeNps(nps) }
        mainSpeed = mainReviewSpeed(nps)
        if (!reviews.containsKey(reviewSpeed)) {
            reviewSpeed = pickSpeed()
            applyReview()
        }
        refresh()
    }

    /** Shows the saved review of the chosen speed: its plies, progress and done state. */
    private fun applyReview() {
        val moveCount = game?.moveCount ?: 0
        val stored = reviews[reviewSpeed]
        reviewTotal = moveCount
        reviewDone = stored?.pliesDone?.coerceIn(0, moveCount) ?: 0
        reviewCompleted = stored != null && stored.completed && stored.pliesDone >= moveCount
        reviewPlies = stored?.plies?.associateBy { it.ply }.orEmpty()
    }

    /** Stops a running review job without touching the screen state. */
    private fun cancelReviewRun() {
        reviewRunId++
        val job = reviewJob
        reviewJob = null
        job?.cancel()
        reviewRunning = false
    }

    /** Searches the position on the board with up to three lines. Waits during a review run. */
    private fun startAnalysis() {
        if (reviewRunning || backgrounded) return
        val current = controller ?: return
        val fen = current.game.toFen()
        val previousJob = analysisJob
        previousJob?.cancel()
        val runId = ++analysisRunId
        clearAnalysis()
        busy = true
        refresh()
        analysisJob = scope.launch {
            val manager = ensureEngine()
            if (manager == null) {
                if (runId == analysisRunId) {
                    busy = false
                    analysisFailed = true
                    refresh()
                }
                return@launch
            }
            try {
                val request = AnalysisRequest(
                    fen = fen,
                    limits = SearchLimits(depth = ANALYSIS_DEPTH),
                    lines = MAX_LINES,
                )
                manager.analyzePosition(request).collect { update ->
                    if (runId != analysisRunId) return@collect
                    onAnalysisUpdate(update)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (runId == analysisRunId) {
                    busy = false
                    analysisFailed = true
                    refresh()
                }
            }
        }
    }

    private fun onAnalysisUpdate(update: AnalysisUpdate) {
        when (update) {
            is AnalysisUpdate.Progress -> {
                lines = update.lines
                busy = true
            }

            is AnalysisUpdate.Done -> {
                lines = update.lines
                flag = update.flag
                busy = false
            }

            is AnalysisUpdate.Failed -> {
                lines = emptyList()
                busy = false
                analysisFailed = true
            }
        }
        refresh()
    }

    /** Rebuilds the position after [index] half moves from the saved PGN. */
    private fun stateAt(pgn: String, totalMoves: Int, index: Int): GameState? {
        val state = GameState.fromPgn(pgn) ?: return null
        repeat(totalMoves - index) {
            state.undo() ?: return null
        }
        return state
    }

    /** Starts the engine once; later analyses reuse it while it runs. */
    private suspend fun ensureEngine(): EngineManager? = engineLock.withLock {
        // The app is in the background: no engine may start until it comes back.
        if (backgrounded) return@withLock null
        val existing = engine
        if (existing != null && existing.isRunning) return@withLock existing
        if (existing != null) {
            engine = null
            runCatching { existing.stop() }
        }
        val created = try {
            createEngine()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return@withLock null
        }
        try {
            created.start()
            engine = created
            runCatching { created.applyOptions(engineOptions) }
            created
        } catch (e: CancellationException) {
            engine = null
            runCatching { created.stop() }
            throw e
        } catch (e: Exception) {
            engine = null
            runCatching { created.stop() }
            null
        }
    }

    /** Waits for cancelled searches to end, then stops the engine. */
    private fun stopEngine(vararg analysedJobs: Job?) {
        val cleanup = CoroutineScope(SupervisorJob() + cleanupDispatcher)
        cleanup.launch {
            val manager = engineLock.withLock {
                val current = engine
                engine = null
                current
            }
            for (job in analysedJobs) {
                try {
                    job?.join()
                } catch (e: CancellationException) {
                    throw e
                }
            }
            if (manager != null) runCatching { manager.stop() }
        }
    }

    private fun refresh() {
        val snapshot = controller?.uiState() ?: game?.board
        val ordered = lines.sortedBy { it.rank }
        val orientation = snapshot?.orientation ?: Color.WHITE
        val best = ordered.firstOrNull { it.rank == 1 } ?: ordered.firstOrNull()
        val shownPly = if (!boardOverride && baseIndex > 0) reviewPlies[baseIndex] else null
        val verdict = shownPly?.let(::verdictOf)
        val bestArrow = if (!boardOverride) bestMoveArrow(shownPly, verdict) else null
        val moveCount = game?.moveCount ?: 0
        val verdicts = if (moveCount > 0) {
            (1..moveCount).map { ply -> reviewPlies[ply]?.let(::verdictOf) }
        } else {
            emptyList()
        }
        val reviewed = reviewPlies.values.sortedBy { it.ply }
        val graph = if (moveCount > 0 && reviewed.isNotEmpty()) {
            buildEvalGraph(reviewed, verdicts, moveCount)
        } else {
            null
        }
        val whiteWinPercent = graph?.points?.map { it.whiteWin * 100.0 }.orEmpty()
        val accuracy = accuracyOf(verdicts, whiteWinPercent)
        val keyMoments = keyMomentsOf(verdicts)
        val variations = buildVariations(ordered)
        val variationArrow = activeWhatIf?.let { arrowFor(it.uci, ArrowStyle.ALTERNATIVE) }
        val completedSpeeds = reviews
            .filter { (_, review) -> review.completed && review.pliesDone >= moveCount }
            .keys
        _uiState.value = ReviewUiState(
            loading = loading,
            failed = failed,
            game = game,
            board = snapshot,
            opening = if (!pastedFen && !inVariation) openingNames.getOrNull(baseIndex) else null,
            currentIndex = baseIndex,
            inVariation = inVariation,
            pastedFen = pastedFen,
            exportPgn = exportPgn,
            boardFen = controller?.game?.toFen(),
            moveLabel = verdict?.label,
            moveLoss = verdict?.lossPercent,
            moveEval = shownPly?.scoreAfter?.toAnalysisScore(),
            moveVerdicts = verdicts,
            accuracy = accuracy,
            evalGraph = graph,
            keyMoments = keyMoments,
            variations = variations,
            lines = ordered,
            selectedRank = selectedRank,
            arrows = arrowsFor(selectedRank, ordered) + listOfNotNull(bestArrow, variationArrow),
            eval = evalDisplay(best?.score, orientation),
            evalScore = best?.score,
            busy = busy,
            analysisFailed = analysisFailed,
            flag = flag,
            reviewSpeed = reviewSpeed,
            mainSpeed = mainSpeed,
            reviewCompletedSpeeds = completedSpeeds,
            reviewRunning = reviewRunning,
            reviewCompleted = reviewCompleted,
            reviewDone = reviewDone,
            reviewTotal = reviewTotal,
            reviewFailed = reviewFailed,
            keepScreenOn = reviewRunning,
            reviewReport = reportText,
        )
    }

    /** Builds the debug timing report of the run from the tracker; does nothing in release. */
    private fun finishReport(status: String, manager: EngineManager?, error: String? = null) {
        val env = reportEnvironment ?: return
        val tracker = timingTracker ?: return
        timingTracker = null
        tracker.addStallSummary(stopStallMonitor())
        val memory = runCatching { engineMemoryReader(manager?.pid) }.getOrNull()
        reportText = tracker.finish().toText(
            environment = env,
            speed = reportSpeed,
            threads = reportThreads,
            hashMb = engineOptions.hashMb,
            benchmark = false,
            status = status,
            error = error,
            engineMemoryBytes = memory,
            aliveEngines = EngineProcessCounter.count,
        )
    }

    /** Stops the stall monitor of the run and returns its stalls. */
    private fun stopStallMonitor(): StallSummary {
        val monitor = stallMonitor ?: return StallSummary()
        stallMonitor = null
        return runCatching { monitor.stop() }.getOrDefault(StallSummary())
    }

    /** The arrow of the first move of the selected line. */
    private fun arrowsFor(rank: Int?, ordered: List<AnalysisLine>): List<BoardArrow> {
        if (rank == null) return emptyList()
        val line = ordered.firstOrNull { it.rank == rank } ?: return emptyList()
        return listOfNotNull(arrowFor(line.firstMove, ArrowStyle.ALTERNATIVE))
    }

    /** The label and loss of one saved ply, or null when it cannot be labelled. */
    private fun verdictOf(ply: ReviewPly): MoveVerdict? =
        classifyMove(ply.ply, ply.playedMove, ply.bestMove, ply.scoreBefore, ply.scoreAfter)

    /** The best-move arrow after a Mistake or Blunder, from the position before the move. */
    private fun bestMoveArrow(ply: ReviewPly?, verdict: MoveVerdict?): BoardArrow? {
        if (ply == null || verdict == null || !verdict.label.showsBestMove) return null
        val best = ply.bestMove ?: return null
        return arrowFor(best, ArrowStyle.HINT)
    }

    private fun arrowFor(uci: String, style: ArrowStyle): BoardArrow? {
        val from = Square.of(uci.take(2)) ?: return null
        val to = Square.of(uci.drop(2).take(2)) ?: return null
        if (from == to) return null
        return BoardArrow(from = from, to = to, style = style)
    }

    /** One what-if move the user played at the game position after [startIndex] moves. */
    private data class WhatIf(val startIndex: Int, val uci: String, val san: String)

    private companion object {
        const val ANALYSIS_DEPTH = 12
        const val MAX_LINES = AnalysisRequest.MAX_LINES
        const val STATUS_DONE = "done"
        const val STATUS_CANCELLED = "cancelled"
        const val STATUS_FAILED = "failed"
    }
}
