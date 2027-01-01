package com.skydive.agent.agent

import com.skydive.agent.domain.model.ActionType
import com.skydive.agent.domain.model.AgentAction

/**
 * Prevents the agent from blindly repeating failed actions or getting stuck in UI loops.
 */
class ActionLoopGuard(
    private val maxIdenticalFailures: Int = 2,
    private val maxConsecutiveRepeats: Int = 3
) {
    private val failureCounts = mutableMapOf<String, Int>()
    private val recentSignatures = ArrayDeque<String>()

    fun checkAllowed(action: AgentAction, screenHash: String): LoopCheckResult {
        if (action.type == ActionType.REPORT_RESULT ||
            action.type == ActionType.ASK_CONFIRMATION ||
            action.type == ActionType.WAIT_FOR_UI
        ) {
            return LoopCheckResult.Allowed
        }

        val key = "${action.signature()}@$screenHash"
        val prevFails = failureCounts[key] ?: 0
        if (prevFails >= maxIdenticalFailures) {
            return LoopCheckResult.Blocked(
                "Blocked repeated failed action (${action.type.name}) on unchanged screen."
            )
        }

        if (recentSignatures.size >= maxConsecutiveRepeats &&
            recentSignatures.all { it == key }
        ) {
            return LoopCheckResult.Blocked(
                "Stopped loop: ${action.type.name} was repeated $maxConsecutiveRepeats times with no progress."
            )
        }

        return LoopCheckResult.Allowed
    }

    fun recordOutcome(action: AgentAction, screenHash: String, succeeded: Boolean, screenChanged: Boolean) {
        val key = "${action.signature()}@$screenHash"
        recentSignatures.addLast(key)
        while (recentSignatures.size > maxConsecutiveRepeats) {
            recentSignatures.removeFirst()
        }

        if (!succeeded || (action.type == ActionType.CLICK_ELEMENT && !screenChanged)) {
            failureCounts[key] = (failureCounts[key] ?: 0) + 1
        } else if (screenChanged) {
            failureCounts.clear()
        }
    }

    fun reset() {
        failureCounts.clear()
        recentSignatures.clear()
    }
}

sealed interface LoopCheckResult {
    data object Allowed : LoopCheckResult
    data class Blocked(val reason: String) : LoopCheckResult
}
