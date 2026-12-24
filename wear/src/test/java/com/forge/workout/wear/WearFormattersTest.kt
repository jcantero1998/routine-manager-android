package com.forge.workout.wear

import com.forge.workout.wear.protocol.WearEntrySummary
import com.forge.workout.wear.protocol.WearSetSummary
import com.forge.workout.wear.ui.RotaryStepAccumulator
import com.forge.workout.wear.ui.WearUiStrings
import com.forge.workout.wear.ui.formatSecondsClock
import com.forge.workout.wear.ui.formatSetSummary
import com.forge.workout.wear.ui.resolveWeightModeLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WearFormattersTest {

    private val en = WearUiStrings.forLanguage("en")

    @Test
    fun `resolveWeightModeLabel handles bodyweight zero, added, assisted, and bar-excluded modes`() {
        val bwEntry = WearEntrySummary(
            entryId = "e1",
            exerciseName = "Pull-up",
            position = 0,
            completedSets = 0,
            totalSets = 3,
            usesBodyweight = true,
            weightIncludesBar = false,
            barWeightDisplay = "20 kg",
        )
        assertNull(resolveWeightModeLabel(bwEntry, 0.0, en))
        assertEquals(en.addedTag, resolveWeightModeLabel(bwEntry, 10.0, en))
        assertEquals(en.assistedTag, resolveWeightModeLabel(bwEntry, -15.0, en))

        val assistedEntry = bwEntry.copy(isAssisted = true, usesBodyweight = false)
        assertEquals(en.assistedTag, resolveWeightModeLabel(assistedEntry, 30.0, en))

        val perSideBarEntry = WearEntrySummary(
            entryId = "e2",
            exerciseName = "Bench",
            position = 1,
            completedSets = 0,
            totalSets = 4,
            weightCountMode = "PER_SIDE",
            weightIncludesBar = false,
            barWeightDisplay = "20 kg",
        )
        assertEquals("PER SIDE + 20 kg bar", resolveWeightModeLabel(perSideBarEntry, 30.0, en))
    }

    @Test
    fun `formatSetSummary includes bodyweight, reps, duration, and distance`() {
        val bwEntry = WearEntrySummary(
            entryId = "e1",
            exerciseName = "Plank",
            position = 0,
            completedSets = 0,
            totalSets = 3,
            usesBodyweight = true,
            tracksDuration = true,
        )
        val bwSet = WearSetSummary(
            setId = "s1",
            position = 0,
            weightDisplayValue = 0.0,
            durationFormatted = "45s",
        )
        assertEquals("Bodyweight · 45s · Set 1/3", formatSetSummary(bwEntry, bwSet, en))

        val carryEntry = WearEntrySummary(
            entryId = "e2",
            exerciseName = "Farmer Carry",
            position = 1,
            completedSets = 0,
            totalSets = 4,
            weightCountMode = "PER_SIDE",
            tracksWeight = true,
            tracksDistance = true,
        )
        val carrySet = WearSetSummary(
            setId = "s2",
            position = 1,
            weightDisplayValue = 24.0,
            weightFormatted = "24 kg",
            distanceFormatted = "40 m",
        )
        assertEquals("24 kg (PER SIDE) · 40 m · Set 2/4", formatSetSummary(carryEntry, carrySet, en))
    }

    @Test
    fun `formatSecondsClock formats positive, zero, and negative values`() {
        assertEquals("00:00", formatSecondsClock(0))
        assertEquals("01:30", formatSecondsClock(90))
        assertEquals("-00:12", formatSecondsClock(-12))
        assertEquals("-02:05", formatSecondsClock(-125))
    }

    @Test
    fun `RotaryStepAccumulator coalesces micro-scrolls, handles multi-step detents, and resets on reversal`() {
        val acc = RotaryStepAccumulator(thresholdPx = 48f)
        assertEquals(0, acc.onScroll(20f))
        assertEquals(0, acc.onScroll(20f))
        assertEquals(1, acc.onScroll(15f)) // total 55 -> emits 1, keeps 7
        assertEquals(0, acc.onScroll(40f)) // total 47 -> below threshold
        assertEquals(0, acc.onScroll(-20f)) // reversal resets +47 -> accumulates -20
        assertEquals(-1, acc.onScroll(-30f)) // total -50 -> emits -1, keeps -2
        assertEquals(2, acc.onScroll(100f)) // reversal resets -2 -> emits 2, keeps 4
        acc.reset()
        assertEquals(0, acc.onScroll(44f))
    }
}
