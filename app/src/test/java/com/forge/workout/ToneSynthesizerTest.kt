package com.forge.workout

import com.forge.workout.service.ToneSynthesizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class ToneSynthesizerTest {

    @Test
    fun `presets are non-empty, ordered in duration, unclipped, and click-free`() {
        val tick = ToneSynthesizer.countdownTickPcm()
        val warning = ToneSynthesizer.warningCuePcm()
        val complete = ToneSynthesizer.restCompletePcm()

        assertTrue(tick.isNotEmpty())
        assertTrue(warning.size > tick.size)
        assertTrue(complete.size > warning.size)

        listOf(tick, warning, complete).forEach { pcm ->
            assertEquals(0.toShort(), pcm.first())
            val maxAbs = pcm.maxOf { abs(it.toInt()) }
            assertTrue("Expected audible peak, got $maxAbs", maxAbs > 2_000)
            assertTrue("Expected headroom below clipping, got $maxAbs", maxAbs < Short.MAX_VALUE)
            assertTrue(
                "Expected clean trailing silence",
                pcm.takeLast(100).all { it == 0.toShort() },
            )
        }
    }
}
