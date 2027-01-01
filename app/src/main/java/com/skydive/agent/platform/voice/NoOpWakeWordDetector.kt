package com.skydive.agent.platform.voice

import com.skydive.agent.domain.service.WakeWordDetector
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * SkyDive intentionally does NOT perform always-on background microphone listening.
 * This class provides the clean DI seam for teams adding an opt-in, on-device
 * wake-word SDK (e.g., Picovoice Porcupine or a local TFLite keyword model) with
 * explicit foreground microphone service consent.
 */
@Singleton
class NoOpWakeWordDetector @Inject constructor() : WakeWordDetector {
    override val isSupported: Boolean = false
    private val _isRunning = MutableStateFlow(false)
    override val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    override fun start(onWakeWordDetected: () -> Unit) {
        _isRunning.value = false
    }

    override fun stop() {
        _isRunning.value = false
    }
}
