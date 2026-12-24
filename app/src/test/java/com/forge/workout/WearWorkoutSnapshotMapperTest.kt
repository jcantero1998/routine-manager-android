package com.forge.workout

import com.forge.workout.domain.model.ActiveRestTimerState
import com.forge.workout.domain.model.AppSettings
import com.forge.workout.domain.model.ExerciseKind
import com.forge.workout.domain.model.LoggedSet
import com.forge.workout.domain.model.SessionEntry
import com.forge.workout.domain.model.SessionEntryWithSets
import com.forge.workout.domain.model.SessionStatus
import com.forge.workout.domain.model.ThemeColor
import com.forge.workout.domain.model.WeightCountMode
import com.forge.workout.domain.model.WorkoutSession
import com.forge.workout.domain.model.WorkoutSessionWithDetails
import com.forge.workout.domain.workout.WearWorkoutSnapshotMapper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WearWorkoutSnapshotMapperTest {

    @Test
    fun `null session produces inactive snapshot carrying theme and language`() {
        val snap = WearWorkoutSnapshotMapper.build(
            session = null,
            focusedEntryIndex = 0,
            restState = ActiveRestTimerState(),
            settings = AppSettings(themeColor = ThemeColor.COBALT),
            isSpanish = true,
            nowEpochMs = 10_000L,
        )

        assertFalse(snap.hasActiveSession)
        assertEquals("COBALT", snap.themeColorName)
        assertEquals("es", snap.languageCode)
        assertNull(snap.currentEntry)
        assertTrue(snap.entriesOutline.isEmpty())
    }

    @Test
    fun `unilateral per-side cable row, barbell bar-excluded, active rest, and outline map accurately`() {
        val ex1 = SessionEntryWithSets(
            entry = SessionEntry(
                id = "e1",
                sessionId = "s1",
                exerciseId = "ex1",
                position = 0,
                exerciseNameSnapshot = "Remo en polea",
                exerciseKindSnapshot = ExerciseKind.WEIGHT_REPS,
                unilateralSnapshot = true,
                weightCountModeSnapshot = WeightCountMode.PER_SIDE,
                weightIncludesBarSnapshot = true,
            ),
            sets = listOf(
                LoggedSet(
                    id = "set1",
                    sessionEntryId = "e1",
                    position = 0,
                    weightKg = 20.0,
                    reps = 10,
                    targetWeightKg = 20.0,
                    targetReps = 10,
                    targetRepsMax = 12,
                    firstHalfCompletedAt = 5_000L,
                ),
                LoggedSet(
                    id = "set2",
                    sessionEntryId = "e1",
                    position = 1,
                    weightKg = 20.0,
                    reps = 10,
                    targetWeightKg = 20.0,
                    targetReps = 10,
                    targetRepsMax = 12,
                ),
            ),
        )
        val ex2 = SessionEntryWithSets(
            entry = SessionEntry(
                id = "e2",
                sessionId = "s1",
                exerciseId = "ex2",
                position = 1,
                exerciseNameSnapshot = "Press banca",
                exerciseKindSnapshot = ExerciseKind.WEIGHT_REPS,
                unilateralSnapshot = false,
                weightCountModeSnapshot = WeightCountMode.PER_SIDE,
                weightIncludesBarSnapshot = false,
                barWeightKgSnapshot = 20.0,
            ),
            sets = listOf(
                LoggedSet(
                    id = "set3",
                    sessionEntryId = "e2",
                    position = 0,
                    weightKg = 30.0,
                    reps = 8,
                    targetWeightKg = 30.0,
                    targetReps = 8,
                ),
            ),
        )
        val session = WorkoutSessionWithDetails(
            session = WorkoutSession(
                id = "s1",
                routineNameSnapshot = "Tirón / Empuje",
                status = SessionStatus.IN_PROGRESS,
                startedAt = 1_000L,
            ),
            entries = listOf(ex1, ex2),
        )
        val rest = ActiveRestTimerState(
            isActive = true,
            startedAtEpochMs = 10_000L,
            targetEndsAtEpochMs = 100_000L,
            totalDurationSeconds = 90,
            exerciseName = "Remo en polea",
        )

        val snap = WearWorkoutSnapshotMapper.build(
            session = session,
            focusedEntryIndex = 0,
            restState = rest,
            settings = AppSettings(themeColor = ThemeColor.VIBRANT, unilateralHalfSets = true),
            isSpanish = true,
            nowEpochMs = 25_000L,
        )

        assertTrue(snap.hasActiveSession)
        assertEquals("Tirón / Empuje", snap.routineName)
        assertEquals(0, snap.completedSetsTotal)
        assertEquals(3, snap.totalSetsTotal)
        assertEquals("Press banca", snap.nextExerciseName)

        val entry = snap.currentEntry
        assertNotNull(entry)
        assertEquals("Remo en polea", entry!!.exerciseName)
        assertTrue(entry.isUnilateral)
        assertTrue(entry.useHalfSets)
        assertEquals("PER_SIDE", entry.weightCountMode)
        assertTrue(entry.weightIncludesBar)

        val set = entry.currentSet!!
        assertEquals("set1", set.setId)
        assertTrue(set.isHalfCompleted)
        assertEquals("20 kg", set.weightFormatted)
        assertEquals("10–12", set.repsFormatted)

        assertTrue(snap.rest.isActive)
        assertFalse(snap.rest.isPaused)
        assertEquals(75_000L, snap.rest.remainingMs(25_000L))

        assertEquals(2, snap.entriesOutline.size)
        assertEquals("PER_SIDE", snap.entriesOutline[0].weightCountMode)

        // Focus on ex2 (bar-excluded, paused rest)
        val pausedRest = rest.copy(pausedAtEpochMs = 40_000L)
        val snapEx2 = WearWorkoutSnapshotMapper.build(
            session = session,
            focusedEntryIndex = 1,
            restState = pausedRest,
            settings = AppSettings(),
            isSpanish = false,
            nowEpochMs = 55_000L,
        )
        assertEquals("en", snapEx2.languageCode)
        assertFalse(snapEx2.currentEntry!!.weightIncludesBar)
        assertEquals("20 kg", snapEx2.currentEntry!!.barWeightDisplay)
        assertTrue(snapEx2.rest.isPaused)
        assertEquals(60_000L, snapEx2.rest.remainingMsWhenPaused)
    }

    @Test
    fun `expired active rest stays active in overtime and propagates sound and vibration settings`() {
        val ex1 = SessionEntryWithSets(
            entry = SessionEntry(
                id = "e1",
                sessionId = "s1",
                exerciseId = "ex1",
                position = 0,
                exerciseNameSnapshot = "Sentadilla",
                exerciseKindSnapshot = ExerciseKind.WEIGHT_REPS,
            ),
            sets = listOf(
                LoggedSet(
                    id = "set1",
                    sessionEntryId = "e1",
                    position = 0,
                    targetWeightKg = 80.0,
                    targetReps = 6,
                ),
            ),
        )
        val session = WorkoutSessionWithDetails(
            session = WorkoutSession(
                id = "s1",
                routineNameSnapshot = "Fuerza",
                status = SessionStatus.IN_PROGRESS,
                startedAt = 1_000L,
            ),
            entries = listOf(ex1),
        )
        val expiredRest = ActiveRestTimerState(
            isActive = true,
            startedAtEpochMs = 10_000L,
            targetEndsAtEpochMs = 70_000L,
            totalDurationSeconds = 60,
            exerciseName = "Sentadilla",
        )
        val now = 82_000L

        val snap = WearWorkoutSnapshotMapper.build(
            session = session,
            focusedEntryIndex = 0,
            restState = expiredRest,
            settings = AppSettings(soundEnabled = false, vibrationEnabled = true),
            isSpanish = true,
            nowEpochMs = now,
        )

        assertFalse(snap.soundEnabled)
        assertTrue(snap.vibrationEnabled)
        assertTrue(snap.rest.isActive)
        assertTrue(snap.rest.isExpired(now))
        assertEquals(0L, snap.rest.remainingMs(now))
        assertEquals(12_000L, snap.rest.overtimeMs(now))
    }

    @Test
    fun `edited reps on a rep-range set overrides the range label in repsFormatted`() {
        val ex = SessionEntryWithSets(
            entry = SessionEntry(
                id = "e1",
                sessionId = "s1",
                exerciseId = "ex1",
                position = 0,
                exerciseNameSnapshot = "Curl",
                exerciseKindSnapshot = ExerciseKind.WEIGHT_REPS,
            ),
            sets = listOf(
                LoggedSet(
                    id = "set1",
                    sessionEntryId = "e1",
                    position = 0,
                    weightKg = 12.0,
                    reps = 14,
                    targetWeightKg = 12.0,
                    targetReps = 10,
                    targetRepsMax = 12,
                ),
            ),
        )
        val session = WorkoutSessionWithDetails(
            session = WorkoutSession(
                id = "s1",
                routineNameSnapshot = "Arms",
                status = SessionStatus.IN_PROGRESS,
                startedAt = 1_000L,
            ),
            entries = listOf(ex),
        )

        val snap = WearWorkoutSnapshotMapper.build(
            session = session,
            focusedEntryIndex = 0,
            restState = ActiveRestTimerState(),
            settings = AppSettings(),
            isSpanish = false,
            nowEpochMs = 5_000L,
        )

        val set = snap.currentEntry!!.currentSet!!
        assertEquals(14, set.reps)
        assertEquals("14", set.repsFormatted)
    }
}
