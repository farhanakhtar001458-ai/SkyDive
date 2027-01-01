package com.skydive.agent.data.repository

import com.skydive.agent.domain.model.ActionType
import com.skydive.agent.domain.model.ScreenSnapshot
import com.skydive.agent.domain.model.ScrollDirection
import com.skydive.agent.domain.model.TaskStatus
import com.skydive.agent.domain.model.UiNodeSnapshot
import com.skydive.agent.domain.model.UserSettings
import com.skydive.agent.domain.service.AgentLlmRequest
import com.skydive.agent.domain.service.AgentLlmResult
import com.skydive.agent.platform.accessibility.AccessibilityNodeExtractor
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalBasicAndScreenContextTest {

    private val provider = LocalBasicCommandProvider()

    private fun req(goal: String, snapshot: ScreenSnapshot? = null) = AgentLlmRequest(
        goal = goal,
        systemInstruction = "",
        screenSnapshot = snapshot,
        history = emptyList(),
        stepNumber = 1,
        maxSteps = 5,
        memorySummary = "",
        settings = UserSettings(),
        apiKey = null
    )

    @Test
    fun `handles English Hindi and Hinglish commands`() = runTest {
        val yt = provider.planNextStep(req("YouTube kholo")) as AgentLlmResult.ToolCall
        assertEquals(ActionType.OPEN_APP, yt.action.type)
        assertEquals("com.google.android.youtube", yt.action.packageName)

        val scroll = provider.planNextStep(req("neeche scroll karo")) as AgentLlmResult.ToolCall
        assertEquals(ActionType.SCROLL_SCREEN, scroll.action.type)
        assertEquals(ScrollDirection.DOWN, scroll.action.scrollDirection)

        val back = provider.planNextStep(req("वापस")) as AgentLlmResult.ToolCall
        assertEquals(ActionType.GO_BACK, back.action.type)

        val wifi = provider.planNextStep(req("Open wifi settings")) as AgentLlmResult.ToolCall
        assertEquals("wifi", wifi.action.settingsSection)
    }

    @Test
    fun `honestly reports API key requirement for complex commands`() = runTest {
        val res = provider.planNextStep(req("Book a flight to Delhi and email my manager")) as AgentLlmResult.ToolCall
        assertEquals(ActionType.REPORT_RESULT, res.action.type)
        assertEquals(TaskStatus.FAILED, res.action.resultStatus)
        assertTrue(res.action.explanation.contains("API key"))
    }

    @Test
    fun `masks password node in compact prompt text and detects hash changes`() {
        val n1 = UiNodeSnapshot(
            id = 0, className = "android.widget.EditText", text = "supersecret123", contentDescription = "",
            viewId = "pw_field", boundsLeft = 0, boundsTop = 100, boundsRight = 500, boundsBottom = 180,
            isClickable = true, isEditable = true, isScrollable = false, isCheckable = false,
            isChecked = false, isEnabled = true, isFocused = true, isPassword = true
        )
        val n2 = UiNodeSnapshot(
            id = 1, className = "android.widget.Button", text = "Sign In", contentDescription = "",
            viewId = "btn_login", boundsLeft = 0, boundsTop = 200, boundsRight = 500, boundsBottom = 280,
            isClickable = true, isEditable = false, isScrollable = false, isCheckable = false,
            isChecked = false, isEnabled = true, isFocused = false, isPassword = false
        )
        val snap = ScreenSnapshot("com.example.login", "Example", "Login", listOf(n1, n2), "h", 0L)
        val prompt = snap.toCompactPromptText()
        assertTrue(prompt.contains("[REDACTED_PASSWORD]"))
        assertTrue(!prompt.contains("supersecret123"))

        val h1 = AccessibilityNodeExtractor.computeScreenHash("com.example", "W", listOf(n1))
        val h2 = AccessibilityNodeExtractor.computeScreenHash("com.example", "W", listOf(n1, n2))
        assertEquals(h1, AccessibilityNodeExtractor.computeScreenHash("com.example", "W", listOf(n1)))
        assertNotEquals(h1, h2)
    }
}
