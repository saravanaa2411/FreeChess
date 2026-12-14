package io.github.saravanaa2411.chessteacher.feature.play

import io.github.saravanaa2411.chessteacher.core.data.settings.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/** The settings in memory, for tests. */
class FakeSettings(
    initialHints: Boolean = true,
    initialSound: Boolean = true,
    initialHaptics: Boolean = false,
) : SettingsRepository {

    private val hints = MutableStateFlow(initialHints)
    private val sound = MutableStateFlow(initialSound)
    private val haptics = MutableStateFlow(initialHaptics)

    /** The last value the app stored, or null when it stored nothing. */
    var stored: Boolean? = null
        private set

    /** The last sound value the app stored, or null when it stored nothing. */
    var storedSound: Boolean? = null
        private set

    /** The last vibration value the app stored, or null when it stored nothing. */
    var storedHaptics: Boolean? = null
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
}
