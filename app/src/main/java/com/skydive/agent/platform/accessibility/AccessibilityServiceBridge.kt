package com.skydive.agent.platform.accessibility

import com.skydive.agent.domain.model.ActionExecutionResult
import com.skydive.agent.domain.model.AgentAction
import com.skydive.agent.domain.model.ScreenSnapshot
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Process-local bridge connecting the Android-managed SkyDiveAccessibilityService
 * to Hilt-injected domain controllers without holding static Context leaks.
 */
object AccessibilityServiceBridge {

    @Volatile
    private var serviceRef: SkyDiveAccessibilityService? = null

    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    private val _uiEvents = MutableSharedFlow<Long>(extraBufferCapacity = 32)
    val uiEvents: SharedFlow<Long> = _uiEvents.asSharedFlow()

    fun attach(service: SkyDiveAccessibilityService) {
        serviceRef = service
        _isConnected.value = true
    }

    fun detach(service: SkyDiveAccessibilityService) {
        if (serviceRef === service) {
            serviceRef = null
            _isConnected.value = false
        }
    }

    fun notifyUiEvent(timestampMs: Long) {
        _uiEvents.tryEmit(timestampMs)
    }

    fun captureSnapshot(): ScreenSnapshot? = serviceRef?.captureCurrentSnapshot()

    suspend fun execute(action: AgentAction, snapshot: ScreenSnapshot?): ActionExecutionResult {
        val svc = serviceRef ?: return ActionExecutionResult(
            success = false,
            message = "Accessibility service is disabled. Enable SkyDive UI Assistant in Android Settings.",
            errorCode = "ACCESSIBILITY_DISABLED"
        )
        return svc.performAgentAction(action, snapshot)
    }
}
