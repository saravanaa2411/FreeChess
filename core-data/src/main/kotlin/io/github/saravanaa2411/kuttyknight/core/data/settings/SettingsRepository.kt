package io.github.saravanaa2411.kuttyknight.core.data.settings

import kotlinx.coroutines.flow.Flow

/**
 * The settings of the app. They never leave the phone.
 *
 * Every screen reads the settings from here. No screen reads DataStore itself.
 */
interface SettingsRepository {

    /** Kids or Adult. Null until the user made the choice on the first launch. */
    val mode: Flow<AppMode?>

    suspend fun setMode(mode: AppMode)

    /** Light, Dark or Follow phone. Follow phone is the default. */
    val theme: Flow<AppTheme>

    suspend fun setTheme(theme: AppTheme)

    /** Classic, Warm, Ocean or High contrast. Classic is the default. */
    val boardStyle: Flow<AppBoardStyle>

    suspend fun setBoardStyle(style: AppBoardStyle)

    /** True when the game makes sounds. On by default. */
    val soundEnabled: Flow<Boolean>

    suspend fun setSoundEnabled(enabled: Boolean)

    /** How loud the sounds play. Low on a phone held near the face. */
    val soundVolume: Flow<SoundVolume>

    suspend fun setSoundVolume(volume: SoundVolume)

    /** True when a move gives a short vibration. Off by default. */
    val hapticsEnabled: Flow<Boolean>

    suspend fun setHapticsEnabled(enabled: Boolean)

    /** True when the Hint button works. On by default. */
    val hintsEnabled: Flow<Boolean>

    suspend fun setHintsEnabled(enabled: Boolean)

    /** The chosen text size. Normal by default. */
    val textSize: Flow<AppTextSize>

    suspend fun setTextSize(size: AppTextSize)

    /** True when the board shows the file and rank letters. On by default. */
    val showCoordinates: Flow<Boolean>

    suspend fun setShowCoordinates(show: Boolean)

    /** True when the bot says short messages during a game. On by default. */
    val botChatEnabled: Flow<Boolean>

    suspend fun setBotChatEnabled(enabled: Boolean)

    /**
     * Engine speed in nodes per second of the one fixed short review calibration search.
     * Null until that search ran. It is stored, so the search runs only once per install.
     */
    val reviewCalibrationNps: Flow<Long?>

    suspend fun setReviewCalibrationNps(nps: Long)
}
