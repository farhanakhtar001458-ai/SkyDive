package com.skydive.agent.platform.accessibility

import com.skydive.agent.domain.model.ActionExecutionResult
import com.skydive.agent.domain.model.AgentAction
import com.skydive.agent.domain.model.ScreenSnapshot
import com.skydive.agent.domain.service.ScreenController
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.withTimeoutOrNull

@Singleton
class AccessibilityScreenController @Inject constructor() : ScreenController {

    override val isServiceConnected: StateFlow<Boolean> = AccessibilityServiceBridge.isConnected
    override val uiEvents: Flow<Long> = AccessibilityServiceBridge.uiEvents

    override suspend fun captureSnapshot(): ScreenSnapshot? = AccessibilityServiceBridge.captureSnapshot()

    override suspend fun executeAction(
        action: AgentAction,
        currentSnapshot: ScreenSnapshot?
    ): ActionExecutionResult = AccessibilityServiceBridge.execute(action, currentSnapshot)

    override suspend fun waitForUiChange(
        previousHash: String,
        expectedText: String?,
        timeoutMs: Long
    ): Boolean {
        val clamped = timeoutMs.coerceIn(400L, 6000L)
        val changed = withTimeoutOrNull(clamped) {
            // Wait briefly for initial transition animation, then poll on UI events
            delay(280L)
            val deadline = System.currentTimeMillis() + clamped
            while (System.currentTimeMillis() < deadline) {
                val snap = captureSnapshot()
                if (snap != null) {
                    val textMatched = expectedText.isNullOrBlank() || snap.nodes.any { node ->
                        node.displayLabel.contains(expectedText, ignoreCase = true)
                    }
                    if (snap.screenHash != previousHash && textMatched) {
                        return@withTimeoutOrNull true
                    }
                }
                withTimeoutOrNull(350L) {
                    uiEvents.firstOrNull()
                }
            }
            false
        }
        return changed == true
    }
}
