package com.skydive.agent.data.repository

import com.skydive.agent.domain.model.ActionType
import com.skydive.agent.domain.model.AgentAction
import com.skydive.agent.domain.model.LlmProviderType
import com.skydive.agent.domain.model.ScrollDirection
import com.skydive.agent.domain.model.TaskStatus
import com.skydive.agent.domain.model.UserSettings
import com.skydive.agent.domain.service.AgentLlmRequest
import com.skydive.agent.domain.service.AgentLlmResult
import com.skydive.agent.domain.service.LlmProvider
import com.skydive.agent.domain.service.MessageRole
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Deterministic, honestly labeled offline command mode when no LLM API key is configured.
 * Handles straightforward English, Hindi, and Hinglish device commands without pretending to
 * run multi-step autonomous LLM reasoning.
 */
@Singleton
class LocalBasicCommandProvider @Inject constructor() : LlmProvider {

    override val providerType: LlmProviderType = LlmProviderType.LOCAL_BASIC

    override suspend fun planNextStep(request: AgentLlmRequest): AgentLlmResult {
        val lastToolResult = request.history.lastOrNull { it.role == MessageRole.TOOL_RESPONSE }
        if (lastToolResult != null) {
            val summary = lastToolResult.text?.take(220) ?: "Done."
            return AgentLlmResult.FinalMessage(
                message = "$summary\n(Local Basic mode completed a single action. Add a Gemini or OpenAI-compatible API key in Settings for multi-step AI tasks.)",
                spokenResponse = summary
            )
        }

        val cmd = request.goal.lowercase().trim()
        val action = when {
            cmd.containsAny("scroll down", "neeche scroll", "niche scroll", "नीचे") ->
                AgentAction(ActionType.SCROLL_SCREEN, "Scrolling down", scrollDirection = ScrollDirection.DOWN)
            cmd.containsAny("scroll up", "upar scroll", "ऊपर") ->
                AgentAction(ActionType.SCROLL_SCREEN, "Scrolling up", scrollDirection = ScrollDirection.UP)
            cmd.containsAny("go back", "back jao", "wapas", "वापस") ->
                AgentAction(ActionType.GO_BACK, "Navigating back")
            cmd.containsAny("go home", "home screen", "home jao", "होम") ->
                AgentAction(ActionType.GO_HOME, "Going to home screen")
            cmd.containsAny("recents", "recent apps") ->
                AgentAction(ActionType.OPEN_RECENTS, "Opening recent apps")
            cmd.containsAny("read screen", "explain screen", "what is on screen", "screen padho", "screen batao", "स्क्रीन") -> {
                val snap = request.screenSnapshot
                val text = if (snap == null) {
                    "Accessibility service is not connected. Enable SkyDive UI Assistant in Settings to read the screen."
                } else {
                    val labels = snap.nodes.map { it.displayLabel }.filter { it.isNotBlank() }.distinct().take(12)
                    "Currently viewing ${snap.appLabel}. Visible items: ${labels.joinToString(", ").ifBlank { "no readable text found" }}."
                }
                AgentAction(
                    type = ActionType.REPORT_RESULT,
                    explanation = text,
                    resultStatus = if (snap != null) TaskStatus.COMPLETED else TaskStatus.FAILED,
                    spokenResponse = text
                )
            }
            cmd.containsAny("wifi", "wi-fi", "वाईफाई") ->
                AgentAction(ActionType.OPEN_APP, "Opening Wi-Fi settings", settingsSection = "wifi")
            cmd.containsAny("bluetooth") ->
                AgentAction(ActionType.OPEN_APP, "Opening Bluetooth settings", settingsSection = "bluetooth")
            cmd.containsAny("display", "brightness") ->
                AgentAction(ActionType.OPEN_APP, "Opening Display settings", settingsSection = "display")
            cmd.containsAny("accessibility") ->
                AgentAction(ActionType.OPEN_APP, "Opening Accessibility settings", settingsSection = "accessibility")
            cmd.containsAny("open settings", "settings kholo", "सेटिंग्स") ->
                AgentAction(ActionType.OPEN_APP, "Opening Settings", appName = "Settings")
            cmd.containsAny("open youtube", "youtube kholo", "यूट्यूब") ->
                AgentAction(ActionType.OPEN_APP, "Opening YouTube", appName = "YouTube", packageName = "com.google.android.youtube")
            cmd.containsAny("open chrome", "chrome kholo") ->
                AgentAction(ActionType.OPEN_APP, "Opening Chrome", appName = "Chrome", packageName = "com.android.chrome")
            cmd.startsWith("open ") -> {
                val app = request.goal.substringAfter(" ").trim()
                AgentAction(ActionType.OPEN_APP, "Opening $app", appName = app)
            }
            cmd.endsWith(" kholo") -> {
                val app = request.goal.substringBeforeLast(" ").trim()
                AgentAction(ActionType.OPEN_APP, "Opening $app", appName = app)
            }
            else -> {
                val msg = "Local Basic mode handles direct commands (open app, Wi-Fi settings, scroll, back, read screen). Add a Gemini or OpenAI-compatible API key in Settings for autonomous multi-step AI tasks."
                AgentAction(
                    type = ActionType.REPORT_RESULT,
                    explanation = msg,
                    resultStatus = TaskStatus.FAILED,
                    spokenResponse = "Please add an AI API key in Settings for multi-step commands."
                )
            }
        }

        return AgentLlmResult.ToolCall(callId = UUID.randomUUID().toString(), action = action)
    }

    override suspend fun testConnection(settings: UserSettings, apiKey: String?): Result<String> =
        Result.success("Local Basic mode is ready (no API key required; single-step commands only).")

    private fun String.containsAny(vararg needles: String): Boolean = needles.any { this.contains(it) }
}
