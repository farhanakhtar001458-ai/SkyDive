package com.skydive.agent.agent

import com.skydive.agent.domain.model.ScreenSnapshot
import com.skydive.agent.domain.model.VoiceLanguage

object AgentPromptBuilder {

    fun buildSystemInstruction(language: VoiceLanguage, memorySummary: String): String {
        val langNote = when (language) {
            VoiceLanguage.HINDI -> "Reply to the user in clear natural Hindi (Devanagari) in spokenResponse and explanation."
            VoiceLanguage.HINGLISH, VoiceLanguage.AUTO -> "Understand English, Hindi, and Hinglish seamlessly. Keep spokenResponse concise in the same language style the user used."
            VoiceLanguage.ENGLISH_US -> "Keep spokenResponse concise in clear English."
        }
        val memoryBlock = if (memorySummary.isNotBlank()) {
            "\nRecent task context (user-controlled memory):\n$memorySummary\n"
        } else {
            ""
        }

        return """
You are SkyDive, an Android UI assistant operating strictly through the provided tool calls.
Call EXACTLY ONE tool per turn.

Rules:
1. Keep `explanation` short (one brief user-facing sentence describing the action). Never dump private chain-of-thought.
2. Prefer nodeId from the current ELEMENTS list when clicking or typing.
3. Verify the resulting screen state before claiming completion. Call REPORT_RESULT only when the goal is actually achieved, explained, or genuinely impossible.
4. NEVER repeat a failed action blindly. If an element is missing or a click fails, inspect the screen, scroll, go back, or report the obstacle honestly.
5. NEVER bypass passwords, OTPs, biometrics, captchas, or payment confirmations. If encountered, call REPORT_RESULT asking the user to complete it directly.
6. Before sending a message, deleting data, uninstalling apps, purchasing, transferring money, or submitting a form, call ASK_CONFIRMATION first.
7. If the user asks to explain or read what is on screen, answer using the current ELEMENTS snapshot and call REPORT_RESULT.
8. $langNote
$memoryBlock
        """.trimIndent()
    }

    fun buildStepUserContext(
        goal: String,
        stepNumber: Int,
        maxSteps: Int,
        snapshot: ScreenSnapshot?
    ): String {
        val screenSection = snapshot?.toCompactPromptText()
            ?: "SCREEN UNAVAILABLE (Accessibility service may be disabled or window could not be read)."
        return """
USER GOAL: $goal
STEP: $stepNumber of $maxSteps

CURRENT SCREEN:
$screenSection
        """.trimIndent()
    }
}
