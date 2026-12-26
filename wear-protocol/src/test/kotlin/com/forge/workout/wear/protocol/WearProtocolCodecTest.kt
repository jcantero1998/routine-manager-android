package com.forge.workout.wear.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WearProtocolCodecTest {

    @Test
    fun `snapshot round-trip preserves unilateral per-side workout, rest, and outline`() {
        val original = WearWorkoutSnapshot(
            updatedAtEpochMs = 1_700_000_000_000L,
            hasActiveSession = true,
            sessionId = "sess-1",
            routineName = "Pull Day",
            isPaused = false,
            completedSetsTotal = 2,
            totalSetsTotal = 8,
            focusedEntryIndex = 0,
            entryCount = 2,
            themeColorName = "COBALT",
            languageCode = "es",
            weightUnitSymbol = "kg",
            weightStepDisplay = 1.0,
            soundEnabled = false,
            vibrationEnabled = true,
            currentEntry = WearEntrySummary(
                entryId = "e1",
                exerciseName = "Remo en polea",
                position = 0,
                completedSets = 1,
                totalSets = 4,
                isUnilateral = true,
                useHalfSets = true,
                weightCountMode = "PER_SIDE",
                weightIncludesBar = true,
                tracksWeight = true,
                tracksReps = true,
                currentSet = WearSetSummary(
                    setId = "s2",
                    position = 1,
                    setType = "WORKING",
                    isHalfCompleted = true,
                    weightDisplayValue = 20.0,
                    weightFormatted = "20 kg",
                    reps = 10,
                    targetRepsMin = 10,
                    targetRepsMax = 12,
                    repsFormatted = "10–12",
                ),
            ),
            nextExerciseName = "Jalón al pecho",
            rest = WearRestSnapshot(
                isActive = true,
                isPaused = false,
                targetEndsAtEpochMs = 1_700_000_090_000L,
                totalDurationSeconds = 90,
                completedExerciseName = "Remo en polea",
            ),
            entriesOutline = listOf(
                WearOutlineEntry("e1", 0, "Remo en polea", 1, 4, "PER_SIDE"),
                WearOutlineEntry("e2", 1, "Jalón al pecho", 0, 4, "TOTAL"),
            ),
        )

        val encoded = WearProtocolCodec.encodeSnapshot(original)
        val decoded = WearProtocolCodec.decodeSnapshot(encoded)

        assertEquals(original, decoded)
        assertEquals(original.copy(updatedAtEpochMs = 0L), original.withoutTimestamp())
    }

    @Test
    fun `command round-trip covers all command types and malformed payloads return null`() {
        for (cmdType in WearCommand.Type.entries) {
            val cmd = WearCommand(
                type = cmdType,
                setId = "set-42",
                entryIndex = 2,
                deltaInt = -1,
                deltaDouble = 2.5,
                sentAtEpochMs = 123_456L,
            )
            val decoded = WearProtocolCodec.decodeCommand(WearProtocolCodec.encodeCommand(cmd))
            assertEquals(cmd, decoded)
        }

        assertNull(WearProtocolCodec.decodeSnapshot("not-json".encodeToByteArray()))
        assertNull(WearProtocolCodec.decodeCommand("{bad".encodeToByteArray()))
    }

    @Test
    fun `oversized payloads are rejected and legacy commands decode with null session and command ids`() {
        val oversized = ByteArray(WearProtocolCodec.MAX_PAYLOAD_BYTES + 1) { ' '.code.toByte() }
        assertNull(WearProtocolCodec.decodeSnapshot(oversized))
        assertNull(WearProtocolCodec.decodeCommand(oversized))

        val legacyJson = """{"type":"NEXT_EXERCISE","sentAtEpochMs":42}"""
        val decoded = WearProtocolCodec.decodeCommand(legacyJson.encodeToByteArray())
        assertEquals(WearCommand.Type.NEXT_EXERCISE, decoded?.type)
        assertEquals(42L, decoded?.sentAtEpochMs)
        assertNull(decoded?.sessionId)
        assertNull(decoded?.commandId)
    }

    @Test
    fun `rest snapshot helpers calculate remainingMs and isRunning for active and paused states`() {
        val running = WearRestSnapshot(
            isActive = true,
            isPaused = false,
            targetEndsAtEpochMs = 50_000L,
            totalDurationSeconds = 40,
        )
        assertTrue(running.isRunning(nowEpochMs = 20_000L))
        assertFalse(running.isExpired(nowEpochMs = 20_000L))
        assertEquals(30_000L, running.remainingMs(nowEpochMs = 20_000L))
        assertEquals(0L, running.overtimeMs(nowEpochMs = 20_000L))
        assertFalse(running.isRunning(nowEpochMs = 50_000L))
        assertTrue(running.isExpired(nowEpochMs = 50_000L))
        assertEquals(0L, running.remainingMs(nowEpochMs = 60_000L))
        assertEquals(10_000L, running.overtimeMs(nowEpochMs = 60_000L))

        val paused = WearRestSnapshot(
            isActive = true,
            isPaused = true,
            remainingMsWhenPaused = 18_500L,
            overtimeMsWhenPaused = 0L,
        )
        assertFalse(paused.isRunning(nowEpochMs = 1_000L))
        assertFalse(paused.isExpired(nowEpochMs = 1_000L))
        assertEquals(18_500L, paused.remainingMs(nowEpochMs = 999_999L))

        val pausedOvertime = WearRestSnapshot(
            isActive = true,
            isPaused = true,
            remainingMsWhenPaused = 0L,
            overtimeMsWhenPaused = 7_000L,
        )
        assertTrue(pausedOvertime.isExpired(nowEpochMs = 1_000L))
        assertEquals(7_000L, pausedOvertime.overtimeMs(nowEpochMs = 1_000L))

        val uninitialized = WearRestSnapshot(
            isActive = true,
            isPaused = false,
            targetEndsAtEpochMs = 0L,
        )
        assertFalse(uninitialized.isRunning(nowEpochMs = 1_700_000_000_000L))
        assertFalse(uninitialized.isExpired(nowEpochMs = 1_700_000_000_000L))
        assertEquals(0L, uninitialized.overtimeMs(nowEpochMs = 1_700_000_000_000L))
    }
}
