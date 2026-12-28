package com.forge.workout.data.ai

import com.forge.workout.data.security.BoundedIo
import java.io.IOException
import java.io.InterruptedIOException
import java.net.SocketTimeoutException
import java.net.URLEncoder
import java.util.UUID
import kotlin.math.roundToLong
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

interface AiChatClient {
    suspend fun generateContent(
        config: AiConfig,
        history: List<ChatMessage>,
        systemInstruction: String,
        tools: List<ToolDefinition>,
    ): GeminiTurn
}

class OkHttpGeminiClient(
    private val httpClient: OkHttpClient,
    rawHostedBaseUrl: String,
    rawDirectBaseUrl: String = GEMINI_BASE_URL,
    private val hostedAccessTokenProvider: suspend (forceRefresh: Boolean) -> String? = { null },
    private val delayFn: suspend (Long) -> Unit = { delay(it) },
    private val randomFn: () -> Double = { Math.random() },
) : AiChatClient {

    private val hostedBaseUrl = rawHostedBaseUrl.trimEnd('/')
    private val directBaseUrl = rawDirectBaseUrl.trimEnd('/')
    private val json = Json { ignoreUnknownKeys = true }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    override suspend fun generateContent(
        config: AiConfig,
        history: List<ChatMessage>,
        systemInstruction: String,
        tools: List<ToolDefinition>,
    ): GeminiTurn {
        val apiKey = config.apiKey.trim()
        val isHosted = apiKey.isEmpty()
        val resolvedModel = config.model.ifBlank { DEFAULT_AI_MODEL }
        val requestBody = if (isHosted) {
            buildHostedRequestBody(history, systemInstruction, tools)
        } else {
            buildDirectRequestBody(resolvedModel, history, systemInstruction, tools)
        }
        val url = if (isHosted) {
            "$hostedBaseUrl/.netlify/functions/chat"
        } else {
            val encodedModel = URLEncoder.encode(resolvedModel, "UTF-8")
            "$directBaseUrl/models/$encodedModel:generateContent"
        }

        var lastError: AiClientException? = null
        for (attempt in 0 until MAX_ATTEMPTS) {
            try {
                return if (isHosted) {
                    runHostedOnce(url, requestBody.toString())
                } else {
                    runDirectOnce(url, requestBody.toString(), apiKey)
                }
            } catch (e: AiClientException) {
                lastError = e
                val retryable = e.code in RETRYABLE_CODES
                if (!retryable || attempt == MAX_ATTEMPTS - 1) {
                    throw e
                }
                val base = BASE_BACKOFF_MS * (1L shl attempt)
                val jitter = base * (0.5 + randomFn()) * 0.5
                delayFn((base + jitter).roundToLong())
            } catch (t: Throwable) {
                throw AiClientException(AiErrorCode.UNKNOWN, t.message ?: "Unknown error", cause = t)
            }
        }
        throw lastError ?: AiClientException(AiErrorCode.UNKNOWN, "Retry loop exhausted")
    }

    private suspend fun runDirectOnce(url: String, payload: String, apiKey: String): GeminiTurn {
        val raw = postJson(url, payload, apiKeyHeader = apiKey, bearerToken = null)
        return parseDirectResponse(raw)
    }

    private suspend fun runHostedOnce(url: String, payload: String): GeminiTurn {
        val initialToken = runCatching { hostedAccessTokenProvider(false) }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
        val raw = try {
            postJson(url, payload, apiKeyHeader = null, bearerToken = initialToken)
        } catch (e: AiClientException) {
            if (e.statusCode != 401 || initialToken == null) throw e
            val refreshed = runCatching { hostedAccessTokenProvider(true) }
                .getOrNull()
                ?.takeIf { it.isNotBlank() && it != initialToken }
                ?: throw e
            postJson(url, payload, apiKeyHeader = null, bearerToken = refreshed)
        }
        return parseHostedResponse(raw)
    }

    private suspend fun postJson(
        url: String,
        payload: String,
        apiKeyHeader: String?,
        bearerToken: String? = null,
    ): String {
        val builder = Request.Builder()
            .url(url)
            .post(payload.toRequestBody(jsonMediaType))
            .header("Content-Type", "application/json; charset=utf-8")
            .header("Accept", "application/json")
        if (!apiKeyHeader.isNullOrBlank()) {
            builder.header("x-goog-api-key", apiKeyHeader)
        }
        if (!bearerToken.isNullOrBlank()) {
            builder.header("Authorization", "Bearer $bearerToken")
        }
        val request = builder.build()

        return try {
            withContext(Dispatchers.IO) {
                httpClient.newCall(request).execute().use { resp ->
                    val rawBody = BoundedIo.readBodyStringBounded(resp.body, BoundedIo.MAX_AI_RESPONSE_BYTES)
                    if (!resp.isSuccessful) {
                        throw classifyHttpError(resp.code, rawBody)
                    }
                    rawBody
                }
            }
        } catch (e: AiClientException) {
            throw e
        } catch (e: SocketTimeoutException) {
            throw AiClientException(AiErrorCode.TIMEOUT, e.message ?: "Request timed out", cause = e)
        } catch (e: InterruptedIOException) {
            throw AiClientException(AiErrorCode.TIMEOUT, e.message ?: "Request timed out", cause = e)
        } catch (e: IOException) {
            throw AiClientException(AiErrorCode.NETWORK, e.message ?: "Network error", cause = e)
        }
    }

    private fun classifyHttpError(status: Int, rawBody: String): AiClientException {
        val obj = runCatching { json.parseToJsonElement(rawBody).jsonObject }.getOrNull()
        val errorObj = obj?.get("error") as? JsonObject
        val message = (errorObj?.get("message") as? JsonPrimitive)?.content
            ?: "HTTP $status"
        val code = when {
            status == 400 && message.contains("API key", ignoreCase = true) -> AiErrorCode.INVALID_KEY
            status == 401 || status == 403 -> AiErrorCode.INVALID_KEY
            status == 429 -> AiErrorCode.RATE_LIMIT
            status >= 500 -> AiErrorCode.SERVER
            else -> AiErrorCode.UNKNOWN
        }
        return AiClientException(code = code, message = message, statusCode = status)
    }

    internal fun buildDirectRequestBody(
        model: String,
        history: List<ChatMessage>,
        systemInstruction: String,
        tools: List<ToolDefinition>,
    ): JsonObject = buildJsonObject {
        put("contents", mapHistoryToContents(history))
        put(
            "systemInstruction",
            buildJsonObject {
                put("role", "system")
                put("parts", buildJsonArray { add(buildJsonObject { put("text", systemInstruction) }) })
            },
        )
        put(
            "generationConfig",
            buildJsonObject {
                put("temperature", 0.4)
                put("topP", 0.9)
                if (model.startsWith("gemini-2.5-flash")) {
                    put("thinkingConfig", buildJsonObject { put("thinkingBudget", 0) })
                }
            },
        )
        if (tools.isNotEmpty()) {
            put(
                "tools",
                buildJsonArray {
                    add(
                        buildJsonObject {
                            put(
                                "functionDeclarations",
                                buildJsonArray { tools.forEach { add(toFunctionDeclaration(it)) } },
                            )
                        },
                    )
                },
            )
        }
    }

    internal fun buildHostedRequestBody(
        history: List<ChatMessage>,
        systemInstruction: String,
        tools: List<ToolDefinition>,
    ): JsonObject = buildJsonObject {
        put("contents", mapHistoryToContents(history))
        put("systemInstruction", systemInstruction)
        put(
            "tools",
            if (tools.isNotEmpty()) {
                buildJsonArray {
                    add(
                        buildJsonObject {
                            put(
                                "functionDeclarations",
                                buildJsonArray { tools.forEach { add(toFunctionDeclaration(it)) } },
                            )
                        },
                    )
                }
            } else {
                JsonArray(emptyList())
            },
        )
    }

    internal fun mapHistoryToContents(history: List<ChatMessage>): JsonArray {
        val contents = mutableListOf<JsonObject>()
        var index = 0
        while (index < history.size) {
            when (val msg = history[index]) {
                is UserMessage -> {
                    contents += buildJsonObject {
                        put("role", "user")
                        put("parts", buildJsonArray { add(buildJsonObject { put("text", msg.text) }) })
                    }
                    index += 1
                }
                is AssistantMessage -> {
                    val providerObj = msg.providerContentJson?.let { raw ->
                        runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull()
                    }
                    if (providerObj != null) {
                        contents += providerObj
                    } else {
                        val parts = buildJsonArray {
                            if (msg.text.isNotEmpty()) {
                                add(buildJsonObject { put("text", msg.text) })
                            }
                            for (call in msg.toolCalls) {
                                val argsObj = runCatching {
                                    json.parseToJsonElement(call.argsJson).jsonObject
                                }.getOrElse { buildJsonObject {} }
                                add(
                                    buildJsonObject {
                                        put(
                                            "functionCall",
                                            buildJsonObject {
                                                put("name", call.name)
                                                put("args", argsObj)
                                            },
                                        )
                                    },
                                )
                            }
                        }
                        contents += buildJsonObject {
                            put("role", "model")
                            put(
                                "parts",
                                if (parts.isEmpty()) buildJsonArray { add(buildJsonObject { put("text", "") }) } else parts,
                            )
                        }
                    }
                    index += 1
                }
                is ToolMessage -> {
                    val parts = buildJsonArray {
                        var cursor = index
                        while (cursor < history.size && history[cursor] is ToolMessage) {
                            val tm = history[cursor] as ToolMessage
                            val responseObj = if (tm.result.ok) {
                                val parsed = tm.result.dataJson?.let { raw ->
                                    runCatching { json.parseToJsonElement(raw) }.getOrNull()
                                }
                                wrapAsObject(parsed)
                            } else {
                                buildJsonObject { put("error", tm.result.error ?: "Tool error") }
                            }
                            add(
                                buildJsonObject {
                                    put(
                                        "functionResponse",
                                        buildJsonObject {
                                            put("name", tm.toolName)
                                            put("response", responseObj)
                                            if (tm.providerCallId != null) {
                                                put("id", tm.providerCallId)
                                            }
                                        },
                                    )
                                },
                            )
                            cursor += 1
                        }
                        index = cursor
                    }
                    contents += buildJsonObject {
                        put("role", "user")
                        put("parts", parts)
                    }
                }
            }
        }
        return JsonArray(contents)
    }

    private fun toFunctionDeclaration(tool: ToolDefinition): JsonObject = buildJsonObject {
        put("name", tool.name)
        put("description", tool.description)
        put("parameters", tool.parameters.toGeminiJson())
    }

    private fun wrapAsObject(value: JsonElement?): JsonObject = when (value) {
        is JsonObject -> value
        null -> buildJsonObject {}
        else -> buildJsonObject { put("value", value) }
    }

    internal fun parseHostedResponse(raw: String): GeminiTurn {
        val root = runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull()
            ?: throw AiClientException(AiErrorCode.SERVER, "Invalid JSON from chat endpoint")
        val text = (root["text"] as? JsonPrimitive)?.takeIf { it.isString }?.content
            ?: throw AiClientException(AiErrorCode.SERVER, "Invalid response from chat endpoint")
        val callsArr = (root["functionCalls"] as? JsonArray)
            ?: throw AiClientException(AiErrorCode.SERVER, "Invalid response from chat endpoint")

        val calls = callsArr.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val name = (obj["name"] as? JsonPrimitive)?.takeIf { it.isString }?.content ?: return@mapNotNull null
            val argsObj = obj["args"] as? JsonObject ?: buildJsonObject {}
            val providerId = (obj["id"] as? JsonPrimitive)?.takeIf { it.isString }?.content
            ToolCall(
                id = UUID.randomUUID().toString(),
                name = name,
                argsJson = argsObj.toString(),
                providerCallId = providerId,
            )
        }
        val providerContent = (root["content"] as? JsonObject)?.toString()
        return GeminiTurn(text = text, toolCalls = calls, providerContentJson = providerContent)
    }

    internal fun parseDirectResponse(raw: String): GeminiTurn {
        val root = runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull()
            ?: throw AiClientException(AiErrorCode.SERVER, "Invalid JSON in response")
        val candidates = root["candidates"] as? JsonArray ?: return GeminiTurn(text = "")
        val first = candidates.firstOrNull() as? JsonObject ?: return GeminiTurn(text = "")
        val content = first["content"] as? JsonObject ?: return GeminiTurn(text = "")
        val parts = content["parts"] as? JsonArray ?: return GeminiTurn(text = "")

        val textBuilder = StringBuilder()
        val calls = mutableListOf<ToolCall>()
        for (el in parts) {
            val part = el as? JsonObject ?: continue
            val textPart = (part["text"] as? JsonPrimitive)?.takeIf { it.isString }?.content
            if (textPart != null) {
                textBuilder.append(textPart)
                continue
            }
            val fc = part["functionCall"] as? JsonObject ?: continue
            val name = (fc["name"] as? JsonPrimitive)?.takeIf { it.isString }?.content ?: continue
            val argsObj = fc["args"] as? JsonObject ?: buildJsonObject {}
            val providerId = (fc["id"] as? JsonPrimitive)?.takeIf { it.isString }?.content
            calls += ToolCall(
                id = UUID.randomUUID().toString(),
                name = name,
                argsJson = argsObj.toString(),
                providerCallId = providerId,
            )
        }
        return GeminiTurn(
            text = textBuilder.toString(),
            toolCalls = calls,
            providerContentJson = content.toString(),
        )
    }

    companion object {
        const val GEMINI_BASE_URL = "https://generativelanguage.googleapis.com/v1beta"
        private const val MAX_ATTEMPTS = 4
        private const val BASE_BACKOFF_MS = 250L
        private val RETRYABLE_CODES = setOf(AiErrorCode.RATE_LIMIT, AiErrorCode.SERVER, AiErrorCode.NETWORK)
    }
}
