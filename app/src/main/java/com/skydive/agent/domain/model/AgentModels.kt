package com.skydive.agent.domain.model

import kotlinx.serialization.Serializable

enum class OrbState {
    IDLE,
    LISTENING,
    THINKING,
    EXECUTING,
    COMPLETED,
    ERROR
}

enum class TaskStatus {
    RUNNING,
    PAUSED,
    AWAITING_CONFIRMATION,
    COMPLETED,
    FAILED,
    STOPPED
}

enum class RiskLevel {
    LOW,
    MEDIUM,
    HIGH
}

enum class LlmProviderType(val displayName: String, val defaultModel: String, val defaultBaseUrl: String) {
    GEMINI(
        displayName = "Google Gemini",
        defaultModel = "gemini-2.5-flash",
        defaultBaseUrl = "https://generativelanguage.googleapis.com"
    ),
    OPENAI_COMPATIBLE(
        displayName = "OpenAI-Compatible",
        defaultModel = "gpt-4.1-mini",
        defaultBaseUrl = "https://api.openai.com/v1"
    ),
    LOCAL_BASIC(
        displayName = "Local Basic (No API Key)",
        defaultModel = "rule-based-v1",
        defaultBaseUrl = ""
    )
}

enum class VoiceLanguage(val tag: String, val displayName: String, val subtitle: String) {
    HINGLISH("en-IN", "Hinglish / English (IN)", "Best for mixed Hindi & English commands"),
    HINDI("hi-IN", "Hindi (हिन्दी)", "Devanagari speech recognition & TTS"),
    ENGLISH_US("en-US", "English (US)", "Standard US English recognition & TTS"),
    AUTO("en-IN", "Auto (IN Bilingual)", "Prefers local bilingual recognition")
}

enum class AccentTheme(val displayName: String) {
    MIDNIGHT_BLUE("Midnight Blue"),
    DEEP_VIOLET("Deep Violet"),
    OBSIDIAN_NEUTRAL("Obsidian Glass")
}

@Serializable
enum class ScrollDirection {
    UP,
    DOWN,
    LEFT,
    RIGHT
}

@Serializable
enum class ActionType {
    OPEN_APP,
    READ_SCREEN,
    CLICK_ELEMENT,
    SCROLL_SCREEN,
    TYPE_TEXT,
    GO_BACK,
    GO_HOME,
    OPEN_RECENTS,
    WAIT_FOR_UI,
    ASK_CONFIRMATION,
    REPORT_RESULT
}

data class AgentAction(
    val type: ActionType,
    val explanation: String,
    val packageName: String? = null,
    val appName: String? = null,
    val settingsSection: String? = null,
    val nodeId: Int? = null,
    val targetText: String? = null,
    val contentDescription: String? = null,
    val x: Float? = null,
    val y: Float? = null,
    val scrollDirection: ScrollDirection = ScrollDirection.DOWN,
    val textToType: String? = null,
    val clearExisting: Boolean = false,
    val submit: Boolean = false,
    val timeoutMs: Long = 2000L,
    val expectedText: String? = null,
    val confirmationSummary: String? = null,
    val riskLevel: RiskLevel = RiskLevel.LOW,
    val resultStatus: TaskStatus = TaskStatus.COMPLETED,
    val spokenResponse: String? = null
) {
    fun signature(): String = listOf(
        type.name,
        packageName.orEmpty(),
        appName.orEmpty().lowercase(),
        nodeId?.toString().orEmpty(),
        targetText.orEmpty().lowercase(),
        contentDescription.orEmpty().lowercase(),
        scrollDirection.name,
        textToType.orEmpty().take(32)
    ).joinToString("|")
}

data class ActionExecutionResult(
    val success: Boolean,
    val message: String,
    val observedScreenChanged: Boolean = false,
    val errorCode: String? = null
)
