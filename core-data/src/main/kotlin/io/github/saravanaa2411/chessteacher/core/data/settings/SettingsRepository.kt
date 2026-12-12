package io.github.saravanaa2411.chessteacher.core.data.settings

import kotlinx.coroutines.flow.Flow

/** The settings of the app. They never leave the phone. */
interface SettingsRepository {

    /** True when the Hint button works. On by default. */
    val hintsEnabled: Flow<Boolean>

    suspend fun setHintsEnabled(enabled: Boolean)
}
