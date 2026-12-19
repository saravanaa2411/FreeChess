package io.github.saravanaa2411.chessteacher.feature.play

import io.github.saravanaa2411.chessteacher.core.data.bot.Bot
import io.github.saravanaa2411.chessteacher.core.data.bot.BotStyle
import io.github.saravanaa2411.chessteacher.core.data.game.FakeGameRepository
import io.github.saravanaa2411.chessteacher.core.engine.EngineManager
import io.github.saravanaa2411.chessteacher.core.engine.FakeEngineProcess
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The bot picker of the start dialog. */
class BotPickerTest {

    private val pip = Bot("pip", "Pip", "chick", "Learns the rules.", BotStyle.AGGRESSIVE, 1)
    private val nora = Bot("nora", "Nora", "bunny", "Plays safe.", BotStyle.DEFENSIVE, 2)
    private val toby = Bot("toby", "Toby", "turtle", "Waits for a slip.", BotStyle.DEFENSIVE, 5)
    private val zara = Bot("zara", "Zara", "fox", "Loves a fork.", BotStyle.TACTICAL, 4)
    private val bots = listOf(pip, nora, zara, toby)

    private fun viewModel(list: List<Bot> = bots): PlayViewModel = PlayViewModel(
        createEngine = { EngineManager(createProcess = { FakeEngineProcess() }, handshakeTimeoutMillis = 2_000) },
        repository = FakeGameRepository(),
        settingsRepository = FakeSettings(),
        dispatcher = Dispatchers.Default,
        bots = list,
    )

    @Test
    fun theStartDialogListsTheBotsAndTheDefaultBot() {
        val vm = viewModel()

        val state = vm.uiState.value
        assertEquals(listOf(pip, nora, zara, toby), state.bots)
        assertTrue(state.showSetup)
        assertEquals(toby, state.setup.bot)
        assertEquals(5, state.setup.level)
        vm.close()
    }

    @Test
    fun choosingABotSetsTheLevelOfTheGame() {
        val vm = viewModel()

        vm.onBotChoice(nora)

        assertEquals(nora, vm.uiState.value.setup.bot)
        assertEquals(2, vm.uiState.value.setup.level)

        vm.startGame()

        val state = vm.uiState.value
        assertEquals(nora, state.setup.bot)
        assertEquals(2, state.level)
        assertEquals(false, state.showSetup)
        vm.close()
    }

    @Test
    fun choosingABotIsIgnoredAfterTheGameStarts() {
        val vm = viewModel()
        vm.onBotChoice(zara)
        vm.startGame()

        vm.onBotChoice(pip)

        assertEquals(zara, vm.uiState.value.setup.bot)
        assertEquals(4, vm.uiState.value.level)
        vm.close()
    }

    @Test
    fun aBotOutsideTheListIsNotChosen() {
        val vm = viewModel()

        vm.onBotChoice(Bot("other", "Other", "robot", "?", BotStyle.BALANCED, 10))

        assertEquals(toby, vm.uiState.value.setup.bot)
        assertEquals(5, vm.uiState.value.setup.level)
        vm.close()
    }

    @Test
    fun withNoBotListThePickerHasNoChoice() {
        val vm = viewModel(emptyList())

        assertTrue(vm.uiState.value.bots.isEmpty())
        assertNull(vm.uiState.value.setup.bot)
        vm.close()
    }

    @Test
    fun randomBotPicksOneOfTheBotsWithItsLevel() {
        val vm = viewModel()
        val seen = mutableSetOf<String>()
        repeat(40) {
            vm.onRandomBotChoice()
            val chosen = vm.uiState.value.setup.bot
            assertTrue("Random bot must be one of the list", chosen in bots)
            assertEquals(chosen!!.level, vm.uiState.value.setup.level)
            seen += chosen.id
        }
        assertTrue("Random bot should reach more than one bot", seen.size > 1)
        vm.close()
    }

    @Test
    fun choosingLevelWithoutABotGivesAPlainGame() {
        val vm = viewModel()

        vm.onNoBotChoice()
        assertNull(vm.uiState.value.setup.bot)
        vm.onLevelChange(8)
        assertEquals(8, vm.uiState.value.setup.level)

        vm.startGame()

        val state = vm.uiState.value
        assertNull(state.setup.bot)
        assertEquals(8, state.level)
        vm.close()
    }
}
