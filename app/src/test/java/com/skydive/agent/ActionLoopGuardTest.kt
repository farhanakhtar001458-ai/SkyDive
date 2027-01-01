package com.skydive.agent.agent

import com.skydive.agent.domain.model.ActionType
import com.skydive.agent.domain.model.AgentAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ActionLoopGuardTest {

    @Test
    fun `blocks repeated failed action on identical screen`() {
        val guard = ActionLoopGuard(maxIdenticalFailures = 2, maxConsecutiveRepeats = 3)
        val action = AgentAction(ActionType.CLICK_ELEMENT, "Tap search", nodeId = 4, targetText = "Search")

        assertEquals(LoopCheckResult.Allowed, guard.checkAllowed(action, "hashA"))
        guard.recordOutcome(action, "hashA", succeeded = false, screenChanged = false)
        assertEquals(LoopCheckResult.Allowed, guard.checkAllowed(action, "hashA"))
        guard.recordOutcome(action, "hashA", succeeded = false, screenChanged = false)
        assertTrue(guard.checkAllowed(action, "hashA") is LoopCheckResult.Blocked)
    }

    @Test
    fun `resets failure count when screen changes`() {
        val guard = ActionLoopGuard(maxIdenticalFailures = 2)
        val action = AgentAction(ActionType.CLICK_ELEMENT, "Tap item", nodeId = 2)

        guard.recordOutcome(action, "hashA", succeeded = false, screenChanged = false)
        guard.recordOutcome(action, "hashB", succeeded = true, screenChanged = true)
        assertEquals(LoopCheckResult.Allowed, guard.checkAllowed(action, "hashA"))
    }

    @Test
    fun `blocks stagnant consecutive repeat loop`() {
        val guard = ActionLoopGuard(maxIdenticalFailures = 5, maxConsecutiveRepeats = 3)
        val action = AgentAction(ActionType.SCROLL_SCREEN, "Scroll down")

        guard.recordOutcome(action, "same", succeeded = true, screenChanged = false)
        guard.recordOutcome(action, "same", succeeded = true, screenChanged = false)
        guard.recordOutcome(action, "same", succeeded = true, screenChanged = false)
        assertTrue(guard.checkAllowed(action, "same") is LoopCheckResult.Blocked)
    }

    @Test
    fun `always allows report result and confirmation`() {
        val guard = ActionLoopGuard(maxIdenticalFailures = 1, maxConsecutiveRepeats = 1)
        val report = AgentAction(ActionType.REPORT_RESULT, "Done")
        assertEquals(LoopCheckResult.Allowed, guard.checkAllowed(report, "same"))
    }
}
