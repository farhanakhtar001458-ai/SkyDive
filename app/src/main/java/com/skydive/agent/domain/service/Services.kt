package com.skydive.agent.domain.service

import com.skydive.agent.domain.model.ActionExecutionResult
import com.skydive.agent.domain.model.AgentAction
import com.skydive.agent.domain.model.LlmProviderType
import com.skydive.agent.domain.model.ScreenSnapshot
import com.skydive.agent.domain.model.SkyDiveError
import com.skydive.agent.domain.model.UserSettings
import com.skydive.agent.domain.model.VoiceLanguage
import com.skydive.agent.domain.model.VoiceState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

data class AgentConversationMessage(
    val role: MessageRole,
    val text: String? = null,
    val toolCallId: String? = null,
    val toolName: String? = null,
    val toolArgsJson: String? = null,
    val toolResultJson: String? = null
)

enum class MessageRole {
    USER,
    MODEL_TOOL_CALL,
    TOOL_RESPONSE,
    MODEL_TEXT
}

data class AgentLlmRequest(
    val goal: String,
    val systemInstruction: String,
    val screenSnapshot: ScreenSnapshot?,
    val screenshotJpeg: ByteArray? = null,
    val history: List<AgentConversationMessage>,
    val stepNumber: Int,
    val maxSteps: Int,
    val memorySummary: String,
    val settings: UserSettings,
    val apiKey: String?
)

sealed interface AgentLlmResult {
    data class ToolCall(
        val callId: String,
        val action: AgentAction
    ) : AgentLlmResult

    data class FinalMessage(
        val message: String,
        val spokenResponse: String? = null
    ) : AgentLlmResult

    data class Failure(
        val error: SkyDiveError
    ) : AgentLlmResult
}

interface LlmProvider {
    val providerType: LlmProviderType
    suspend fun planNextStep(request: AgentLlmRequest): AgentLlmResult
    suspend fun testConnection(settings: UserSettings, apiKey: String?): Result<String>
}

interface ScreenController {
    val isServiceConnected: StateFlow<Boolean>
    val uiEvents: Flow<Long>
    suspend fun captureSnapshot(): ScreenSnapshot?
    suspend fun executeAction(action: AgentAction, currentSnapshot: ScreenSnapshot?): ActionExecutionResult
    suspend fun waitForUiChange(previousHash: String, expectedText: String?, timeoutMs: Long): Boolean
}

interface ScreenCaptureProvider {
    val isCaptureActive: StateFlow<Boolean>
    val latestPreviewJpeg: StateFlow<ByteArray?>
    suspend fun captureInMemoryJpeg(maxDimensionPx: Int = 1024, quality: Int = 72): ByteArray?
    fun clearTransientPreview()
    fun stopCapture()
}

interface SpeechRecognizerEngine {
    val state: StateFlow<VoiceState>
    val rmsLevel: StateFlow<Float>
    fun isAvailable(): Boolean
    fun startListening(language: VoiceLanguage)
    fun stopListening()
    fun cancel()
    fun resetState()
}

interface TextToSpeechEngine {
    val isSpeaking: StateFlow<Boolean>
    fun speak(text: String, language: VoiceLanguage, speechRate: Float, onDone: (() -> Unit)? = null)
    fun stop()
    fun shutdown()
}

/**
 * Extension point for optional on-device wake-word engines (e.g., Picovoice Porcupine or TFLite).
 * SkyDive does NOT ship continuous background microphone recording by default.
 */
interface WakeWordDetector {
    val isSupported: Boolean
    val isRunning: StateFlow<Boolean>
    fun start(onWakeWordDetected: () -> Unit)
    fun stop()
}

interface AppLauncherService {
    suspend fun openApp(packageName: String?, appName: String?, settingsSection: String?): ActionExecutionResult
    fun resolvePackageName(query: String): String?
}

interface NetworkStatusProvider {
    fun isOnline(): Boolean
}
