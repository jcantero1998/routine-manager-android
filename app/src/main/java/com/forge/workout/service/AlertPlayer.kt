package com.forge.workout.service

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class AlertPlayer(
    private val context: Context,
) {
    private val scope = CoroutineScope(Dispatchers.Default)

    fun playCountdownTick(soundEnabled: Boolean, vibrationEnabled: Boolean) {
        if (soundEnabled) {
            scope.launch {
                playTone(ToneGenerator.TONE_PROP_BEEP, 90, 75)
            }
        }
        if (vibrationEnabled) {
            vibrate(longArrayOf(0, 25))
        }
    }

    fun playWarningCue(soundEnabled: Boolean, vibrationEnabled: Boolean) {
        if (soundEnabled) {
            scope.launch {
                playTone(ToneGenerator.TONE_PROP_PROMPT, 80, 70)
            }
        }
        if (vibrationEnabled) {
            vibrate(longArrayOf(0, 45))
        }
    }

    fun playRestComplete(soundEnabled: Boolean, vibrationEnabled: Boolean) {
        if (soundEnabled) {
            scope.launch {
                playTone(ToneGenerator.TONE_PROP_BEEP2, 130, 90)
                delay(160)
                playTone(ToneGenerator.TONE_PROP_ACK, 180, 95)
            }
        }
        if (vibrationEnabled) {
            vibrate(longArrayOf(0, 120, 70, 120, 70, 180))
        }
    }

    fun playTapHaptic(vibrationEnabled: Boolean) {
        if (!vibrationEnabled) return
        vibrate(longArrayOf(0, 22))
    }

    private fun playTone(toneType: Int, durationMs: Int, volume: Int) {
        runCatching {
            val generator = ToneGenerator(AudioManager.STREAM_NOTIFICATION, volume)
            generator.startTone(toneType, durationMs)
            Thread.sleep((durationMs + 40).toLong())
            generator.release()
        }
    }

    private fun vibrate(pattern: LongArray) {
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            } ?: return
            if (!vibrator.hasVibrator()) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val amplitudes = IntArray(pattern.size) { idx ->
                    if (idx % 2 == 0) 0 else VibrationEffect.DEFAULT_AMPLITUDE
                }
                vibrator.vibrate(VibrationEffect.createWaveform(pattern, amplitudes, -1))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(pattern, -1)
            }
        }
    }
}
