package com.forge.workout

import com.forge.workout.data.ai.AiChatClient
import com.forge.workout.data.ai.AiClientException
import com.forge.workout.data.ai.AiConfig
import com.forge.workout.data.ai.AiErrorCode
import com.forge.workout.data.ai.ChatMessage
import com.forge.workout.data.ai.ExerciseAiAutofillService
import com.forge.workout.data.ai.GeminiTurn
import com.forge.workout.data.ai.InMemoryAiConfigStorage
import com.forge.workout.data.ai.ToolDefinition
import com.forge.workout.domain.model.Equipment
import com.forge.workout.domain.model.ExerciseKind
import com.forge.workout.domain.model.MuscleGroup
import com.forge.workout.domain.model.WeightCountMode
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExerciseAiAutofillTest {

    private class FakeAiChatClient(
        private val replyProvider: suspend (AiConfig, List<ChatMessage>, String, List<ToolDefinition>) -> GeminiTurn,
    ) : AiChatClient {
        var lastToolsCount: Int = -1
        var lastSystemInstruction: String = ""

        override suspend fun generateContent(
            config: AiConfig,
            history: List<ChatMessage>,
            systemInstruction: String,
            tools: List<ToolDefinition>,
        ): GeminiTurn {
            lastToolsCount = tools.size
            lastSystemInstruction = systemInstruction
            return replyProvider(config, history, systemInstruction, tools)
        }
    }

    @Test
    fun `suggestExercise parses clean Spanish JSON response and uses zero tools`() = runTest {
        val fakeClient = FakeAiChatClient { _, _, _, _ ->
            GeminiTurn(
                text = """
                    {
                      "name": "Elevaciones laterales en polea baja por detrás",
                      "kind": "WEIGHT_REPS",
                      "muscleGroups": ["SIDE_DELTS"],
                      "equipment": ["CABLE"],
                      "unilateral": true,
                      "weightCountMode": "TOTAL",
                      "weightIncludesBar": true,
                      "defaultSets": 3,
                      "defaultReps": 12,
                      "defaultRepsMax": 15,
                      "defaultTimeSeconds": null,
                      "defaultDistanceMeters": null,
                      "defaultRestSeconds": 60,
                      "defaultRir": 1,
                      "notes": "Pasa el cable por detrás de la cadera y eleva hasta la horizontal."
                    }
                """.trimIndent(),
            )
        }
        val service = ExerciseAiAutofillService(
            clientProvider = { fakeClient },
            configStorage = InMemoryAiConfigStorage(apiKey = "test-key"),
        )

        val result = service.suggestExercise("elevaciones laterales polea detras", isSpanish = true)
        assertTrue(result.isSuccess)
        assertEquals(0, fakeClient.lastToolsCount)
        assertTrue(fakeClient.lastSystemInstruction.contains("Spanish"))

        val tpl = result.getOrThrow()
        assertEquals("Elevaciones laterales en polea baja por detrás", tpl.nameEs)
        assertEquals(ExerciseKind.WEIGHT_REPS, tpl.kind)
        assertEquals(listOf(MuscleGroup.SIDE_DELTS), tpl.muscleGroups)
        assertEquals(listOf(Equipment.CABLE), tpl.equipment)
        assertTrue(tpl.unilateral)
        assertEquals(WeightCountMode.TOTAL, tpl.weightCountMode)
        assertEquals(3, tpl.defaultSets)
        assertEquals(12, tpl.defaultReps)
        assertEquals(15, tpl.defaultRepsMax)
        assertEquals(60, tpl.defaultRestSeconds)
        assertEquals(1, tpl.defaultRir)
        assertTrue(tpl.notesEs.contains("cadera"))
    }

    @Test
    fun `parseAutofillResponse handles markdown fences, unknown enums, and out-of-range clamping`() {
        val fakeClient = FakeAiChatClient { _, _, _, _ -> GeminiTurn(text = "") }
        val service = ExerciseAiAutofillService(
            clientProvider = { fakeClient },
            configStorage = InMemoryAiConfigStorage(),
        )

        val wrapped = """
            Here is your JSON:
            ```json
            {
              "name": "",
              "kind": "UNKNOWN_KIND",
              "muscleGroups": ["SIDE_DELTS", "NOT_A_MUSCLE", "side_delts"],
              "equipment": ["dumbbell", "FAKE_EQ"],
              "unilateral": false,
              "weightCountMode": "PER_SIDE",
              "defaultSets": 99,
              "defaultReps": 10,
              "defaultRepsMax": 8,
              "defaultRestSeconds": -5,
              "defaultRir": 10,
              "notes": "Keep elbows soft."
            }
            ```
        """.trimIndent()

        val result = service.parseAutofillResponse(
            rawText = wrapped,
            fallbackName = "Lateral Raise Variant",
            isSpanish = false,
        )
        assertTrue(result.isSuccess)
        val tpl = result.getOrThrow()
        assertEquals("Lateral Raise Variant", tpl.nameEn)
        assertEquals(ExerciseKind.WEIGHT_REPS, tpl.kind)
        assertEquals(listOf(MuscleGroup.SIDE_DELTS), tpl.muscleGroups)
        assertEquals(listOf(Equipment.DUMBBELL), tpl.equipment)
        assertEquals(WeightCountMode.PER_SIDE, tpl.weightCountMode)
        assertEquals(20, tpl.defaultSets)
        assertEquals(10, tpl.defaultReps)
        assertNull(tpl.defaultRepsMax)
        assertEquals(0, tpl.defaultRestSeconds)
        assertEquals(5, tpl.defaultRir)
    }

    @Test
    fun `suggestExercise propagates network errors and rejects non-JSON replies`() = runTest {
        val failingClient = FakeAiChatClient { _, _, _, _ ->
            throw AiClientException(AiErrorCode.NETWORK, "Offline")
        }
        val netService = ExerciseAiAutofillService(
            clientProvider = { failingClient },
            configStorage = InMemoryAiConfigStorage(),
        )
        val netRes = netService.suggestExercise("Zercher Carry", isSpanish = false)
        assertTrue(netRes.isFailure)
        val err = netRes.exceptionOrNull() as? AiClientException
        assertEquals(AiErrorCode.NETWORK, err?.code)

        val badJsonClient = FakeAiChatClient { _, _, _, _ ->
            GeminiTurn(text = "Sorry, I cannot help with that.")
        }
        val badService = ExerciseAiAutofillService(
            clientProvider = { badJsonClient },
            configStorage = InMemoryAiConfigStorage(),
        )
        val badRes = badService.suggestExercise("Zercher Carry", isSpanish = false)
        assertTrue(badRes.isFailure)
    }
}
