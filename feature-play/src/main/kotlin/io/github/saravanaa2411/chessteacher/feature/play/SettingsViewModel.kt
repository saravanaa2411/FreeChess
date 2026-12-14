package io.github.saravanaa2411.chessteacher.feature.play

import io.github.saravanaa2411.chessteacher.core.data.settings.AppMode
import io.github.saravanaa2411.chessteacher.core.data.settings.AppTextSize
import io.github.saravanaa2411.chessteacher.core.data.settings.SettingsRepository
import io.github.saravanaa2411.chessteacher.core.data.settings.SoundVolume
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the Settings screen shows. */
data class SettingsUiState(
    val mode: AppMode = AppMode.ADULT,
    val soundEnabled: Boolean = true,
    val soundVolume: SoundVolume = SoundVolume.LOW,
    val hapticsEnabled: Boolean = false,
    val hintsEnabled: Boolean = true,
    val textSize: AppTextSize = AppTextSize.NORMAL,
    val showCoordinates: Boolean = true,
)

/**
 * The Settings screen. It reads and writes one [SettingsRepository] and nothing else.
 *
 * A change of the sound volume plays one sample move sound at the new volume, so the user
 * hears what they chose.
 */
class SettingsViewModel(
    private val settings: SettingsRepository,
    private val soundPlayer: SoundPlayer = SoundPlayer.None,
    dispatcher: CoroutineDispatcher = Dispatchers.IO,
) {

    private val scope = CoroutineScope(SupervisorJob() + dispatcher)

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        scope.launch { settings.mode.collect { set { copy(mode = it ?: AppMode.ADULT) } } }
        scope.launch { settings.soundEnabled.collect { set { copy(soundEnabled = it) } } }
        scope.launch { settings.soundVolume.collect { set { copy(soundVolume = it) } } }
        scope.launch { settings.hapticsEnabled.collect { set { copy(hapticsEnabled = it) } } }
        scope.launch { settings.hintsEnabled.collect { set { copy(hintsEnabled = it) } } }
        scope.launch { settings.textSize.collect { set { copy(textSize = it) } } }
        scope.launch { settings.showCoordinates.collect { set { copy(showCoordinates = it) } } }
    }

    /** Frees the collectors. Call this when the view model is cleared. */
    fun close() {
        scope.cancel()
    }

    fun onModeChange(mode: AppMode) {
        set { copy(mode = mode) }
        store { settings.setMode(mode) }
    }

    fun onSoundEnabledChange(enabled: Boolean) {
        set { copy(soundEnabled = enabled) }
        store { settings.setSoundEnabled(enabled) }
    }

    /** Stores the new volume and plays one sample move sound at it. */
    fun onSoundVolumeChange(volume: SoundVolume) {
        set { copy(soundVolume = volume) }
        store { settings.setSoundVolume(volume) }
        soundPlayer.play(SoundEvent.MOVE, SoundVolumeLevel.of(volume))
    }

    fun onHapticsEnabledChange(enabled: Boolean) {
        set { copy(hapticsEnabled = enabled) }
        store { settings.setHapticsEnabled(enabled) }
    }

    fun onHintsEnabledChange(enabled: Boolean) {
        set { copy(hintsEnabled = enabled) }
        store { settings.setHintsEnabled(enabled) }
    }

    fun onTextSizeChange(size: AppTextSize) {
        set { copy(textSize = size) }
        store { settings.setTextSize(size) }
    }

    fun onShowCoordinatesChange(show: Boolean) {
        set { copy(showCoordinates = show) }
        store { settings.setShowCoordinates(show) }
    }

    private fun set(change: SettingsUiState.() -> SettingsUiState) {
        // update is atomic: seven collectors write this state at the same time.
        _uiState.update { it.change() }
    }

    private fun store(save: suspend () -> Unit) {
        scope.launch { runCatching { save() } }
    }
}
