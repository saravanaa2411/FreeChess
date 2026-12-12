package io.github.saravanaa2411.chessteacher.feature.play

import io.github.saravanaa2411.chessteacher.core.chess.Color
import io.github.saravanaa2411.chessteacher.core.chess.GameResult
import io.github.saravanaa2411.chessteacher.core.chess.GameState
import io.github.saravanaa2411.chessteacher.core.chess.Move
import io.github.saravanaa2411.chessteacher.core.chess.MoveResult
import io.github.saravanaa2411.chessteacher.core.chess.PieceType
import io.github.saravanaa2411.chessteacher.core.chess.Square
import io.github.saravanaa2411.chessteacher.core.data.game.GameOutcome
import io.github.saravanaa2411.chessteacher.core.data.game.GameRecord
import io.github.saravanaa2411.chessteacher.core.data.game.GameRepository
import io.github.saravanaa2411.chessteacher.core.data.game.SavedGame
import io.github.saravanaa2411.chessteacher.core.engine.BestMoveResult
import io.github.saravanaa2411.chessteacher.core.engine.EngineManager
import io.github.saravanaa2411.chessteacher.core.engine.LevelMapping
import io.github.saravanaa2411.chessteacher.core.engine.LevelSettings
import io.github.saravanaa2411.chessteacher.core.engine.SearchLimits
import io.github.saravanaa2411.chessteacher.core.engine.uci.UciInfo
import io.github.saravanaa2411.chessteacher.ui.board.BoardController
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import kotlin.random.Random

/**
 * One game of the human against Stockfish.
 *
 * The class has no Android dependencies, so it is easy to test. The screen collects [uiState].
 * Engine work and saving run on [dispatcher], never on the caller's thread.
 *
 * Lifecycle: [startSession] when the screen opens, [stopSession] when it is left, and [close]
 * when the view model goes away. Every path that stops the engine cancels the running search
 * first.
 *
 * Saving: the game is stored after every move, after an undo, on resign and when it is replaced
 * by a new game. Saves of one game are chained, so they land in the order they were made. A late
 * save of an old game is dropped, so it cannot overwrite the next game.
 */
class PlayViewModel(
    private val createEngine: () -> EngineManager,
    private val repository: GameRepository,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val random: Random = Random.Default,
    private val clock: () -> Long = System::currentTimeMillis,
) {

    private val controller = BoardController()
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private val saveMutex = Mutex()

    // The fields come first: the first snapshot below reads them.
    private var engine: EngineManager? = null
    private var startJob: Job? = null
    private var searchJob: Job? = null
    private var engineReady = false
    private var engineError: String? = null
    private var thinking = false
    /** Bumped for every search, so a cancelled search cannot change the game any more. */
    private var searchToken = 0
    private var gameStarted = false
    private var resigned = false
    private var humanColor = Color.WHITE
    private var level = LevelMapping.DEFAULT_LEVEL
    private var setup = GameSetup()

    /** The saved game: its row, when it started, and a token that drops late saves. */
    private var savedGameId: Long? = null
    private var startedAt = 0L
    private var gameToken = 0
    private var resumeGame: SavedGame? = null
    private var loadedSavedGame = false
    private var saveError: String? = null

    /** The engine settings already sent to the engine, so they are sent only when they change. */
    private var appliedSettings: LevelSettings? = null

    private val _uiState = MutableStateFlow(snapshot())
    val uiState: StateFlow<PlayUiState> = _uiState.asStateFlow()

    // The start dialog and the resume prompt.

    fun onColorChoice(choice: ColorChoice) {
        if (gameStarted) return
        setup = setup.copy(colorChoice = choice)
        refresh()
    }

    fun onLevelChange(newLevel: Int) {
        if (gameStarted) return
        setup = setup.withLevel(newLevel)
        refresh()
    }

    /** Starts the game with the color and level of the dialog. The engine moves first when needed. */
    fun startGame() {
        humanColor = setup.colorChoice.resolve(random)
        level = setup.level
        gameStarted = true
        resigned = false
        engineError = null
        saveError = null
        startedAt = clock()
        savedGameId = null
        resumeGame = null
        gameToken++
        controller.newGame()
        controller.setOrientation(humanColor)
        refresh()
        maybeEngineTurn()
    }

    /** Asks for the color and the level again. The engine keeps running. */
    fun newGame() {
        cancelSearch()
        val leaving = if (gameStarted && (savedGameId != null || controller.game.moveHistory.isNotEmpty())) {
            currentRecord(abandonedOutcome()) to savedGameId
        } else {
            null
        }
        gameToken++
        gameStarted = false
        resigned = false
        savedGameId = null
        startedAt = 0L
        resumeGame = null
        controller.newGame()
        leaving?.let { (record, id) -> persist(record, id) }
        refresh()
    }

    /** Looks for an unfinished game once. The screen shows a resume prompt when there is one. */
    fun loadSavedGame() {
        if (loadedSavedGame) return
        loadedSavedGame = true
        scope.launch {
            val saved = runCatching { repository.unfinished() }.getOrNull() ?: return@launch
            if (gameStarted) return@launch
            if (saved.moveCount == 0) {
                // A game with no moves has nothing to resume.
                runCatching { repository.delete(saved.id) }
                return@launch
            }
            resumeGame = saved
            refresh()
        }
    }

    /** Resumes the saved game: position, moves, color and level. The engine starts again. */
    fun resumeSavedGame() {
        val saved = resumeGame ?: return
        resumeGame = null
        val game = GameState.fromPgn(saved.pgn)
        if (game == null) {
            refresh()
            deleteLater(saved.id)
            return
        }
        controller.restore(game)
        controller.setOrientation(saved.humanColor)
        humanColor = saved.humanColor
        level = saved.level
        setup = GameSetup(
            colorChoice = if (saved.humanColor == Color.WHITE) ColorChoice.WHITE else ColorChoice.BLACK,
            level = saved.level,
        )
        savedGameId = saved.id
        startedAt = saved.startedAt
        gameStarted = true
        resigned = false
        engineError = null
        saveError = null
        gameToken++
        refresh()
        startSession()
        autosave()
    }

    /** Answers the resume prompt with "New game". The old game is kept and marked abandoned. */
    fun discardSavedGame() {
        val saved = resumeGame ?: return
        resumeGame = null
        refresh()
        persist(
            GameRecord(
                startedAt = saved.startedAt,
                pgn = saved.pgn,
                fen = saved.fen,
                humanColor = saved.humanColor,
                level = saved.level,
                outcome = GameOutcome.ABANDONED,
                title = saved.title,
            ),
            saved.id,
        )
    }

    // The engine session.

    /** Starts the engine on a background thread. Safe to call more than once. */
    fun startSession() {
        if (engine != null || startJob?.isActive == true) {
            maybeEngineTurn()
            return
        }
        val manager = try {
            createEngine()
        } catch (e: Exception) {
            engineError = e.message ?: "Cannot start the engine."
            refresh()
            return
        }
        engine = manager
        engineError = null
        appliedSettings = null
        startJob = scope.launch {
            try {
                manager.start()
                engineReady = true
                engineError = null
                refresh()
                maybeEngineTurn()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                engineReady = false
                engine = null
                engineError = e.message ?: "The engine did not start."
                refresh()
            }
        }
    }

    /** Stops the engine after cancelling its search. The session can start again later. */
    fun stopSession() {
        cancelSearch()
        startJob?.cancel()
        startJob = null
        val manager = engine ?: return
        engine = null
        engineReady = false
        appliedSettings = null
        refresh()
        stopEngineLater(manager)
    }

    /** Tries again after an engine failure. */
    fun retryEngine() {
        stopSession()
        engineError = null
        engineReady = false
        refresh()
        startSession()
    }

    /** Frees everything. Call this when the view model is cleared. */
    fun close() {
        cancelSearch()
        startJob?.cancel()
        startJob = null
        val manager = engine
        engine = null
        engineReady = false
        appliedSettings = null
        scope.cancel()
        refresh()
        if (manager != null) stopEngineLater(manager)
    }

    // Board input. These are ignored while the engine thinks or when it is not the human's turn.

    fun onSquareTap(square: Square) {
        if (!canHumanMove()) return
        controller.tap(square)
        afterHumanAction()
    }

    fun onDrop(from: Square, to: Square) {
        if (!canHumanMove()) return
        controller.drop(from, to)
        afterHumanAction()
    }

    fun onPromotionChoice(type: PieceType) {
        if (!canHumanMove()) return
        controller.choosePromotion(type)
        afterHumanAction()
    }

    fun onPromotionCancel() {
        if (resigned) return
        controller.cancelPromotion()
        refresh()
    }

    // Game commands.

    /**
     * Takes back the last move of the engine and the last move of the human. When the engine
     * has not answered yet, it takes back only the human's move.
     */
    fun undo() {
        if (!gameStarted || resigned) return
        cancelSearch()
        if (!humanHasMoved()) {
            refresh()
            return
        }
        if (controller.game.sideToMove == humanColor) controller.undo()
        controller.undo()
        refresh()
        autosave()
    }

    fun resign() {
        if (!gameStarted || resigned || controller.game.result.isOver) return
        cancelSearch()
        resigned = true
        refresh()
        autosave()
    }

    fun flip() {
        controller.flip()
        refresh()
    }

    private fun canHumanMove(): Boolean =
        gameStarted &&
            !thinking &&
            !resigned &&
            engineError == null &&
            !controller.game.result.isOver &&
            controller.game.sideToMove == humanColor

    private fun afterHumanAction() {
        refresh()
        if (resigned) return
        // A tap that only selects a piece changes nothing, so there is nothing to save.
        if (controller.game.moveHistory.isNotEmpty()) autosave()
        if (controller.game.result.isOver) return
        maybeEngineTurn()
    }

    private fun humanHasMoved(): Boolean {
        val moves = controller.game.moveHistory.size
        return if (humanColor == Color.WHITE) moves > 0 else moves >= 2
    }

    // The engine turn.

    /** Starts the engine move when it is the engine's turn and the engine is ready. */
    private fun maybeEngineTurn() {
        if (!gameStarted || resigned || thinking || engineError != null) return
        if (!engineReady || engine == null) return
        if (controller.game.result.isOver) return
        if (controller.game.sideToMove == humanColor) return
        engineTurn()
    }

    private fun engineTurn() {
        val manager = engine ?: return
        val settings = LevelMapping.settingsFor(level)
        val fen = controller.game.toFen()
        thinking = true
        searchToken++
        val token = searchToken
        refresh()
        searchJob = scope.launch {
            var failure: String? = null
            try {
                applyStrength(manager, settings)
                when (val result = askForMove(manager, fen, settings)) {
                    // A cancelled search may still bring a move back. Drop it.
                    is BestMoveResult.Move -> if (token == searchToken) playEngineMove(result.move)
                    BestMoveResult.NoMove -> Unit
                    is BestMoveResult.Failure -> failure = result.message
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failure = e.message ?: "The engine failed."
            } finally {
                if (token == searchToken) {
                    thinking = false
                    if (failure != null) engineError = failure
                    refresh()
                }
            }
        }
    }

    /** Sends the strength settings of this level, once. */
    private suspend fun applyStrength(manager: EngineManager, settings: LevelSettings) {
        if (appliedSettings == settings) return
        when {
            settings.usesEloLimit -> manager.setStrength(settings.eloLimit)
            settings.fullStrength -> manager.setStrength(null)
            else -> {
                manager.setStrength(null)
                manager.setOption(SKILL_LEVEL_OPTION, settings.skillLevel?.toString())
            }
        }
        appliedSettings = settings
    }

    /** One engine search for the position [fen]. */
    private suspend fun askForMove(
        manager: EngineManager,
        fen: String,
        settings: LevelSettings,
    ): BestMoveResult {
        if (!settings.picksWeakerMove) {
            return manager.bestMove(fen, SearchLimits(moveTimeMs = settings.moveTimeMs))
        }
        val lines = collectFor(manager, fen, settings)
        val candidates = candidateMoves(lines)
        if (candidates.isEmpty()) return BestMoveResult.Failure("The engine gave no move.")
        val index = LevelMapping.pickCandidateIndex(settings, candidates.size, random)
        return BestMoveResult.Move(candidates[index], null)
    }

    /**
     * Collects the top lines for a short time. The time limit is the move time, so a weak
     * level never thinks long. When the time is up the manager stops the search itself.
     */
    private suspend fun collectFor(
        manager: EngineManager,
        fen: String,
        settings: LevelSettings,
    ): List<UciInfo> {
        val lines = mutableListOf<UciInfo>()
        try {
            withTimeout(settings.moveTimeMs) {
                manager.analyze(fen, depth = WEAK_SEARCH_DEPTH, multiPv = settings.multiPv)
                    .collect { lines += it }
            }
        } catch (e: TimeoutCancellationException) {
            // The time is up. Keep the lines we have.
        }
        return lines
    }

    /** The first move of the last line of each MultiPV index, best first. */
    private fun candidateMoves(lines: List<UciInfo>): List<String> {
        val byIndex = sortedMapOf<Int, String>()
        for (line in lines) {
            val move = line.pv.firstOrNull() ?: continue
            byIndex[line.multipv ?: 1] = move
        }
        return byIndex.values.toList()
    }

    private fun playEngineMove(uci: String) {
        val move = parseUci(uci)
        if (move == null) {
            engineError = "The engine sent a move we cannot read: $uci"
            return
        }
        val result = controller.playMove(move)
        if (result is MoveResult.Illegal) {
            engineError = "The engine sent a move that is not legal: $uci"
            return
        }
        autosave()
    }

    private fun parseUci(uci: String): Move? {
        val text = uci.trim().lowercase()
        if (text.length !in 4..5) return null
        val from = Square.of(text.substring(0, 2)) ?: return null
        val to = Square.of(text.substring(2, 4)) ?: return null
        val promotion = if (text.length == 5) {
            PieceType.fromLetter(text[4]) ?: return null
        } else {
            null
        }
        return Move(from, to, promotion)
    }

    private fun cancelSearch() {
        searchToken++
        searchJob?.cancel()
        searchJob = null
        thinking = false
    }

    /** Stops the engine on a scope of its own, so a closing view model still frees the process. */
    private fun stopEngineLater(manager: EngineManager) {
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            runCatching { manager.stop() }
        }
    }

    // Saving.

    /** The game as it is now, with [outcome] as its result. */
    private fun currentRecord(outcome: GameOutcome): GameRecord = GameRecord(
        startedAt = startedAt,
        pgn = controller.game.toPgn(mapOf("Result" to outcome.pgnToken)),
        fen = controller.game.toFen(),
        humanColor = humanColor,
        level = level,
        outcome = outcome,
    )

    /** The result of the game now: a finish, or "abandoned" for a game that is left. */
    private fun abandonedOutcome(): GameOutcome =
        if (resigned || controller.game.result.isOver) outcomeOf() else GameOutcome.ABANDONED

    private fun outcomeOf(): GameOutcome = when {
        resigned -> GameOutcome.ONGOING.afterResign(humanColor)
        else -> when (val result = controller.game.result) {
            GameResult.WhiteWins -> GameOutcome.WHITE_WINS
            GameResult.BlackWins -> GameOutcome.BLACK_WINS
            is GameResult.Draw -> GameOutcome.DRAW
            GameResult.Ongoing -> GameOutcome.ONGOING
        }
    }

    /** Saves the game after a change. A save that comes too late for its game is dropped. */
    private fun autosave() {
        if (!gameStarted) return
        val token = gameToken
        val record = currentRecord(outcomeOf())
        scope.launch {
            saveMutex.withLock {
                if (token != gameToken) return@withLock
                val id = savedGameId
                val saved = runCatching { repository.save(id, record) }.getOrNull()
                if (saved == null) {
                    saveError = SAVE_FAILED
                    refresh()
                    return@withLock
                }
                if (id == null && savedGameId == null) savedGameId = saved
                if (saveError != null) {
                    saveError = null
                    refresh()
                }
            }
        }
    }

    /** Saves one record, also when its game is no longer the current one. */
    private fun persist(record: GameRecord, id: Long?) {
        scope.launch {
            saveMutex.withLock {
                if (runCatching { repository.save(id, record) }.isFailure) {
                    saveError = SAVE_FAILED
                    refresh()
                }
            }
        }
    }

    private fun deleteLater(id: Long) {
        scope.launch { runCatching { repository.delete(id) } }
    }

    private fun refresh() {
        _uiState.value = snapshot()
    }

    private fun snapshot(): PlayUiState = PlayUiState(
        board = controller.uiState(),
        moveHistory = controller.game.moveHistory,
        result = gameResult(),
        canUndo = gameStarted && !resigned && humanHasMoved(),
        setup = setup,
        gameStarted = gameStarted,
        resumeGame = resumeGame,
        humanColor = humanColor,
        level = level,
        thinking = thinking,
        engineReady = engineReady,
        engineError = engineError,
        resigned = resigned,
        saveError = saveError,
    )

    /** The rules result, or the loss of a human who resigned. */
    private fun gameResult(): GameResult {
        if (!resigned) return controller.game.result
        return if (humanColor == Color.WHITE) GameResult.BlackWins else GameResult.WhiteWins
    }

    private companion object {
        const val SKILL_LEVEL_OPTION = "Skill Level"

        /** The weak levels are stopped by time, so the depth is only a safety cap. */
        const val WEAK_SEARCH_DEPTH = 64

        const val SAVE_FAILED = "The game could not be saved."
    }
}
