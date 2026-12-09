package com.forge.workout.wear.data

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

class WearHaptics(context: Context) {
    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
        vm?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    fun tap() {
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        runCatching {
            v.vibrate(VibrationEffect.createOneShot(28L, VibrationEffect.DEFAULT_AMPLITUDE))
        }
    }

    fun restComplete() {
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        runCatching {
            val timings = longArrayOf(0L, 140L, 90L, 180L, 90L, 220L)
            val amplitudes = intArrayOf(0, 220, 0, 255, 0, 255)
            v.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
        }
    }
}
