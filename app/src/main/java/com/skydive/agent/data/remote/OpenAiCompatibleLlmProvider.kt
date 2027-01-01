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
 * Configurable OpenAI-compatible Chat Completions provider with structured tool calling.
 * Works with OpenAI, OpenRouter, Groq, Together, DeepSeek, and HTTPS-proxied endpoints.
 */
@Singleton
class OpenAiCompatibleLlmProvider @Inject constructor(
    private val httpClient: OkHttpClient,
    private val json: Json
) : LlmProvider {

    override val providerType: LlmProviderType = LlmProviderType.OPENAI_COMPATIBLE

    override suspend fun planNextStep(request: AgentLlmRequest): AgentLlmResult = withContext(Dispatchers.IO) {
        val baseUrl = request.settings.openAiBaseUrl.trim().trimEnd('/')
        if (!baseUrl.startsWith("https://")) {
            return@withContext AgentLlmResult.Failure(
                SkyDiveError("INSECURE_URL", "Custom AI endpoint must use HTTPS for security.")
            )
        }
        val apiKey = request.apiKey?.trim().orEmpty()
        if (apiKey.isEmpty()) {
            return@withContext AgentLlmResult.Failure(
                SkyDiveError("MISSING_API_KEY", "Add your API key in Settings for ${request.settings.openAiBaseUrl}.")
            )
        }

        val url = "$baseUrl/chat/completions"
        val body = buildPayload(request)

        val httpRequest = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Content-Type", "application/json")
            .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        return@withContext try {
            httpClient.newCall(httpRequest).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    AgentLlmResult.Failure(mapHttpError(response.code))
                } else {
                    parseSuccessBody(raw)
                }
            }
        } catch (t: Throwable) {
            SafeLog.w("OpenAI", "Request failed: ${t.javaClass.simpleName}")
            AgentLlmResult.Failure(mapNetworkError(t))
        }
    }

    override suspend fun testConnection(settings: UserSettings, apiKey: String?): Result<String> =
        withContext(Dispatchers.IO) {
            val baseUrl = settings.openAiBaseUrl.trim().trimEnd('/')
            if (!baseUrl.startsWith("https://")) {
                return@withContext Result.failure(IllegalArgumentException("Endpoint must use HTTPS."))
            }
            val cleanKey = apiKey?.trim().orEmpty()
            if (cleanKey.isEmpty()) {
                return@withContext Result.failure(IllegalArgumentException("Enter an API key first."))
            }
            val model = settings.modelName.trim().ifBlank { providerType.defaultModel }
            val body = buildJsonObject {
                put("model", model)
                put("max_tokens", 8)
                put("messages", buildJsonArray {
                    add(buildJsonObject {
                        put("role", "user")
                        put("content", "Reply with OK.")
                    })
                })
            }
            val req = Request.Builder()
                .url("$baseUrl/chat/completions")
                .addHeader("Authorization", "Bearer $cleanKey")
                .addHeader("Content-Type", "application/json")
                .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build()

            try {
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        return@withContext Result.failure(IllegalStateException(mapHttpError(resp.code).userMessage))
                    }
                    Result.success("Connected to $model.")
                }
            } catch (t: Throwable) {
                Result.failure(IllegalStateException(mapNetworkError(t).userMessage))
            }
        }

    internal fun buildPayload(request: AgentLlmRequest): JsonObject {
        val model = request.settings.modelName.trim().ifBlank { providerType.defaultModel }
        val messages = buildJsonArray {
            add(buildJsonObject {
                put("role", "system")
                put("content", request.systemInstruction)
            })
            for (msg in request.history) {
                when (msg.role) {
                    MessageRole.USER -> add(buildJsonObject {
                        put("role", "user")
                        put("content", msg.text.orEmpty())
                    })
                    MessageRole.MODEL_TOOL_CALL -> add(buildJsonObject {
                        put("role", "assistant")
                        put("tool_calls", buildJsonArray {
                            add(buildJsonObject {
                                put("id", msg.toolCallId ?: "call_0")
                                put("type", "function")
                                put("function", buildJsonObject {
                                    put("name", msg.toolName.orEmpty())
                                    put("arguments", msg.toolArgsJson ?: "{}")
                                })
                            })
                        })
                    })
                    MessageRole.TOOL_RESPONSE -> add(buildJsonObject {
                        put("role", "tool")
                        put("tool_call_id", msg.toolCallId ?: "call_0")
                        put("content", msg.toolResultJson ?: msg.text.orEmpty())
                    })
                    MessageRole.MODEL_TEXT -> add(buildJsonObject {
                        put("role", "assistant")
                        put("content", msg.text.orEmpty())
                    })
                }
            }

            val contextText = AgentPromptBuilder.buildStepUserContext(
                goal = request.goal,
                stepNumber = request.stepNumber,
                maxSteps = request.maxSteps,
                snapshot = request.screenSnapshot
            )
            if (request.screenshotJpeg != null && request.screenshotJpeg.isNotEmpty()) {
                val b64 = Base64.encodeToString(request.screenshotJpeg, Base64.NO_WRAP)
                add(buildJsonObject {
                    put("role", "user")
                    put("content", buildJsonArray {
                        add(buildJsonObject {
                            put("type", "text")
                            put("text", contextText)
                        })
                        add(buildJsonObject {
                            put("type", "image_url")
                            put("image_url", buildJsonObject {
                                put("url", "data:image/jpeg;base64,$b64")
                            })
                        })
                    })
                })
            } else {
                add(buildJsonObject {
                    put("role", "user")
                    put("content", contextText)
                })
            }
        }

        val tools = buildJsonArray {
            AgentToolDefinitions.allSpecs.forEach { spec ->
                add(buildJsonObject {
                    put("type", "function")
                    put("function", buildJsonObject {
                        put("name", spec.name)
                        put("description", spec.description)
                        put("parameters", spec.parametersJson)
                    })
                })
            }
        }

        return buildJsonObject {
            put("model", model)
            put("temperature", 0.2)
            put("max_tokens", 512)
            put("messages", messages)
            put("tools", tools)
            put("tool_choice", "auto")
        }
    }

    internal fun parseSuccessBody(raw: String): AgentLlmResult {
        val root = try {
            json.parseToJsonElement(raw).jsonObject
        } catch (_: Throwable) {
            return AgentLlmResult.Failure(
                SkyDiveError("INVALID_RESPONSE", "AI endpoint returned unreadable JSON.", isRetryable = true)
            )
        }
        val choice = root["choices"]?.jsonArray?.firstOrNull()?.jsonObject
            ?: return AgentLlmResult.Failure(SkyDiveError("EMPTY_CHOICES", "AI endpoint returned no choices."))

        val message = choice["message"]?.jsonObject ?: JsonObject(emptyMap())
        val toolCalls = message["tool_calls"]?.jsonArray ?: JsonArray(emptyList())
        if (toolCalls.isNotEmpty()) {
            val first = toolCalls[0].jsonObject
            val callId = first["id"]?.jsonPrimitive?.content ?: UUID.randomUUID().toString()
            val fn = first["function"]?.jsonObject
            val name = fn?.get("name")?.jsonPrimitive?.content.orEmpty()
            val argsStr = fn?.get("arguments")?.jsonPrimitive?.content ?: "{}"
            val argsObj = runCatching { json.parseToJsonElement(argsStr).jsonObject }
                .getOrDefault(JsonObject(emptyMap()))
            val action = AgentToolDefinitions.parseAction(name, argsObj)
            if (action != null) {
                return AgentLlmResult.ToolCall(callId = callId, action = action)
            }
        }

        val content = (message["content"] as? JsonPrimitive)?.content?.trim().orEmpty()
        return if (content.isNotEmpty()) {
            AgentLlmResult.FinalMessage(message = content, spokenResponse = content)
        } else {
            AgentLlmResult.Failure(SkyDiveError("NO_ACTION", "Provider returned neither a tool call nor message."))
        }
    }

    private fun mapHttpError(code: Int): SkyDiveError = when (code) {
        401, 403 -> SkyDiveError("INVALID_API_KEY", "Invalid API key or unauthorized endpoint (HTTP $code).")
        404 -> SkyDiveError("MODEL_NOT_FOUND", "Model or chat completions endpoint not found (HTTP 404).")
        429 -> SkyDiveError("QUOTA_EXCEEDED", "Rate limit or quota exceeded (HTTP 429).", isRetryable = true)
        in 500..599 -> SkyDiveError("SERVER_ERROR", "AI server error (HTTP $code).", isRetryable = true)
        else -> SkyDiveError("HTTP_$code", "AI request failed (HTTP $code).")
    }

    private fun mapNetworkError(t: Throwable): SkyDiveError = when (t) {
        is SocketTimeoutException -> SkyDiveError("TIMEOUT", "AI request timed out.", isRetryable = true)
        is UnknownHostException -> SkyDiveError("OFFLINE", "No internet connection or unreachable host.", isRetryable = true)
        is IOException -> SkyDiveError("NETWORK_ERROR", "Network connection error.", isRetryable = true)
        else -> SkyDiveError("CLIENT_ERROR", "Unexpected AI error (${t.javaClass.simpleName}).")
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
