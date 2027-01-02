package io.github.saravanaa2411.kuttyknight.feature.play

import io.github.saravanaa2411.kuttyknight.core.chess.Color
import io.github.saravanaa2411.kuttyknight.core.chess.GameResult
import io.github.saravanaa2411.kuttyknight.core.chess.GameState
import io.github.saravanaa2411.kuttyknight.core.chess.Move
import io.github.saravanaa2411.kuttyknight.core.chess.MoveResult
import io.github.saravanaa2411.kuttyknight.core.chess.PieceType
import io.github.saravanaa2411.kuttyknight.core.chess.Square
import io.github.saravanaa2411.kuttyknight.core.data.bot.Bot
import io.github.saravanaa2411.kuttyknight.core.data.game.GameOutcome
import io.github.saravanaa2411.kuttyknight.core.data.game.GameRecord
import io.github.saravanaa2411.kuttyknight.core.data.game.GameRepository
import io.github.saravanaa2411.kuttyknight.core.data.game.SavedGame
import io.github.saravanaa2411.kuttyknight.core.data.messages.BotMessages
import io.github.saravanaa2411.kuttyknight.core.data.messages.ReactionLookup
import io.github.saravanaa2411.kuttyknight.core.data.opening.EmptyOpeningBook
import io.github.saravanaa2411.kuttyknight.core.data.opening.Opening
import io.github.saravanaa2411.kuttyknight.core.data.opening.OpeningBook
import io.github.saravanaa2411.kuttyknight.core.data.opening.OpeningMatcher
import io.github.saravanaa2411.kuttyknight.core.data.settings.AppMode
import io.github.saravanaa2411.kuttyknight.core.data.settings.SettingsRepository
import io.github.saravanaa2411.kuttyknight.core.data.settings.SoundVolume
import io.github.saravanaa2411.kuttyknight.core.engine.BestMoveResult
import io.github.saravanaa2411.kuttyknight.core.engine.EngineManager
import io.github.saravanaa2411.kuttyknight.core.engine.EngineMemory
import io.github.saravanaa2411.kuttyknight.core.engine.EngineOptions
import io.github.saravanaa2411.kuttyknight.core.engine.LevelMapping
import io.github.saravanaa2411.kuttyknight.core.engine.LevelSettings
import io.github.saravanaa2411.kuttyknight.core.engine.MercyTracker
import io.github.saravanaa2411.kuttyknight.core.engine.MistakeProfiles
import io.github.saravanaa2411.kuttyknight.core.engine.SearchLimits
import io.github.saravanaa2411.kuttyknight.core.engine.uci.UciInfo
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
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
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
 *
 * Hints: the hint search runs at full strength for a short fixed time, then the level settings
 * of the bot go back, also after a cancel or a failure.
 *
 * Lifecycle: [onAppBackgrounded] frees the engine and [onAppForegrounded] starts it again,
 * lazily. The game never changes because of it. When the process dies during a search, the
 * manager starts a new one once and repeats the search.
 */
class PlayViewModel(
    private val createEngine: () -> EngineManager,
    private val repository: GameRepository,
    private val settingsRepository: SettingsRepository,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val random: Random = Random.Default,
    private val clock: () -> Long = System::currentTimeMillis,
    /** The memory and thread options of the engine. */
    private val engineOptions: EngineOptions = EngineOptions(),
    /** A debug log for the engine start. Null in a release build. */
    private val debugLog: ((String) -> Unit)? = null,
    /** The short sounds of a game. The owner of the player frees it. */
    private val soundPlayer: SoundPlayer = SoundPlayer.None,
    /** The short vibration on a move. */
    private val haptics: Haptics = Haptics.None,
    /** The bots the start dialog lists. Empty when no bot list is loaded. */
    private val bots: List<Bot> = emptyList(),
    /** The messages of the bots. Empty means the bots stay silent. */
    private val botMessages: BotMessages = BotMessages(0, emptyMap(), emptyMap()),
    /** The random source of the reaction messages, separate from the move choice. */
    private val reactionRandom: Random = Random.Default,
    /** Opening names by position. Empty in tests that do not use openings. */
    private val openingBook: OpeningBook = EmptyOpeningBook,
) {

    private val controller = BoardController()
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private val saveMutex = Mutex()
    private val settingsWrite = Mutex()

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
    private var setup = GameSetup(bot = defaultBot())

    /** The saved row id of each game token, while that game can still be saved. */
    private val savedIds = mutableMapOf<Int, Long>()

    /** The saves that are queued or running, so a test can wait for them. */
    private val saveJobs = mutableListOf<Job>()
    private val saveJobsLock = Any()
    private var lastSaveJob: Job? = null

    /** When the game started, and a token that drops late saves. */
    private var startedAt = 0L
    private var gameToken = 0
    private var resumeGame: SavedGame? = null
    private var loadedSavedGame = false
    private var saveError: String? = null

    /** The engine settings already sent to the engine, so they are sent only when they change. */
    private var appliedSettings: LevelSettings? = null

    /** The Hash and Threads options of the current process. */
    private var optionsApplied = false

    /** True between [onAppBackgrounded] and [onAppForegrounded]. */
    private var appInBackground = false

    // The hint.
    private var hintsEnabled = true
    private var hintStage = HintStage.NONE
    private var hintMove: Move? = null
    private var hintsUsed = 0
    private var hintBusy = false
    private var hintError: String? = null
    private var hintJob: Job? = null

    // Sound and the short vibration.
    private var soundEnabled = true
    private var soundVolume = SoundVolume.LOW
    private var hapticsEnabled = false

    /** The value the user chose, until the store sends it back. Older values stay ignored. */
    @Volatile private var pendingHints: Boolean? = null
    @Volatile private var pendingSound: Boolean? = null
    @Volatile private var pendingHaptics: Boolean? = null

    // The mode and the board look.
    private var mode = AppMode.ADULT
    private var showCoordinates = true

    /** The stop of the last engine process, so a new start waits until it is gone. */
    private var stopJob: Job? = null

    /** Counts bot moves in a row with the bot far ahead, for the Kids mercy rule. */
    private val mercyTracker = MercyTracker()

    /** Bot moves of this game, for the debug-only line. Never saved. */
    private val botMoveDebug = mutableListOf<PickedMove>()

    // The reaction messages. None of this goes into the saved game.
    private val reactionLookup = ReactionLookup(botMessages)
    private val reactionCoordinator = ReactionCoordinator(reactionLookup, reactionRandom)
    private var reactionEvents: ReactionEvents? = null
    private var botChatEnabled = true
    private var botMessage: BotMessage? = null
    private var nextBotMessageId = 0L
    /** Bumped when a search is cancelled, so a late message of an old game stays away. */
    private var reactionToken = 0
    private var hintRunId = 0

    // The opening name of the current position, looked up off the main thread.
    private var opening: Opening? = null
    private var openingJob: Job? = null
    private var openingToken = 0

    /** Guards the writes to [_uiState]; see [refresh]. */
    private val stateLock = Any()

    private val _uiState = MutableStateFlow(snapshot())
    val uiState: StateFlow<PlayUiState> = _uiState.asStateFlow()

    init {
        scope.launch {
            settingsRepository.hintsEnabled.collect { enabled ->
                val pending = pendingHints
                if (pending != null && pending != enabled) return@collect
                pendingHints = null
                hintsEnabled = enabled
                if (!enabled) clearHint()
                refresh()
            }
        }
        scope.launch {
            settingsRepository.soundEnabled.collect { enabled ->
                val pending = pendingSound
                if (pending != null && pending != enabled) return@collect
                pendingSound = null
                soundEnabled = enabled
                refresh()
            }
        }
        scope.launch {
            settingsRepository.hapticsEnabled.collect { enabled ->
                val pending = pendingHaptics
                if (pending != null && pending != enabled) return@collect
                pendingHaptics = null
                hapticsEnabled = enabled
                refresh()
            }
        }
        scope.launch {
            settingsRepository.soundVolume.collect { volume ->
                soundVolume = volume
                refresh()
            }
        }
        scope.launch {
            settingsRepository.mode.collect { chosen ->
                // The first launch has no mode yet. Until then the plain mode shows.
                mode = chosen ?: AppMode.ADULT
                refresh()
            }
        }
        scope.launch {
            settingsRepository.showCoordinates.collect { show ->
                showCoordinates = show
                refresh()
            }
        }
        scope.launch {
            settingsRepository.botChatEnabled.collect { enabled ->
                botChatEnabled = enabled
                if (!enabled) clearBotMessage()
                refresh()
            }
        }
    }

    // The start dialog and the resume prompt.

    fun onColorChoice(choice: ColorChoice) {
        if (gameStarted) return
        setup = setup.copy(colorChoice = choice)
        refresh()
    }

    /** Kept for a level caller: picks the bot with that level when there is one. */
    fun onLevelChange(newLevel: Int) {
        if (gameStarted) return
        val clamped = newLevel.coerceIn(LevelMapping.MIN_LEVEL, LevelMapping.MAX_LEVEL)
        setup = setup.withLevel(clamped).let { old ->
            val bot = bots.firstOrNull { it.level == clamped } ?: old.bot
            if (bot != null) old.withBot(bot) else old
        }
        refresh()
    }

    /** Picks [bot] in the start dialog. Its level gives the strength of the game. */
    fun onBotChoice(bot: Bot) {
        if (gameStarted) return
        if (bot !in bots) return
        setup = setup.withBot(bot)
        refresh()
    }

    /** Picks the "Random bot" option: one of the bots, with equal chance. */
    fun onRandomBotChoice() {
        if (gameStarted || bots.isEmpty()) return
        val bot = bots[random.nextInt(bots.size)]
        setup = setup.withBot(bot)
        refresh()
    }

    /** Picks the "Choose level without a bot" option: a plain Level game. */
    fun onNoBotChoice() {
        if (gameStarted) return
        setup = setup.copy(bot = null)
        refresh()
    }

    /** The bot that matches the default level, or the first bot when there is none. */
    private fun defaultBot(): Bot? =
        bots.firstOrNull { it.level == LevelMapping.DEFAULT_LEVEL } ?: bots.firstOrNull()

    /** The bot of [game]: by its id first, then by its level for old games without an id. */
    private fun botFor(game: SavedGame?): Bot? = game?.let { saved ->
        bots.firstOrNull { it.id == saved.botId } ?: bots.firstOrNull { it.level == saved.level }
    }

    /** Starts the game with the color and level of the dialog. The engine moves first when needed. */
    fun startGame() {
        synchronized(stateLock) {
            // A search of the old game must never land in the new one.
            cancelSearch()
            hintJob?.cancel()
            hintJob = null
            humanColor = setup.colorChoice.resolve(random)
            level = setup.bot?.level ?: setup.level
            gameStarted = true
            resigned = false
            engineError = null
            saveError = null
            clearHint()
            hintsUsed = 0
            startedAt = clock()
            resumeGame = null
            mercyTracker.reset()
            botMoveDebug.clear()
            gameToken++
            reactionCoordinator.reset()
            reactionEvents = ReactionEvents(humanColor)
            clearBotMessage()
            controller.newGame()
            controller.setOrientation(humanColor)
            opening = null
            refresh()
            requestOpening()
            // The start messages belong to a new game only, never to a resume.
            val startMoments = reactionEvents?.newGameEvents().orEmpty()
            emitReactions(startMoments, ply = 0)
            maybeEngineTurn()
        }
    }

    /** Asks for the color and the level again. The engine keeps running. */
    fun newGame() {
        synchronized(stateLock) {
            cancelSearch()
            clearHint()
            hintsUsed = 0
            val leavingToken = gameToken
            val leaving = if (gameStarted && (savedId(leavingToken) != null || controller.game.moveHistory.isNotEmpty())) {
                currentRecord(abandonedOutcome())
            } else {
                null
            }
            gameToken++
            gameStarted = false
            resigned = false
            startedAt = 0L
            resumeGame = null
            mercyTracker.reset()
            botMoveDebug.clear()
            reactionEvents = null
            reactionCoordinator.reset()
            clearBotMessage()
            controller.newGame()
            opening = null
            leaving?.let { record -> persistLeaving(record, leavingToken) }
            refresh()
            requestOpening()
        }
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
        synchronized(stateLock) {
            val saved = resumeGame ?: return
            resumeGame = null
            // A search of the show position must not land in the resumed game.
            cancelSearch()
            val game = GameState.fromPgn(saved.pgn)
            if (game == null) {
                refresh()
                deleteLater(saved.id)
                return
            }
            // Only a game played against the bot is ever unfinished, so it has a human color.
            val savedHuman = saved.humanColor ?: run {
                refresh()
                deleteLater(saved.id)
                return
            }
            controller.restore(game)
            controller.setOrientation(savedHuman)
            humanColor = savedHuman
            val bot = botFor(saved)
            level = bot?.level ?: saved.level ?: LevelMapping.DEFAULT_LEVEL
            setup = GameSetup(
                colorChoice = if (savedHuman == Color.WHITE) ColorChoice.WHITE else ColorChoice.BLACK,
                level = level,
                bot = bot,
            )
            startedAt = saved.startedAt
            gameStarted = true
            resigned = false
            engineError = null
            saveError = null
            clearHint()
            hintsUsed = 0
            mercyTracker.reset()
            botMoveDebug.clear()
            gameToken++
            // A resumed game shows no message until a new event happens.
            reactionCoordinator.reset()
            reactionEvents = ReactionEvents(humanColor)
            clearBotMessage()
            setSavedId(gameToken, saved.id)
            opening = null
            refresh()
            requestOpening()
            startSession()
            autosave()
        }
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
                botId = saved.botId,
            ),
            saved.id,
        )
    }

    // The engine session.

    /** Starts the engine on a background thread. Safe to call more than once. */
    fun startSession() {
        // The play screen is in front or the app came back on it, so the engine may run.
        appInBackground = false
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
                // A late stop of the old process must not kill the new one.
                stopJob?.join()
                manager.start()
                applyEngineOptions(manager)
                logEngineStart(manager)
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
        val manager = detachEngine() ?: return
        stopEngineLater(manager)
    }

    /**
     * Stops the engine and waits until it is gone. The Engine test screen uses this, so the
     * two engines never run together.
     */
    suspend fun stopSessionAndWait() {
        val manager = detachEngine()
        if (manager != null) runCatching { manager.stop() }
        // A stop started earlier must be gone before another engine starts.
        stopJob?.join()
    }

    /** Frees the engine of this session and returns it, or null when there is none. */
    private fun detachEngine(): EngineManager? {
        cancelSearch()
        startJob?.cancel()
        startJob = null
        val manager = engine
        engine = null
        engineReady = false
        appliedSettings = null
        optionsApplied = false
        refresh()
        return manager
    }

    /**
     * The app went to the background. The search is dropped and the engine is stopped, which
     * frees its memory. The game stays as it is.
     */
    fun onAppBackgrounded() {
        appInBackground = true
        detachEngine()?.let(::stopEngineLater)
    }

    /**
     * The app came back. The play engine starts again only when the play screen is in front
     * ([screenActive]); behind the review or engine test screen it stays off, so two engines
     * never run.
     */
    fun onAppForegrounded(screenActive: Boolean = true) {
        appInBackground = !screenActive
        if (!screenActive) {
            detachEngine()?.let(::stopEngineLater)
            return
        }
        if (!gameStarted || resigned || engineError != null) return
        startSession()
    }

    /** The system needs memory: drop the engine the same way as in the background. */
    fun onLowMemory() {
        appInBackground = true
        detachEngine()?.let(::stopEngineLater)
    }

    /** True when the app is in the background, so the engine must stay off. */
    val isEngineAllowed: Boolean get() = !appInBackground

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
        clearHint()
        startJob?.cancel()
        startJob = null
        openingJob?.cancel()
        openingJob = null
        val manager = engine
        engine = null
        engineReady = false
        appliedSettings = null
        optionsApplied = false
        scope.cancel()
        refresh()
        if (manager != null) stopEngineLater(manager)
    }

    // Board input. These are ignored while the engine thinks or when it is not the human's turn.

    fun onSquareTap(square: Square) {
        synchronized(stateLock) {
            if (!canHumanMove()) return
            val beforeFen = controller.game.toFen()
            controller.tap(square)
            afterHumanAction(beforeFen)
        }
    }

    fun onDrop(from: Square, to: Square) {
        synchronized(stateLock) {
            if (!canHumanMove()) return
            val beforeFen = controller.game.toFen()
            controller.drop(from, to)
            afterHumanAction(beforeFen)
        }
    }

    fun onPromotionChoice(type: PieceType) {
        synchronized(stateLock) {
            if (!canHumanMove()) return
            val beforeFen = controller.game.toFen()
            controller.choosePromotion(type)
            afterHumanAction(beforeFen)
        }
    }

    fun onPromotionCancel() {
        synchronized(stateLock) {
            if (resigned) return
            controller.cancelPromotion()
            refresh()
        }
    }

    // Game commands.

    /**
     * Takes back the last move of the engine and the last move of the human. When the engine
     * has not answered yet, it takes back only the human's move.
     */
    fun undo() {
        synchronized(stateLock) {
            if (!gameStarted || resigned) return
            cancelSearch()
            clearHint()
            if (!humanHasMoved()) {
                refresh()
                return
            }
            val botMoveUndone = controller.game.sideToMove == humanColor
            if (botMoveUndone) controller.undo()
            controller.undo()
            if (botMoveUndone) botMoveDebug.removeLastOrNull()
            // The old score history and the old message do not fit the earlier position.
            reactionEvents?.reset()
            clearBotMessage()
            refresh()
            emitReactions(reactionEvents?.onTakeBack().orEmpty(), ply = controller.game.moveHistory.size)
            requestOpening()
            autosave()
        }
    }

    fun resign() {
        synchronized(stateLock) {
            if (!gameStarted || resigned || controller.game.result.isOver) return
            cancelSearch()
            clearHint()
            resigned = true
            if (soundEnabled) soundPlayer.play(SoundEvent.GAME_OVER, playVolume())
            refresh()
            emitReactions(reactionEvents?.onResign().orEmpty(), ply = controller.game.moveHistory.size)
            autosave()
        }
    }

    /** Turns the sound on or off, and stores it. */
    fun onSoundEnabledChange(enabled: Boolean) {
        if (soundEnabled == enabled) return
        soundEnabled = enabled
        pendingSound = enabled
        refresh()
        storeSetting { settingsRepository.setSoundEnabled(enabled) }
    }

    /** The small mute button of the play screen: turns the sound on or off. */
    fun onSoundToggle() {
        onSoundEnabledChange(!soundEnabled)
    }

    /** Turns the short vibration on or off, and stores it. */
    fun onHapticsEnabledChange(enabled: Boolean) {
        if (hapticsEnabled == enabled) return
        hapticsEnabled = enabled
        pendingHaptics = enabled
        refresh()
        storeSetting { settingsRepository.setHapticsEnabled(enabled) }
    }

    /** Writes one setting, one write at a time, so quick changes land in order. */
    private fun storeSetting(write: suspend () -> Unit) {
        scope.launch {
            settingsWrite.withLock { runCatching { write() } }
        }
    }

    fun flip() {
        synchronized(stateLock) {
            controller.flip()
            refresh()
        }
    }

    private fun canHumanMove(): Boolean = synchronized(stateLock) {
        gameStarted &&
            !thinking &&
            !resigned &&
            engineError == null &&
            !controller.game.result.isOver &&
            controller.game.sideToMove == humanColor
    }

    private fun afterHumanAction(beforeFen: String) {
        clearHint()
        val played = controller.takeLastResult() as? MoveResult.Played
        refresh()
        if (played != null) {
            afterMovePlayed(played)
            emitHumanMoveReactions(beforeFen, played)
            requestOpening()
        }
        if (resigned) return
        // A tap that only selects a piece changes nothing, so there is nothing to save.
        if (controller.game.moveHistory.isNotEmpty()) autosave()
        if (controller.game.result.isOver) return
        maybeEngineTurn()
    }

    private fun humanHasMoved(): Boolean = synchronized(stateLock) {
        val moves = controller.game.moveHistory.size
        if (humanColor == Color.WHITE) moves > 0 else moves >= 2
    }

    // The engine turn.

    /** Starts the engine move when it is the engine's turn and the engine is ready. */
    private fun maybeEngineTurn() {
        synchronized(stateLock) {
            if (appInBackground) return
            if (!gameStarted || resigned || thinking || engineError != null) return
            if (!engineReady || engine == null) return
            if (controller.game.result.isOver) return
            if (controller.game.sideToMove == humanColor) return
            engineTurn()
        }
    }

    private fun engineTurn() {
        synchronized(stateLock) { engineTurnLocked() }
    }

    private fun engineTurnLocked() {
        val manager = engine ?: return
        val settings = LevelMapping.settingsFor(level)
        val bot = setup.bot
        val fen = controller.game.toFen()
        val position = GameState.fromFen(fen)
        val history = controller.game.uciHistory.toList()
        thinking = true
        searchToken++
        val token = searchToken
        refresh()
        searchJob = scope.launch {
            var failure: String? = null
            // One automatic restart after a crash. A second crash shows the error.
            var restarted = false
            try {
                while (true) {
                    // Every step of the search can fail when the process is gone, so the
                    // restart below covers the options too.
                    var botPick: Pair<Bot, PickedMove>? = null
                    val result = try {
                        applyEngineOptions(manager)
                        applyStrength(manager, settings)
                        if (bot == null || position == null) {
                            askForMove(manager, fen, settings)
                        } else {
                            val picked = BotMovePicker.pick(
                                game = position,
                                bot = bot,
                                history = history,
                                engine = botEngineAccess(manager),
                                rng = random,
                                mercyEnabled = MistakeProfiles.MERCY_IN_KIDS_ENABLED && mode == AppMode.KIDS,
                                mercyTracker = mercyTracker,
                            )
                            if (picked == null) {
                                BestMoveResult.NoMove
                            } else {
                                botPick = bot to picked
                                BestMoveResult.Move(picked.move, null)
                            }
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        BestMoveResult.Failure(e.message ?: "The engine failed.")
                    }
                    when (result) {
                        // A cancelled search may still bring a move back. Drop it.
                        is BestMoveResult.Move -> {
                            if (token == searchToken) {
                                botPick?.let { (chosenBot, picked) ->
                                    logBotMove(chosenBot, picked)
                                    synchronized(stateLock) { botMoveDebug += picked }
                                }
                                playEngineMove(result.move, botPick?.second, token)
                            }
                            break
                        }

                        BestMoveResult.NoMove -> break
                        is BestMoveResult.Failure -> {
                            if (!restarted && !manager.isRunning) {
                                restarted = true
                                if (restartEngine(manager)) continue
                                // The restart itself failed. Its message is on the screen now.
                                failure = null
                                break
                            }
                            failure = result.message
                            break
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failure = e.message ?: "The engine failed."
            } finally {
                synchronized(stateLock) {
                    if (token == searchToken) {
                        thinking = false
                        if (failure != null) {
                            engineReady = false
                            engineError = failure
                        }
                        refresh()
                    }
                }
            }
        }
    }

    /** The engine as the bot move picker sees it. */
    private fun botEngineAccess(manager: EngineManager): BotEngineAccess = object : BotEngineAccess {
        override suspend fun candidateMoves(fen: String, limits: SearchLimits, multiPv: Int) =
            manager.candidateMoves(fen, limits, multiPv)

        override suspend fun plainMove(fen: String, settings: LevelSettings) =
            askForMove(manager, fen, settings)
    }

    /** Writes the bot move and its source to the debug log, never in a release build. */
    private fun logBotMove(bot: Bot, picked: PickedMove) {
        debugLog?.invoke("Bot ${bot.name}: ${picked.move} from ${picked.sourceText}")
    }

    /** Sends the Hash and Threads options once for the current process. */
    private suspend fun applyEngineOptions(manager: EngineManager) {
        if (optionsApplied) return
        manager.applyOptions(engineOptions)
        optionsApplied = true
    }

    /** Starts a new process after a crash. Returns false when it does not start. */
    private suspend fun restartEngine(manager: EngineManager): Boolean {
        appliedSettings = null
        optionsApplied = false
        return try {
            manager.start()
            applyEngineOptions(manager)
            engineReady = true
            engineError = null
            refresh()
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            engineReady = false
            engineError = e.message ?: "The engine did not start again."
            refresh()
            false
        }
    }

    /**
     * Writes one line to [debugLog] after the engine starts: its process id, its resident
     * memory and the options in use. The app passes a debug-only logger.
     */
    private fun logEngineStart(manager: EngineManager) {
        val log = debugLog ?: return
        val pid = manager.pid
        val residentMb = pid?.let(EngineMemory::residentBytes)?.let { it / (1024L * 1024L) }
        log(
            "Engine started: pid=$pid resident=${residentMb ?: "?"}MB " +
                "hash=${engineOptions.hashMb}MB threads=${engineOptions.threads}",
        )
    }

    /** Sends the strength settings of this level, once, unless [force] asks again. */
    private suspend fun applyStrength(
        manager: EngineManager,
        settings: LevelSettings,
        force: Boolean = false,
    ) {
        if (!force && appliedSettings == settings) return
        when {
            settings.usesEloLimit -> {
                manager.setStrength(settings.eloLimit)
                // The Skill Level of an earlier weak game must not stay on the engine.
                manager.setOption(SKILL_LEVEL_OPTION, FULL_SKILL_LEVEL)
            }
            settings.fullStrength -> {
                manager.setStrength(null)
                manager.setOption(SKILL_LEVEL_OPTION, FULL_SKILL_LEVEL)
            }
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

    private fun playEngineMove(uci: String, picked: PickedMove? = null, token: Int? = null) {
        synchronized(stateLock) {
            if (token != null && token != searchToken) return
            val move = parseUci(uci)
            if (move == null) {
                engineError = "The engine sent a move we cannot read: $uci"
                return
            }
            val before = GameState.fromFen(controller.game.toFen())
            val result = controller.playMove(move)
            if (result is MoveResult.Illegal) {
                controller.takeLastResult()
                engineError = "The engine sent a move that is not legal: $uci"
                return
            }
            clearHint()
            val played = controller.takeLastResult() as? MoveResult.Played ?: return
            afterMovePlayed(played)
            emitBotMoveReactions(before, played.move, picked)
            requestOpening()
            autosave()
        }
    }

    /**
     * The sound and the vibration of one move. A move of the engine makes them as well as a
     * move of the human. A game read back with [resumeSavedGame] never makes them.
     */
    private fun afterMovePlayed(played: MoveResult.Played) {
        if (!soundEnabled && !hapticsEnabled) return
        val event = soundFor(played.move, played.san, controller.game.result)
        if (soundEnabled) soundPlayer.play(event, playVolume())
        if (hapticsEnabled) haptics.onMove()
    }

    /** The playback volume of the chosen sound volume. */
    private fun playVolume(): Float = SoundVolumeLevel.of(soundVolume)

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
        synchronized(stateLock) {
            searchToken++
            reactionToken++
            searchJob?.cancel()
            searchJob = null
            thinking = false
            clearBotMessage()
        }
    }

    /** Stops the engine on a scope of its own, so a closing view model still frees the process. */
    private fun stopEngineLater(manager: EngineManager) {
        stopJob = CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            runCatching { manager.stop() }
        }
    }

    // The hint.

    /** The Hint button. The first tap shows the piece to move, the second one adds the arrow. */
    fun onHint() {
        if (!canShowHint()) return
        if (hintStage == HintStage.PIECE && hintMove != null) {
            hintStage = HintStage.ARROW
            hintsUsed++
            refresh()
            return
        }
        startHintSearch()
    }

    /** Turns the Hints switch on or off, and stores it. */
    fun onHintsEnabledChange(enabled: Boolean) {
        if (hintsEnabled == enabled) return
        hintsEnabled = enabled
        pendingHints = enabled
        if (!enabled) clearHint()
        refresh()
        storeSetting { settingsRepository.setHintsEnabled(enabled) }
    }

    /** The Hint button works only on the human's turn, when the engine is idle. */
    private fun canShowHint(): Boolean = synchronized(stateLock) {
        hintsEnabled &&
            gameStarted &&
            !thinking &&
            !hintBusy &&
            !resigned &&
            engineError == null &&
            !controller.game.result.isOver &&
            controller.game.sideToMove == humanColor
    }

    /** The arrows to draw now: the hint arrow after the second tap. */
    private fun hintArrows(): List<BoardArrow> {
        if (hintStage != HintStage.ARROW) return emptyList()
        val move = hintMove ?: return emptyList()
        return listOf(BoardArrow(from = move.from, to = move.to, style = ArrowStyle.HINT))
    }

    /**
     * Searches the best move at full strength. The bot settings come back afterwards, also
     * when the search is cancelled or fails, so the bot never keeps the hint strength.
     */
    private fun startHintSearch() {
        val manager = engine ?: return
        val botSettings = LevelMapping.settingsFor(level)
        val fen = synchronized(stateLock) { controller.game.toFen() }
        val runId = ++hintRunId
        val token = reactionToken
        hintBusy = true
        hintError = null
        refresh()
        hintJob = scope.launch {
            var answer: String? = null
            var failure: String? = null
            try {
                setFullStrengthForHint(manager)
                when (val result = manager.bestMove(fen, SearchLimits(moveTimeMs = HINT_MOVE_TIME_MS))) {
                    is BestMoveResult.Move -> answer = result.move
                    is BestMoveResult.Failure -> failure = result.message
                    BestMoveResult.NoMove -> failure = "The engine gave no hint."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failure = e.message ?: "The hint failed."
            } finally {
                withContext(NonCancellable) {
                    runCatching { applyStrength(manager, botSettings, force = true) }
                }
                hintBusy = false
                if (failure != null) hintError = failure
                val move = answer?.let(::parseUci)
                if (move != null) {
                    synchronized(stateLock) {
                        hintMove = move
                        hintStage = HintStage.PIECE
                        controller.select(move.from)
                    }
                }
                refresh()
                // A hint of an old game or a cancelled hint search shows no message.
                if (move != null && runId == hintRunId && token == reactionToken) {
                    val ply = synchronized(stateLock) { controller.game.moveHistory.size }
                    emitReactions(reactionEvents?.onHint().orEmpty(), ply = ply)
                }
            }
        }
    }

    /** Full strength for the hint search, with no Elo limit and the highest Skill Level. */
    private suspend fun setFullStrengthForHint(manager: EngineManager) {
        manager.setStrength(null)
        manager.setOption(SKILL_LEVEL_OPTION, FULL_SKILL_LEVEL)
        appliedSettings = null
    }

    /** Drops the hint and stops its search. The bot strength still comes back. */
    private fun clearHint() {
        hintRunId++
        hintJob?.cancel()
        hintJob = null
        hintBusy = false
        hintStage = HintStage.NONE
        hintMove = null
        hintError = null
    }

    // Saving.

    /** The game as it is now, with [outcome] as its result. */
    private fun currentRecord(outcome: GameOutcome): GameRecord = synchronized(stateLock) {
        GameRecord(
            startedAt = startedAt,
            pgn = controller.game.toPgn(mapOf("Result" to outcome.pgnToken)),
            fen = controller.game.toFen(),
            humanColor = humanColor,
            level = level,
            outcome = outcome,
            botId = setup.bot?.id,
        )
    }

    /** The result of the game now: a finish, or "abandoned" for a game that is left. */
    private fun abandonedOutcome(): GameOutcome =
        if (resigned || controller.game.result.isOver) outcomeOf() else GameOutcome.ABANDONED

    private fun outcomeOf(): GameOutcome = synchronized(stateLock) {
        when {
            resigned -> GameOutcome.ONGOING.afterResign(humanColor)
            else -> when (val result = controller.game.result) {
                GameResult.WhiteWins -> GameOutcome.WHITE_WINS
                GameResult.BlackWins -> GameOutcome.BLACK_WINS
                is GameResult.Draw -> GameOutcome.DRAW
                GameResult.Ongoing -> GameOutcome.ONGOING
            }
        }
    }

    private fun savedId(token: Int): Long? = synchronized(savedIds) { savedIds[token] }

    private fun setSavedId(token: Int, id: Long) {
        synchronized(savedIds) { savedIds[token] = id }
    }

    private fun dropSavedId(token: Int) {
        synchronized(savedIds) { savedIds.remove(token) }
    }

    /** Saves the game after a change. A save that comes too late for its game is dropped. */
    private fun autosave() {
        if (!gameStarted) return
        val token = gameToken
        val record = currentRecord(outcomeOf())
        launchSave {
            if (token != gameToken) return@launchSave
            val saved = runCatching { repository.save(savedId(token), record) }.getOrNull()
            if (saved == null) {
                saveError = SAVE_FAILED
                refresh()
                return@launchSave
            }
            val hadId = savedId(token)
            setSavedId(token, saved)
            if (saveError != null || hadId != saved) {
                saveError = null
                refresh()
            }
        }
    }

    /** Saves one record, also when its game is no longer the current one. */
    private fun persist(record: GameRecord, id: Long?) {
        launchSave {
            if (runCatching { repository.save(id, record) }.isFailure) {
                saveError = SAVE_FAILED
                refresh()
            }
        }
    }

    /**
     * Saves the game that was left, under the token it had. A save of the new game that runs
     * first must not make it a second row.
     */
    private fun persistLeaving(record: GameRecord, token: Int) {
        launchSave {
            if (runCatching { repository.save(savedId(token), record) }.isFailure) {
                saveError = SAVE_FAILED
                refresh()
            }
            dropSavedId(token)
        }
    }

    /**
     * Starts one save on the save chain and remembers it, so a test can wait for it.
     * Each save waits for the save before it, so an old record never lands after a new one.
     */
    private fun launchSave(block: suspend () -> Unit) {
        val job = synchronized(saveJobsLock) {
            val previous = lastSaveJob
            val next = scope.launch {
                previous?.join()
                saveMutex.withLock { block() }
            }
            lastSaveJob = next
            saveJobs += next
            next
        }
        job.invokeOnCompletion { synchronized(saveJobsLock) { saveJobs.remove(job) } }
    }

    /** For tests: waits until every save that was started so far is done. */
    internal suspend fun awaitSaves() {
        while (true) {
            val jobs = synchronized(saveJobsLock) { saveJobs.toList() }
            if (jobs.isEmpty()) return
            jobs.forEach { it.join() }
        }
    }

    private fun deleteLater(id: Long) {
        scope.launch { runCatching { repository.delete(id) } }
    }

    /**
     * Writes the current state. The refresh runs on the settings threads and on the engine
     * threads, so a lock keeps a slow writer from putting an old state back.
     */
    private fun refresh() {
        synchronized(stateLock) {
            _uiState.value = snapshot()
        }
    }

    private fun snapshot(): PlayUiState = PlayUiState(
        board = controller.uiState(),
        moveHistory = controller.game.moveHistory,
        result = gameResult(),
        canUndo = gameStarted && !resigned && humanHasMoved(),
        setup = setup,
        bots = bots,
        gameStarted = gameStarted,
        resumeGame = resumeGame,
        resumeBot = botFor(resumeGame),
        humanColor = humanColor,
        level = level,
        thinking = thinking,
        engineReady = engineReady,
        engineError = engineError,
        resigned = resigned,
        saveError = saveError,
        arrows = hintArrows(),
        hintsEnabled = hintsEnabled,
        hintStage = hintStage,
        hintBusy = hintBusy,
        hintError = hintError,
        hintsUsed = hintsUsed,
        canHint = canShowHint(),
        soundEnabled = soundEnabled,
        hapticsEnabled = hapticsEnabled,
        mode = mode,
        soundVolume = soundVolume,
        showCoordinates = showCoordinates,
        botMessage = botMessage,
        botChatEnabled = botChatEnabled,
        savedGameId = if (gameStarted) savedId(gameToken) else null,
        opening = opening,
        botDebug = if (debugLog != null) {
            val last = synchronized(stateLock) { botMoveDebug.lastOrNull() }
            if (last == null) {
                null
            } else {
                val moves = synchronized(stateLock) { botMoveDebug.toList() }
                BotDebugInfo(
                    sourceText = last.sourceText,
                    scoreLossCp = last.scoreLossCp,
                    mistakes = moves.count { it.wasMistake },
                    botMoves = moves.size,
                )
            }
        } else {
            null
        },
    )

    /**
     * Looks up the latest known opening name off the main thread and keeps it after the game
     * leaves known theory. An older lookup that finishes late is dropped.
     */
    private fun requestOpening() {
        synchronized(stateLock) {
            val token = ++openingToken
            openingJob?.cancel()
            if (!gameStarted) {
                opening = null
                openingJob = null
                return
            }
            val game = controller.game
            val startFen = game.startFen
            val moves = game.uciHistory.toList()
            openingJob = scope.launch {
                val found = runCatching { OpeningMatcher.latest(openingBook, startFen, moves) }.getOrNull()
                synchronized(stateLock) {
                    if (token != openingToken) return@launch
                    opening = found
                }
                refresh()
            }
        }
    }

    // The reaction messages.

    private fun reactionsEnabled(): Boolean = botChatEnabled && setup.bot != null && gameStarted

    /** Hides [id] when it is the message on the screen now. A newer message stays. */
    fun dismissBotMessage(id: Long) {
        val cleared = synchronized(stateLock) {
            if (botMessage?.id == id) {
                botMessage = null
                true
            } else {
                false
            }
        }
        if (cleared) refresh()
    }

    private fun clearBotMessage() {
        synchronized(stateLock) { botMessage = null }
    }

    private fun emitHumanMoveReactions(beforeFen: String, played: MoveResult.Played) {
        if (!reactionsEnabled()) return
        val events = reactionEvents ?: return
        val before = GameState.fromFen(beforeFen) ?: return
        val moments = events.onHumanMove(before, played.move, controller.game)
        emitReactions(moments, ply = controller.game.moveHistory.size)
    }

    private fun emitBotMoveReactions(before: GameState?, move: Move, picked: PickedMove?) {
        if (!reactionsEnabled()) return
        val events = reactionEvents ?: return
        before ?: return
        val moments = events.onBotMove(
            before = before,
            move = move,
            after = controller.game,
            picked = picked,
            botScoreCp = picked?.botScoreCp,
        )
        emitReactions(moments, ply = controller.game.moveHistory.size)
    }

    /** Asks the coordinator for the best moment and shows its line for the current game. */
    private fun emitReactions(moments: List<ReactionMoment>, ply: Int) {
        if (!reactionsEnabled()) return
        if (moments.isEmpty()) return
        val bot = setup.bot ?: return
        val token = reactionToken
        val reply = reactionCoordinator.onMoments(moments, ply, bot.id, mode) ?: return
        if (token != reactionToken || !reactionsEnabled()) return
        val message = synchronized(stateLock) {
            val next = BotMessage(
                id = ++nextBotMessageId,
                event = reply.event,
                text = reply.text,
                botName = bot.name,
                botAvatar = bot.avatar,
                gameToken = token,
            )
            botMessage = next
            next
        }
        if (message.gameToken == token) refresh()
    }

    /** The rules result, or the loss of a human who resigned. */
    private fun gameResult(): GameResult = synchronized(stateLock) {
        if (!resigned) controller.game.result
        else if (humanColor == Color.WHITE) GameResult.BlackWins else GameResult.WhiteWins
    }

    private companion object {
        const val SKILL_LEVEL_OPTION = "Skill Level"

        /** The weak levels are stopped by time, so the depth is only a safety cap. */
        const val WEAK_SEARCH_DEPTH = 64

        const val SAVE_FAILED = "The game could not be saved."

        /** The hint search is short and fixed, so a hint comes fast. */
        const val HINT_MOVE_TIME_MS = 500L

        /** The Skill Level option value for full strength. */
        const val FULL_SKILL_LEVEL = "20"
    }
}
