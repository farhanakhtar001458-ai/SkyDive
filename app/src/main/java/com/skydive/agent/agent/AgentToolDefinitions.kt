package com.skydive.agent.agent

import com.skydive.agent.domain.model.ActionType
import com.skydive.agent.domain.model.AgentAction
import com.skydive.agent.domain.model.RiskLevel
import com.skydive.agent.domain.model.ScrollDirection
import com.skydive.agent.domain.model.TaskStatus
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

data class ToolSpec(
    val name: String,
    val description: String,
    val parametersJson: JsonObject
)

/**
 * Single source of truth for structured agent tools across Gemini and OpenAI-compatible providers.
 */
object AgentToolDefinitions {

    val allSpecs: List<ToolSpec> = listOf(
        ToolSpec(
            name = ActionType.OPEN_APP.name,
            description = "Launch an installed Android app or a specific Android Settings section.",
            parametersJson = obj(
                "explanation" to str("Short user-facing reason for this action."),
                "appName" to str("App name such as YouTube, Settings, Chrome, Maps."),
                "packageName" to str("Exact Android package name if known."),
                "settingsSection" to str("Optional settings screen: wifi, bluetooth, display, sound, battery, apps, accessibility, storage, location, security.")
            ).withRequired("explanation")
        ),
        ToolSpec(
            name = ActionType.READ_SCREEN.name,
            description = "Re-read the current screen's visible text and interactive accessibility nodes.",
            parametersJson = obj(
                "explanation" to str("Short user-facing reason for reading the screen.")
            ).withRequired("explanation")
        ),
        ToolSpec(
            name = ActionType.CLICK_ELEMENT.name,
            description = "Tap a UI element using its nodeId from the latest screen snapshot (preferred), or text/contentDescription, or x/y coordinates.",
            parametersJson = obj(
                "explanation" to str("Short user-facing reason for tapping this element."),
                "nodeId" to integer("Index from the ELEMENTS list in the current snapshot."),
                "targetText" to str("Visible text of the button or item to click."),
                "contentDescription" to str("Accessibility content description fallback."),
                "x" to num("Optional X coordinate fallback in pixels."),
                "y" to num("Optional Y coordinate fallback in pixels.")
            ).withRequired("explanation")
        ),
        ToolSpec(
            name = ActionType.SCROLL_SCREEN.name,
            description = "Scroll the current screen or a scrollable container.",
            parametersJson = obj(
                "explanation" to str("Short user-facing reason for scrolling."),
                "direction" to enumStr("Scroll direction", listOf("DOWN", "UP", "LEFT", "RIGHT")),
                "nodeId" to integer("Optional scrollable container nodeId.")
            ).withRequired("explanation", "direction")
        ),
        ToolSpec(
            name = ActionType.TYPE_TEXT.name,
            description = "Type text into an editable field (search box, form field). Never use for passwords or OTPs.",
            parametersJson = obj(
                "explanation" to str("Short user-facing reason for typing text."),
                "nodeId" to integer("Editable nodeId from the ELEMENTS list."),
                "targetText" to str("Label/hint of the text field if nodeId is unavailable."),
                "text" to str("Text to enter."),
                "clearExisting" to bool("Whether to replace existing text."),
                "submit" to bool("Whether to trigger IME submit/search after entering text.")
            ).withRequired("explanation", "text")
        ),
        ToolSpec(
            name = ActionType.GO_BACK.name,
            description = "Navigate back using Android's global back action.",
            parametersJson = obj(
                "explanation" to str("Short user-facing reason for going back.")
            ).withRequired("explanation")
        ),
        ToolSpec(
            name = ActionType.GO_HOME.name,
            description = "Return to the Android home screen.",
            parametersJson = obj(
                "explanation" to str("Short user-facing reason for going home.")
            ).withRequired("explanation")
        ),
        ToolSpec(
            name = ActionType.OPEN_RECENTS.name,
            description = "Open the Android recent apps switcher.",
            parametersJson = obj(
                "explanation" to str("Short user-facing reason for opening recents.")
            ).withRequired("explanation")
        ),
        ToolSpec(
            name = ActionType.WAIT_FOR_UI.name,
            description = "Wait briefly for UI loading or screen transition.",
            parametersJson = obj(
                "explanation" to str("Short user-facing reason for waiting."),
                "timeoutMs" to integer("Wait duration in milliseconds (500 to 6000)."),
                "expectedText" to str("Optional text expected to appear.")
            ).withRequired("explanation")
        ),
        ToolSpec(
            name = ActionType.ASK_CONFIRMATION.name,
            description = "Ask the user for explicit approval before a sensitive action (sending messages, deleting data, purchases, submitting forms).",
            parametersJson = obj(
                "explanation" to str("Short reason why confirmation is requested."),
                "confirmationSummary" to str("Exact action the user will approve or deny."),
                "riskLevel" to enumStr("Risk level", listOf("LOW", "MEDIUM", "HIGH"))
            ).withRequired("explanation", "confirmationSummary", "riskLevel")
        ),
        ToolSpec(
            name = ActionType.REPORT_RESULT.name,
            description = "Finish the task and report the verified outcome or explanation to the user.",
            parametersJson = obj(
                "explanation" to str("Short summary of what was completed or explained."),
                "status" to enumStr("Final outcome", listOf("COMPLETED", "FAILED")),
                "spokenResponse" to str("Concise friendly response to speak aloud (match user's language: English, Hindi, or Hinglish).")
            ).withRequired("explanation", "status")
        )
    )

    fun parseAction(toolName: String, args: JsonObject): AgentAction? {
        val actionType = ActionType.entries.firstOrNull {
            it.name.equals(toolName.trim(), ignoreCase = true)
        } ?: return null

        val explanation = args.strVal("explanation")
            ?.takeIf { it.isNotBlank() }
            ?: defaultExplanation(actionType)

        val direction = args.strVal("direction")?.let { raw ->
            ScrollDirection.entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
        } ?: ScrollDirection.DOWN

        val riskLevel = args.strVal("riskLevel")?.let { raw ->
            RiskLevel.entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
        } ?: RiskLevel.LOW

        val resultStatus = args.strVal("status")?.let { raw ->
            if (raw.equals("FAILED", ignoreCase = true)) TaskStatus.FAILED else TaskStatus.COMPLETED
        } ?: TaskStatus.COMPLETED

        return AgentAction(
            type = actionType,
            explanation = explanation,
            packageName = args.strVal("packageName")?.takeIf { it.isNotBlank() },
            appName = args.strVal("appName")?.takeIf { it.isNotBlank() },
            settingsSection = args.strVal("settingsSection")?.takeIf { it.isNotBlank() },
            nodeId = args.intVal("nodeId"),
            targetText = args.strVal("targetText")?.takeIf { it.isNotBlank() },
            contentDescription = args.strVal("contentDescription")?.takeIf { it.isNotBlank() },
            x = args.floatVal("x"),
            y = args.floatVal("y"),
            scrollDirection = direction,
            textToType = args.strVal("text"),
            clearExisting = args.boolVal("clearExisting") ?: false,
            submit = args.boolVal("submit") ?: false,
            timeoutMs = (args.longVal("timeoutMs") ?: 2000L).coerceIn(500L, 6000L),
            expectedText = args.strVal("expectedText")?.takeIf { it.isNotBlank() },
            confirmationSummary = args.strVal("confirmationSummary")?.takeIf { it.isNotBlank() },
            riskLevel = riskLevel,
            resultStatus = resultStatus,
            spokenResponse = args.strVal("spokenResponse")?.takeIf { it.isNotBlank() }
        )
    }

    private fun defaultExplanation(type: ActionType): String = when (type) {
        ActionType.OPEN_APP -> "Opening requested app"
        ActionType.READ_SCREEN -> "Reading current screen"
        ActionType.CLICK_ELEMENT -> "Tapping UI element"
        ActionType.SCROLL_SCREEN -> "Scrolling screen"
        ActionType.TYPE_TEXT -> "Entering text"
        ActionType.GO_BACK -> "Navigating back"
        ActionType.GO_HOME -> "Returning to home screen"
        ActionType.OPEN_RECENTS -> "Opening recent apps"
        ActionType.WAIT_FOR_UI -> "Waiting for screen update"
        ActionType.ASK_CONFIRMATION -> "Requesting confirmation"
        ActionType.REPORT_RESULT -> "Reporting final result"
    }

    private fun obj(vararg props: Pair<String, JsonObject>): JsonObject = buildJsonObject {
        put("type", "object")
        put("properties", buildJsonObject {
            props.forEach { (k, v) -> put(k, v) }
        })
    }

    private fun JsonObject.withRequired(vararg required: String): JsonObject = buildJsonObject {
        this@withRequired.forEach { (k, v) -> put(k, v) }
        put("required", buildJsonArray { required.forEach { add(JsonPrimitive(it)) } })
    }

    private fun str(desc: String): JsonObject = buildJsonObject {
        put("type", "string")
        put("description", desc)
    }

    private fun integer(desc: String): JsonObject = buildJsonObject {
        put("type", "integer")
        put("description", desc)
    }

    private fun num(desc: String): JsonObject = buildJsonObject {
        put("type", "number")
        put("description", desc)
    }

    private fun bool(desc: String): JsonObject = buildJsonObject {
        put("type", "boolean")
        put("description", desc)
    }

    private fun enumStr(desc: String, values: List<String>): JsonObject = buildJsonObject {
        put("type", "string")
        put("description", desc)
        put("enum", JsonArray(values.map { JsonPrimitive(it) }))
    }

    private fun JsonObject.strVal(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

    private fun JsonObject.intVal(key: String): Int? =
        (this[key] as? JsonPrimitive)?.intOrNull

    private fun JsonObject.longVal(key: String): Long? =
        (this[key] as? JsonPrimitive)?.longOrNull

    private fun JsonObject.floatVal(key: String): Float? =
        (this[key] as? JsonPrimitive)?.floatOrNull

    private fun JsonObject.boolVal(key: String): Boolean? =
        (this[key] as? JsonPrimitive)?.booleanOrNull
}

/**
 * Helper to avoid unused-import lint issues on JsonElement.
 */
@Suppress("unused")
private fun JsonElement.isPresent(): Boolean = true
