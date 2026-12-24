package com.forge.workout.service

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class AlertPlayer(
    private val context: Context,
    private val isAppInForeground: () -> Boolean = { true },
    private val allowBackgroundVibration: () -> Boolean = { false },
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val playMutex = Mutex()

    private val tickPcm by lazy { ToneSynthesizer.countdownTickPcm() }
    private val warningPcm by lazy { ToneSynthesizer.warningCuePcm() }
    private val completePcm by lazy { ToneSynthesizer.restCompletePcm() }

    private val mediaAttributes: AudioAttributes by lazy {
        AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
    }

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

    suspend fun playRestCompleteAndWait(soundEnabled: Boolean, vibrationEnabled: Boolean) {
        if (vibrationEnabled) {
            vibrate(longArrayOf(0, 120, 70, 120, 70, 180))
        }
        if (soundEnabled) {
            playPcm(completePcm)
        }
    }

    fun playTapHaptic(vibrationEnabled: Boolean) {
        if (!vibrationEnabled) return
        vibrate(longArrayOf(0, 22))
    }

    private suspend fun playPcm(pcm: ShortArray) = withContext(Dispatchers.IO) {
        if (pcm.isEmpty()) return@withContext
        playMutex.withLock {
            try {
                val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                var focusRequest: AudioFocusRequest? = null
                if (audioManager != null) {
                    val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                        .setAudioAttributes(mediaAttributes)
                        .setAcceptsDelayedFocusGain(false)
                        .build()
                    focusRequest = req
                    audioManager.requestAudioFocus(req)
                }

                try {
                    val minBuffer = AudioTrack.getMinBufferSize(
                        ToneSynthesizer.SAMPLE_RATE,
                        AudioFormat.CHANNEL_OUT_MONO,
                        AudioFormat.ENCODING_PCM_16BIT,
                    ).coerceAtLeast(4096)

                    // Append 120ms of trailing zero-padding so hardware/Bluetooth output drains cleanly.
                    val tailSamples = (ToneSynthesizer.SAMPLE_RATE * 120) / 1000
                    val padded = ShortArray(pcm.size + tailSamples)
                    pcm.copyInto(padded)

                    val track = AudioTrack.Builder()
                        .setAudioAttributes(mediaAttributes)
                        .setAudioFormat(
                            AudioFormat.Builder()
                                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                .setSampleRate(ToneSynthesizer.SAMPLE_RATE)
                                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                                .build(),
                        )
                        .setBufferSizeInBytes(minBuffer)
                        .setTransferMode(AudioTrack.MODE_STREAM)
                        .build()

                    if (track.state != AudioTrack.STATE_INITIALIZED) {
                        Log.w(TAG, "AudioTrack failed to initialize (state=${track.state})")
                        safeRelease(track)
                        return@withLock
                    }

                    try {
                        track.play()
                        var offset = 0
                        while (offset < padded.size) {
                            val written = track.write(
                                padded,
                                offset,
                                padded.size - offset,
                                AudioTrack.WRITE_BLOCKING,
                            )
                            if (written <= 0) {
                                Log.w(TAG, "AudioTrack.write returned $written")
                                break
                            }
                            offset += written
                        }

                        val durationMs = (pcm.size * 1000L) / ToneSynthesizer.SAMPLE_RATE
                        val deadlineMs = SystemClock.elapsedRealtime() + durationMs + 400L
                        while (SystemClock.elapsedRealtime() < deadlineMs) {
                            val playedFrames = try {
                                track.playbackHeadPosition
                            } catch (_: Exception) {
                                pcm.size
                            }
                            if (playedFrames >= pcm.size) break
                            delay(25L)
                        }
                        delay(80L)
                    } finally {
                        safeStop(track)
                        safeRelease(track)
                    }
                } finally {
                    if (audioManager != null && focusRequest != null) {
                        try {
                            audioManager.abandonAudioFocusRequest(focusRequest)
                        } catch (_: Exception) {
                            // Ignore focus release errors during teardown.
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (err: Exception) {
                Log.w(TAG, "Failed to play alert tone", err)
            }
        }
    }

    private fun safeStop(track: AudioTrack) {
        try {
            track.stop()
        } catch (_: Exception) {
            // Ignore stop errors if track never started.
        }
    }

    private fun safeRelease(track: AudioTrack) {
        try {
            track.release()
        } catch (_: Exception) {
            // Ignore release errors.
        }
    }

    private fun vibrate(pattern: LongArray) {
        if (!shouldVibrate(vibrationEnabled = true, isAppInForeground = isAppInForeground(), allowBackgroundVibration = allowBackgroundVibration())) {
            return
        }
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            } ?: return
            if (!vibrator.hasVibrator()) return
            val amplitudes = IntArray(pattern.size) { idx ->
                if (idx % 2 == 0) 0 else VibrationEffect.DEFAULT_AMPLITUDE
            }
            vibrator.vibrate(VibrationEffect.createWaveform(pattern, amplitudes, -1))
        } catch (_: Exception) {
            // Ignore vibration failures on devices without usable actuator.
        }
    }

    companion object {
        private const val TAG = "AlertPlayer"

        fun shouldVibrate(
            vibrationEnabled: Boolean,
            isAppInForeground: Boolean,
            allowBackgroundVibration: Boolean,
        ): Boolean = vibrationEnabled && (isAppInForeground || allowBackgroundVibration)
    }
}
