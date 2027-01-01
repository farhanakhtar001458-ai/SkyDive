package com.skydive.agent.agent

import com.skydive.agent.domain.model.ActionType
import com.skydive.agent.domain.model.AgentAction
import com.skydive.agent.domain.model.RiskLevel
import com.skydive.agent.domain.model.ScreenSnapshot
import com.skydive.agent.domain.model.UiNodeSnapshot
import com.skydive.agent.domain.model.UserSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SafetyPolicyEngineTest {

    private val engine = SafetyPolicyEngine()
    private val defaultSettings = UserSettings()

    private fun snapshotOf(
        pkg: String = "com.example.app",
        nodes: List<UiNodeSnapshot> = emptyList()
    ) = ScreenSnapshot(
        packageName = pkg,
        appLabel = "Test App",
        windowTitle = "Main",
        nodes = nodes,
        screenHash = "abc123",
        capturedAtMs = 1L
    )

    @Test
    fun `allows safe navigation and read actions`() {
        val res = engine.evaluate(AgentAction(ActionType.OPEN_APP, "Open YouTube", appName = "YouTube"), snapshotOf(), defaultSettings)
        assertEquals(SafetyDecision.Allow, res)
        assertEquals(SafetyDecision.Allow, engine.evaluate(AgentAction(ActionType.READ_SCREEN, "Read screen"), snapshotOf(), defaultSettings))
        assertEquals(SafetyDecision.Allow, engine.evaluate(AgentAction(ActionType.GO_BACK, "Go back"), snapshotOf(), defaultSettings))
    }

    @Test
    fun `blocks typing into password field unconditionally`() {
        val pwdNode = UiNodeSnapshot(
            id = 0, className = "android.widget.EditText", text = "", contentDescription = "Password",
            viewId = "pw", boundsLeft = 0, boundsTop = 0, boundsRight = 200, boundsBottom = 60,
            isClickable = true, isEditable = true, isScrollable = false, isCheckable = false,
            isChecked = false, isEnabled = true, isFocused = true, isPassword = true
        )
        val decision = engine.evaluate(
            AgentAction(ActionType.TYPE_TEXT, "Fill password", nodeId = 0, textToType = "secret"),
            snapshotOf(nodes = listOf(pwdNode)),
            defaultSettings
        )
        assertTrue(decision is SafetyDecision.Block)
    }

    @Test
    fun `requires high-risk confirmation for delete and purchase buttons`() {
        val delDecision = engine.evaluate(
            AgentAction(ActionType.CLICK_ELEMENT, "Tap Delete Account", targetText = "Delete"),
            snapshotOf(),
            defaultSettings
        )
        assertTrue(delDecision is SafetyDecision.RequireConfirmation)
        assertEquals(RiskLevel.HIGH, (delDecision as SafetyDecision.RequireConfirmation).riskLevel)

        val buyHinglish = engine.evaluate(
            AgentAction(ActionType.CLICK_ELEMENT, "Khareedo button tap", targetText = "Khareedo"),
            snapshotOf(),
            defaultSettings
        )
        assertTrue(buyHinglish is SafetyDecision.RequireConfirmation)
        assertEquals(RiskLevel.HIGH, (buyHinglish as SafetyDecision.RequireConfirmation).riskLevel)
    }

    @Test
    fun `requires medium-risk confirmation for send button`() {
        val sendDecision = engine.evaluate(
            AgentAction(ActionType.CLICK_ELEMENT, "Tap Send", targetText = "Send"),
            snapshotOf(),
            defaultSettings
        )
        assertTrue(sendDecision is SafetyDecision.RequireConfirmation)
        assertEquals(RiskLevel.MEDIUM, (sendDecision as SafetyDecision.RequireConfirmation).riskLevel)
    }

    @Test
    fun `requires high-risk confirmation inside sensitive payment apps`() {
        val decision = engine.evaluate(
            AgentAction(ActionType.CLICK_ELEMENT, "Tap next", targetText = "Next"),
            snapshotOf(pkg = "com.phonepe.app"),
            defaultSettings
        )
        assertTrue(decision is SafetyDecision.RequireConfirmation)
        assertEquals(RiskLevel.HIGH, (decision as SafetyDecision.RequireConfirmation).riskLevel)
    }
}
