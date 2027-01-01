package com.skydive.agent.data.remote

import android.util.Base64
import com.skydive.agent.agent.AgentPromptBuilder
import com.skydive.agent.agent.AgentToolDefinitions
import com.skydive.agent.data.security.SafeLog
import com.skydive.agent.domain.model.LlmProviderType
import com.skydive.agent.domain.model.SkyDiveError
import com.skydive.agent.domain.model.UserSettings
import com.skydive.agent.domain.service.AgentLlmRequest
import com.skydive.agent.domain.service.AgentLlmResult
import com.skydive.agent.domain.service.LlmProvider
import com.skydive.agent.domain.service.MessageRole
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * Google Gemini REST API provider using structured function calling.
 * Sends API key via `x-goog-api-key` header (never in query string).
 */
@Singleton
class GeminiLlmProvider @Inject constructor(
    private val httpClient: OkHttpClient,
    private val json: Json
) : LlmProvider {

    internal var baseUrlOverrideForTesting: String? = null

    override val providerType: LlmProviderType = LlmProviderType.GEMINI

    override suspend fun planNextStep(request: AgentLlmRequest): AgentLlmResult = withContext(Dispatchers.IO) {
        val apiKey = request.apiKey?.trim().orEmpty()
        if (apiKey.isEmpty()) {
            return@withContext AgentLlmResult.Failure(
                SkyDiveError("MISSING_API_KEY", "Add your Gemini API key in Settings to run AI tasks.")
            )
        }

        val model = request.settings.modelName.trim().ifBlank { providerType.defaultModel }
        val baseUrl = (baseUrlOverrideForTesting ?: providerType.defaultBaseUrl).trimEnd('/')
        val url = "$baseUrl/v1beta/models/$model:generateContent"

        val payload = buildRequestPayload(request)
        val httpRequest = Request.Builder()
            .url(url)
            .addHeader("x-goog-api-key", apiKey)
            .addHeader("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        executeAndParse(httpRequest)
    }

    override suspend fun testConnection(settings: UserSettings, apiKey: String?): Result<String> =
        withContext(Dispatchers.IO) {
            val cleanKey = apiKey?.trim().orEmpty()
            if (cleanKey.isEmpty()) {
                return@withContext Result.failure(IllegalArgumentException("Enter a Gemini API key first."))
            }
            val model = settings.modelName.trim().ifBlank { providerType.defaultModel }
            val url = "${providerType.defaultBaseUrl}/v1beta/models/$model:generateContent"
            val body = buildJsonObject {
                put("contents", buildJsonArray {
                    add(buildJsonObject {
                        put("role", "user")
                        put("parts", buildJsonArray {
                            add(buildJsonObject { put("text", "Reply with OK.") })
                        })
                    })
                })
                put("generationConfig", buildJsonObject {
                    put("maxOutputTokens", 12)
                })
            }
            val req = Request.Builder()
                .url(url)
                .addHeader("x-goog-api-key", cleanKey)
                .addHeader("Content-Type", "application/json")
                .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build()

            try {
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        val err = mapHttpError(resp.code, resp.body?.string().orEmpty())
                        return@withContext Result.failure(IllegalStateException(err.userMessage))
                    }
                    Result.success("Connected to Gemini ($model).")
                }
            } catch (t: Throwable) {
                Result.failure(IllegalStateException(mapNetworkError(t).userMessage))
            }
        }

    internal fun buildRequestPayload(request: AgentLlmRequest): JsonObject {
        val contents = buildJsonArray {
            for (msg in request.history) {
                when (msg.role) {
                    MessageRole.USER -> {
                        add(buildJsonObject {
                            put("role", "user")
                            put("parts", buildJsonArray {
                                add(buildJsonObject { put("text", msg.text.orEmpty()) })
                            })
                        })
                    }
                    MessageRole.MODEL_TOOL_CALL -> {
                        val parsedArgs = msg.toolArgsJson?.let {
                            runCatching { json.parseToJsonElement(it).jsonObject }.getOrNull()
                        } ?: JsonObject(emptyMap())
                        add(buildJsonObject {
                            put("role", "model")
                            put("parts", buildJsonArray {
                                add(buildJsonObject {
                                    put("functionCall", buildJsonObject {
                                        put("name", msg.toolName.orEmpty())
                                        put("args", parsedArgs)
                                    })
                                })
                            })
                        })
                    }
                    MessageRole.TOOL_RESPONSE -> {
                        val responseObj = msg.toolResultJson?.let {
                            runCatching { json.parseToJsonElement(it).jsonObject }.getOrNull()
                        } ?: buildJsonObject { put("result", msg.text.orEmpty()) }
                        add(buildJsonObject {
                            put("role", "user")
                            put("parts", buildJsonArray {
                                add(buildJsonObject {
                                    put("functionResponse", buildJsonObject {
                                        put("name", msg.toolName.orEmpty())
                                        put("response", responseObj)
                                    })
                                })
                            })
                        })
                    }
                    MessageRole.MODEL_TEXT -> {
                        add(buildJsonObject {
                            put("role", "model")
                            put("parts", buildJsonArray {
                                add(buildJsonObject { put("text", msg.text.orEmpty()) })
                            })
                        })
                    }
                }
            }

            // Always end with a fresh `user` turn carrying the live screen context
            // (required by Gemini 3.6+ which rejects requests ending on non-empty model turns).
            val contextText = AgentPromptBuilder.buildStepUserContext(
                goal = request.goal,
                stepNumber = request.stepNumber,
                maxSteps = request.maxSteps,
                snapshot = request.screenSnapshot
            )
            add(buildJsonObject {
                put("role", "user")
                put("parts", buildJsonArray {
                    add(buildJsonObject { put("text", contextText) })
                    if (request.screenshotJpeg != null && request.screenshotJpeg.isNotEmpty()) {
                        add(buildJsonObject {
                            put("inlineData", buildJsonObject {
                                put("mimeType", "image/jpeg")
                                put("data", Base64.encodeToString(request.screenshotJpeg, Base64.NO_WRAP))
                            })
                        })
                    }
                })
            })
        }

        val declarations = buildJsonArray {
            AgentToolDefinitions.allSpecs.forEach { spec ->
                add(buildJsonObject {
                    put("name", spec.name)
                    put("description", spec.description)
                    put("parameters", spec.parametersJson)
                })
            }
        }

        return buildJsonObject {
            put("systemInstruction", buildJsonObject {
                put("parts", buildJsonArray {
                    add(buildJsonObject { put("text", request.systemInstruction) })
                })
            })
            put("contents", contents)
            put("tools", buildJsonArray {
                add(buildJsonObject { put("functionDeclarations", declarations) })
            })
            put("toolConfig", buildJsonObject {
                put("functionCallingConfig", buildJsonObject {
                    put("mode", "ANY")
                })
            })
            put("generationConfig", buildJsonObject {
                put("temperature", 0.2)
                put("maxOutputTokens", 512)
            })
        }
    }

    private fun executeAndParse(httpRequest: Request): AgentLlmResult {
        return try {
            httpClient.newCall(httpRequest).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return AgentLlmResult.Failure(mapHttpError(response.code, rawBody))
                }
                parseSuccessBody(rawBody)
            }
        } catch (t: Throwable) {
            SafeLog.w("Gemini", "Request failed: ${t.javaClass.simpleName}")
            AgentLlmResult.Failure(mapNetworkError(t))
        }
    }

    internal fun parseSuccessBody(rawBody: String): AgentLlmResult {
        val root = try {
            json.parseToJsonElement(rawBody).jsonObject
        } catch (_: Throwable) {
            return AgentLlmResult.Failure(
                SkyDiveError("INVALID_RESPONSE", "AI returned an unreadable response format.", isRetryable = true)
            )
        }

        val candidates = root["candidates"]?.jsonArray
        if (candidates.isNullOrEmpty()) {
            return AgentLlmResult.Failure(
                SkyDiveError("EMPTY_CANDIDATES", "Gemini returned no response candidate.", isRetryable = true)
            )
        }

        val parts = candidates[0].jsonObject["content"]?.jsonObject?.get("parts")?.jsonArray
            ?: JsonArray(emptyList())

        for (part in parts) {
            val partObj = part.jsonObject
            val fc = partObj["functionCall"]?.jsonObject
            if (fc != null) {
                val name = fc["name"]?.jsonPrimitive?.content.orEmpty()
                val args = fc["args"]?.jsonObject ?: JsonObject(emptyMap())
                val action = AgentToolDefinitions.parseAction(name, args)
                if (action != null) {
                    return AgentLlmResult.ToolCall(
                        callId = UUID.randomUUID().toString(),
                        action = action
                    )
                }
            }
        }

        val text = parts.mapNotNull { part ->
            (part.jsonObject["text"] as? JsonPrimitive)?.content
        }.joinToString(" ").trim()

        return if (text.isNotEmpty()) {
            AgentLlmResult.FinalMessage(message = text, spokenResponse = text)
        } else {
            AgentLlmResult.Failure(
                SkyDiveError("NO_ACTION", "Gemini did not return an action or explanation.", isRetryable = true)
            )
        }
    }

    private fun mapHttpError(code: Int, body: String): SkyDiveError {
        val apiMsg = runCatching {
            json.parseToJsonElement(body).jsonObject["error"]?.jsonObject?.get("message")?.jsonPrimitive?.content
        }.getOrNull()?.take(180)

        return when (code) {
            400 -> SkyDiveError("BAD_REQUEST", apiMsg ?: "Invalid Gemini request or model name.")
            401, 403 -> SkyDiveError("INVALID_API_KEY", "Invalid or unauthorized Gemini API key (HTTP $code).")
            404 -> SkyDiveError("MODEL_NOT_FOUND", "Configured Gemini model was not found (HTTP 404).")
            429 -> SkyDiveError("QUOTA_EXCEEDED", "Gemini API rate limit or quota exceeded. Try again shortly.", isRetryable = true)
            in 500..599 -> SkyDiveError("SERVER_ERROR", "Gemini service error (HTTP $code). Retrying may help.", isRetryable = true)
            else -> SkyDiveError("HTTP_$code", apiMsg ?: "Gemini request failed (HTTP $code).")
        }
    }

    private fun mapNetworkError(t: Throwable): SkyDiveError = when (t) {
        is SocketTimeoutException -> SkyDiveError("TIMEOUT", "Gemini request timed out.", isRetryable = true)
        is UnknownHostException -> SkyDiveError("OFFLINE", "No internet connection or DNS error.", isRetryable = true)
        is IOException -> SkyDiveError("NETWORK_ERROR", "Network connection interrupted.", isRetryable = true)
        else -> SkyDiveError("CLIENT_ERROR", "Unexpected AI error (${t.javaClass.simpleName}).")
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
