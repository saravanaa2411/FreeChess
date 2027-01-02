package io.github.saravanaa2411.kuttyknight.feature.play

import io.github.saravanaa2411.kuttyknight.core.data.settings.AppBoardStyle
import io.github.saravanaa2411.kuttyknight.core.data.settings.AppMode
import io.github.saravanaa2411.kuttyknight.core.data.settings.AppTextSize
import io.github.saravanaa2411.kuttyknight.core.data.settings.AppTheme
import io.github.saravanaa2411.kuttyknight.core.data.settings.SettingsRepository
import io.github.saravanaa2411.kuttyknight.core.data.settings.SoundVolume
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/** The settings in memory, for tests. */
class FakeSettings(
    initialHints: Boolean = true,
    initialSound: Boolean = true,
    initialHaptics: Boolean = false,
    initialMode: AppMode? = AppMode.ADULT,
    initialTheme: AppTheme = AppTheme.FOLLOW_PHONE,
    initialBoardStyle: AppBoardStyle = AppBoardStyle.CLASSIC,
    initialVolume: SoundVolume = SoundVolume.LOW,
    initialTextSize: AppTextSize = AppTextSize.NORMAL,
    initialCoordinates: Boolean = true,
    initialBotChat: Boolean = true,
) : SettingsRepository {

    private val hints = MutableStateFlow(initialHints)
    private val sound = MutableStateFlow(initialSound)
    private val haptics = MutableStateFlow(initialHaptics)
    private val modeFlow = MutableStateFlow(initialMode)
    private val themeFlow = MutableStateFlow(initialTheme)
    private val boardStyleFlow = MutableStateFlow(initialBoardStyle)
    private val volume = MutableStateFlow(initialVolume)
    private val text = MutableStateFlow(initialTextSize)
    private val coordinates = MutableStateFlow(initialCoordinates)
    private val botChat = MutableStateFlow(initialBotChat)
    private val reviewCalibration = MutableStateFlow<Long?>(null)

    /** The last hints value the app stored, or null when it stored nothing. */
    var stored: Boolean? = null
        private set

    /** The last sound value the app stored, or null when it stored nothing. */
    var storedSound: Boolean? = null
        private set

    /** The last vibration value the app stored, or null when it stored nothing. */
    var storedHaptics: Boolean? = null
        private set

    /** The last mode the app stored, or null when it stored nothing. */
    var storedMode: AppMode? = null
        private set

    /** The last color theme the app stored, or null when it stored nothing. */
    var storedTheme: AppTheme? = null
        private set

    /** The last board style the app stored, or null when it stored nothing. */
    var storedBoardStyle: AppBoardStyle? = null
        private set

    /** The last volume the app stored, or null when it stored nothing. */
    var storedVolume: SoundVolume? = null
        private set

    /** The last text size the app stored, or null when it stored nothing. */
    var storedTextSize: AppTextSize? = null
        private set

    /** The last coordinates value the app stored, or null when it stored nothing. */
    var storedCoordinates: Boolean? = null
        private set

    /** The last bot chat value the app stored, or null when it stored nothing. */
    var storedBotChat: Boolean? = null
        private set

    /** The last review calibration value the app stored, or null when it stored nothing. */
    var storedReviewCalibrationNps: Long? = null
        private set

    override val hintsEnabled: Flow<Boolean> = hints

    override suspend fun setHintsEnabled(enabled: Boolean) {
        stored = enabled
        hints.value = enabled
    }

    override val soundEnabled: Flow<Boolean> = sound

    override suspend fun setSoundEnabled(enabled: Boolean) {
        storedSound = enabled
        sound.value = enabled
    }

    override val hapticsEnabled: Flow<Boolean> = haptics

    override suspend fun setHapticsEnabled(enabled: Boolean) {
        storedHaptics = enabled
        haptics.value = enabled
    }

    override val mode: Flow<AppMode?> = modeFlow

    override suspend fun setMode(mode: AppMode) {
        storedMode = mode
        modeFlow.value = mode
    }

    override val theme: Flow<AppTheme> = themeFlow

    override suspend fun setTheme(theme: AppTheme) {
        storedTheme = theme
        themeFlow.value = theme
    }

    override val boardStyle: Flow<AppBoardStyle> = boardStyleFlow

    override suspend fun setBoardStyle(style: AppBoardStyle) {
        storedBoardStyle = style
        boardStyleFlow.value = style
    }

    override val soundVolume: Flow<SoundVolume> = volume

    override suspend fun setSoundVolume(volume: SoundVolume) {
        storedVolume = volume
        this.volume.value = volume
    }

    override val textSize: Flow<AppTextSize> = text

    override suspend fun setTextSize(size: AppTextSize) {
        storedTextSize = size
        text.value = size
    }

    override val showCoordinates: Flow<Boolean> = coordinates

    override suspend fun setShowCoordinates(show: Boolean) {
        storedCoordinates = show
        coordinates.value = show
    }

    override val botChatEnabled: Flow<Boolean> = botChat

    override suspend fun setBotChatEnabled(enabled: Boolean) {
        storedBotChat = enabled
        botChat.value = enabled
    }

    override val reviewCalibrationNps: Flow<Long?> = reviewCalibration

    override suspend fun setReviewCalibrationNps(nps: Long) {
        storedReviewCalibrationNps = nps
        reviewCalibration.value = nps
    }

    /** Lets a test change the bot chat setting from outside the screen. */
    fun emitBotChat(enabled: Boolean) {
        botChat.value = enabled
    }
}
