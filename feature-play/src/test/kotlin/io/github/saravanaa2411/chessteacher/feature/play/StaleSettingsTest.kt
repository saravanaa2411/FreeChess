package io.github.saravanaa2411.chessteacher.feature.play

import io.github.saravanaa2411.chessteacher.core.data.game.FakeGameRepository
import io.github.saravanaa2411.chessteacher.core.data.settings.SettingsRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * A settings store that sends the old stored value late, after the user made a new choice.
 * The screen must keep the new value.
 */
class StaleSettingsTest {

    private class LateSettings : SettingsRepository by FakeSettings() {
        private val hints = Channel<Boolean>(Channel.UNLIMITED)
        private val sound = Channel<Boolean>(Channel.UNLIMITED)
        private val botChat = Channel<Boolean>(Channel.UNLIMITED)

        var storedHints: Boolean? = null
        var storedSound: Boolean? = null
        var storedBotChat: Boolean? = null

        override val hintsEnabled: Flow<Boolean> = hints.receiveAsFlow()
        override val soundEnabled: Flow<Boolean> = sound.receiveAsFlow()
        override val botChatEnabled: Flow<Boolean> = botChat.receiveAsFlow()

        override suspend fun setHintsEnabled(enabled: Boolean) {
            storedHints = enabled
        }

        override suspend fun setSoundEnabled(enabled: Boolean) {
            storedSound = enabled
        }

        override suspend fun setBotChatEnabled(enabled: Boolean) {
            storedBotChat = enabled
        }

        /** The old stored Hint value arrives now. */
        fun deliverOldHints() {
            hints.trySend(true)
        }

        /** The old stored Sound value arrives now. */
        fun deliverOldSound() {
            sound.trySend(true)
        }

        /** The old stored Bot chat value arrives now. */
        fun deliverOldBotChat() {
            botChat.trySend(true)
        }
    }

    private fun playViewModel(settings: LateSettings, dispatcher: CoroutineDispatcher) =
        PlayViewModel(
            createEngine = { error("The test has no engine.") },
            repository = FakeGameRepository(),
            settingsRepository = settings,
            dispatcher = dispatcher,
        )

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun aLateOldHintsValueDoesNotOverwriteTheNewChoice() {
        val dispatcher = UnconfinedTestDispatcher()
        val settings = LateSettings()
        val viewModel = playViewModel(settings, dispatcher)
        viewModel.onColorChoice(ColorChoice.WHITE)
        viewModel.startGame()
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onHintsEnabledChange(false)
        dispatcher.scheduler.advanceUntilIdle()
        assertEquals(false, settings.storedHints)

        settings.deliverOldHints()
        dispatcher.scheduler.advanceUntilIdle()

        assertFalse(viewModel.uiState.value.hintsEnabled)
        assertFalse(viewModel.uiState.value.canHint)
        viewModel.close()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun aLateOldSoundValueDoesNotOverwriteTheNewChoice() {
        val dispatcher = UnconfinedTestDispatcher()
        val settings = LateSettings()
        val viewModel = playViewModel(settings, dispatcher)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onSoundEnabledChange(false)
        dispatcher.scheduler.advanceUntilIdle()
        assertEquals(false, settings.storedSound)

        settings.deliverOldSound()
        dispatcher.scheduler.advanceUntilIdle()

        assertFalse(viewModel.uiState.value.soundEnabled)
        viewModel.close()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun theSettingsScreenKeepsTheNewHintsChoiceAfterALateOldValue() {
        val dispatcher = UnconfinedTestDispatcher()
        val settings = LateSettings()
        val viewModel = SettingsViewModel(settings, dispatcher = dispatcher)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onHintsEnabledChange(false)
        dispatcher.scheduler.advanceUntilIdle()
        assertEquals(false, settings.storedHints)

        settings.deliverOldHints()
        dispatcher.scheduler.advanceUntilIdle()

        assertFalse(viewModel.uiState.value.hintsEnabled)
        viewModel.close()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun theSettingsScreenKeepsTheNewSoundChoiceAfterALateOldValue() {
        val dispatcher = UnconfinedTestDispatcher()
        val settings = LateSettings()
        val viewModel = SettingsViewModel(settings, dispatcher = dispatcher)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onSoundEnabledChange(false)
        dispatcher.scheduler.advanceUntilIdle()
        assertEquals(false, settings.storedSound)

        settings.deliverOldSound()
        dispatcher.scheduler.advanceUntilIdle()

        assertFalse(viewModel.uiState.value.soundEnabled)
        viewModel.close()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun theSettingsScreenKeepsTheNewBotChatChoiceAfterALateOldValue() {
        val dispatcher = UnconfinedTestDispatcher()
        val settings = LateSettings()
        val viewModel = SettingsViewModel(settings, dispatcher = dispatcher)
        dispatcher.scheduler.advanceUntilIdle()

        viewModel.onBotChatEnabledChange(false)
        dispatcher.scheduler.advanceUntilIdle()
        assertEquals(false, settings.storedBotChat)

        settings.deliverOldBotChat()
        dispatcher.scheduler.advanceUntilIdle()

        assertFalse(viewModel.uiState.value.botChatEnabled)
        viewModel.close()
    }
}
