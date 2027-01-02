package io.github.saravanaa2411.kuttyknight

import io.github.saravanaa2411.kuttyknight.core.chess.Color
import io.github.saravanaa2411.kuttyknight.core.chess.GameState
import io.github.saravanaa2411.kuttyknight.core.chess.Square
import io.github.saravanaa2411.kuttyknight.core.data.game.GameOutcome
import io.github.saravanaa2411.kuttyknight.core.data.game.GameRecord
import io.github.saravanaa2411.kuttyknight.core.data.game.GameRepository
import io.github.saravanaa2411.kuttyknight.core.data.game.SavedGame
import io.github.saravanaa2411.kuttyknight.core.data.review.GameReview
import io.github.saravanaa2411.kuttyknight.core.data.review.ReviewPly
import io.github.saravanaa2411.kuttyknight.core.data.review.ReviewRepository
import io.github.saravanaa2411.kuttyknight.core.data.settings.AppBoardStyle
import io.github.saravanaa2411.kuttyknight.core.data.settings.AppMode
import io.github.saravanaa2411.kuttyknight.core.data.settings.AppTextSize
import io.github.saravanaa2411.kuttyknight.core.data.settings.AppTheme
import io.github.saravanaa2411.kuttyknight.core.data.settings.SettingsRepository
import io.github.saravanaa2411.kuttyknight.core.data.settings.SoundVolume
import io.github.saravanaa2411.kuttyknight.core.engine.EngineManager
import io.github.saravanaa2411.kuttyknight.core.engine.FakeEngineProcess
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import java.util.concurrent.CopyOnWriteArrayList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class MainViewModelTest {

    private fun square(name: String) = Square.of(name)!!

    /** A repository with no games. The app tests never save anything they read back. */
    private class EmptyRepository : GameRepository {
        override suspend fun save(id: Long?, record: GameRecord): Long = id ?: 1L

        override suspend fun importGame(record: GameRecord): Long = 1L

        override suspend fun discard(id: Long) = Unit

        override suspend fun unfinished(): SavedGame? = null

        override fun observeGames(): Flow<List<SavedGame>> = flowOf(emptyList())

        override suspend fun game(id: Long): SavedGame? = null

        override suspend fun delete(id: Long) = Unit

        override suspend fun abandonUnfinished() = Unit
    }

    /** No reviews stored. The app tests never read one back. */
    private class EmptyReviewRepository : ReviewRepository {
        override suspend fun list(gameId: Long): List<GameReview> = emptyList()

        override suspend fun load(gameId: Long, speed: String): GameReview? = null

        override suspend fun saveMeta(
            gameId: Long,
            speed: String,
            moveCount: Int,
            pliesDone: Int,
            nodesPerSecond: Long?,
            completed: Boolean,
        ) = Unit

        override suspend fun savePly(ply: ReviewPly) = Unit

        override suspend fun delete(gameId: Long, speed: String) = Unit

        override suspend fun latestNodesPerSecond(): Long? = null
    }

    /** The settings in memory. [initialMode] null means the first launch. */
    private class FakeSettings(initialMode: AppMode?) : SettingsRepository {
        private val modeFlow = MutableStateFlow(initialMode)
        private val themeFlow = MutableStateFlow(AppTheme.FOLLOW_PHONE)
        private val boardStyleFlow = MutableStateFlow(AppBoardStyle.CLASSIC)
        private val textSizeFlow = MutableStateFlow(AppTextSize.NORMAL)
        private val calibrationFlow = MutableStateFlow<Long?>(null)

        var storedMode: AppMode? = null
        var storedTheme: AppTheme? = null
        var storedBoardStyle: AppBoardStyle? = null
        var storedSound: Boolean? = null
        var storedVolume: SoundVolume? = null
        var storedTextSize: AppTextSize? = null
        var storedCoordinates: Boolean? = null
        var storedHints: Boolean? = null
        var storedHaptics: Boolean? = null
        var storedBotChat: Boolean? = null
        var storedReviewCalibrationNps: Long? = null

        override val mode: Flow<AppMode?> = modeFlow
        override val theme: Flow<AppTheme> = themeFlow
        override val boardStyle: Flow<AppBoardStyle> = boardStyleFlow
        override val soundEnabled: Flow<Boolean> = flowOf(true)
        override val soundVolume: Flow<SoundVolume> = flowOf(SoundVolume.LOW)
        override val hapticsEnabled: Flow<Boolean> = flowOf(false)
        override val hintsEnabled: Flow<Boolean> = flowOf(true)
        override val textSize: Flow<AppTextSize> = textSizeFlow
        override val showCoordinates: Flow<Boolean> = flowOf(true)
        override val botChatEnabled: Flow<Boolean> = flowOf(true)
        override val reviewCalibrationNps: Flow<Long?> = calibrationFlow

        override suspend fun setMode(mode: AppMode) {
            storedMode = mode
            modeFlow.value = mode
        }

        override suspend fun setTheme(theme: AppTheme) {
            storedTheme = theme
            themeFlow.value = theme
        }

        override suspend fun setBoardStyle(style: AppBoardStyle) {
            storedBoardStyle = style
            boardStyleFlow.value = style
        }

        override suspend fun setSoundEnabled(enabled: Boolean) {
            storedSound = enabled
        }

        override suspend fun setSoundVolume(volume: SoundVolume) {
            storedVolume = volume
        }

        override suspend fun setHapticsEnabled(enabled: Boolean) {
            storedHaptics = enabled
        }

        override suspend fun setHintsEnabled(enabled: Boolean) {
            storedHints = enabled
        }

        override suspend fun setTextSize(size: AppTextSize) {
            storedTextSize = size
            textSizeFlow.value = size
        }

        override suspend fun setShowCoordinates(show: Boolean) {
            storedCoordinates = show
        }

        override suspend fun setBotChatEnabled(enabled: Boolean) {
            storedBotChat = enabled
        }

        override suspend fun setReviewCalibrationNps(nps: Long) {
            storedReviewCalibrationNps = nps
            calibrationFlow.value = nps
        }
    }

    private class Harness(initialMode: AppMode? = AppMode.ADULT) {
        val fake = FakeEngineProcess()
        val settings = FakeSettings(initialMode)
        val viewModel = MainViewModel(
            createEngine = {
                EngineManager(createProcess = { fake }, handshakeTimeoutMillis = 2_000)
            },
            repository = EmptyRepository(),
            reviewRepository = EmptyReviewRepository(),
            settings = settings,
        )

        fun await(what: String, timeoutMillis: Long = 5_000, condition: () -> Boolean) {
            val deadline = System.currentTimeMillis() + timeoutMillis
            while (System.currentTimeMillis() < deadline) {
                if (condition()) return
                Thread.sleep(10)
            }
            fail("Timed out waiting until $what")
        }
    }

    @Test
    fun theAppStartsOnTheHomeScreen() {
        assertEquals(AppScreen.HOME, Harness().viewModel.screen)
    }

    @Test
    fun backOnTheHomeScreenIsNotHandled() {
        val vm = Harness().viewModel

        assertFalse(vm.onBack())
        assertEquals(AppScreen.HOME, vm.screen)
    }

    @Test
    fun backOnThePlayScreenGoesHome() {
        val harness = Harness()
        val vm = harness.viewModel
        vm.showPlay()
        harness.await("the play screen opens") { vm.screen == AppScreen.PLAY }

        assertTrue(vm.onBack())

        harness.await("the home screen is back") { vm.screen == AppScreen.HOME }
    }

    @Test
    fun backOnTheOpeningsScreenGoesHome() {
        val harness = Harness()
        val vm = harness.viewModel

        vm.openOpenings()
        assertEquals(AppScreen.OPENINGS, vm.screen)
        assertTrue(vm.onBack())

        harness.await("the home screen is back") { vm.screen == AppScreen.HOME }
    }

    @Test
    fun explorerOpensFromOpeningsAndBackReturnsToOpenings() {
        val harness = Harness()
        val vm = harness.viewModel

        vm.openOpeningExplorer()
        assertEquals("The explorer does not open from Home", AppScreen.HOME, vm.screen)

        vm.openOpenings()
        assertEquals(AppScreen.OPENINGS, vm.screen)
        vm.openOpeningExplorer()
        assertEquals(AppScreen.OPENING_EXPLORER, vm.screen)
        assertTrue(vm.onBack())

        assertEquals(AppScreen.OPENINGS, vm.screen)
    }

    @Test
    fun backOnThePuzzlesScreenGoesHome() {
        val harness = Harness()
        val vm = harness.viewModel
        vm.openPuzzles()
        assertEquals(AppScreen.PUZZLES, vm.screen)

        assertTrue(vm.onBack())

        harness.await("the home screen is back") { vm.screen == AppScreen.HOME }
    }

    @Test
    fun backOnTheEngineTestScreenReturnsHome() {
        val harness = Harness()
        harness.viewModel.openEngineTest()
        harness.await("the test screen opens") { harness.viewModel.screen == AppScreen.ENGINE_TEST }

        assertTrue(harness.viewModel.onBack())

        harness.await("the home screen is back") { harness.viewModel.screen == AppScreen.HOME }
    }

    @Test
    fun backOnTheGamesScreenReturnsHome() {
        val harness = Harness()
        harness.viewModel.openGames()
        assertEquals(AppScreen.GAMES, harness.viewModel.screen)

        assertTrue(harness.viewModel.onBack())

        harness.await("the home screen is back") { harness.viewModel.screen == AppScreen.HOME }
    }

    @Test
    fun theHomeButtonReturnsHomeFromTheEngineTest() {
        val harness = Harness()
        harness.viewModel.openEngineTest()
        harness.await("the test screen opens") { harness.viewModel.screen == AppScreen.ENGINE_TEST }

        harness.viewModel.showHome()

        harness.await("the home screen is back") { harness.viewModel.screen == AppScreen.HOME }
    }

    @Test
    fun theGameSurvivesAnEngineTestVisit() {
        val harness = Harness()
        val vm = harness.viewModel
        vm.play.startGame()
        vm.play.onDrop(square("e2"), square("e4"))
        vm.play.flip()

        vm.openEngineTest()
        harness.await("the test screen opens") { vm.screen == AppScreen.ENGINE_TEST }
        vm.onBack()
        harness.await("the home screen is back") { vm.screen == AppScreen.HOME }
        vm.showPlay()
        harness.await("the play screen is back") { vm.screen == AppScreen.PLAY }

        val state = vm.play.uiState.value
        assertEquals(listOf("e4"), state.moveHistory)
        assertEquals(Color.BLACK, state.board.orientation)
        assertEquals(Color.WHITE, state.board.pieces[square("e4")]?.color)
    }

    @Test
    fun theGameListIsSeparateFromTheGame() {
        val vm = Harness().viewModel

        vm.openGames()

        assertNotNull(vm.games)
        assertEquals(AppScreen.GAMES, vm.screen)
        assertEquals(0, vm.play.uiState.value.moveHistory.size)
    }

    @Test
    fun theEngineTestScreenStopsThePlayEngineFirst() {
        val harness = Harness()
        val vm = harness.viewModel
        vm.play.startSession()
        harness.await("the play engine is ready") { vm.play.uiState.value.engineReady }

        vm.openEngineTest()

        harness.await("the test screen opens") { vm.screen == AppScreen.ENGINE_TEST }
        assertFalse("The play engine must be stopped", vm.play.uiState.value.engineReady)
        assertTrue("The play engine must get quit", harness.fake.commands("quit").isNotEmpty())
        assertNotNull("The test screen gets its own engine", vm.engineTestManager)
        vm.play.close()
    }

    @Test
    fun theFirstLaunchAsksWhoIsPlaying() {
        val harness = Harness(initialMode = null)

        harness.await("the settings are read") { harness.viewModel.settingsLoaded }

        assertTrue("The first launch must ask", harness.viewModel.askForMode)
        assertNull(harness.viewModel.mode)
    }

    @Test
    fun aUserWithAModeIsNotAskedAgain() {
        val harness = Harness(initialMode = AppMode.KIDS)

        harness.await("the settings are read") { harness.viewModel.settingsLoaded }

        assertFalse(harness.viewModel.askForMode)
        assertEquals(AppMode.KIDS, harness.viewModel.mode)
    }

    @Test
    fun theModeChoiceIsStoredAndTheQuestionIsGone() {
        val harness = Harness(initialMode = null)
        harness.await("the settings are read") { harness.viewModel.settingsLoaded }

        harness.viewModel.chooseMode(AppMode.KIDS)

        assertEquals(AppMode.KIDS, harness.viewModel.mode)
        assertFalse("The question comes only once", harness.viewModel.askForMode)
        harness.await("the choice is stored") { harness.settings.storedMode == AppMode.KIDS }
    }

    @Test
    fun theMuteButtonTogglesTheSoundAndStoresIt() {
        val harness = Harness()
        val vm = harness.viewModel
        harness.await("the sound setting is read") { vm.play.uiState.value.soundEnabled }

        vm.play.onSoundToggle()
        harness.await("the sound is off") { harness.settings.storedSound == false }
        assertFalse(vm.play.uiState.value.soundEnabled)

        vm.play.onSoundToggle()
        harness.await("the sound is on again") { harness.settings.storedSound == true }
        assertTrue(vm.play.uiState.value.soundEnabled)
    }

    @Test
    fun reviewOpensFromMyGamesAndBackReturnsThere() {
        val harness = Harness()
        val vm = harness.viewModel
        vm.openGames()

        vm.openReview(5L)

        harness.await("the review screen opens") { vm.screen == AppScreen.REVIEW }
        assertTrue(vm.onBack())
        assertEquals(AppScreen.GAMES, vm.screen)
    }

    @Test
    fun reviewOpensFromAFinishedGameAndStopsThePlayEngine() {
        val harness = Harness()
        val vm = harness.viewModel
        vm.showPlay()
        harness.await("the play screen opens") { vm.screen == AppScreen.PLAY }
        vm.play.startSession()
        harness.await("the play engine is ready") { vm.play.uiState.value.engineReady }

        vm.openReview(5L)

        harness.await("the review screen opens") { vm.screen == AppScreen.REVIEW }
        assertFalse("The play engine must be stopped", vm.play.uiState.value.engineReady)
        assertTrue("The play engine must get quit", harness.fake.commands("quit").isNotEmpty())
        assertTrue(vm.onBack())
        assertEquals(AppScreen.PLAY, vm.screen)
        vm.play.close()
    }

    @Test
    fun returningToTheReviewScreenFromTheBackgroundNeverStartsTwoEngines() {
        val pgn = "1. e4 e5 2. Nf3 *"
        val state = GameState.fromPgn(pgn)!!
        val saved = SavedGame(
            id = 3L,
            startedAt = 1_000L,
            updatedAt = 2_000L,
            pgn = pgn,
            fen = state.toFen(),
            humanColor = Color.WHITE,
            level = 5,
            outcome = GameOutcome.WHITE_WINS,
            title = null,
            moveCount = state.uciHistory.size,
        )
        val gameRepository = object : GameRepository {
            override suspend fun save(id: Long?, record: GameRecord): Long = id ?: 1L
            override suspend fun importGame(record: GameRecord): Long = 1L
            override suspend fun discard(id: Long) = Unit
            override suspend fun unfinished(): SavedGame? = null
            override fun observeGames(): Flow<List<SavedGame>> = flowOf(listOf(saved))
            override suspend fun game(id: Long): SavedGame? = saved.takeIf { it.id == id }
            override suspend fun delete(id: Long) = Unit
            override suspend fun abandonUnfinished() = Unit
        }
        val engines = CopyOnWriteArrayList<FakeEngineProcess>()
        val vm = MainViewModel(
            createEngine = {
                EngineManager(
                    createProcess = { FakeEngineProcess().also { engines += it } },
                    handshakeTimeoutMillis = 2_000,
                )
            },
            repository = gameRepository,
            reviewRepository = EmptyReviewRepository(),
            settings = FakeSettings(AppMode.ADULT),
        )
        fun await(what: String, condition: () -> Boolean) {
            val deadline = System.currentTimeMillis() + 5_000
            while (System.currentTimeMillis() < deadline) {
                if (condition()) return
                Thread.sleep(20)
            }
            fail("Timed out waiting until $what")
        }

        // A game is on in play: its engine runs.
        vm.play.startGame()
        vm.play.startSession()
        await("the play engine is ready") { vm.play.uiState.value.engineReady }
        assertEquals(1, engines.count { it.isAliveNow })

        // The review screen opens from My games: only the review engine runs.
        vm.openGames()
        vm.openReview(3L)
        await("the review game is loaded and analysed") {
            vm.screen == AppScreen.REVIEW && vm.review.uiState.value.game != null && !vm.review.uiState.value.busy
        }
        assertEquals("Only the review engine runs", 1, engines.count { it.isAliveNow })

        // Background and return: the play engine must not start behind the review screen.
        vm.onAppBackgrounded()
        await("both engines are stopped in the background") { engines.none { it.isAliveNow } }
        vm.onAppForegrounded()
        await("the review analysis runs after the return") {
            engines.any { it.isAliveNow } && !vm.review.uiState.value.busy
        }
        Thread.sleep(500)
        assertEquals(
            "Never more than one Stockfish after background and return",
            1,
            engines.count { it.isAliveNow },
        )
        assertFalse("The play engine stays off behind the review screen", vm.play.uiState.value.engineReady)
    }

    @Test
    fun settingsOpenFromHomeAndBackReturnsHome() {
        val harness = Harness()
        val vm = harness.viewModel

        vm.openSettings()
        assertEquals(AppScreen.SETTINGS, vm.screen)

        assertTrue(vm.onBack())
        harness.await("the home screen is back") { vm.screen == AppScreen.HOME }
    }

    @Test
    fun settingsOpenFromMyGamesAndBackReturnsHome() {
        val harness = Harness()
        val vm = harness.viewModel

        vm.openGames()
        vm.openSettings()
        assertEquals(AppScreen.SETTINGS, vm.screen)

        vm.closeSettings()
        harness.await("the home screen is back") { vm.screen == AppScreen.HOME }
    }
}
