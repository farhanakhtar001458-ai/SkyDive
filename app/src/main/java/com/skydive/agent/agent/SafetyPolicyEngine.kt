package com.skydive.agent.agent

import com.skydive.agent.data.security.SensitiveContentRedactor
import com.skydive.agent.domain.model.ActionType
import com.skydive.agent.domain.model.AgentAction
import com.skydive.agent.domain.model.RiskLevel
import com.skydive.agent.domain.model.ScreenSnapshot
import com.skydive.agent.domain.model.UserSettings
import javax.inject.Inject
import javax.inject.Singleton

sealed interface SafetyDecision {
    data object Allow : SafetyDecision
    data class RequireConfirmation(
        val title: String,
        val summary: String,
        val reason: String,
        val riskLevel: RiskLevel
    ) : SafetyDecision
    data class Block(val reason: String) : SafetyDecision
}

/**
 * Deterministic defense-in-depth policy engine that validates every AgentAction
 * regardless of what the LLM chose.
 */
@Singleton
class SafetyPolicyEngine @Inject constructor() {

    fun evaluate(
        action: AgentAction,
        snapshot: ScreenSnapshot?,
        settings: UserSettings
    ): SafetyDecision {
        // Explicit LLM confirmation tool always triggers dialog
        if (action.type == ActionType.ASK_CONFIRMATION) {
            return SafetyDecision.RequireConfirmation(
                title = "Confirm Action",
                summary = action.confirmationSummary ?: action.explanation,
                reason = action.explanation,
                riskLevel = action.riskLevel
            )
        }

        // Read-only, wait, navigation, and result reporting actions are always safe
        if (action.type in SAFE_READ_NAV_ACTIONS) {
            return SafetyDecision.Allow
        }

        // Block typing into password / OTP / security credential fields unconditionally
        if (action.type == ActionType.TYPE_TEXT && snapshot != null) {
            val targetNode = action.nodeId?.let { id -> snapshot.nodes.firstOrNull { it.id == id } }
                ?: snapshot.nodes.firstOrNull {
                    !action.targetText.isNullOrBlank() &&
                        it.displayLabel.contains(action.targetText, ignoreCase = true)
                }
            if (targetNode != null && (
                    targetNode.isPassword ||
                        SensitiveContentRedactor.looksLikeSensitiveField(
                            targetNode.text,
                            targetNode.viewId,
                            targetNode.contentDescription
                        )
                    )
            ) {
                return SafetyDecision.Block(
                    "For your security, SkyDive cannot enter passwords, OTPs, or payment details automatically. Please enter them directly."
                )
            }
        }

        // Sensitive app protection (banking, UPI, wallets, password managers, billing)
        val targetPackage = snapshot?.packageName.orEmpty()
        if (settings.requireConfirmationForSensitiveApps &&
            targetPackage.isNotBlank() &&
            SensitiveContentRedactor.isSensitivePackage(targetPackage)
        ) {
            return SafetyDecision.RequireConfirmation(
                title = "Sensitive App Guard",
                summary = action.explanation,
                reason = "This action interacts with ${snapshot?.appLabel ?: targetPackage}, which looks like a financial or credential app.",
                riskLevel = RiskLevel.HIGH
            )
        }

        // Check click targets & submit flags against sensitive action keywords (EN + HI/Hinglish)
        if (action.type == ActionType.CLICK_ELEMENT) {
            val nodeLabel = action.nodeId
                ?.let { id -> snapshot?.nodes?.firstOrNull { it.id == id }?.displayLabel }
                .orEmpty()
            val combined = "${action.targetText.orEmpty()} ${action.contentDescription.orEmpty()} $nodeLabel ${action.explanation}".lowercase()

            val highRiskHit = HIGH_RISK_KEYWORDS.firstOrNull { wordMatches(combined, it) }
            if (highRiskHit != null) {
                return SafetyDecision.RequireConfirmation(
                    title = "Approval Required",
                    summary = action.explanation,
                    reason = "Detected sensitive action keyword: \"$highRiskHit\".",
                    riskLevel = RiskLevel.HIGH
                )
            }

            val medRiskHit = MEDIUM_RISK_KEYWORDS.firstOrNull { wordMatches(combined, it) }
            if (medRiskHit != null) {
                return SafetyDecision.RequireConfirmation(
                    title = "Confirm Before Continuing",
                    summary = action.explanation,
                    reason = "Detected sensitive control: \"$medRiskHit\".",
                    riskLevel = RiskLevel.MEDIUM
                )
            }
        }

        if (action.type == ActionType.TYPE_TEXT && action.submit) {
            val combined = action.explanation.lowercase()
            val formSubmit = FORM_SUBMIT_HINTS.any { combined.contains(it) }
            if (formSubmit) {
                return SafetyDecision.RequireConfirmation(
                    title = "Confirm Form Submission",
                    summary = "Submit text: \"${action.textToType?.take(60).orEmpty()}\"",
                    reason = "Submitting a form can trigger external actions.",
                    riskLevel = RiskLevel.MEDIUM
                )
            }
        }

        return SafetyDecision.Allow
    }

    private fun wordMatches(haystack: String, keyword: String): Boolean {
        return if (keyword.contains(' ')) {
            haystack.contains(keyword)
        } else {
            Regex("""\b${Regex.escape(keyword)}\b""").containsMatchIn(haystack)
        }
    }

    companion object {
        private val SAFE_READ_NAV_ACTIONS = setOf(
            ActionType.OPEN_APP,
            ActionType.READ_SCREEN,
            ActionType.SCROLL_SCREEN,
            ActionType.GO_BACK,
            ActionType.GO_HOME,
            ActionType.OPEN_RECENTS,
            ActionType.WAIT_FOR_UI,
            ActionType.REPORT_RESULT
        )

        private val HIGH_RISK_KEYWORDS = listOf(
            "pay", "pay now", "purchase", "buy", "buy now", "checkout", "place order",
            "transfer", "delete", "delete all", "remove account", "uninstall",
            "khareedo", "delete karo", "payment", "हटाएं", "भुगतान"
        )

        private val MEDIUM_RISK_KEYWORDS = listOf(
            "send", "submit", "post", "publish", "order", "confirm", "remove", "reset",
            "bhejo", "भेजें"
        )

        private val FORM_SUBMIT_HINTS = listOf(
            "send message", "submit form", "checkout", "post comment", "publish", "confirm order"
        )
    }
}
