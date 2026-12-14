package io.github.saravanaa2411.chessteacher.feature.play

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/**
 * The short tick on a move, through the phone vibrator.
 *
 * The app asks only for the normal VIBRATE permission, which the user never has to grant.
 * When the phone has no vibrator, or the permission is missing, nothing happens.
 */
class VibratorHaptics(context: Context) : Haptics {

    private val vibrator: Vibrator? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Vibrator::class.java)
        }
    }.getOrNull()

    private val hasPermission: Boolean =
        context.checkSelfPermission(android.Manifest.permission.VIBRATE) ==
            PackageManager.PERMISSION_GRANTED

    override fun onMove() {
        val device = vibrator ?: return
        if (!hasPermission || !device.hasVibrator()) return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                device.vibrate(VibrationEffect.createOneShot(MOVE_MILLIS, AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                device.vibrate(MOVE_MILLIS)
            }
        }
    }

    private companion object {
        /** A tick this short feels light and costs little battery. */
        const val MOVE_MILLIS = 12L

        /** About a quarter of the strength. */
        const val AMPLITUDE = 60
    }
}
