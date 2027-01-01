package com.skydive.agent.data.remote

import com.skydive.agent.domain.model.ActionType
import com.skydive.agent.domain.model.ScreenSnapshot
import com.skydive.agent.domain.model.UserSettings
import com.skydive.agent.domain.service.AgentConversationMessage
import com.skydive.agent.domain.service.AgentLlmRequest
import com.skydive.agent.domain.service.AgentLlmResult
import com.skydive.agent.domain.service.MessageRole
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class GeminiLlmProviderTest {

    private lateinit var server: MockWebServer
    private lateinit var json: Json
    private lateinit var provider: GeminiLlmProvider

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        json = Json { ignoreUnknownKeys = true; isLenient = true }
        provider = GeminiLlmProvider(OkHttpClient(), json)
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `payload always ends with user turn for Gemini 3_6 compatibility`() {
        val req = AgentLlmRequest(
            goal = "Open YouTube",
            systemInstruction = "Be helpful",
            screenSnapshot = ScreenSnapshot("com.android.launcher", "Home", "Home", emptyList(), "h1", 0L),
            history = listOf(
                AgentConversationMessage(MessageRole.MODEL_TOOL_CALL, toolName = "READ_SCREEN", toolArgsJson = """{"explanation":"read"}""")
            ),
            stepNumber = 1,
            maxSteps = 10,
            memorySummary = "",
            settings = UserSettings(),
            apiKey = "test-key"
        )
        val payload = provider.buildRequestPayload(req)
        val contents = payload["contents"]!!.jsonArray
        assertEquals("user", contents.last().jsonObject["role"]!!.jsonPrimitive.content)
        assertTrue(payload["tools"]!!.jsonArray.isNotEmpty())
    }

    @Test
    fun `parses structured functionCall response`() {
        val raw = """
            {
              "candidates": [{
                "content": {
                  "parts": [{
                    "functionCall": {
                      "name": "OPEN_APP",
                      "args": {
                        "explanation": "Opening YouTube as requested",
                        "appName": "YouTube"
                      }
                    }
                  }]
                }
              }]
            }
        """.trimIndent()
        val parsed = provider.parseSuccessBody(raw)
        assertTrue(parsed is AgentLlmResult.ToolCall)
        val tc = parsed as AgentLlmResult.ToolCall
        assertEquals(ActionType.OPEN_APP, tc.action.type)
        assertEquals("YouTube", tc.action.appName)
    }

    @Test
    fun `missing api key fails gracefully without network call`() = runTest {
        val result = provider.planNextStep(
            AgentLlmRequest(
                goal = "Test",
                systemInstruction = "sys",
                screenSnapshot = null,
                history = emptyList(),
                stepNumber = 1,
                maxSteps = 5,
                memorySummary = "",
                settings = UserSettings(),
                apiKey = ""
            )
        )
        assertTrue(result is AgentLlmResult.Failure)
        assertEquals("MISSING_API_KEY", (result as AgentLlmResult.Failure).error.code)
    }

    @Test
    fun `parses fallback text response`() {
        val raw = """
            {
              "candidates": [{
                "content": {
                  "parts": [{ "text": "You are on the Settings screen." }]
                }
              }]
            }
        """.trimIndent()
        val parsed = provider.parseSuccessBody(raw)
        assertTrue(parsed is AgentLlmResult.FinalMessage)
        assertFalse((parsed as AgentLlmResult.FinalMessage).message.isBlank())
    }

    @Test
    fun `openai provider rejects insecure http endpoint`() = runTest {
        val openAi = OpenAiCompatibleLlmProvider(OkHttpClient(), json)
        val res = openAi.planNextStep(
            AgentLlmRequest(
                goal = "Test",
                systemInstruction = "sys",
                screenSnapshot = null,
                history = emptyList(),
                stepNumber = 1,
                maxSteps = 5,
                memorySummary = "",
                settings = UserSettings(openAiBaseUrl = "http://insecure.example.com/v1"),
                apiKey = "key"
            )
        )
        assertTrue(res is AgentLlmResult.Failure)
        assertEquals("INSECURE_URL", (res as AgentLlmResult.Failure).error.code)
    }

    @Test
    fun `openai provider parses tool_calls JSON accurately`() {
        val openAi = OpenAiCompatibleLlmProvider(OkHttpClient(), json)
        val raw = """
            {
              "choices": [{
                "message": {
                  "tool_calls": [{
                    "id": "call_123",
                    "type": "function",
                    "function": {
                      "name": "SCROLL_SCREEN",
                      "arguments": "{\"explanation\":\"Scroll down\",\"direction\":\"DOWN\"}"
                    }
                  }]
                }
              }]
            }
        """.trimIndent()
        val res = openAi.parseSuccessBody(raw)
        assertTrue(res is AgentLlmResult.ToolCall)
        assertEquals("call_123", (res as AgentLlmResult.ToolCall).callId)
        assertEquals(ActionType.SCROLL_SCREEN, res.action.type)
    }

    @Test
    fun `whisper client rejects http and deletes temp file in finally block`() = runTest {
        val whisper = WhisperTranscriptionClient(OkHttpClient(), json)
        val tmp = java.io.File.createTempFile("skydive_test_", ".m4a")
        tmp.writeText("fake audio")
        val res = whisper.transcribeAndDelete(
            audioFile = tmp,
            baseUrl = "http://insecure.example.com/v1",
            apiKey = "abc",
            language = com.skydive.agent.domain.model.VoiceLanguage.HINGLISH
        )
        assertTrue(res.isFailure)
        assertFalse("Temp audio file must be deleted even on failure", tmp.exists())
    }

    @Test
    fun `gemini wire request sends key in header never query string and parses tool call`() = runTest {
        provider.baseUrlOverrideForTesting = server.url("/").toString()
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {"candidates":[{"content":{"parts":[{"functionCall":{"name":"GO_BACK","args":{"explanation":"Return to previous screen"}}}]}}]}
                    """.trimIndent()
                )
        )

        val result = provider.planNextStep(
            AgentLlmRequest(
                goal = "Go back",
                systemInstruction = "sys",
                screenSnapshot = null,
                history = emptyList(),
                stepNumber = 1,
                maxSteps = 5,
                memorySummary = "",
                settings = UserSettings(modelName = "gemini-2.5-flash"),
                apiKey = "secret-test-key"
            )
        )

        val recorded = server.takeRequest()
        assertEquals("secret-test-key", recorded.getHeader("x-goog-api-key"))
        assertFalse("API key must never appear in request URL", recorded.path.orEmpty().contains("secret-test-key"))
        assertTrue(recorded.path.orEmpty().contains("/v1beta/models/gemini-2.5-flash:generateContent"))
        assertTrue(result is AgentLlmResult.ToolCall)
        assertEquals(ActionType.GO_BACK, (result as AgentLlmResult.ToolCall).action.type)
    }

    @Test
    fun `gemini maps HTTP 401 and 429 cleanly`() = runTest {
        provider.baseUrlOverrideForTesting = server.url("/").toString()
        server.enqueue(MockResponse().setResponseCode(401).setBody("""{"error":{"message":"bad key"}}"""))
        val unauth = provider.planNextStep(
            AgentLlmRequest("x", "s", null, history = emptyList(), stepNumber = 1, maxSteps = 5, memorySummary = "", settings = UserSettings(), apiKey = "bad")
        ) as AgentLlmResult.Failure
        assertEquals("INVALID_API_KEY", unauth.error.code)
        assertFalse(unauth.error.isRetryable)

        server.enqueue(MockResponse().setResponseCode(429).setBody("""{"error":{"message":"quota"}}"""))
        val quota = provider.planNextStep(
            AgentLlmRequest("x", "s", null, history = emptyList(), stepNumber = 1, maxSteps = 5, memorySummary = "", settings = UserSettings(), apiKey = "k")
        ) as AgentLlmResult.Failure
        assertEquals("QUOTA_EXCEEDED", quota.error.code)
        assertTrue(quota.error.isRetryable)
    }
}
