package io.github.saravanaa2411.chessteacher.feature.play

import io.github.saravanaa2411.chessteacher.core.data.settings.SoundVolume

/**
 * The playback volume of each sound volume setting, for SoundPool.
 *
 * These three numbers are the only place to change how loud the game is. The sounds
 * themselves have a peak of about -20 dBFS, and the system volume still applies.
 */
object SoundVolumeLevel {

    const val LOW = 0.35f
    const val MEDIUM = 0.6f
    const val HIGH = 0.9f

    /** The playback volume of [volume], from 0 to 1. */
    fun of(volume: SoundVolume): Float = when (volume) {
        SoundVolume.LOW -> LOW
        SoundVolume.MEDIUM -> MEDIUM
        SoundVolume.HIGH -> HIGH
    }
}
