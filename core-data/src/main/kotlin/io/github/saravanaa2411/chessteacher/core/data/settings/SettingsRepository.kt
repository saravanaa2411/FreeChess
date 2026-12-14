package io.github.saravanaa2411.chessteacher.core.data.settings

import kotlinx.coroutines.flow.Flow

/** The settings of the app. They never leave the phone. */
interface SettingsRepository {

    /** True when the Hint button works. On by default. */
    val hintsEnabled: Flow<Boolean>

    suspend fun setHintsEnabled(enabled: Boolean)

    /** True when the game makes sounds. On by default. */
    val soundEnabled: Flow<Boolean>

    suspend fun setSoundEnabled(enabled: Boolean)

    /** True when a move gives a short vibration. Off by default. */
    val hapticsEnabled: Flow<Boolean>

    suspend fun setHapticsEnabled(enabled: Boolean)
}
