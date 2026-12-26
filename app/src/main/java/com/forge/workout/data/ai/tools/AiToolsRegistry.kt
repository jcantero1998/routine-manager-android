package com.forge.workout.data.ai.tools

import com.forge.workout.data.ai.ToolDefinition
import com.forge.workout.data.ai.ToolResult
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

class AiToolsRegistry(
    private val deps: AiToolDeps,
) {
    private val json = Json { ignoreUnknownKeys = true }

    fun list(): List<ToolDefinition> = buildList {
        addAll(readTools(deps))
        addAll(routineTools(deps))
        addAll(exerciseTools(deps))
        addAll(workoutTools(deps))
        addAll(appTools(deps))
    }

    suspend fun execute(name: String, argsJson: String): ToolResult {
        val tool = list().firstOrNull { it.name == name }
            ?: return ToolResult(ok = false, error = "Unknown tool \"$name\".")
        val argsObj = runCatching {
            val trimmed = argsJson.trim()
            if (trimmed.isEmpty()) kotlinx.serialization.json.buildJsonObject {}
            else json.parseToJsonElement(trimmed).jsonObject
        }.getOrElse {
            return ToolResult(ok = false, error = "Invalid JSON arguments for $name")
        }
        return try {
            tool.execute(argsObj)
        } catch (t: Throwable) {
            ToolResult(ok = false, error = t.message ?: "Unknown error")
        }
    }

    companion object {
        val DESTRUCTIVE_TOOL_NAMES = setOf(
            "delete_routine",
            "delete_exercise",
            "delete_session",
            "discard_workout",
            "reset_settings",
            "delete_bodyweight_entry",
            "restore_backup",
            "delete_backup",
            "clear_all_data",
        )
    }
}
