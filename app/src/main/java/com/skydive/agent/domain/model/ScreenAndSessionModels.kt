package com.skydive.agent.domain.model

data class UiNodeSnapshot(
    val id: Int,
    val className: String,
    val text: String,
    val contentDescription: String,
    val viewId: String,
    val boundsLeft: Int,
    val boundsTop: Int,
    val boundsRight: Int,
    val boundsBottom: Int,
    val isClickable: Boolean,
    val isEditable: Boolean,
    val isScrollable: Boolean,
    val isCheckable: Boolean,
    val isChecked: Boolean,
    val isEnabled: Boolean,
    val isFocused: Boolean,
    val isPassword: Boolean
) {
    val centerX: Float get() = (boundsLeft + boundsRight) / 2f
    val centerY: Float get() = (boundsTop + boundsBottom) / 2f
    val displayLabel: String
        get() = when {
            isPassword -> "[REDACTED_PASSWORD]"
            text.isNotBlank() -> text
            contentDescription.isNotBlank() -> contentDescription
            else -> ""
        }
}

data class ScreenSnapshot(
    val packageName: String,
    val appLabel: String,
    val windowTitle: String,
    val nodes: List<UiNodeSnapshot>,
    val screenHash: String,
    val capturedAtMs: Long,
    val isSensitiveApp: Boolean = false,
    val screenWidth: Int = 1080,
    val screenHeight: Int = 2400,
    val hasScreenshot: Boolean = false,
    val isTruncated: Boolean = false
) {
    fun toCompactPromptText(maxChars: Int = 4500): String {
        val sb = StringBuilder()
        sb.appendLine("APP: $appLabel ($packageName)")
        if (windowTitle.isNotBlank()) sb.appendLine("WINDOW: $windowTitle")
        if (isSensitiveApp) sb.appendLine("NOTICE: Potentially sensitive app detected; confirmation enforced.")
        if (isTruncated) sb.appendLine("NOTICE: UI tree truncated to keep context compact.")
        sb.appendLine("ELEMENTS (${nodes.size}):")
        for (node in nodes) {
            val flags = buildList {
                if (node.isClickable) add("click")
                if (node.isEditable) add("edit")
                if (node.isScrollable) add("scroll")
                if (node.isCheckable) add(if (node.isChecked) "checked" else "unchecked")
                if (node.isFocused) add("focused")
                if (!node.isEnabled) add("disabled")
                if (node.isPassword) add("password")
            }.joinToString(",")
            val role = node.className.substringAfterLast('.')
            val label = node.displayLabel.replace('\n', ' ').take(100)
            val idPart = if (node.viewId.isNotBlank()) " id=${node.viewId.substringAfterLast('/')}" else ""
            val flagPart = if (flags.isNotBlank()) " [$flags]" else ""
            val line = "[${node.id}] $role \"$label\"$idPart$flagPart"
            if (sb.length + line.length + 1 > maxChars) {
                sb.appendLine("... (more nodes omitted)")
                break
            }
            sb.appendLine(line)
        }
        return sb.toString().trim()
    }
}

data class ConfirmationRequest(
    val id: String,
    val title: String,
    val summary: String,
    val reason: String,
    val targetApp: String?,
    val riskLevel: RiskLevel,
    val expiresAtMs: Long
)

data class StepLogEntry(
    val stepIndex: Int,
    val actionType: ActionType,
    val explanation: String,
    val targetSummary: String,
    val succeeded: Boolean,
    val verified: Boolean,
    val timestampMs: Long
)

data class TaskRecord(
    val id: String,
    val title: String,
    val originalCommand: String,
    val status: TaskStatus,
    val providerUsed: String,
    val startedAtMs: Long,
    val endedAtMs: Long?,
    val durationMs: Long,
    val summary: String,
    val stepCount: Int,
    val errorMessage: String? = null,
    val steps: List<StepLogEntry> = emptyList()
)

data class LiveAgentState(
    val isRunning: Boolean = false,
    val isPaused: Boolean = false,
    val taskId: String? = null,
    val taskTitle: String = "",
    val originalCommand: String = "",
    val status: TaskStatus? = null,
    val orbState: OrbState = OrbState.IDLE,
    val currentExplanation: String = "",
    val currentActionLabel: String = "",
    val currentStep: Int = 0,
    val maxSteps: Int = 20,
    val spokenResponse: String = "",
    val errorMessage: String? = null,
    val steps: List<StepLogEntry> = emptyList(),
    val pendingConfirmation: ConfirmationRequest? = null,
    val latestScreenSummary: String = ""
)

sealed interface VoiceState {
    data object Idle : VoiceState
    data object Listening : VoiceState
    data class Partial(val text: String) : VoiceState
    data class Final(val text: String) : VoiceState
    data object Transcribing : VoiceState
    data object Speaking : VoiceState
    data class Error(val message: String, val recoverable: Boolean = true) : VoiceState
    data object Unavailable : VoiceState
}

data class UserSettings(
    val providerType: LlmProviderType = LlmProviderType.GEMINI,
    val modelName: String = LlmProviderType.GEMINI.defaultModel,
    val openAiBaseUrl: String = LlmProviderType.OPENAI_COMPATIBLE.defaultBaseUrl,
    val voiceLanguage: VoiceLanguage = VoiceLanguage.HINGLISH,
    val speechRate: Float = 1.0f,
    val speakResponses: Boolean = true,
    val continuousConversation: Boolean = false,
    val whisperEnabled: Boolean = false,
    val whisperBaseUrl: String = "https://api.openai.com/v1",
    val accentTheme: AccentTheme = AccentTheme.MIDNIGHT_BLUE,
    val allowScreenshotSharing: Boolean = false,
    val requireConfirmationForSensitiveApps: Boolean = true,
    val saveTaskHistory: Boolean = true,
    val memoryEnabled: Boolean = true,
    val maxStepsPerTask: Int = 20,
    val taskTimeoutSeconds: Int = 120,
    val maxRetriesPerStep: Int = 2,
    val onboardingCompleted: Boolean = false,
    val accessibilityDisclosureAccepted: Boolean = false
)

enum class ConnectionState {
    READY_CLOUD,
    READY_LOCAL_BASIC,
    NEEDS_API_KEY,
    OFFLINE
}

data class SkyDiveError(
    val code: String,
    val userMessage: String,
    val isRetryable: Boolean = false
)
