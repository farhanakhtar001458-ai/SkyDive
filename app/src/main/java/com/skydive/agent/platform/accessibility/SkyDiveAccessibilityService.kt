package com.skydive.agent.platform.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Build
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.skydive.agent.data.security.SafeLog
import com.skydive.agent.domain.model.ActionExecutionResult
import com.skydive.agent.domain.model.ActionType
import com.skydive.agent.domain.model.AgentAction
import com.skydive.agent.domain.model.ScreenSnapshot
import com.skydive.agent.domain.model.ScrollDirection
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * SkyDive's user-authorized AccessibilityService.
 * Strictly passive until the user explicitly launches a task inside SkyDive.
 */
class SkyDiveAccessibilityService : AccessibilityService() {

    private var lastExtractedNodes: Map<Int, AccessibilityNodeInfo> = emptyMap()
    private var lastPackageName: String = ""
    private var lastWindowTitle: String = ""

    override fun onServiceConnected() {
        super.onServiceConnected()
        AccessibilityServiceBridge.attach(this)
        SafeLog.i("A11y", "SkyDive AccessibilityService connected.")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString().orEmpty()
        if (pkg.isNotBlank()) lastPackageName = pkg
        val textTitle = event.text?.firstOrNull()?.toString().orEmpty()
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && textTitle.isNotBlank()) {
            lastWindowTitle = textTitle.take(80)
        }
        AccessibilityServiceBridge.notifyUiEvent(System.currentTimeMillis())
    }

    override fun onInterrupt() {
        SafeLog.i("A11y", "AccessibilityService interrupted.")
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        lastExtractedNodes = emptyMap()
        AccessibilityServiceBridge.detach(this)
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        lastExtractedNodes = emptyMap()
        AccessibilityServiceBridge.detach(this)
        super.onDestroy()
    }

    fun captureCurrentSnapshot(): ScreenSnapshot? {
        val root = try {
            rootInActiveWindow
        } catch (t: Throwable) {
            SafeLog.w("A11y", "rootInActiveWindow failed: ${t.javaClass.simpleName}")
            null
        } ?: return null

        val pkg = root.packageName?.toString()?.takeIf { it.isNotBlank() } ?: lastPackageName
        val appLabel = resolveAppLabel(pkg)
        val dm = resources.displayMetrics
        val extracted = AccessibilityNodeExtractor.extract(
            root = root,
            packageName = pkg,
            appLabel = appLabel,
            windowTitle = lastWindowTitle,
            screenWidth = dm.widthPixels,
            screenHeight = dm.heightPixels
        ) ?: return null

        lastExtractedNodes = extracted.liveNodes
        return extracted.snapshot
    }

    suspend fun performAgentAction(
        action: AgentAction,
        snapshot: ScreenSnapshot?
    ): ActionExecutionResult {
        return when (action.type) {
            ActionType.READ_SCREEN -> {
                val snap = captureCurrentSnapshot()
                if (snap != null) {
                    ActionExecutionResult(true, "Read ${snap.nodes.size} elements on ${snap.appLabel}.")
                } else {
                    ActionExecutionResult(false, "Unable to read the active window.", errorCode = "SCREEN_UNREADABLE")
                }
            }
            ActionType.CLICK_ELEMENT -> performClick(action, snapshot)
            ActionType.SCROLL_SCREEN -> performScroll(action, snapshot)
            ActionType.TYPE_TEXT -> performTypeText(action, snapshot)
            ActionType.GO_BACK -> performGlobalNav(GLOBAL_ACTION_BACK, "Navigated back.")
            ActionType.GO_HOME -> performGlobalNav(GLOBAL_ACTION_HOME, "Returned to home screen.")
            ActionType.OPEN_RECENTS -> performGlobalNav(GLOBAL_ACTION_RECENTS, "Opened recent apps.")
            else -> ActionExecutionResult(false, "Unsupported direct accessibility action: ${action.type}")
        }
    }

    private suspend fun performClick(
        action: AgentAction,
        snapshot: ScreenSnapshot?
    ): ActionExecutionResult {
        val targetNode = resolveNode(action.nodeId, action.targetText, action.contentDescription)
        if (targetNode != null) {
            val clickable = findClickableAncestor(targetNode)
            if (clickable != null && clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                return ActionExecutionResult(true, "Tapped '${action.targetText ?: action.explanation}'.")
            }
            val rect = android.graphics.Rect()
            targetNode.getBoundsInScreen(rect)
            if (rect.width() > 0 && rect.height() > 0) {
                val tapped = dispatchTapGesture(rect.exactCenterX(), rect.exactCenterY())
                return if (tapped) {
                    ActionExecutionResult(true, "Tapped element via gesture.")
                } else {
                    ActionExecutionResult(false, "Gesture tap was cancelled or blocked.", errorCode = "GESTURE_FAILED")
                }
            }
        }

        val x = action.x
        val y = action.y
        if (x != null && y != null && snapshot != null) {
            val safeX = x.coerceIn(1f, snapshot.screenWidth.toFloat() - 1f)
            val safeY = y.coerceIn(1f, snapshot.screenHeight.toFloat() - 1f)
            val tapped = dispatchTapGesture(safeX, safeY)
            return if (tapped) {
                ActionExecutionResult(true, "Tapped coordinates (${safeX.toInt()}, ${safeY.toInt()}).")
            } else {
                ActionExecutionResult(false, "Coordinate tap gesture failed.", errorCode = "GESTURE_FAILED")
            }
        }

        return ActionExecutionResult(
            success = false,
            message = "Target element was not accessible on the current screen.",
            errorCode = "ELEMENT_NOT_ACCESSIBLE"
        )
    }

    private suspend fun performScroll(
        action: AgentAction,
        snapshot: ScreenSnapshot?
    ): ActionExecutionResult {
        val target = action.nodeId?.let { lastExtractedNodes[it] } ?: findFirstScrollable(rootInActiveWindow)
        if (target != null) {
            val scrollAction = when (action.scrollDirection) {
                ScrollDirection.DOWN, ScrollDirection.RIGHT -> AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
                ScrollDirection.UP, ScrollDirection.LEFT -> AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
            }
            if (target.performAction(scrollAction)) {
                return ActionExecutionResult(true, "Scrolled ${action.scrollDirection.name.lowercase()}.")
            }
        }

        val dm = resources.displayMetrics
        val w = (snapshot?.screenWidth ?: dm.widthPixels).toFloat()
        val h = (snapshot?.screenHeight ?: dm.heightPixels).toFloat()
        val (x1, y1, x2, y2) = when (action.scrollDirection) {
            ScrollDirection.DOWN -> listOf(w * 0.5f, h * 0.72f, w * 0.5f, h * 0.28f)
            ScrollDirection.UP -> listOf(w * 0.5f, h * 0.28f, w * 0.5f, h * 0.72f)
            ScrollDirection.RIGHT -> listOf(w * 0.80f, h * 0.50f, w * 0.20f, h * 0.50f)
            ScrollDirection.LEFT -> listOf(w * 0.20f, h * 0.50f, w * 0.80f, h * 0.50f)
        }
        val ok = dispatchSwipeGesture(x1, y1, x2, y2)
        return if (ok) {
            ActionExecutionResult(true, "Swiped ${action.scrollDirection.name.lowercase()}.")
        } else {
            ActionExecutionResult(false, "Unable to scroll this screen.", errorCode = "SCROLL_FAILED")
        }
    }

    private fun performTypeText(
        action: AgentAction,
        snapshot: ScreenSnapshot?
    ): ActionExecutionResult {
        val text = action.textToType ?: return ActionExecutionResult(false, "No text provided to enter.")
        val target = resolveNode(action.nodeId, action.targetText, action.contentDescription)
            ?: findFirstEditable(rootInActiveWindow)
            ?: return ActionExecutionResult(
                false,
                "No editable text field found on screen.",
                errorCode = "ELEMENT_NOT_ACCESSIBLE"
            )

        if (target.isPassword) {
            return ActionExecutionResult(
                false,
                "Refused to type into a password field for your security. Please enter it directly.",
                errorCode = "PASSWORD_FIELD_BLOCKED"
            )
        }

        target.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        target.performAction(AccessibilityNodeInfo.ACTION_CLICK)

        val newText = if (action.clearExisting || target.text.isNullOrBlank()) {
            text
        } else {
            text // ACTION_SET_TEXT replaces text predictably
        }
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, newText)
        }
        val setOk = target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        if (!setOk) {
            return ActionExecutionResult(false, "Could not enter text into target field.", errorCode = "TYPE_FAILED")
        }

        if (action.submit && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            target.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
        }
        return ActionExecutionResult(true, "Entered text into field.")
    }

    private fun performGlobalNav(globalAction: Int, successMsg: String): ActionExecutionResult {
        val ok = performGlobalAction(globalAction)
        return if (ok) {
            ActionExecutionResult(true, successMsg)
        } else {
            ActionExecutionResult(false, "System navigation action failed.", errorCode = "NAV_FAILED")
        }
    }

    private fun resolveNode(
        nodeId: Int?,
        targetText: String?,
        contentDesc: String?
    ): AccessibilityNodeInfo? {
        if (nodeId != null) {
            lastExtractedNodes[nodeId]?.let { return it }
        }
        val root = rootInActiveWindow ?: return null
        if (!targetText.isNullOrBlank()) {
            root.findAccessibilityNodeInfosByText(targetText)?.firstOrNull { it.isVisibleToUser }
                ?.let { return it }
        }
        if (!contentDesc.isNullOrBlank()) {
            findByContentDescription(root, contentDesc)?.let { return it }
        }
        return null
    }

    private fun findByContentDescription(node: AccessibilityNodeInfo?, query: String): AccessibilityNodeInfo? {
        if (node == null) return null
        val desc = node.contentDescription?.toString().orEmpty()
        if (desc.contains(query, ignoreCase = true) && node.isVisibleToUser) return node
        for (i in 0 until node.childCount) {
            findByContentDescription(node.getChild(i), query)?.let { return it }
        }
        return null
    }

    private fun findClickableAncestor(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var current: AccessibilityNodeInfo? = node
        var depth = 0
        while (current != null && depth < 6) {
            if (current.isClickable && current.isEnabled) return current
            current = current.parent
            depth++
        }
        return null
    }

    private fun findFirstScrollable(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.isScrollable && node.isVisibleToUser) return node
        for (i in 0 until node.childCount) {
            findFirstScrollable(node.getChild(i))?.let { return it }
        }
        return null
    }

    private fun findFirstEditable(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.isEditable && node.isVisibleToUser && !node.isPassword) return node
        for (i in 0 until node.childCount) {
            findFirstEditable(node.getChild(i))?.let { return it }
        }
        return null
    }

    private suspend fun dispatchTapGesture(x: Float, y: Float): Boolean =
        suspendCancellableCoroutine { cont ->
            val path = Path().apply { moveTo(x, y) }
            val stroke = GestureDescription.StrokeDescription(path, 0L, 65L)
            val gesture = GestureDescription.Builder().addStroke(stroke).build()
            val dispatched = dispatchGesture(gesture, object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    if (cont.isActive) cont.resume(true)
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    if (cont.isActive) cont.resume(false)
                }
            }, null)
            if (!dispatched && cont.isActive) cont.resume(false)
        }

    private suspend fun dispatchSwipeGesture(
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float
    ): Boolean = suspendCancellableCoroutine { cont ->
        val path = Path().apply {
            moveTo(x1, y1)
            lineTo(x2, y2)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 320L)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        val dispatched = dispatchGesture(gesture, object : GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) {
                if (cont.isActive) cont.resume(true)
            }

            override fun onCancelled(gestureDescription: GestureDescription?) {
                if (cont.isActive) cont.resume(false)
            }
        }, null)
        if (!dispatched && cont.isActive) cont.resume(false)
    }

    private fun resolveAppLabel(packageName: String): String {
        if (packageName.isBlank()) return "Unknown"
        return try {
            val info = packageManager.getApplicationInfo(packageName, 0)
            packageManager.getApplicationLabel(info).toString()
        } catch (_: Throwable) {
            packageName.substringAfterLast('.')
        }
    }
}
