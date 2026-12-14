package io.github.saravanaa2411.chessteacher.feature.play

/**
 * Plays the short sounds of a game. The game code asks for an event and never touches the
 * audio system itself.
 */
interface SoundPlayer {

    /**
     * Plays [event] at [volume], from 0 to 1. Unknown or not loaded sounds do nothing.
     * The game code gets [volume] from [SoundVolumeLevel].
     */
    fun play(event: SoundEvent, volume: Float)

    /** Frees the audio memory. Call this when the app goes away. */
    fun release()

    /** A player that does nothing. It is the default, so a test needs no audio. */
    object None : SoundPlayer {
        override fun play(event: SoundEvent, volume: Float) = Unit

        override fun release() = Unit
    }
}

/** A short, light vibration on a move. It has its own setting. */
interface Haptics {

    /** One short tick. */
    fun onMove()

    /** Haptics that do nothing. */
    object None : Haptics {
        override fun onMove() = Unit
    }
}
