package com.forge.workout.service

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class AlertPlayer(
    private val context: Context,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val tickPcm by lazy { ToneSynthesizer.countdownTickPcm() }
    private val warningPcm by lazy { ToneSynthesizer.warningCuePcm() }
    private val completePcm by lazy { ToneSynthesizer.restCompletePcm() }

    fun playCountdownTick(soundEnabled: Boolean, vibrationEnabled: Boolean) {
        if (soundEnabled) {
            scope.launch { playPcm(tickPcm) }
        }
        if (vibrationEnabled) {
            vibrate(longArrayOf(0, 25))
        }
    }

    fun playWarningCue(soundEnabled: Boolean, vibrationEnabled: Boolean) {
        if (soundEnabled) {
            scope.launch { playPcm(warningPcm) }
        }
        if (vibrationEnabled) {
            vibrate(longArrayOf(0, 45))
        }
    }

    fun playRestComplete(soundEnabled: Boolean, vibrationEnabled: Boolean) {
        if (soundEnabled) {
            scope.launch { playPcm(completePcm) }
        }
        if (vibrationEnabled) {
            vibrate(longArrayOf(0, 120, 70, 120, 70, 180))
        }
    }

    fun playTapHaptic(vibrationEnabled: Boolean) {
        if (!vibrationEnabled) return
        vibrate(longArrayOf(0, 22))
    }

    private suspend fun playPcm(pcm: ShortArray) {
        if (pcm.isEmpty()) return
        runCatching {
            val bytesNeeded = pcm.size * Short.SIZE_BYTES
            val minBuffer = AudioTrack.getMinBufferSize(
                ToneSynthesizer.SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            ).coerceAtLeast(bytesNeeded)
            val bufferSize = maxOf(bytesNeeded, minBuffer)

            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(ToneSynthesizer.SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                )
                .setBufferSizeInBytes(bufferSize)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()

            try {
                track.write(pcm, 0, pcm.size)
                track.play()
                val durationMs = (pcm.size * 1000L) / ToneSynthesizer.SAMPLE_RATE
                delay(durationMs + 80L)
            } finally {
                runCatching { track.stop() }
                runCatching { track.release() }
            }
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
