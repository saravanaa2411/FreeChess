package io.github.saravanaa2411.chessteacher.feature.play

import io.github.saravanaa2411.chessteacher.core.data.settings.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/** The settings in memory, for tests. */
class FakeSettings(initialHints: Boolean = true) : SettingsRepository {

    private val state = MutableStateFlow(initialHints)

    /** The last value the app stored, or null when it stored nothing. */
    var stored: Boolean? = null
        private set

    override val hintsEnabled: Flow<Boolean> = state

    override suspend fun setHintsEnabled(enabled: Boolean) {
        stored = enabled
        state.value = enabled
    }
}
