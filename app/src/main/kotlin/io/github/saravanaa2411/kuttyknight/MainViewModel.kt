package io.github.saravanaa2411.kuttyknight

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import io.github.saravanaa2411.kuttyknight.core.data.bot.Bot
import io.github.saravanaa2411.kuttyknight.core.data.game.GameRepository
import io.github.saravanaa2411.kuttyknight.core.data.messages.BotMessages
import io.github.saravanaa2411.kuttyknight.core.data.opening.EmptyOpeningBook
import io.github.saravanaa2411.kuttyknight.core.data.opening.EmptyOpeningLineRepository
import io.github.saravanaa2411.kuttyknight.core.data.opening.EmptyOpeningProgressRepository
import io.github.saravanaa2411.kuttyknight.core.data.opening.OpeningBook
import io.github.saravanaa2411.kuttyknight.core.data.opening.OpeningLineRepository
import io.github.saravanaa2411.kuttyknight.core.data.opening.OpeningProgressRepository
import io.github.saravanaa2411.kuttyknight.core.data.mistake.EmptyMistakeRepository
import io.github.saravanaa2411.kuttyknight.core.data.mistake.MistakeRepository
import io.github.saravanaa2411.kuttyknight.core.data.puzzle.EmptyPuzzleProgressRepository
import io.github.saravanaa2411.kuttyknight.core.data.puzzle.EmptyPuzzleRepository
import io.github.saravanaa2411.kuttyknight.core.data.puzzle.PuzzleProgressRepository
import io.github.saravanaa2411.kuttyknight.core.data.puzzle.PuzzleRepository
import io.github.saravanaa2411.kuttyknight.core.data.review.ReviewRepository
import io.github.saravanaa2411.kuttyknight.core.data.settings.AppBoardStyle
import io.github.saravanaa2411.kuttyknight.core.data.settings.AppMode
import io.github.saravanaa2411.kuttyknight.core.data.settings.AppTextSize
import io.github.saravanaa2411.kuttyknight.core.data.settings.AppTheme
import io.github.saravanaa2411.kuttyknight.core.data.settings.SettingsRepository
import io.github.saravanaa2411.kuttyknight.core.engine.EngineManager
import io.github.saravanaa2411.kuttyknight.core.engine.EngineOptions
import io.github.saravanaa2411.kuttyknight.feature.play.GamesViewModel
import io.github.saravanaa2411.kuttyknight.feature.play.Haptics
import io.github.saravanaa2411.kuttyknight.feature.play.PlayViewModel
import io.github.saravanaa2411.kuttyknight.feature.play.SettingsViewModel
import io.github.saravanaa2411.kuttyknight.feature.openings.OpeningExplorerViewModel
import io.github.saravanaa2411.kuttyknight.feature.openings.OpeningsViewModel
import io.github.saravanaa2411.kuttyknight.feature.play.SoundPlayer
import io.github.saravanaa2411.kuttyknight.feature.puzzles.PuzzleViewModel
import io.github.saravanaa2411.kuttyknight.feature.review.NoStallMonitor
import io.github.saravanaa2411.kuttyknight.feature.review.ReviewCalibrationStore
import io.github.saravanaa2411.kuttyknight.feature.review.ReviewReportEnvironment
import io.github.saravanaa2411.kuttyknight.feature.review.ReviewViewModel
import io.github.saravanaa2411.kuttyknight.feature.review.StallMonitor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** The screens of the app. Home is the start screen. */
enum class AppScreen { HOME, PLAY, PUZZLES, OPENINGS, OPENING_EXPLORER, GAMES, ENGINE_TEST, SETTINGS, REVIEW }

/**
 * Holds the screen choice, the game, the saved games and the settings. All of it lives in the
 * activity view model store, so it survives a rotation and a screen switch.
 *
 * [createEngine] gives the play screen its Stockfish process. The app passes the real one; a
 * test passes a fake. Only one engine runs at a time: the Engine test screen stops the play
 * engine before it starts its own.
 *
 * The mode and the text size are read once at the start and kept here, so the whole app
 * follows them: the theme applies the text size, and every screen reads the mode.
 */
class MainViewModel(
    private val createEngine: () -> EngineManager,
    repository: GameRepository,
    reviewRepository: ReviewRepository,
    settings: SettingsRepository,
    engineOptions: EngineOptions = EngineOptions(),
    debugLog: ((String) -> Unit)? = null,
    private val soundPlayer: SoundPlayer = SoundPlayer.None,
    haptics: Haptics = Haptics.None,
    bots: List<Bot> = emptyList(),
    botMessages: BotMessages = BotMessages(0, emptyMap(), emptyMap()),
    /** Device and app facts for the debug timing report; null in release builds. */
    val reportEnvironment: ReviewReportEnvironment? = null,
    /** Makes the monitor that finds main-thread stalls over 700 ms. */
    private val newStallMonitor: () -> StallMonitor = { NoStallMonitor },
    /** The bundled puzzle database, or an empty one in tests that do not use puzzles. */
    puzzleRepository: PuzzleRepository = EmptyPuzzleRepository,
    /** Puzzle rating and progress in the main database. */
    puzzleProgressRepository: PuzzleProgressRepository = EmptyPuzzleProgressRepository,
    /** Opening names by position, shared by Play and Review. Empty in tests. */
    openingBook: OpeningBook = EmptyOpeningBook,
    /** The bundled opening trainer lines. Empty in tests. */
    openingLineRepository: OpeningLineRepository = EmptyOpeningLineRepository,
    /** Opening trainer spaced repetition progress in the main database. */
    openingProgressRepository: OpeningProgressRepository = EmptyOpeningProgressRepository,
    /** Mistake puzzles from my reviewed games. Empty in tests. */
    mistakeRepository: MistakeRepository = EmptyMistakeRepository,
) : ViewModel() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Settings store, used by the one-time review calibration result. */
    private val settingsStore: SettingsRepository = settings

    /** Keeps the one fixed short calibration search result in DataStore. */
    private val reviewCalibration = object : ReviewCalibrationStore {
        override suspend fun readNps(): Long? = settingsStore.reviewCalibrationNps.first()

        override suspend fun writeNps(nps: Long) {
            settingsStore.setReviewCalibrationNps(nps)
        }
    }

    /** The game against the engine. It is never recreated when the screen changes. */
    val play: PlayViewModel = PlayViewModel(
        createEngine = createEngine,
        repository = repository,
        settingsRepository = settings,
        engineOptions = engineOptions,
        debugLog = debugLog,
        soundPlayer = soundPlayer,
        haptics = haptics,
        bots = bots,
        botMessages = botMessages,
        openingBook = openingBook,
    )

    /** The bots loaded from bots.json, also used by the debug engine smoke test. */
    val bots: List<Bot> = bots

    /** The list of saved games and the review of one game. */
    val games: GamesViewModel = GamesViewModel(repository = repository, bots = bots)

    /** The Settings screen. */
    val settingsScreen: SettingsViewModel = SettingsViewModel(settings, soundPlayer)

    /**
     * The puzzle trainer screen. It holds an engine only while My mistakes is checked,
     * and stops the play engine first so only one engine runs.
     */
    val puzzles: PuzzleViewModel = PuzzleViewModel(
        puzzles = puzzleRepository,
        progress = puzzleProgressRepository,
        mistakes = mistakeRepository,
        createEngine = createEngine,
        engineOptions = engineOptions,
        stopOtherEngines = { play.stopSessionAndWait() },
    )

    /** The opening trainer screen. It holds no engine. */
    val openings: OpeningsViewModel = OpeningsViewModel(
        linesRepository = openingLineRepository,
        progressRepository = openingProgressRepository,
        book = openingBook,
    )

    /** The offline opening explorer screen. It holds no engine. */
    val openingExplorer: OpeningExplorerViewModel = OpeningExplorerViewModel(book = openingBook)

    /** The review and analysis screen of one saved game. */
    val review: ReviewViewModel = ReviewViewModel(
        repository = repository,
        reviewRepository = reviewRepository,
        createEngine = createEngine,
        engineOptions = engineOptions,
        // The review log: nodes per second and elapsed time per search and per run.
        logger = { message -> runCatching { android.util.Log.i("Review", message) } },
        bots = bots,
        reportEnvironment = reportEnvironment,
        newStallMonitor = newStallMonitor,
        calibration = reviewCalibration,
        openingBook = openingBook,
    )

    /** The engine of the Engine test screen, or null while that screen is closed. */
    var engineTestManager: EngineManager? = null
        private set

    var screen by mutableStateOf(AppScreen.HOME)
        private set

    /** Kids or Adult, or null until the user chose on the first launch. */
    var mode by mutableStateOf<AppMode?>(null)
        private set

    /** True when the stored settings were read. Before that, no choice is shown. */
    var settingsLoaded by mutableStateOf(false)
        private set

    /** The text size the whole app uses. */
    var textSize by mutableStateOf(AppTextSize.NORMAL)
        private set

    /** Light, Dark or Follow phone for the whole app. */
    var theme by mutableStateOf(AppTheme.FOLLOW_PHONE)
        private set

    /** Classic, Warm, Ocean or High contrast for the board. */
    var boardStyle by mutableStateOf(AppBoardStyle.CLASSIC)
        private set

    /** The screen the review screen came from, so Back returns there. */
    private var screenBeforeReview = AppScreen.PLAY

    /** The mode the user chose, until the store sends it back. Older values stay ignored. */
    @Volatile private var pendingMode: AppMode? = null

    /** The theme the user chose, until the store sends it back. */
    @Volatile private var pendingTheme: AppTheme? = null

    /** The board style the user chose, until the store sends it back. */
    @Volatile private var pendingBoardStyle: AppBoardStyle? = null

    /** True when the app must ask who is playing. It asks once, and never again. */
    val askForMode: Boolean get() = settingsLoaded && mode == null

    init {
        scope.launch {
            settings.mode.collect { chosen ->
                val pending = pendingMode
                if (pending != null && pending != chosen) {
                    settingsLoaded = true
                    return@collect
                }
                pendingMode = null
                mode = chosen
                settingsLoaded = true
            }
        }
        scope.launch {
            settings.theme.collect { chosen ->
                val pending = pendingTheme
                if (pending != null && pending != chosen) return@collect
                pendingTheme = null
                theme = chosen
            }
        }
        scope.launch {
            settings.boardStyle.collect { chosen ->
                val pending = pendingBoardStyle
                if (pending != null && pending != chosen) return@collect
                pendingBoardStyle = null
                boardStyle = chosen
            }
        }
        scope.launch {
            settings.textSize.collect { textSize = it }
        }
    }

    /** Saves the Kids or Adult choice of the first launch. */
    fun chooseMode(chosen: AppMode) {
        pendingMode = chosen
        mode = chosen
        settingsScreen.onModeChange(chosen)
    }

    /** Applies a mode choice from Settings at once, before the store writes it. */
    fun onModeChanged(chosen: AppMode) {
        pendingMode = chosen
        mode = chosen
    }

    /** Applies a theme choice from Settings at once, before the store writes it. */
    fun onThemeChanged(chosen: AppTheme) {
        pendingTheme = chosen
        theme = chosen
    }

    /** Applies a board style choice from Settings at once, before the store writes it. */
    fun onBoardStyleChanged(chosen: AppBoardStyle) {
        pendingBoardStyle = chosen
        boardStyle = chosen
    }

    /** Opens the Settings screen. Back from it goes to Home. */
    fun openSettings() {
        if (screen == AppScreen.SETTINGS) return
        screen = AppScreen.SETTINGS
    }

    /** Opens the Engine test screen. The play engine stops first, so two engines never run. */
    fun openEngineTest() {
        if (screen == AppScreen.ENGINE_TEST) return
        scope.launch {
            play.stopSessionAndWait()
            engineTestManager = runCatching { createEngine() }.getOrNull()
            screen = AppScreen.ENGINE_TEST
        }
    }

    fun openGames() {
        screen = AppScreen.GAMES
    }

    /** Opens the puzzle trainer screen. Back from it goes to Home. */
    fun openPuzzles() {
        screen = AppScreen.PUZZLES
    }

    /** Opens the opening trainer screen. Back from it goes to Home. */
    fun openOpenings() {
        screen = AppScreen.OPENINGS
    }

    /** Opens the opening explorer from the opening trainer. Back returns to the trainer. */
    fun openOpeningExplorer() {
        if (screen != AppScreen.OPENINGS) return
        screen = AppScreen.OPENING_EXPLORER
    }

    /**
     * Opens the review screen of the game [gameId]. The play engine stops first, so only
     * the review engine runs while the review screen shows.
     */
    fun openReview(gameId: Long, startPly: Int? = null) {
        val from = screen
        if (from == AppScreen.REVIEW) return
        screenBeforeReview = from
        scope.launch {
            play.stopSessionAndWait()
            puzzles.stopMistakeCheckAndWait()
            review.open(gameId, startPly)
            screen = AppScreen.REVIEW
        }
    }

    /** Closes the review screen and returns to the screen that opened it. */
    fun closeReview() {
        if (screen != AppScreen.REVIEW) return
        review.close()
        screen = screenBeforeReview
    }

    /** Opens the play screen. The test engine stops first. */
    fun showPlay() {
        if (screen == AppScreen.PLAY) return
        val manager = engineTestManager
        engineTestManager = null
        scope.launch {
            if (manager != null) runCatching { manager.stop() }
            screen = AppScreen.PLAY
        }
    }

    /** Goes back to the home screen. The test engine and the mistake check stop first. */
    fun showHome() {
        if (screen == AppScreen.HOME) return
        val manager = engineTestManager
        engineTestManager = null
        val leavingPuzzles = screen == AppScreen.PUZZLES
        scope.launch {
            if (leavingPuzzles) puzzles.stopMistakeCheckAndWait()
            if (manager != null) runCatching { manager.stop() }
            screen = AppScreen.HOME
        }
    }

    /**
     * Handles the system back. Returns true when this screen used it.
     * Every screen goes back to Home, and Home returns false so the system exits the app.
     * The review screen returns to the screen that opened it first.
     */
    fun onBack(): Boolean {
        return when (screen) {
            AppScreen.HOME -> false
            AppScreen.REVIEW -> {
                closeReview()
                true
            }
            AppScreen.OPENING_EXPLORER -> {
                screen = AppScreen.OPENINGS
                true
            }
            AppScreen.SETTINGS -> {
                closeSettings()
                true
            }
            else -> {
                showHome()
                true
            }
        }
    }

    /** Closes the Settings screen and goes back to Home. */
    fun closeSettings() {
        if (screen != AppScreen.SETTINGS) return
        screen = AppScreen.HOME
    }

    /**
     * The whole app went to the background: stop the play engine and the review engine, so no
     * engine stays alive. Both screens wait until the app comes back.
     */
    fun onAppBackgrounded() {
        play.onAppBackgrounded()
        review.onAppBackgrounded()
        puzzles.onAppBackgrounded()
    }

    /**
     * The whole app came back. Only the screen in front may start its engine, so the play
     * engine never starts behind the review screen or the engine test screen.
     */
    fun onAppForegrounded() {
        play.onAppForegrounded(screenActive = screen == AppScreen.PLAY)
        if (screen == AppScreen.REVIEW) review.onAppForegrounded()
    }

    /** Stops the engine and its search when the activity goes away for good. */
    override fun onCleared() {
        val testEngine = engineTestManager
        engineTestManager = null
        play.close()
        puzzles.closeAll()
        games.close()
        openingExplorer.closeAll()
        settingsScreen.close()
        review.closeAll()
        soundPlayer.release()
        scope.cancel()
        if (testEngine != null) {
            // A new scope: the one above is cancelled, but the process must still stop.
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                runCatching { testEngine.stop() }
            }
        }
    }
}
