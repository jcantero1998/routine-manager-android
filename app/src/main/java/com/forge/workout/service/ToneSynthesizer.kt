package com.forge.workout.service

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

/**
 * Pure Kotlin synthesizer that generates warm, click-free marimba/chime PCM audio
 * for countdown ticks, pre-warning alerts, and timer completion cues.
 */
object ToneSynthesizer {
    const val SAMPLE_RATE = 44_100
    private const val TRAILING_SILENCE_MS = 10

    data class SynthNote(
        val startMs: Int,
        val durationMs: Int,
        val frequencyHz: Double,
        val peakGain: Double,
        val decayRate: Double,
    )

    fun synthesize(notes: List<SynthNote>): ShortArray {
        val maxEndMs = notes.maxOfOrNull { it.startMs + it.durationMs } ?: 0
        if (maxEndMs <= 0) return ShortArray(0)

        val totalSamples = ((maxEndMs + TRAILING_SILENCE_MS) * SAMPLE_RATE) / 1000
        val mix = DoubleArray(totalSamples)

        for (note in notes) {
            if (note.durationMs <= 0 || note.frequencyHz <= 0.0) continue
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

                val attackEnv = if (attackSec > 0.0 && t < attackSec) {
                    0.5 * (1.0 - cos(PI * t / attackSec))
                } else {
                    1.0
                }
                val releaseEnv = if (releaseSec > 0.0 && remaining < releaseSec) {
                    0.5 * (1.0 - cos(PI * remaining / releaseSec))
                } else {
                    1.0
                }
                val decayEnv = exp(-note.decayRate * t)

                val wT = twoPiFreq * t
                val partial1 = 0.85 * sin(wT)
                val partial2 = 0.12 * sin(2.0 * wT) * exp(-note.decayRate * t)
                val partial3 = 0.03 * sin(3.0 * wT) * exp(-note.decayRate * 2.5 * t)

                mix[outIdx] += note.peakGain * attackEnv * releaseEnv * decayEnv * (partial1 + partial2 + partial3)
            }
        }

        return ShortArray(totalSamples) { idx ->
            val clamped = mix[idx].coerceIn(-0.95, 0.95)
            (clamped * Short.MAX_VALUE).toInt().toShort()
        }
    }

    /** Soft marimba tap (D5) for final countdown seconds. */
    fun countdownTickPcm(): ShortArray = synthesize(
        listOf(
            SynthNote(
                startMs = 0,
                durationMs = 95,
                frequencyHz = 587.33,
                peakGain = 0.72,
                decayRate = 22.0,
            ),
        ),
    )

    /** Gentle rising two-note chime (C5 -> E5) for pre-warning / phase transitions. */
    fun warningCuePcm(): ShortArray = synthesize(
        listOf(
            SynthNote(
                startMs = 0,
                durationMs = 135,
                frequencyHz = 523.25,
                peakGain = 0.78,
                decayRate = 16.0,
            ),
            SynthNote(
                startMs = 100,
                durationMs = 180,
                frequencyHz = 659.25,
                peakGain = 0.78,
                decayRate = 13.5,
            ),
        ),
    )

    /** Warm overlapping ascending triad (C5 -> E5 -> G5) for timer completion. */
    fun restCompletePcm(): ShortArray = synthesize(
        listOf(
            SynthNote(
                startMs = 0,
                durationMs = 180,
                frequencyHz = 523.25,
                peakGain = 0.85,
                decayRate = 12.0,
            ),
            SynthNote(
                startMs = 95,
                durationMs = 200,
                frequencyHz = 659.25,
                peakGain = 0.85,
                decayRate = 11.0,
            ),
            SynthNote(
                startMs = 190,
                durationMs = 310,
                frequencyHz = 783.99,
                peakGain = 0.85,
                decayRate = 8.5,
            ),
        ),
    )
}
