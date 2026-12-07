package com.forge.workout

import com.forge.workout.domain.model.ExerciseKind
import com.forge.workout.domain.model.LoggedSet
import com.forge.workout.domain.model.SessionEntry
import com.forge.workout.domain.model.SessionEntryWithSets
import com.forge.workout.domain.model.SetType
import com.forge.workout.domain.model.SupersetLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SupersetLayoutTest {

    private fun entry(
        id: String,
        pos: Int,
        supersetGroup: String?,
        completedSets: Int,
        totalSets: Int,
        firstSetWarmup: Boolean = false,
    ): SessionEntryWithSets {
        val e = SessionEntry(
            id = id,
            sessionId = "ses-1",
            exerciseId = "ex-$id",
            position = pos,
            exerciseNameSnapshot = "Ex $id",
            exerciseKindSnapshot = ExerciseKind.WEIGHT_REPS,
            supersetGroup = supersetGroup,
        )
        val sets = (0 until totalSets).map { idx ->
            LoggedSet(
                id = "$id-s$idx",
                sessionEntryId = id,
                position = idx,
                setType = if (firstSetWarmup && idx == 0) SetType.WARMUP else SetType.WORKING,
                completedAt = if (idx < completedSets) 1000L + idx else null,
            )
        }
        return SessionEntryWithSets(e, sets)
    }

    @Test
    fun `computeLabels assigns A1 A2 B1 B2 and ignores singletons`() {
        val labels = SupersetLayout.computeLabels(
            listOf("g1", "g1", null, "solo", "g2", "g2", "g2"),
        )
        assertEquals(listOf("A1", "A2", null, null, "B1", "B2", "B3"), labels)
    }

    @Test
    fun `cleanupSingletonGroups strips orphan and blank groups`() {
        val cleaned = SupersetLayout.cleanupSingletonGroups(listOf("g1", "solo", "", "g1"))
        assertEquals(listOf("g1", null, null, "g1"), cleaned)
    }

    @Test
    fun `resolveTransition alternates A1 to A2 without rest then wraps to A1 with rest`() {
        val entries = listOf(
            entry("e0", 0, "g1", completedSets = 0, totalSets = 3),
            entry("e1", 1, "g1", completedSets = 0, totalSets = 3),
        )

        // Completing A1 set 0 -> jump to A2 (index 1) and suppress rest
        val t1 = SupersetLayout.resolveTransition(entries, currentIndex = 0, completedSet = entries[0].sets[0])
        assertEquals(1, t1.nextEntryIndex)
        assertTrue(t1.suppressRestTimer)

        // After A1 set 0 is marked done, completing A2 set 0 -> wrap to A1 (index 0) and DO NOT suppress rest
        val entriesAfterA1 = listOf(
            entry("e0", 0, "g1", completedSets = 1, totalSets = 3),
            entry("e1", 1, "g1", completedSets = 0, totalSets = 3),
        )
        val t2 = SupersetLayout.resolveTransition(entriesAfterA1, currentIndex = 1, completedSet = entriesAfterA1[1].sets[0])
        assertEquals(0, t2.nextEntryIndex)
        assertFalse(t2.suppressRestTimer)
    }

    @Test
    fun `resolveTransition handles triset A1 A2 A3 and does not jump on warmup`() {
        val entries = listOf(
            entry("e0", 0, "tri", completedSets = 0, totalSets = 2, firstSetWarmup = true),
            entry("e1", 1, "tri", completedSets = 0, totalSets = 2),
            entry("e2", 2, "tri", completedSets = 0, totalSets = 2),
        )

        val warmupT = SupersetLayout.resolveTransition(entries, currentIndex = 0, completedSet = entries[0].sets[0])
        assertNull(warmupT.nextEntryIndex)
        assertFalse(warmupT.suppressRestTimer)

        val workingT = SupersetLayout.resolveTransition(entries, currentIndex = 0, completedSet = entries[0].sets[1])
        assertEquals(1, workingT.nextEntryIndex)
        assertTrue(workingT.suppressRestTimer)
    }

    @Test
    fun `circuit groups label C1 C2 C3 and emit transition and round rest seconds`() {
        val circuitGroup = "${SupersetLayout.CIRCUIT_PREFIX}main"
        assertTrue(SupersetLayout.isCircuitGroup(circuitGroup))
        assertFalse(SupersetLayout.isCircuitGroup("g1"))

        val labels = SupersetLayout.computeLabels(
            listOf(circuitGroup, circuitGroup, null, "g1", "g1", circuitGroup),
        )
        assertEquals(listOf("C1", "C2", null, "A1", "A2", "C3"), labels)

        val cfg = com.forge.workout.domain.model.ModalityConfig(
            circuitTransitionSeconds = 12,
            circuitRoundRestSeconds = 75,
        )
        fun circuitEntry(id: String, pos: Int, completed: Int) = entry(id, pos, circuitGroup, completed, totalSets = 2).let {
            it.copy(entry = it.entry.copy(modalityConfig = cfg))
        }

        val entries = listOf(
            circuitEntry("c0", 0, 0),
            circuitEntry("c1", 1, 0),
        )
        val t1 = SupersetLayout.resolveTransition(entries, currentIndex = 0, completedSet = entries[0].sets[0])
        assertEquals(1, t1.nextEntryIndex)
        assertTrue(t1.isCircuitTransition)
        assertFalse(t1.suppressRestTimer)
        assertEquals(12, t1.circuitTransitionSeconds)

        val entriesAfterC0 = listOf(
            circuitEntry("c0", 0, 1),
            circuitEntry("c1", 1, 0),
        )
        val tWrap = SupersetLayout.resolveTransition(entriesAfterC0, currentIndex = 1, completedSet = entriesAfterC0[1].sets[0])
        assertEquals(0, tWrap.nextEntryIndex)
        assertTrue(tWrap.isCircuitTransition)
        assertEquals(75, tWrap.circuitTransitionSeconds)

        // Final station of the final round -> no wrap and no automatic rest
        val entriesFinal = listOf(
            circuitEntry("c0", 0, 2),
            circuitEntry("c1", 1, 1),
        )
        val tEnd = SupersetLayout.resolveTransition(entriesFinal, currentIndex = 1, completedSet = entriesFinal[1].sets[1])
        assertNull(tEnd.nextEntryIndex)
        assertTrue(tEnd.isCircuitTransition)
        assertTrue(tEnd.suppressRestTimer)
        assertEquals(0, tEnd.circuitTransitionSeconds)
    }
}
