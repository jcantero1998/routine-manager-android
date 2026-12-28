package com.forge.workout.data.ai

import java.util.concurrent.TimeUnit
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

class GeminiClientTest {

    private lateinit var server: MockWebServer
    private lateinit var client: OkHttpGeminiClient
    private val json = Json { ignoreUnknownKeys = true }

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        val base = server.url("").toString().trimEnd('/')
        val ok = OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .build()
        client = OkHttpGeminiClient(
            httpClient = ok,
            rawHostedBaseUrl = base,
            rawDirectBaseUrl = base,
            delayFn = {},
            randomFn = { 0.0 },
        )
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `hosted proxy is used when apiKey is blank and sends expected payload`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {
                      "text": "Your 1RM is ~120 kg",
                      "functionCalls": [],
                      "content": {"role":"model","parts":[{"text":"Your 1RM is ~120 kg"}]}
                    }
                    """.trimIndent(),
                ),
        )

        val tools = listOf(
            ToolDefinition(
                name = "estimate_1rm",
                description = "Estimate 1RM",
                parameters = ToolParamSchema.Obj(
                    properties = mapOf(
                        "weight_kg" to ToolParamSchema.Num("Weight"),
                        "reps" to ToolParamSchema.IntParam("Reps"),
                    ),
                    required = listOf("weight_kg", "reps"),
                ),
                execute = { ToolResult(ok = true, dataJson = "{}") },
            ),
        )

        val turn = client.generateContent(
            config = AiConfig(apiKey = "", model = "gemini-2.5-flash"),
            history = listOf(UserMessage("m1", "Estimate my bench 1RM", 100L)),
            systemInstruction = "Be concise.",
            tools = tools,
        )

        assertEquals("Your 1RM is ~120 kg", turn.text)
        assertTrue(turn.toolCalls.isEmpty())
        assertNotNull(turn.providerContentJson)

        val req = server.takeRequest()
        assertEquals("/.netlify/functions/chat", req.path)
        val body = json.parseToJsonElement(req.body.readUtf8()).jsonObject
        val schema = body["tools"]!!.jsonArray[0].jsonObject["functionDeclarations"]!!
            .jsonArray[0].jsonObject["parameters"]!!.jsonObject
        assertEquals("OBJECT", schema["type"]!!.jsonPrimitive.content)
        assertEquals("NUMBER", schema["properties"]!!.jsonObject["weight_kg"]!!.jsonObject["type"]!!.jsonPrimitive.content)
        assertEquals("INTEGER", schema["properties"]!!.jsonObject["reps"]!!.jsonObject["type"]!!.jsonPrimitive.content)
    }

    @Test
    fun `direct Gemini endpoint is used with personal apiKey and batches consecutive tool responses`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {
                      "candidates": [{
                        "content": {
                          "role": "model",
                          "parts": [{"text": "Done checking both."}]
                        }
                      }]
                    }
                    """.trimIndent(),
                ),
        )

        val history = listOf(
            UserMessage("u1", "Check my routines and settings", 10L),
            AssistantMessage(
                id = "a1",
                text = "",
                toolCalls = listOf(
                    ToolCall("c1", "list_routines", "{}"),
                    ToolCall("c2", "get_settings", "{}"),
                ),
                providerContentJson = """{"role":"model","parts":[{"functionCall":{"name":"list_routines","args":{}}},{"functionCall":{"name":"get_settings","args":{}}}]}""",
                createdAt = 20L,
            ),
            ToolMessage(
                id = "t1",
                callId = "c1",
                toolName = "list_routines",
                result = ToolResult(ok = true, dataJson = """{"count":2}"""),
                createdAt = 30L,
            ),
            ToolMessage(
                id = "t2",
                callId = "c2",
                toolName = "get_settings",
                result = ToolResult(ok = false, error = "denied"),
                createdAt = 31L,
            ),
        )

        val turn = client.generateContent(
            config = AiConfig(apiKey = "AIzaSecretKey", model = "gemini-2.5-pro"),
            history = history,
            systemInstruction = "Coach prompt",
            tools = emptyList(),
        )

        assertEquals("Done checking both.", turn.text)

        val req = server.takeRequest()
        assertEquals("/models/gemini-2.5-pro:generateContent", req.path)
        assertEquals("AIzaSecretKey", req.getHeader("x-goog-api-key"))
        val body = json.parseToJsonElement(req.body.readUtf8()).jsonObject
        val contents = body["contents"]!!.jsonArray
        // user + model + batched user (2 functionResponses) = 3 entries
        assertEquals(3, contents.size)
        val batchedParts = contents[2].jsonObject["parts"]!!.jsonArray
        assertEquals(2, batchedParts.size)
        assertEquals("list_routines", batchedParts[0].jsonObject["functionResponse"]!!.jsonObject["name"]!!.jsonPrimitive.content)
        assertEquals("get_settings", batchedParts[1].jsonObject["functionResponse"]!!.jsonObject["name"]!!.jsonPrimitive.content)
    }

    @Test
    fun `retries rate limit up to 4 attempts and succeeds while invalid key fails immediately`() = runTest {
        server.enqueue(MockResponse().setResponseCode(429).setBody("rate limit"))
        server.enqueue(MockResponse().setResponseCode(429).setBody("rate limit"))
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"text":"Recovered response","functionCalls":[]}"""),
        )

        val turn = client.generateContent(
            config = AiConfig(apiKey = ""),
            history = listOf(UserMessage("u1", "hi", 1L)),
            systemInstruction = "sys",
            tools = emptyList(),
        )
        assertEquals("Recovered response", turn.text)
        assertEquals(3, server.requestCount)

        server.enqueue(MockResponse().setResponseCode(401).setBody("bad key"))
        try {
            client.generateContent(
                config = AiConfig(apiKey = "bad"),
                history = listOf(UserMessage("u2", "hi", 2L)),
                systemInstruction = "sys",
                tools = emptyList(),
            )
            fail("Expected AiClientException")
        } catch (e: AiClientException) {
            assertEquals(AiErrorCode.INVALID_KEY, e.code)
        }
        assertEquals(4, server.requestCount)
    }

    @Test
    fun `socket timeout maps to TIMEOUT and does not retry`() = runTest {
        val shortTimeoutOk = OkHttpClient.Builder()
            .connectTimeout(1, TimeUnit.SECONDS)
            .readTimeout(200, TimeUnit.MILLISECONDS)
            .build()
        val base = server.url("").toString().trimEnd('/')
        val fastTimeoutClient = OkHttpGeminiClient(
            httpClient = shortTimeoutOk,
            rawHostedBaseUrl = base,
            rawDirectBaseUrl = base,
            delayFn = {},
            randomFn = { 0.0 },
        )
        server.enqueue(
            MockResponse()
                .setBodyDelay(1500, TimeUnit.MILLISECONDS)
                .setResponseCode(200)
                .setBody("""{"text":"late","functionCalls":[]}"""),
        )

        try {
            fastTimeoutClient.generateContent(
                config = AiConfig(apiKey = ""),
                history = listOf(UserMessage("u1", "hola", 1L)),
                systemInstruction = "sys",
                tools = emptyList(),
            )
            fail("Expected AiClientException")
        } catch (e: AiClientException) {
            assertEquals(AiErrorCode.TIMEOUT, e.code)
        }
        assertEquals(1, server.requestCount)
    }

    @Test
    fun `direct flash requests disable thinking while pro omits thinkingConfig`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"candidates":[{"content":{"role":"model","parts":[{"text":"flash ok"}]}}]}"""),
        )
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"candidates":[{"content":{"role":"model","parts":[{"text":"pro ok"}]}}]}"""),
        )

        client.generateContent(
            config = AiConfig(apiKey = "AIzaKey", model = "gemini-2.5-flash"),
            history = listOf(UserMessage("u1", "hi", 1L)),
            systemInstruction = "sys",
            tools = emptyList(),
        )
        client.generateContent(
            config = AiConfig(apiKey = "AIzaKey", model = "gemini-2.5-pro"),
            history = listOf(UserMessage("u2", "hi", 2L)),
            systemInstruction = "sys",
            tools = emptyList(),
        )

        val flashBody = json.parseToJsonElement(server.takeRequest().body.readUtf8()).jsonObject
        val flashGenConfig = flashBody["generationConfig"]!!.jsonObject
        assertEquals(
            0,
            flashGenConfig["thinkingConfig"]!!.jsonObject["thinkingBudget"]!!.jsonPrimitive.int,
        )

        val proBody = json.parseToJsonElement(server.takeRequest().body.readUtf8()).jsonObject
        val proGenConfig = proBody["generationConfig"]!!.jsonObject
        assertTrue(!proGenConfig.containsKey("thinkingConfig"))
    }

    @Test
    fun `hosted proxy sends bearer token, refreshes once on 401, and never leaks JWT to direct endpoint`() = runTest {
        val refreshCalls = mutableListOf<Boolean>()
        val base = server.url("").toString().trimEnd('/')
        val ok = OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .build()
        val authClient = OkHttpGeminiClient(
            httpClient = ok,
            rawHostedBaseUrl = base,
            rawDirectBaseUrl = base,
            hostedAccessTokenProvider = { forceRefresh ->
                refreshCalls += forceRefresh
                if (forceRefresh) "refreshed-jwt" else "initial-jwt"
            },
            delayFn = {},
            randomFn = { 0.0 },
        )

        server.enqueue(MockResponse().setResponseCode(401).setBody("""{"error":{"message":"expired"}}"""))
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"text":"ok after refresh","functionCalls":[]}"""))
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"candidates":[{"content":{"role":"model","parts":[{"text":"direct ok"}]}}]}"""),
        )

        val hostedTurn = authClient.generateContent(
            config = AiConfig(apiKey = ""),
            history = listOf(UserMessage("u1", "hi", 1L)),
            systemInstruction = "sys",
            tools = emptyList(),
        )
        assertEquals("ok after refresh", hostedTurn.text)
        assertEquals(listOf(false, true), refreshCalls)

        val firstHosted = server.takeRequest()
        assertEquals("Bearer initial-jwt", firstHosted.getHeader("Authorization"))
        assertEquals(null, firstHosted.getHeader("x-goog-api-key"))

        val secondHosted = server.takeRequest()
        assertEquals("Bearer refreshed-jwt", secondHosted.getHeader("Authorization"))
        assertEquals(null, secondHosted.getHeader("x-goog-api-key"))

        val directTurn = authClient.generateContent(
            config = AiConfig(apiKey = "AIzaDirectKey", model = "gemini-2.5-flash"),
            history = listOf(UserMessage("u2", "hi", 2L)),
            systemInstruction = "sys",
            tools = emptyList(),
        )
        assertEquals("direct ok", directTurn.text)
        assertEquals(listOf(false, true), refreshCalls)

        val directReq = server.takeRequest()
        assertEquals("AIzaDirectKey", directReq.getHeader("x-goog-api-key"))
        assertEquals(null, directReq.getHeader("Authorization"))
    }
}
