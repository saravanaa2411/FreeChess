package io.github.saravanaa2411.kuttyknight.feature.review

import io.github.saravanaa2411.kuttyknight.core.engine.SearchLimits

/**
 * One fixed short calibration search decides if this phone is slow.
 *
 * The search is the same on every phone and runs once. Its result (nodes per second) is
 * stored, so the main "Review game" button keeps the same speed on the next review.
 * The speed of the last review is never used for this choice.
 */
internal const val CALIBRATION_DEPTH: Int = 10
internal const val CALIBRATION_TIME_MS: Long = 400L

/** Limits of the calibration search: fixed depth or fixed short time, whichever comes first. */
internal val CALIBRATION_LIMITS: SearchLimits = SearchLimits(depth = CALIBRATION_DEPTH, moveTimeMs = CALIBRATION_TIME_MS)

/** Below this calibration speed (nodes per second), the phone counts as slow. */
internal const val SLOW_PHONE_NODES_PER_SECOND: Long = 150_000L

/**
 * The speed of the main "Review game" button: Normal, or Quick only on a slow phone as
 * measured by the calibration search. Deep is never picked here.
 */
fun mainReviewSpeed(calibrationNps: Long?): ReviewSpeed =
    if (calibrationNps != null && calibrationNps in 1 until SLOW_PHONE_NODES_PER_SECOND) {
        ReviewSpeed.QUICK
    } else {
        ReviewSpeed.NORMAL
    }

/**
 * The deepest saved review of a game: Deep, else Normal, else Quick, else null.
 * A saved review of any speed still opens.
 */
fun deepestSavedSpeed(saved: Set<ReviewSpeed>): ReviewSpeed? = saved.maxByOrNull { it.depth }

/** Keeps the stored result of the one-time calibration search. */
interface ReviewCalibrationStore {
    /** The stored calibration speed in nodes per second, or null when the search never ran. */
    suspend fun readNps(): Long?

    /** Stores the calibration speed in nodes per second. */
    suspend fun writeNps(nps: Long)
}
