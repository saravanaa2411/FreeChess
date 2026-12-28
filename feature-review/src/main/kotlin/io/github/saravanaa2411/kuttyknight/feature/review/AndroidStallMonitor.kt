package io.github.saravanaa2411.kuttyknight.feature.review

import android.os.Handler
import android.os.Looper
import android.os.SystemClock

/**
 * Watches the main thread with a heartbeat every [intervalMillis]. A heartbeat that arrives
 * more than the threshold (700 ms) late counts as a stall.
 */
class AndroidStallMonitor(
    thresholdMillis: Long = ReviewTiming.STALL_THRESHOLD_MS,
    private val intervalMillis: Long = 100L,
) : StallMonitor {

    private val handler = Handler(Looper.getMainLooper())
    private val detector = StallDetector(thresholdMillis, SystemClock::uptimeMillis)
    private var active = false

    private val beat = object : Runnable {
        override fun run() {
            detector.onBeat()
            if (active) handler.postDelayed(this, intervalMillis)
        }
    }

    override fun start() {
        if (active) return
        active = true
        detector.reset()
        handler.post(beat)
    }

    @Synchronized
    override fun stop(): StallSummary {
        if (!active) return StallSummary()
        active = false
        handler.removeCallbacks(beat)
        return StallSummary(detector.count, detector.longestMillis)
    }
}
