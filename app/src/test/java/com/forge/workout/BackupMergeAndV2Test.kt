package com.forge.workout

import com.forge.workout.data.backup.ForgeBackupPayload
import com.forge.workout.domain.model.MesoProgression
import com.forge.workout.domain.model.MesoProgressionMode
import com.forge.workout.domain.model.Mesocycle
import com.forge.workout.domain.model.Routine
import com.forge.workout.domain.model.SessionStatus
import com.forge.workout.domain.model.WorkoutSession
import com.forge.workout.data.backup.SerializedSessionBundle
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupMergeAndV2Test {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Test
    fun `v2 payload serializes and deserializes mesocycles and session metadata`() {
        val payload = ForgeBackupPayload(
            exportedAt = 123_456L,
            routines = listOf(Routine(id = "r1", name = "Auto Push", automatic = true)),
            sessions = listOf(
                SerializedSessionBundle(
                    session = WorkoutSession(
                        id = "s1",
                        routineId = "r1",
                        routineNameSnapshot = "Auto Push",
                        status = SessionStatus.COMPLETED,
                        startedAt = 1000L,
                        endedAt = 2000L,
                        mesocycleId = "m1",
                        mesoWeekIndex = 1,
                        mesoDay = 2,
                    ),
                    entries = emptyList(),
                ),
            ),
            mesocycles = listOf(
                Mesocycle(
                    id = "m1",
                    name = "Hypertrophy 4w",
                    weekCount = 4,
                    progression = MesoProgression(mode = MesoProgressionMode.PERCENT, perWeek = 2.5),
                ),
            ),
        )

        assertEquals(2, payload.schemaVersion)
        val encoded = json.encodeToString(payload)
        val decoded = json.decodeFromString<ForgeBackupPayload>(encoded)

        assertEquals(2, decoded.schemaVersion)
        assertTrue(decoded.routines.single().automatic)
        assertEquals("m1", decoded.mesocycles.single().id)
        assertEquals("m1", decoded.sessions.single().session.mesocycleId)
        assertEquals(1, decoded.sessions.single().session.mesoWeekIndex)
        assertEquals(2, decoded.sessions.single().session.mesoDay)
    }

    @Test
    fun `legacy v1 backup JSON without v2 fields decodes cleanly with safe defaults`() {
        val v1Json = """
        {
          "format": "forge_backup",
          "schemaVersion": 1,
          "exportedAt": 50000,
          "settings": { "weightUnit": "LB", "firstDayOfWeek": 7 },
          "exercises": [],
          "routines": [
            { "id": "r-legacy", "name": "Full Body", "scheduledDays": [1, 3, 5] }
          ],
          "routineExercises": [],
          "sessions": [
            {
              "session": {
                "id": "s-legacy",
                "routineId": "r-legacy",
                "routineNameSnapshot": "Full Body",
                "status": "COMPLETED",
                "startedAt": 10000,
                "endedAt": 13600
              },
              "entries": []
            }
          ],
          "bodyweight": [],
          "measurements": []
        }
        """.trimIndent()

        val decoded = json.decodeFromString<ForgeBackupPayload>(v1Json)
        assertEquals(1, decoded.schemaVersion)
        assertTrue(decoded.mesocycles.isEmpty())
        assertFalse(decoded.routines.single().automatic)
        assertNull(decoded.sessions.single().session.mesocycleId)
        assertEquals(listOf(30, 60, 90, 120, 180), decoded.settings.timerPresetsSeconds)
        assertEquals(3, decoded.settings.autoSecondsPerRep)
    }

    @Test
    fun `payload roundtrips embedded exerciseImages map cleanly`() {
        val dataUrl = "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII="
        val payload = ForgeBackupPayload(
            exportedAt = 200_000L,
            exerciseImages = mapOf("exercise_images/squat.png" to dataUrl),
        )
        val encoded = json.encodeToString(payload)
        val decoded = json.decodeFromString<ForgeBackupPayload>(encoded)
        assertEquals(payload.exerciseImages, decoded.exerciseImages)
    }
}
