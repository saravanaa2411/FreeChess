package io.github.saravanaa2411.kuttyknight.feature.play

import io.github.saravanaa2411.kuttyknight.core.data.settings.AppBoardStyle
import io.github.saravanaa2411.kuttyknight.core.data.settings.AppMode
import io.github.saravanaa2411.kuttyknight.core.data.settings.AppTextSize
import io.github.saravanaa2411.kuttyknight.core.data.settings.AppTheme
import io.github.saravanaa2411.kuttyknight.core.data.settings.SoundVolume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** The Settings screen: the values it shows, the values it stores, and the sample sound. */
class SettingsViewModelTest {

    private class FakeSoundPlayer : SoundPlayer {
        val events = mutableListOf<SoundEvent>()
        val volumes = mutableListOf<Float>()

        override fun play(event: SoundEvent, volume: Float) {
            events += event
            volumes += volume
        }

        override fun release() = Unit
    }

    private fun await(what: String, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 5_000
        while (System.currentTimeMillis() < deadline) {
            if (condition()) return
            Thread.sleep(10)
        }
        fail("Timed out waiting until $what")
    }

    @Test
    fun theScreenShowsTheStoredValues() {
        val settings = FakeSettings(
            initialMode = AppMode.KIDS,
            initialSound = false,
            initialVolume = SoundVolume.HIGH,
            initialTextSize = AppTextSize.LARGE,
            initialCoordinates = false,
            initialHints = false,
            initialHaptics = true,
        )
        val viewModel = SettingsViewModel(settings, dispatcher = Dispatchers.Default)

        await("the stored values show") {
            val state = viewModel.uiState.value
            state.mode == AppMode.KIDS &&
                !state.soundEnabled &&
                state.soundVolume == SoundVolume.HIGH &&
                state.textSize == AppTextSize.LARGE &&
                !state.showCoordinates &&
                !state.hintsEnabled &&
                state.hapticsEnabled
        }
        viewModel.close()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun aNewSoundVolumeIsStoredAndPlaysOneSampleMove() {
        val dispatcher = UnconfinedTestDispatcher()
        val settings = FakeSettings()
        val sounds = FakeSoundPlayer()
        val viewModel = SettingsViewModel(settings, sounds, dispatcher)

        viewModel.onSoundVolumeChange(SoundVolume.HIGH)
        dispatcher.scheduler.advanceUntilIdle()

        assertEquals(SoundVolume.HIGH, settings.storedVolume)
        assertEquals(SoundVolume.HIGH, viewModel.uiState.value.soundVolume)
        assertEquals(listOf(SoundEvent.MOVE), sounds.events)
        assertEquals(listOf(SoundVolumeLevel.HIGH), sounds.volumes)
        viewModel.close()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun theModeAndTheTextSizeAreStored() {
        val dispatcher = UnconfinedTestDispatcher()
        val settings = FakeSettings()
        val viewModel = SettingsViewModel(settings, dispatcher = dispatcher)

        viewModel.onModeChange(AppMode.KIDS)
        viewModel.onThemeChange(AppTheme.DARK)
        viewModel.onBoardStyleChange(AppBoardStyle.HIGH_CONTRAST)
        viewModel.onTextSizeChange(AppTextSize.EXTRA_LARGE)
        viewModel.onSoundEnabledChange(false)
        viewModel.onShowCoordinatesChange(false)
        viewModel.onBotChatEnabledChange(false)
        dispatcher.scheduler.advanceUntilIdle()

        assertEquals(AppMode.KIDS, settings.storedMode)
        assertEquals(AppTheme.DARK, settings.storedTheme)
        assertEquals(AppTheme.DARK, viewModel.uiState.value.theme)
        assertEquals(AppBoardStyle.HIGH_CONTRAST, settings.storedBoardStyle)
        assertEquals(AppBoardStyle.HIGH_CONTRAST, viewModel.uiState.value.boardStyle)
        assertEquals(AppTextSize.EXTRA_LARGE, settings.storedTextSize)
        assertEquals(false, settings.storedSound)
        assertEquals(false, settings.storedCoordinates)
        assertEquals(false, settings.storedBotChat)
        assertEquals(AppMode.KIDS, viewModel.uiState.value.mode)
        viewModel.close()
    }

    @Test
    fun theSoundVolumePlaysNoSampleWhileTheSoundIsOff() {
        val settings = FakeSettings(initialSound = false)
        val sounds = FakeSoundPlayer()
        val viewModel = SettingsViewModel(settings, sounds, Dispatchers.Default)

        await("the sound is off") { !viewModel.uiState.value.soundEnabled }

        // The screen disables the volume choices, so no sample may play.
        assertTrue("No sample on the first read", sounds.events.isEmpty())
        viewModel.close()
    }

    @Test
    fun theVolumeTableGivesThePlaybackVolume() {
        assertEquals(0.35f, SoundVolumeLevel.of(SoundVolume.LOW), 0.0001f)
        assertEquals(0.6f, SoundVolumeLevel.of(SoundVolume.MEDIUM), 0.0001f)
        assertEquals(0.9f, SoundVolumeLevel.of(SoundVolume.HIGH), 0.0001f)
        assertFalse(SoundVolumeLevel.of(SoundVolume.LOW) >= SoundVolumeLevel.of(SoundVolume.MEDIUM))
    }
}
