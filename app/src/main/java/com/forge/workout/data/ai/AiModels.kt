package com.forge.workout.data.ai

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

@Serializable
data class Conversation(
    val id: String,
    val title: String,
    val createdAt: Long,
    val updatedAt: Long,
    val messages: List<ChatMessage> = emptyList(),
)

@Serializable
data class ConversationsState(
    val conversations: List<Conversation> = emptyList(),
    val activeId: String? = null,
)

@Serializable
sealed interface ChatMessage {
    val id: String
    val createdAt: Long
}

@Serializable
@SerialName("user")
data class UserMessage(
    override val id: String,
    val text: String,
    override val createdAt: Long,
) : ChatMessage

@Serializable
@SerialName("assistant")
data class AssistantMessage(
    override val id: String,
    val text: String,
    val toolCalls: List<ToolCall> = emptyList(),
    val providerContentJson: String? = null,
    override val createdAt: Long,
) : ChatMessage

@Serializable
@SerialName("tool")
data class ToolMessage(
    override val id: String,
    val callId: String,
    val toolName: String,
    val providerCallId: String? = null,
    val result: ToolResult,
    override val createdAt: Long,
) : ChatMessage

@Serializable
data class ToolCall(
    val id: String,
    val name: String,
    val argsJson: String = "{}",
    val providerCallId: String? = null,
)

@Serializable
data class ToolResult(
    val ok: Boolean,
    val dataJson: String? = null,
    val error: String? = null,
)

enum class AssistantStatus {
    IDLE,
    THINKING,
    TOOL_RUNNING,
}

enum class AiErrorCode {
    INVALID_KEY,
    RATE_LIMIT,
    NETWORK,
    TIMEOUT,
    SERVER,
    UNKNOWN,
}

class AiClientException(
    val code: AiErrorCode,
    override val message: String,
    val statusCode: Int? = null,
    cause: Throwable? = null,
) : Exception(message, cause)

data class AiConfig(
    val apiKey: String = "",
    val model: String = DEFAULT_AI_MODEL,
)

data class GeminiTurn(
    val text: String,
    val toolCalls: List<ToolCall> = emptyList(),
    val providerContentJson: String? = null,
)

sealed interface ToolParamSchema {
    data class Str(
        val description: String? = null,
        val enumValues: List<String>? = null,
    ) : ToolParamSchema

    data class Num(val description: String? = null) : ToolParamSchema
    data class IntParam(val description: String? = null) : ToolParamSchema
    data class Bool(val description: String? = null) : ToolParamSchema
    data class Arr(
        val items: ToolParamSchema,
        val description: String? = null,
    ) : ToolParamSchema

    data class Obj(
        val properties: Map<String, ToolParamSchema> = emptyMap(),
        val required: List<String> = emptyList(),
        val description: String? = null,
    ) : ToolParamSchema

    fun toGeminiJson(): JsonObject = when (this) {
        is Str -> buildJsonObject {
            put("type", "STRING")
            if (description != null) put("description", description)
            if (enumValues != null) {
                put("enum", buildJsonArray { enumValues.forEach { add(JsonPrimitive(it)) } })
            }
        }
        is Num -> buildJsonObject {
            put("type", "NUMBER")
            if (description != null) put("description", description)
        }
        is IntParam -> buildJsonObject {
            put("type", "INTEGER")
            if (description != null) put("description", description)
        }
        is Bool -> buildJsonObject {
            put("type", "BOOLEAN")
            if (description != null) put("description", description)
        }
        is Arr -> buildJsonObject {
            put("type", "ARRAY")
            put("items", items.toGeminiJson())
            if (description != null) put("description", description)
        }
        is Obj -> buildJsonObject {
            put("type", "OBJECT")
            put(
                "properties",
                buildJsonObject {
                    for ((key, schema) in properties) {
                        put(key, schema.toGeminiJson())
                    }
                },
            )
            if (required.isNotEmpty()) {
                put("required", JsonArray(required.map { JsonPrimitive(it) }))
            }
            if (description != null) put("description", description)
        }
    }
}

data class ToolDefinition(
    val name: String,
    val description: String,
    val parameters: ToolParamSchema,
    val execute: suspend (JsonObject) -> ToolResult,
)

const val DEFAULT_AI_MODEL = "gemini-2.5-flash"
val SUPPORTED_AI_MODELS = listOf("gemini-2.5-flash", "gemini-2.5-flash-lite", "gemini-2.5-pro")
