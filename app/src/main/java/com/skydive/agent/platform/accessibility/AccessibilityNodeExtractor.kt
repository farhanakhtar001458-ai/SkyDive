package com.skydive.agent.platform.accessibility

import android.view.accessibility.AccessibilityNodeInfo
import com.skydive.agent.data.security.SensitiveContentRedactor
import com.skydive.agent.domain.model.ScreenSnapshot
import com.skydive.agent.domain.model.UiNodeSnapshot
import java.security.MessageDigest

data class ExtractedTree(
    val snapshot: ScreenSnapshot,
    val liveNodes: Map<Int, AccessibilityNodeInfo>
)

/**
 * Converts an Android AccessibilityNodeInfo hierarchy into a compact, redacted ScreenSnapshot
 * suitable for LLM reasoning and UI-change verification.
 */
object AccessibilityNodeExtractor {

    const val MAX_NODES = 160
    const val MAX_DEPTH = 32

    fun extract(
        root: AccessibilityNodeInfo?,
        packageName: String,
        appLabel: String,
        windowTitle: String,
        screenWidth: Int,
        screenHeight: Int,
        nowMs: Long = System.currentTimeMillis()
    ): ExtractedTree? {
        if (root == null) return null
        val isSensitiveApp = SensitiveContentRedactor.isSensitivePackage(packageName)
        val collected = mutableListOf<UiNodeSnapshot>()
        val nodeMap = LinkedHashMap<Int, AccessibilityNodeInfo>()
        var truncated = false
        val rect = android.graphics.Rect()

        fun traverse(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || depth > MAX_DEPTH) return
            if (collected.size >= MAX_NODES) {
                truncated = true
                return
            }
            if (!node.isVisibleToUser) return

            node.getBoundsInScreen(rect)
            val hasValidBounds = rect.width() > 0 && rect.height() > 0 &&
                rect.bottom >= 0 && rect.right >= 0 &&
                rect.top <= screenHeight && rect.left <= screenWidth

            val isPassword = node.isPassword
            val rawText = node.text?.toString()?.trim().orEmpty()
            val rawDesc = node.contentDescription?.toString()?.trim().orEmpty()
            val viewId = node.viewIdResourceName?.trim().orEmpty()
            val isInteractive = node.isClickable || node.isEditable || node.isScrollable ||
                node.isCheckable || node.isFocusable

            val looksSensitiveField = isPassword ||
                SensitiveContentRedactor.looksLikeSensitiveField(rawText, viewId, rawDesc)

            val shouldInclude = hasValidBounds && (
                isInteractive || rawText.isNotEmpty() || rawDesc.isNotEmpty()
                )

            if (shouldInclude) {
                val safeText = when {
                    isPassword -> "[REDACTED_PASSWORD]"
                    isSensitiveApp && node.isEditable && rawText.isNotEmpty() -> "[REDACTED_INPUT]"
                    looksSensitiveField && rawText.isNotEmpty() && rawText.any(Char::isDigit) -> "[REDACTED_SENSITIVE]"
                    else -> SensitiveContentRedactor.redact(rawText).take(160)
                }
                val safeDesc = if (isPassword) {
                    "[REDACTED_PASSWORD]"
                } else {
                    SensitiveContentRedactor.redact(rawDesc).take(160)
                }

                val id = collected.size
                collected.add(
                    UiNodeSnapshot(
                        id = id,
                        className = node.className?.toString().orEmpty(),
                        text = safeText,
                        contentDescription = safeDesc,
                        viewId = viewId,
                        boundsLeft = rect.left,
                        boundsTop = rect.top,
                        boundsRight = rect.right,
                        boundsBottom = rect.bottom,
                        isClickable = node.isClickable,
                        isEditable = node.isEditable,
                        isScrollable = node.isScrollable,
                        isCheckable = node.isCheckable,
                        isChecked = if (android.os.Build.VERSION.SDK_INT >= 36) {
                            node.checked == AccessibilityNodeInfo.CHECKED_STATE_TRUE
                        } else {
                            @Suppress("DEPRECATION")
                            node.isChecked
                        },
                        isEnabled = node.isEnabled,
                        isFocused = node.isFocused,
                        isPassword = isPassword
                    )
                )
                nodeMap[id] = node
            }

            val childCount = node.childCount
            for (i in 0 until childCount) {
                if (collected.size >= MAX_NODES) {
                    truncated = true
                    break
                }
                traverse(node.getChild(i), depth + 1)
            }
        }

        traverse(root, 0)

        val hash = computeScreenHash(packageName, windowTitle, collected)
        return ExtractedTree(
            snapshot = ScreenSnapshot(
                packageName = packageName,
                appLabel = appLabel.ifBlank { packageName },
                windowTitle = windowTitle,
                nodes = collected,
                screenHash = hash,
                capturedAtMs = nowMs,
                isSensitiveApp = isSensitiveApp,
                screenWidth = screenWidth,
                screenHeight = screenHeight,
                isTruncated = truncated
            ),
            liveNodes = nodeMap
        )
    }

    fun computeScreenHash(
        packageName: String,
        windowTitle: String,
        nodes: List<UiNodeSnapshot>
    ): String {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(packageName.toByteArray())
        digest.update(0)
        digest.update(windowTitle.toByteArray())
        for (n in nodes) {
            val row = "${n.className}|${n.displayLabel}|${n.viewId}|${n.isChecked}|${n.isEnabled}|${n.boundsLeft / 16},${n.boundsTop / 16}\n"
            digest.update(row.toByteArray())
        }
        return digest.digest().joinToString("") { "%02x".format(it) }.take(16)
    }
}
