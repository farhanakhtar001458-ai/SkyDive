package com.skydive.agent.agent

import com.skydive.agent.domain.model.ActionType
import com.skydive.agent.domain.model.RiskLevel
import com.skydive.agent.domain.model.ScrollDirection
import com.skydive.agent.domain.model.TaskStatus
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentToolDefinitionsTest {

    @Test
    fun `parses every tool schema accurately`() {
        val clickArgs = buildJsonObject {
            put("explanation", "Open video result")
            put("nodeId", 7)
            put("targetText", "SkyDive Demo")
        }
        val click = AgentToolDefinitions.parseAction("CLICK_ELEMENT", clickArgs)!!
        assertEquals(ActionType.CLICK_ELEMENT, click.type)
        assertEquals(7, click.nodeId)
        assertEquals("SkyDive Demo", click.targetText)

        val scrollArgs = buildJsonObject {
            put("explanation", "Scroll up")
            put("direction", "UP")
        }
        val scroll = AgentToolDefinitions.parseAction("SCROLL_SCREEN", scrollArgs)!!
        assertEquals(ScrollDirection.UP, scroll.scrollDirection)

        val confirmArgs = buildJsonObject {
            put("explanation", "Confirm delete")
            put("confirmationSummary", "Delete draft note")
            put("riskLevel", "HIGH")
        }
        val confirm = AgentToolDefinitions.parseAction("ASK_CONFIRMATION", confirmArgs)!!
        assertEquals(RiskLevel.HIGH, confirm.riskLevel)

        val resultArgs = buildJsonObject {
            put("explanation", "Task finished")
            put("status", "COMPLETED")
            put("spokenResponse", "All done!")
        }
        val result = AgentToolDefinitions.parseAction("REPORT_RESULT", resultArgs)!!
        assertEquals(TaskStatus.COMPLETED, result.resultStatus)
        assertEquals("All done!", result.spokenResponse)
    }

    @Test
    fun `returns null for unknown tool and clamps timeout`() {
        assertNull(AgentToolDefinitions.parseAction("UNKNOWN_MAGIC", buildJsonObject {}))
        val wait = AgentToolDefinitions.parseAction("WAIT_FOR_UI", buildJsonObject {
            put("explanation", "Wait")
            put("timeoutMs", 999999)
        })!!
        assertEquals(6000L, wait.timeoutMs)
        assertTrue(AgentToolDefinitions.allSpecs.size == 11)
    }
}
