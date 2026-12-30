package com.forge.workout.wear

import com.forge.workout.wear.ui.WearUiStrings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WearStringsTest {

    @Test
    fun `english unilateral labels do not leak Spanish ordinals`() {
        val en = WearUiStrings.forLanguage("en")
        assertEquals("UNILAT. · 1st", en.unilateralFirstSideTag)
        assertEquals("UNILAT. · 2nd", en.unilateralSecondSideTag)
        assertFalse(en.unilateralFirstSideTag.contains("º"))
        assertFalse(en.unilateralSecondSideTag.contains("º"))
    }

    @Test
    fun `spanish and english string sets provide non-blank accessibility and status labels`() {
        for (lang in listOf("en", "es")) {
            val s = WearUiStrings.forLanguage(lang)
            assertTrue(s.pausedBadge.isNotBlank())
            assertTrue(s.disconnectedShort.isNotBlank())
            assertTrue(s.noAdjustableMetrics.isNotBlank())
            assertTrue(s.prevExerciseDesc.isNotBlank())
            assertTrue(s.nextExerciseDesc.isNotBlank())
            assertTrue(s.decreaseLabel("WEIGHT").isNotBlank())
            assertTrue(s.increaseLabel("REPS").isNotBlank())
            assertTrue(s.restBeepLabel.isNotBlank())
            assertTrue(s.restBeepOn.isNotBlank())
            assertTrue(s.restBeepMuted.isNotBlank())
            assertTrue(s.muteRestBeepDesc.isNotBlank())
            assertTrue(s.unmuteRestBeepDesc.isNotBlank())
        }
    }
}
