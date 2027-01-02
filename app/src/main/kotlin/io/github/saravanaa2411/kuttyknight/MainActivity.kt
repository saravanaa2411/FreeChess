package io.github.saravanaa2411.kuttyknight

import android.app.Activity
import android.app.ActivityManager
import android.content.ComponentCallbacks2
import android.content.pm.ApplicationInfo
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import io.github.saravanaa2411.kuttyknight.core.data.ChessDatabase
import io.github.saravanaa2411.kuttyknight.core.data.bot.BotCatalog
import io.github.saravanaa2411.kuttyknight.core.data.game.RoomGameRepository
import io.github.saravanaa2411.kuttyknight.core.data.messages.BotMessagesCatalog
import io.github.saravanaa2411.kuttyknight.core.data.mistake.RoomMistakeRepository
import io.github.saravanaa2411.kuttyknight.core.data.opening.BundledOpeningBook
import io.github.saravanaa2411.kuttyknight.core.data.opening.BundledOpeningLineRepository
import io.github.saravanaa2411.kuttyknight.core.data.opening.RoomOpeningProgressRepository
import io.github.saravanaa2411.kuttyknight.core.data.puzzle.BundledPuzzleRepository
import io.github.saravanaa2411.kuttyknight.core.data.puzzle.RoomPuzzleProgressRepository
import io.github.saravanaa2411.kuttyknight.core.data.review.RoomReviewRepository
import io.github.saravanaa2411.kuttyknight.core.data.settings.AppBoardStyle
import io.github.saravanaa2411.kuttyknight.core.data.settings.AppMode
import io.github.saravanaa2411.kuttyknight.core.data.settings.AppTheme
import io.github.saravanaa2411.kuttyknight.core.data.settings.DataStoreSettings
import io.github.saravanaa2411.kuttyknight.core.engine.EngineManager
import io.github.saravanaa2411.kuttyknight.core.engine.EngineMemory
import io.github.saravanaa2411.kuttyknight.core.engine.EngineOptions
import androidx.compose.ui.res.stringResource
import io.github.saravanaa2411.kuttyknight.feature.openings.OpeningExplorerScreen
import io.github.saravanaa2411.kuttyknight.feature.openings.OpeningScreen
import io.github.saravanaa2411.kuttyknight.feature.play.EngineTestScreen
import io.github.saravanaa2411.kuttyknight.feature.play.GamesScreen
import io.github.saravanaa2411.kuttyknight.feature.play.ModeChoiceScreen
import io.github.saravanaa2411.kuttyknight.feature.play.PlayScreen
import io.github.saravanaa2411.kuttyknight.feature.play.SettingsScreen
import io.github.saravanaa2411.kuttyknight.feature.play.SoundPoolPlayer
import io.github.saravanaa2411.kuttyknight.feature.puzzles.PuzzleScreen
import io.github.saravanaa2411.kuttyknight.feature.review.AndroidStallMonitor
import io.github.saravanaa2411.kuttyknight.feature.review.ReviewBenchmarkPanel
import io.github.saravanaa2411.kuttyknight.feature.review.ReviewReportEnvironment
import io.github.saravanaa2411.kuttyknight.feature.review.ReviewScreen
import io.github.saravanaa2411.kuttyknight.feature.play.VibratorHaptics
import io.github.saravanaa2411.kuttyknight.ui.theme.BoardStyle
import io.github.saravanaa2411.kuttyknight.ui.theme.KuttyKnightTheme
import io.github.saravanaa2411.kuttyknight.ui.theme.LocalKuttyColors
import io.github.saravanaa2411.kuttyknight.ui.theme.ThemeStyle
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {

    private lateinit var viewModel: MainViewModel

    /**
     * Stops the engine when the whole app goes to the background, and starts it again when the
     * app comes back. The game and the board are not touched.
     */
    private val appLifecycle = object : DefaultLifecycleObserver {
        override fun onStop(owner: LifecycleOwner) {
            viewModel.onAppBackgrounded()
        }

        override fun onStart(owner: LifecycleOwner) {
            viewModel.onAppForegrounded()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Draw behind the system bars, then keep the content inside the safe area.
        enableEdgeToEdge()
        // The engine binary is packaged as libstockfish.so and run from nativeLibraryDir.
        val enginePath = applicationInfo.nativeLibraryDir + "/libstockfish.so"
        val debuggable = (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        val debugLog: ((String) -> Unit)? = if (debuggable) { message ->
            Log.d("ChessEngine", message)
        } else {
            null
        }
        val database = ChessDatabase.create(applicationContext)
        val repository = RoomGameRepository(database.savedGameDao())
        val reviewRepository = RoomReviewRepository(database.gameReviewDao())
        val puzzleRepository = BundledPuzzleRepository(applicationContext)
        val puzzleProgressRepository = RoomPuzzleProgressRepository(database.puzzleProgressDao())
        val openingBook = BundledOpeningBook(applicationContext)
        val openingLines = BundledOpeningLineRepository(applicationContext)
        val openingProgress = RoomOpeningProgressRepository(database.openingProgressDao())
        val mistakeRepository = RoomMistakeRepository(database.mistakePuzzleDao())
        val settings = DataStoreSettings.create(applicationContext)
        val engineOptions = engineOptions()
        val versionName = runCatching {
            packageManager.getPackageInfo(packageName, 0).versionName
        }.getOrNull().orEmpty()
        // Debug-only timing report facts. Release builds get null and show no report.
        val reportEnvironment = if (debuggable) {
            ReviewReportEnvironment(
                appVersion = versionName,
                gitCommit = BuildConfig.GIT_COMMIT,
                phoneModel = Build.MODEL,
                androidVersion = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
                cores = Runtime.getRuntime().availableProcessors(),
                ramBytes = totalRamBytes(),
            )
        } else {
            null
        }
        // The sounds load once and stay until the view model goes away.
        val soundPlayer = SoundPoolPlayer(applicationContext)
        val haptics = VibratorHaptics(applicationContext)
        val bots = BotCatalog.load(applicationContext)
        val botMessages = BotMessagesCatalog.load(applicationContext, bots.map { it.id }.toSet())
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                MainViewModel(
                    createEngine = { EngineManager(enginePath) },
                    repository = repository,
                    reviewRepository = reviewRepository,
                    settings = settings,
                    engineOptions = engineOptions,
                    debugLog = debugLog,
                    soundPlayer = soundPlayer,
                    haptics = haptics,
                    bots = bots,
                    botMessages = botMessages,
                    reportEnvironment = reportEnvironment,
                    newStallMonitor = { AndroidStallMonitor() },
                    puzzleRepository = puzzleRepository,
                    puzzleProgressRepository = puzzleProgressRepository,
                    openingBook = openingBook,
                    openingLineRepository = openingLines,
                    openingProgressRepository = openingProgress,
                    mistakeRepository = mistakeRepository,
                ) as T
        }
        viewModel = ViewModelProvider(this, factory)[MainViewModel::class.java]
        ProcessLifecycleOwner.get().lifecycle.addObserver(appLifecycle)

        setContent {
            val darkTheme = when (viewModel.theme) {
                AppTheme.LIGHT -> false
                AppTheme.DARK -> true
                AppTheme.FOLLOW_PHONE -> isSystemInDarkTheme()
            }
            val style = if (viewModel.mode == AppMode.KIDS) ThemeStyle.KIDS else ThemeStyle.ADULT
            val boardStyle = when (viewModel.boardStyle) {
                AppBoardStyle.CLASSIC -> BoardStyle.CLASSIC
                AppBoardStyle.WARM -> BoardStyle.WARM
                AppBoardStyle.OCEAN -> BoardStyle.OCEAN
                AppBoardStyle.HIGH_CONTRAST -> BoardStyle.HIGH_CONTRAST
            }
            // The text size is the size of the phone times the choice in Settings.
            KuttyKnightTheme(
                style = style,
                darkTheme = darkTheme,
                fontScale = viewModel.textSize.scale,
                boardStyle = boardStyle,
            ) {
                SystemBarsEffect(darkTheme)
                val colors = LocalKuttyColors.current
                CompositionLocalProvider(LocalContentColor provides colors.onBackground) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(colors.systemBarBackground),
                ) {
                    // The loading screen shows once at the start, not again on a rotation.
                    var showSplash by rememberSaveable { mutableStateOf(true) }
                    if (showSplash) {
                        LaunchedEffect(Unit) {
                            delay(SPLASH_MILLIS)
                            showSplash = false
                        }
                        SplashScreen()
                    } else {
                        Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                            if (viewModel.askForMode) {
                                // The first launch: the app cannot go on without this choice.
                                ModeChoiceScreen(onChoose = viewModel::chooseMode)
                            } else {
                                when (viewModel.screen) {
                    AppScreen.HOME -> HomeScreen(
                        mode = viewModel.mode ?: AppMode.ADULT,
                        showEngineTest = debuggable,
                        onPlay = viewModel::showPlay,
                        onPuzzles = viewModel::openPuzzles,
                        onOpenings = viewModel::openOpenings,
                        onMyGames = viewModel::openGames,
                        onSettings = viewModel::openSettings,
                        onEngineTest = viewModel::openEngineTest,
                    )

                    AppScreen.ENGINE_TEST -> {
                        // Back on the engine test screen returns to the game. The engine test
                        // screen uses the engine of the view model, which the view model stops
                        // on the way back, so only one engine is ever alive.
                        BackHandler { viewModel.onBack() }
                        Column(Modifier.fillMaxSize()) {
                            TextButton(onClick = viewModel::showHome) {
                                Text(stringResource(R.string.home_back))
                            }
                            val benchmarkEnvironment = viewModel.reportEnvironment
                            EngineTestScreen(
                                manager = viewModel.engineTestManager,
                                bots = viewModel.bots,
                                modifier = Modifier.weight(1f),
                                benchmark = benchmarkEnvironment?.let { env ->
                                    { enabled, onRunningChange ->
                                        ReviewBenchmarkPanel(
                                            manager = viewModel.engineTestManager,
                                            environment = env,
                                            enabled = enabled,
                                            newStallMonitor = { AndroidStallMonitor() },
                                            onRunningChange = onRunningChange,
                                        )
                                    }
                                },
                            )
                        }
                    }

                    AppScreen.GAMES -> {
                        BackHandler { viewModel.onBack() }
                        GamesScreen(
                            viewModel = viewModel.games,
                            mode = viewModel.mode ?: AppMode.ADULT,
                            onBack = viewModel::showHome,
                            onSettings = viewModel::openSettings,
                            onOpenReview = viewModel::openReview,
                        )
                    }

                    AppScreen.PUZZLES -> {
                        BackHandler { viewModel.onBack() }
                        PuzzleScreen(
                            viewModel = viewModel.puzzles,
                            mode = viewModel.mode ?: AppMode.ADULT,
                            onBack = { viewModel.onBack() },
                            onOpenReview = { gameId, ply -> viewModel.openReview(gameId, ply) },
                        )
                    }

                    AppScreen.OPENINGS -> {
                        BackHandler {
                            if (viewModel.openings.uiState.value.inLine) {
                                viewModel.openings.onBackToLines()
                            } else {
                                viewModel.onBack()
                            }
                        }
                        OpeningScreen(
                            viewModel = viewModel.openings,
                            mode = viewModel.mode ?: AppMode.ADULT,
                            onBack = { viewModel.onBack() },
                            onExplore = viewModel::openOpeningExplorer,
                        )
                    }

                    AppScreen.OPENING_EXPLORER -> {
                        BackHandler { viewModel.onBack() }
                        OpeningExplorerScreen(
                            viewModel = viewModel.openingExplorer,
                            mode = viewModel.mode ?: AppMode.ADULT,
                            onBack = { viewModel.onBack() },
                        )
                    }

                    AppScreen.SETTINGS -> {
                        BackHandler { viewModel.closeSettings() }
                        SettingsScreen(
                            viewModel = viewModel.settingsScreen,
                            version = versionName,
                            onBack = viewModel::closeSettings,
                            onModeSelected = viewModel::onModeChanged,
                            onThemeSelected = viewModel::onThemeChanged,
                            onBoardStyleSelected = viewModel::onBoardStyleChanged,
                        )
                    }

                    AppScreen.REVIEW -> {
                        BackHandler { viewModel.onBack() }
                        ReviewScreen(
                            viewModel = viewModel.review,
                            mode = viewModel.mode ?: AppMode.ADULT,
                            onBack = viewModel::closeReview,
                        )
                    }

                    AppScreen.PLAY -> {
                        BackHandler { viewModel.onBack() }
                        PlayScreen(
                            viewModel = viewModel.play,
                            onOpenGames = viewModel::openGames,
                            onOpenSettings = viewModel::openSettings,
                            onOpenReview = viewModel::openReview,
                        )
                    }
                                }
                            }
                        }
                    }
                }
                }
            }
        }
    }

    /** Sets the status and navigation bar icons to match the Light or Dark theme. */
    @Composable
    private fun SystemBarsEffect(darkTheme: Boolean) {
        val view = LocalView.current
        SideEffect {
            if (view.isInEditMode) return@SideEffect
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    /**
     * Frees the engine when the system needs memory. The UI hidden level and above, and the
     * critical level, stop the engine the same way as the background does.
     */
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL ||
            level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN
        ) {
            viewModel.play.onLowMemory()
        }
    }

    override fun onDestroy() {
        ProcessLifecycleOwner.get().lifecycle.removeObserver(appLifecycle)
        super.onDestroy()
    }

    /** The engine memory options for the RAM of this phone. */
    private fun engineOptions(): EngineOptions =
        EngineMemory.optionsFor(totalRamBytes())

    /** Total RAM of this phone in bytes. */
    private fun totalRamBytes(): Long {
        val activityManager = getSystemService(ActivityManager::class.java)
        val info = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(info)
        return info.totalMem
    }
}
