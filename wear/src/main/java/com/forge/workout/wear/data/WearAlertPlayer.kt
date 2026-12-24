package com.forge.workout.wear.data

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.SystemClock
import android.os.VibrationAttributes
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
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

/**
 * Plays synthesized completion chimes (C5 -> E5 -> G5 marimba triad) and alarm-usage
 * wrist haptics on the watch when a rest period ends.
 */
class WearAlertPlayer(context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val playMutex = Mutex()

    private val completePcm: ShortArray by lazy { synthesizeRestCompletePcm() }

    private val alarmAudioAttributes: AudioAttributes by lazy {
        AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
    }

    fun playRestComplete(soundEnabled: Boolean, vibrationEnabled: Boolean) {
        if (vibrationEnabled) {
            vibrateAlarmPattern()
        }
        if (soundEnabled) {
            scope.launch { playPcm(completePcm) }
        }
    }

    suspend fun playRestCompleteAndWait(soundEnabled: Boolean, vibrationEnabled: Boolean) {
        if (vibrationEnabled) {
            vibrateAlarmPattern()
        }
        if (soundEnabled) {
            playPcm(completePcm)
        }
    }

    private fun vibrateAlarmPattern() {
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            } ?: return
            if (!vibrator.hasVibrator()) return

            val timings = longArrayOf(0L, 160L, 85L, 180L, 85L, 260L)
            val amplitudes = intArrayOf(0, 230, 0, 255, 0, 255)
            val effect = VibrationEffect.createWaveform(timings, amplitudes, -1)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val attrs = VibrationAttributes.Builder()
                    .setUsage(VibrationAttributes.USAGE_ALARM)
                    .build()
                vibrator.vibrate(effect, attrs)
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(effect, alarmAudioAttributes)
            }
        } catch (err: Exception) {
            Log.w(TAG, "Vibration failed", err)
        }
    }

    private suspend fun playPcm(pcm: ShortArray) = withContext(Dispatchers.IO) {
        if (pcm.isEmpty()) return@withContext
        playMutex.withLock {
            try {
                val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                // Respect alarm stream volume while allowing USAGE_ALARM on vibrate-mode watches.
                if (audioManager != null && audioManager.getStreamVolume(AudioManager.STREAM_ALARM) <= 0) {
                    return@withLock
                }

                val focusRequest = audioManager?.let {
                    AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                        .setAudioAttributes(alarmAudioAttributes)
                        .setAcceptsDelayedFocusGain(false)
                        .build()
                        .also { req -> it.requestAudioFocus(req) }
                }

                try {
                    val minBuffer = AudioTrack.getMinBufferSize(
                        SAMPLE_RATE,
                        AudioFormat.CHANNEL_OUT_MONO,
                        AudioFormat.ENCODING_PCM_16BIT,
                    ).coerceAtLeast(4096)

                    val tailSamples = (SAMPLE_RATE * 120) / 1000
                    val padded = ShortArray(pcm.size + tailSamples)
                    pcm.copyInto(padded)

                    val track = AudioTrack.Builder()
                        .setAudioAttributes(alarmAudioAttributes)
                        .setAudioFormat(
                            AudioFormat.Builder()
                                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                .setSampleRate(SAMPLE_RATE)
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
                            if (written <= 0) break
                            offset += written
                        }

                        val durationMs = (pcm.size * 1000L) / SAMPLE_RATE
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
            // Ignore stop errors if track never played.
        }
    }

    private fun safeRelease(track: AudioTrack) {
        try {
            track.release()
        } catch (_: Exception) {
            // Ignore release errors.
        }
    }

    private data class SynthNote(
        val startMs: Int,
        val durationMs: Int,
        val frequencyHz: Double,
        val peakGain: Double,
        val decayRate: Double,
    )

    private fun synthesizeRestCompletePcm(): ShortArray {
        val notes = listOf(
            SynthNote(startMs = 0, durationMs = 180, frequencyHz = 523.25, peakGain = 0.85, decayRate = 12.0),
            SynthNote(startMs = 95, durationMs = 200, frequencyHz = 659.25, peakGain = 0.85, decayRate = 11.0),
            SynthNote(startMs = 190, durationMs = 310, frequencyHz = 783.99, peakGain = 0.85, decayRate = 8.5),
        )
        val maxEndMs = notes.maxOfOrNull { it.startMs + it.durationMs } ?: 0
        if (maxEndMs <= 0) return ShortArray(0)

        val totalSamples = ((maxEndMs + 10) * SAMPLE_RATE) / 1000
        val mix = DoubleArray(totalSamples)

        for (note in notes) {
            val startSample = ((note.startMs * SAMPLE_RATE) / 1000).coerceAtLeast(0)
            val noteSamples = (note.durationMs * SAMPLE_RATE) / 1000
            val durationSec = noteSamples.toDouble() / SAMPLE_RATE
            val attackSec = min(0.006, durationSec * 0.2)
            val releaseSec = min(0.010, durationSec * 0.35)
            val twoPiFreq = 2.0 * PI * note.frequencyHz

            for (i in 0 until noteSamples) {
                val outIdx = startSample + i
                if (outIdx >= totalSamples) break
                val t = i.toDouble() / SAMPLE_RATE
                val remaining = (noteSamples - 1 - i).toDouble() / SAMPLE_RATE

                val attackEnv = if (t < attackSec) 0.5 * (1.0 - cos(PI * t / attackSec)) else 1.0
                val releaseEnv = if (remaining < releaseSec) 0.5 * (1.0 - cos(PI * remaining / releaseSec)) else 1.0
                val decayEnv = exp(-note.decayRate * t)

                val wT = twoPiFreq * t
                val partial1 = 0.85 * sin(wT)
                val partial2 = 0.12 * sin(2.0 * wT) * exp(-note.decayRate * t)
                val partial3 = 0.03 * sin(3.0 * wT) * exp(-note.decayRate * 2.5 * t)

                mix[outIdx] += note.peakGain * attackEnv * releaseEnv * decayEnv * (partial1 + partial2 + partial3)
            }
        }

        return ShortArray(totalSamples) { idx ->
            (mix[idx].coerceIn(-0.95, 0.95) * Short.MAX_VALUE).toInt().toShort()
        }
    }

    companion object {
        private const val TAG = "WearAlertPlayer"
        private const val SAMPLE_RATE = 44_100
    }
}
