package io.github.saravanaa2411.chessteacher.feature.play

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool

/**
 * The game sounds through one [SoundPool]. All sounds load once when the object is made and
 * play with low latency. There is no audio focus request: these are short effects and they
 * follow the volume of the music stream.
 */
class SoundPoolPlayer(context: Context) : SoundPlayer {

    private val pool = SoundPool.Builder()
        .setMaxStreams(MAX_STREAMS)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build(),
        )
        .build()

    private val soundIds = mutableMapOf<SoundEvent, Int>()
    private val loaded = mutableSetOf<Int>()
    private var released = false

    init {
        pool.setOnLoadCompleteListener { _, sampleId, status ->
            if (status == 0) loaded += sampleId
        }
        val appContext = context.applicationContext
        for ((event, resId) in RESOURCES) {
            soundIds[event] = pool.load(appContext, resId, 1)
        }
    }

    /** Plays the sound of [event], unless it is still loading or the pool is gone. */
    override fun play(event: SoundEvent) {
        if (released) return
        val id = soundIds[event] ?: return
        if (id !in loaded) return
        pool.play(id, VOLUME, VOLUME, 1, 0, 1f)
    }

    override fun release() {
        if (released) return
        released = true
        loaded.clear()
        soundIds.clear()
        pool.release()
    }

    private companion object {
        /** Two streams, so a fast move over the engine answer never cuts a sound short. */
        const val MAX_STREAMS = 2

        /**
         * Playback volume, about 60 % of the file level. The sounds are already quiet
         * (about -20 dBFS); this keeps them soft under the other sounds of the phone.
         * The system volume still applies.
         */
        const val VOLUME = 0.6f

        val RESOURCES: Map<SoundEvent, Int> = mapOf(
            SoundEvent.MOVE to R.raw.move,
            SoundEvent.CAPTURE to R.raw.capture,
            SoundEvent.CHECK to R.raw.check,
            SoundEvent.CASTLE to R.raw.castle,
            SoundEvent.PROMOTION to R.raw.promotion,
            SoundEvent.GAME_OVER to R.raw.game_over,
        )
    }
}
