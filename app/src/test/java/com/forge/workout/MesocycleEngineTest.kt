package com.forge.workout

import com.forge.workout.domain.mesocycle.MesocycleProgressionEngine
import com.forge.workout.domain.model.MesoProgression
import com.forge.workout.domain.model.MesoProgressionMode
import com.forge.workout.domain.model.MesoWeekOverride
import com.forge.workout.domain.model.Mesocycle
import com.forge.workout.domain.model.SessionStatus
import com.forge.workout.domain.model.WeightUnit
import com.forge.workout.domain.model.WorkoutSession
import com.forge.workout.domain.model.scrubRoutineFromMesocycle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class MesocycleEngineTest {

    @Test
    fun `weekProgression respects manual override over deload over mode`() {
        val meso = Mesocycle(
            id = "m-1",
            name = "Strength Block",
            weekCount = 5,
            progression = MesoProgression(
                mode = MesoProgressionMode.PERCENT,
                perWeek = 5.0,
                deloadWeeks = listOf(3),
                deloadFactorPct = 60,
            ),
            weekOverrides = listOf(
                MesoWeekOverride(weekIndex = 2, progressionOverridePct = 115),
                MesoWeekOverride(weekIndex = 4, deload = true),
            ),
        )

        val w0 = MesocycleProgressionEngine.weekProgression(meso, 0)
        assertFalse(w0.deload)
        assertEquals(1.0, w0.multiplier!!, 0.0001)
        assertEquals(100.0, MesocycleProgressionEngine.suggestedWeightKg(meso, 0, 100.0), 0.001)

        val w1 = MesocycleProgressionEngine.weekProgression(meso, 1)
        assertEquals(1.05, w1.multiplier!!, 0.0001)
        assertEquals(105.0, MesocycleProgressionEngine.suggestedWeightKg(meso, 1, 100.0), 0.001)

        val w2Override = MesocycleProgressionEngine.weekProgression(meso, 2)
        assertEquals(1.15, w2Override.multiplier!!, 0.0001)

        val w3Deload = MesocycleProgressionEngine.weekProgression(meso, 3)
        assertTrue(w3Deload.deload)
        assertEquals(0.60, w3Deload.multiplier!!, 0.0001)
        assertEquals(60.0, MesocycleProgressionEngine.suggestedWeightKg(meso, 3, 100.0), 0.001)

        val w4OverrideDeload = MesocycleProgressionEngine.weekProgression(meso, 4)
        assertTrue(w4OverrideDeload.deload)
        assertEquals(0.60, w4OverrideDeload.multiplier!!, 0.0001)
    }

    @Test
    fun `absolute progression mode adds weekly increment and formats labels`() {
        val meso = Mesocycle(
            id = "m-abs",
            name = "Linear Block",
            weekCount = 4,
            progression = MesoProgression(
                mode = MesoProgressionMode.ABSOLUTE,
                perWeek = 2.5,
            ),
        )
        val w2 = MesocycleProgressionEngine.weekProgression(meso, 2)
        assertNull(w2.multiplier)
        assertEquals(5.0, w2.addKg, 0.001)
        assertEquals(85.0, MesocycleProgressionEngine.suggestedWeightKg(meso, 2, 80.0), 0.001)
        assertEquals("+5 kg", MesocycleProgressionEngine.formatProgressionLabel(w2, WeightUnit.KG))
    }

    @Test
    fun `currentWeekIndex and activeMesoToday resolve dates and week overrides`() {
        val zone = ZoneOffset.UTC
        val startDay = LocalDate.of(2026, 11, 2) // Monday (ISO 1)
        val startMs = startDay.atStartOfDay(zone).toInstant().toEpochMilli()

        val meso = Mesocycle(
            id = "m-cal",
            name = "Autumn Meso",
            startDate = startMs,
            weekCount = 4,
            baseWeek = listOf("rt-push", null, "rt-pull", null, "rt-legs", null, null),
            weekOverrides = listOf(
                MesoWeekOverride(
                    weekIndex = 1,
                    days = listOf("rt-override", null, null, null, null, null, null),
                ),
            ),
        )

        assertNull(MesocycleProgressionEngine.currentWeekIndex(meso, startDay.minusDays(1), zone))
        assertEquals(0, MesocycleProgressionEngine.currentWeekIndex(meso, startDay, zone))
        assertEquals(1, MesocycleProgressionEngine.currentWeekIndex(meso, startDay.plusDays(7), zone))
        assertEquals(3, MesocycleProgressionEngine.currentWeekIndex(meso, startDay.plusDays(27), zone))
        assertNull(MesocycleProgressionEngine.currentWeekIndex(meso, startDay.plusDays(28), zone))

        val week1Monday = MesocycleProgressionEngine.activeMesoToday(listOf(meso), startDay.plusDays(7), zone)
        assertNotNull(week1Monday)
        assertEquals(1, week1Monday!!.weekIndex)
        assertEquals(0, week1Monday.dayIndex)
        assertEquals("rt-override", week1Monday.routineId)
    }

    @Test
    fun `computeAdherence deduplicates same day completions and counts distinct planned days`() {
        val meso = Mesocycle(
            id = "m-adh",
            name = "Adherence Block",
            weekCount = 2,
            baseWeek = listOf("r1", null, "r2", null, null, null, null), // 2 planned days/week = 4 total
        )
        val sessions = listOf(
            WorkoutSession("s1", "r1", "Push", SessionStatus.COMPLETED, 1000L, 2000L, mesocycleId = "m-adh", mesoWeekIndex = 0, mesoDay = 0),
            WorkoutSession("s2", "r1", "Push", SessionStatus.COMPLETED, 3000L, 4000L, mesocycleId = "m-adh", mesoWeekIndex = 0, mesoDay = 0),
            WorkoutSession("s3", "r2", "Pull", SessionStatus.COMPLETED, 5000L, 6000L, mesocycleId = "m-other", mesoWeekIndex = 0, mesoDay = 2),
            WorkoutSession("s4", "r2", "Pull", SessionStatus.IN_PROGRESS, 7000L, null, mesocycleId = "m-adh", mesoWeekIndex = 1, mesoDay = 2),
        )

        val adherence = MesocycleProgressionEngine.computeAdherence(meso, sessions)
        assertEquals(4, adherence.plannedDays)
        assertEquals(1, adherence.completedDays)
        assertEquals(2, adherence.sessionCount)
        assertEquals(0.25, adherence.ratio, 0.001)
    }

    @Test
    fun `scrubRoutineFromMesocycle clears deleted routine from baseWeek and overrides`() {
        val meso = Mesocycle(
            id = "m-scrub",
            name = "Block",
            baseWeek = listOf("rt-a", null, "rt-b", null, null, null, null),
            weekOverrides = listOf(
                MesoWeekOverride(weekIndex = 1, days = listOf("rt-b", null, "rt-a", null, null, null, null)),
            ),
        )

        assertNull(scrubRoutineFromMesocycle(meso, "non-existent"))

        val cleaned = scrubRoutineFromMesocycle(meso, "rt-b")!!
        assertEquals(listOf("rt-a", null, null, null, null, null, null), cleaned.baseWeek)
        assertEquals(listOf(null, null, "rt-a", null, null, null, null), cleaned.weekOverrides.single().days)
    }

    @Test
    fun `unmarking deload week restores linear progression suggestion`() {
        val base = Mesocycle(
            id = "m-unmark",
            name = "Block",
            weekCount = 4,
            progression = MesoProgression(
                mode = MesoProgressionMode.PERCENT,
                perWeek = 5.0,
                deloadWeeks = listOf(2),
                deloadFactorPct = 60,
            ),
        )
        assertEquals(60.0, MesocycleProgressionEngine.suggestedWeightKg(base, 2, 100.0), 0.001)

        // Simulating WeekOverrideSheet unmarking deload on week 2
        val unmarked = base.copy(
            progression = base.progression.copy(deloadWeeks = base.progression.deloadWeeks.filterNot { it == 2 }),
            weekOverrides = listOf(MesoWeekOverride(weekIndex = 2, deload = false)),
        )
        assertEquals(110.0, MesocycleProgressionEngine.suggestedWeightKg(unmarked, 2, 100.0), 0.001)
    }
}
