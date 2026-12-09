package com.forge.workout.data.ai

import com.forge.workout.domain.model.Equipment
import com.forge.workout.domain.model.ExerciseCatalogTemplate
import com.forge.workout.domain.model.ExerciseKind
import com.forge.workout.domain.model.MuscleGroup
import com.forge.workout.domain.model.WeightCountMode
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull

class ExerciseAiAutofillService(
    private val clientProvider: () -> AiChatClient,
    private val configStorage: AiConfigStorage,
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun suggestExercise(
        exerciseName: String,
        isSpanish: Boolean,
    ): Result<ExerciseCatalogTemplate> {
        val trimmed = exerciseName.trim()
        if (trimmed.length < 2) {
            return Result.failure(IllegalArgumentException("Exercise name is too short"))
        }

        return try {
            val config = AiConfig(
                apiKey = configStorage.getApiKey(),
                model = configStorage.getModel(),
            )
            val systemInstruction = buildSystemInstruction(isSpanish)
            val userPrompt = if (isSpanish) {
                "Genera los parámetros por defecto para este ejercicio: \"$trimmed\""
            } else {
                "Generate default exercise metadata for: \"$trimmed\""
            }
            val turn = clientProvider().generateContent(
                config = config,
                history = listOf(
                    UserMessage(
                        id = UUID.randomUUID().toString(),
                        text = userPrompt,
                        createdAt = System.currentTimeMillis(),
                    ),
                ),
                systemInstruction = systemInstruction,
                tools = emptyList(),
            )
            parseAutofillResponse(
                rawText = turn.text,
                fallbackName = trimmed,
                isSpanish = isSpanish,
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    internal fun parseAutofillResponse(
        rawText: String,
        fallbackName: String,
        isSpanish: Boolean,
    ): Result<ExerciseCatalogTemplate> {
        val jsonSlice = extractJsonObject(rawText)
            ?: return Result.failure(IllegalStateException("AI response did not contain a JSON object"))

        val obj = runCatching {
            json.parseToJsonElement(jsonSlice) as? JsonObject
        }.getOrNull()
            ?: return Result.failure(IllegalStateException("Invalid JSON object from AI"))

        val resolvedName = obj.str("name")?.takeIf { it.isNotBlank() } ?: fallbackName.trim()
        val kind = parseEnum(obj.str("kind"), ExerciseKind.entries, ExerciseKind.WEIGHT_REPS)

        val muscles = obj.strArray("muscleGroups")
            .mapNotNull { parseEnumOrNull(it, MuscleGroup.entries) }
            .distinct()
            .take(4)

        val equipment = obj.strArray("equipment")
            .mapNotNull { parseEnumOrNull(it, Equipment.entries) }
            .distinct()
            .take(3)

        val unilateral = obj.bool("unilateral") ?: false
        val weightCountMode = parseEnum(
            obj.str("weightCountMode"),
            WeightCountMode.entries,
            WeightCountMode.TOTAL,
        )
        val weightIncludesBar = obj.bool("weightIncludesBar") ?: true

        val defaultSets = (obj.int("defaultSets") ?: 3).coerceIn(1, 20)
        val defaultReps = obj.int("defaultReps")?.coerceIn(1, 200)
        val rawRepsMax = obj.int("defaultRepsMax")?.coerceIn(1, 200)
        val defaultRepsMax = if (defaultReps != null && rawRepsMax != null && rawRepsMax > defaultReps) {
            rawRepsMax
        } else {
            null
        }
        val defaultTimeSeconds = obj.int("defaultTimeSeconds")?.coerceIn(5, 7200)
        val defaultDistanceMeters = obj.double("defaultDistanceMeters")?.takeIf { it > 0.0 }
        val defaultRestSeconds = (obj.int("defaultRestSeconds") ?: 90).coerceIn(0, 600)
        val defaultRir = obj.int("defaultRir")?.coerceIn(0, 5)
        val notes = obj.str("notes")
            .orEmpty()
            .replace('\n', ' ')
            .trim()
            .take(240)

        return Result.success(
            ExerciseCatalogTemplate(
                id = "ai_suggestion",
                nameEn = resolvedName,
                nameEs = resolvedName,
                kind = kind,
                muscleGroups = muscles,
                equipment = equipment,
                unilateral = unilateral,
                weightCountMode = weightCountMode,
                weightIncludesBar = weightIncludesBar,
                defaultSets = defaultSets,
                defaultReps = defaultReps,
                defaultRepsMax = defaultRepsMax,
                defaultTimeSeconds = defaultTimeSeconds,
                defaultDistanceMeters = defaultDistanceMeters,
                defaultRestSeconds = defaultRestSeconds,
                defaultRir = defaultRir,
                notesEn = notes,
                notesEs = notes,
            ),
        )
    }

    private fun buildSystemInstruction(isSpanish: Boolean): String {
        val kinds = ExerciseKind.entries.joinToString(", ") { it.name }
        val muscles = MuscleGroup.entries.joinToString(", ") { it.name }
        val equipment = Equipment.entries.joinToString(", ") { it.name }
        val weightModes = WeightCountMode.entries.joinToString(", ") { it.name }
        val langRule = if (isSpanish) {
            "Write \"name\" and \"notes\" in natural Spanish."
        } else {
            "Write \"name\" and \"notes\" in natural English."
        }

        return """
            You are a strength & conditioning exercise database assistant.
            Reply with ONLY a single valid JSON object (no markdown, no code fences, no extra prose).
            $langRule
            Keep "notes" concise (1 short form cue sentence, max 160 characters).
            Use ONLY exact enum values from these lists:
            - kind: [$kinds]
            - muscleGroups (1 to 3 items): [$muscles]
            - equipment (1 to 2 items): [$equipment]
            - weightCountMode: [$weightModes] (use PER_SIDE for paired dumbbells/handles/plate-loaded limbs, otherwise TOTAL)

            Required JSON schema:
            {
              "name": string,
              "kind": string,
              "muscleGroups": string[],
              "equipment": string[],
              "unilateral": boolean,
              "weightCountMode": string,
              "weightIncludesBar": boolean,
              "defaultSets": integer,
              "defaultReps": integer | null,
              "defaultRepsMax": integer | null,
              "defaultTimeSeconds": integer | null,
              "defaultDistanceMeters": number | null,
              "defaultRestSeconds": integer,
              "defaultRir": integer | null,
              "notes": string
            }
        """.trimIndent()
    }

    private fun extractJsonObject(raw: String): String? {
        val cleaned = raw.trim()
            .removePrefix("```json")
            .removePrefix("```JSON")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val start = cleaned.indexOf('{')
        if (start < 0) return null

        var depth = 0
        var inString = false
        var escaped = false
        for (i in start until cleaned.length) {
            val ch = cleaned[i]
            if (escaped) {
                escaped = false
                continue
            }
            if (ch == '\\' && inString) {
                escaped = true
                continue
            }
            if (ch == '"') {
                inString = !inString
                continue
            }
            if (!inString) {
                if (ch == '{') depth++
                else if (ch == '}') {
                    depth--
                    if (depth == 0) {
                        return cleaned.substring(start, i + 1)
                    }
                }
            }
        }
        return null
    }

    private fun JsonObject.str(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()

    private fun JsonObject.bool(key: String): Boolean? =
        (this[key] as? JsonPrimitive)?.booleanOrNull

    private fun JsonObject.int(key: String): Int? =
        (this[key] as? JsonPrimitive)?.intOrNull

    private fun JsonObject.double(key: String): Double? =
        (this[key] as? JsonPrimitive)?.doubleOrNull

    private fun JsonObject.strArray(key: String): List<String> {
        val arr = this[key] as? JsonArray ?: return emptyList()
        return arr.mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content?.trim() }
    }

    private fun <T : Enum<T>> parseEnum(
        raw: String?,
        entries: List<T>,
        default: T,
    ): T = parseEnumOrNull(raw, entries) ?: default

    private fun <T : Enum<T>> parseEnumOrNull(
        raw: String?,
        entries: List<T>,
    ): T? {
        val normalized = raw?.trim()
            ?.replace('-', '_')
            ?.replace(' ', '_')
            ?.uppercase(Locale.ROOT)
            ?: return null
        if (normalized.isEmpty()) return null
        return entries.firstOrNull { it.name == normalized }
    }
}
