package io.github.saravanaa2411.kuttyknight.feature.play

import io.github.saravanaa2411.kuttyknight.core.data.settings.AppBoardStyle
import io.github.saravanaa2411.kuttyknight.core.data.settings.AppMode
import io.github.saravanaa2411.kuttyknight.core.data.settings.AppTextSize
import io.github.saravanaa2411.kuttyknight.core.data.settings.AppTheme
import io.github.saravanaa2411.kuttyknight.core.data.settings.SettingsRepository
import io.github.saravanaa2411.kuttyknight.core.data.settings.SoundVolume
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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** What the Settings screen shows. */
data class SettingsUiState(
    val mode: AppMode = AppMode.ADULT,
    val theme: AppTheme = AppTheme.FOLLOW_PHONE,
    val boardStyle: AppBoardStyle = AppBoardStyle.CLASSIC,
    val soundEnabled: Boolean = true,
    val soundVolume: SoundVolume = SoundVolume.LOW,
    val hapticsEnabled: Boolean = false,
    val hintsEnabled: Boolean = true,
    val textSize: AppTextSize = AppTextSize.NORMAL,
    val showCoordinates: Boolean = true,
    val botChatEnabled: Boolean = true,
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
    private val settingsWrite = Mutex()

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    /** The value the user chose, until the store sends it back. Older values stay ignored. */
    @Volatile private var pendingMode: AppMode? = null
    @Volatile private var pendingTheme: AppTheme? = null
    @Volatile private var pendingBoardStyle: AppBoardStyle? = null
    @Volatile private var pendingSound: Boolean? = null
    @Volatile private var pendingVolume: SoundVolume? = null
    @Volatile private var pendingHaptics: Boolean? = null
    @Volatile private var pendingHints: Boolean? = null
    @Volatile private var pendingTextSize: AppTextSize? = null
    @Volatile private var pendingCoordinates: Boolean? = null
    @Volatile private var pendingBotChat: Boolean? = null

    init {
        scope.launch {
            settings.mode.collect { mode ->
                val pending = pendingMode
                if (pending != null && pending != mode) return@collect
                pendingMode = null
                set { copy(mode = mode ?: AppMode.ADULT) }
            }
        }
        scope.launch {
            settings.theme.collect { theme ->
                val pending = pendingTheme
                if (pending != null && pending != theme) return@collect
                pendingTheme = null
                set { copy(theme = theme) }
            }
        }
        scope.launch {
            settings.boardStyle.collect { style ->
                val pending = pendingBoardStyle
                if (pending != null && pending != style) return@collect
                pendingBoardStyle = null
                set { copy(boardStyle = style) }
            }
        }
        scope.launch {
            settings.soundEnabled.collect { enabled ->
                val pending = pendingSound
                if (pending != null && pending != enabled) return@collect
                pendingSound = null
                set { copy(soundEnabled = enabled) }
            }
        }
        scope.launch {
            settings.soundVolume.collect { volume ->
                val pending = pendingVolume
                if (pending != null && pending != volume) return@collect
                pendingVolume = null
                set { copy(soundVolume = volume) }
            }
        }
        scope.launch {
            settings.hapticsEnabled.collect { enabled ->
                val pending = pendingHaptics
                if (pending != null && pending != enabled) return@collect
                pendingHaptics = null
                set { copy(hapticsEnabled = enabled) }
            }
        }
        scope.launch {
            settings.hintsEnabled.collect { enabled ->
                val pending = pendingHints
                if (pending != null && pending != enabled) return@collect
                pendingHints = null
                set { copy(hintsEnabled = enabled) }
            }
        }
        scope.launch {
            settings.textSize.collect { size ->
                val pending = pendingTextSize
                if (pending != null && pending != size) return@collect
                pendingTextSize = null
                set { copy(textSize = size) }
            }
        }
        scope.launch {
            settings.showCoordinates.collect { show ->
                val pending = pendingCoordinates
                if (pending != null && pending != show) return@collect
                pendingCoordinates = null
                set { copy(showCoordinates = show) }
            }
        }
        scope.launch {
            settings.botChatEnabled.collect { enabled ->
                val pending = pendingBotChat
                if (pending != null && pending != enabled) return@collect
                pendingBotChat = null
                set { copy(botChatEnabled = enabled) }
            }
        }
    }

    /** Frees the collectors. Call this when the view model is cleared. */
    fun close() {
        scope.cancel()
    }

    fun onModeChange(mode: AppMode) {
        pendingMode = mode
        set { copy(mode = mode) }
        store { settings.setMode(mode) }
    }

    fun onThemeChange(theme: AppTheme) {
        pendingTheme = theme
        set { copy(theme = theme) }
        store { settings.setTheme(theme) }
    }

    fun onBoardStyleChange(style: AppBoardStyle) {
        pendingBoardStyle = style
        set { copy(boardStyle = style) }
        store { settings.setBoardStyle(style) }
    }

    fun onSoundEnabledChange(enabled: Boolean) {
        pendingSound = enabled
        set { copy(soundEnabled = enabled) }
        store { settings.setSoundEnabled(enabled) }
    }

    /** Stores the new volume and plays one sample move sound at it. */
    fun onSoundVolumeChange(volume: SoundVolume) {
        pendingVolume = volume
        set { copy(soundVolume = volume) }
        store { settings.setSoundVolume(volume) }
        soundPlayer.play(SoundEvent.MOVE, SoundVolumeLevel.of(volume))
    }

    fun onHapticsEnabledChange(enabled: Boolean) {
        pendingHaptics = enabled
        set { copy(hapticsEnabled = enabled) }
        store { settings.setHapticsEnabled(enabled) }
    }

    fun onHintsEnabledChange(enabled: Boolean) {
        pendingHints = enabled
        set { copy(hintsEnabled = enabled) }
        store { settings.setHintsEnabled(enabled) }
    }

    fun onTextSizeChange(size: AppTextSize) {
        pendingTextSize = size
        set { copy(textSize = size) }
        store { settings.setTextSize(size) }
    }

    fun onShowCoordinatesChange(show: Boolean) {
        pendingCoordinates = show
        set { copy(showCoordinates = show) }
        store { settings.setShowCoordinates(show) }
    }

    fun onBotChatEnabledChange(enabled: Boolean) {
        pendingBotChat = enabled
        set { copy(botChatEnabled = enabled) }
        store { settings.setBotChatEnabled(enabled) }
    }

    private fun set(change: SettingsUiState.() -> SettingsUiState) {
        // update is atomic: seven collectors write this state at the same time.
        _uiState.update { it.change() }
    }

    /** Writes one setting, one write at a time, so quick changes land in order. */
    private fun store(save: suspend () -> Unit) {
        scope.launch {
            settingsWrite.withLock { runCatching { save() } }
        }
    }
}
