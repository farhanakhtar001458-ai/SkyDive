package com.skydive.agent.agent

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.skydive.agent.data.security.SafeLog
import com.skydive.agent.data.security.SensitiveContentRedactor
import com.skydive.agent.domain.model.ActionExecutionResult
import com.skydive.agent.domain.model.ActionType
import com.skydive.agent.domain.model.AgentAction
import com.skydive.agent.domain.model.ConfirmationRequest
import com.skydive.agent.domain.model.LiveAgentState
import com.skydive.agent.domain.model.LlmProviderType
import com.skydive.agent.domain.model.OrbState
import com.skydive.agent.domain.model.RiskLevel
import com.skydive.agent.domain.model.ScreenSnapshot
import com.skydive.agent.domain.model.StepLogEntry
import com.skydive.agent.domain.model.TaskRecord
import com.skydive.agent.domain.model.TaskStatus
import com.skydive.agent.domain.model.UserSettings
import com.skydive.agent.domain.repository.SecretKey
import com.skydive.agent.domain.repository.SecretStore
import com.skydive.agent.domain.repository.SettingsRepository
import com.skydive.agent.domain.repository.TaskHistoryRepository
import com.skydive.agent.domain.service.AgentConversationMessage
import com.skydive.agent.domain.service.AgentLlmRequest
import com.skydive.agent.domain.service.AgentLlmResult
import com.skydive.agent.domain.service.AppLauncherService
import com.skydive.agent.domain.service.LlmProvider
import com.skydive.agent.domain.service.MessageRole
import com.skydive.agent.domain.service.NetworkStatusProvider
import com.skydive.agent.domain.service.ScreenCaptureProvider
import com.skydive.agent.domain.service.ScreenController
import com.skydive.agent.domain.service.TextToSpeechEngine
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.UUID
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Core autonomous execution engine implementing:
 * Input -> Plan -> Loop Guard -> Safety/Confirmation -> Execute -> Observe/Verify -> Persist -> Speak
 */
@Singleton
class AgentOrchestrator @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val secretStore: SecretStore,
    private val taskHistoryRepository: TaskHistoryRepository,
    private val screenController: ScreenController,
    private val screenCaptureProvider: ScreenCaptureProvider,
    private val appLauncher: AppLauncherService,
    private val ttsEngine: TextToSpeechEngine,
    private val networkStatusProvider: NetworkStatusProvider,
    private val safetyPolicyEngine: SafetyPolicyEngine,
    @Named("gemini") private val geminiProvider: LlmProvider,
    @Named("openai") private val openAiProvider: LlmProvider,
    @Named("local") private val localProvider: LlmProvider
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var activeJob: Job? = null
    private val pauseGate = MutableStateFlow(false)
    private var pendingConfirmDeferred: CompletableDeferred<Boolean>? = null
    private val loopGuard = ActionLoopGuard()

    private val _state = MutableStateFlow(LiveAgentState())
    val state: StateFlow<LiveAgentState> = _state.asStateFlow()

    fun startTask(rawCommand: String) {
        val command = rawCommand.trim()
        if (command.isEmpty()) return

        // Stop any running task cleanly before starting a new one
        stopTaskInternal(recordStopped = true)
        ttsEngine.stop()

        val taskId = UUID.randomUUID().toString()
        val startedAt = System.currentTimeMillis()
        pauseGate.value = false
        loopGuard.reset()

        activeJob = scope.launch {
            val settings = settingsRepository.getSnapshot()
            val provider = selectProvider(settings.providerType)
            val apiKey = resolveApiKey(settings.providerType)

            val taskTitle = command.take(54).replaceFirstChar { it.uppercaseChar() }
            _state.value = LiveAgentState(
                isRunning = true,
                isPaused = false,
                taskId = taskId,
                taskTitle = taskTitle,
                originalCommand = command,
                status = TaskStatus.RUNNING,
                orbState = OrbState.THINKING,
                currentExplanation = "Preparing plan for your request...",
                currentActionLabel = "Initializing",
                currentStep = 0,
                maxSteps = settings.maxStepsPerTask
            )

            startIndicatorService(taskTitle)

            if (settings.saveTaskHistory) {
                taskHistoryRepository.upsertTask(
                    TaskRecord(
                        id = taskId,
                        title = taskTitle,
                        originalCommand = command,
                        status = TaskStatus.RUNNING,
                        providerUsed = provider.providerType.displayName,
                        startedAtMs = startedAt,
                        endedAtMs = null,
                        durationMs = 0L,
                        summary = "In progress...",
                        stepCount = 0
                    )
                )
            }

            try {
                val timeoutMs = settings.taskTimeoutSeconds * 1000L
                val completed = withTimeoutOrNull(timeoutMs) {
                    runLoop(
                        taskId = taskId,
                        command = command,
                        startedAt = startedAt,
                        settings = settings,
                        provider = provider,
                        apiKey = apiKey
                    )
                }
                if (completed == null) {
                    finishTask(
                        taskId = taskId,
                        taskTitle = taskTitle,
                        command = command,
                        providerName = provider.providerType.displayName,
                        startedAt = startedAt,
                        status = TaskStatus.FAILED,
                        summary = "Task stopped after reaching the ${settings.taskTimeoutSeconds}s timeout.",
                        errorMessage = "Task timeout reached.",
                        spoken = "The task timed out before finishing.",
                        settings = settings
                    )
                }
            } catch (_: CancellationException) {
                finishTask(
                    taskId = taskId,
                    taskTitle = taskTitle,
                    command = command,
                    providerName = provider.providerType.displayName,
                    startedAt = startedAt,
                    status = TaskStatus.STOPPED,
                    summary = "Stopped by user.",
                    errorMessage = null,
                    spoken = null,
                    settings = settings
                )
            } catch (t: Throwable) {
                SafeLog.e("Orchestrator", "Unexpected error: ${t.javaClass.simpleName}", t)
                finishTask(
                    taskId = taskId,
                    taskTitle = taskTitle,
                    command = command,
                    providerName = provider.providerType.displayName,
                    startedAt = startedAt,
                    status = TaskStatus.FAILED,
                    summary = "Unexpected failure (${t.javaClass.simpleName}).",
                    errorMessage = t.message ?: "Unexpected execution error.",
                    spoken = "Sorry, something went wrong while executing that task.",
                    settings = settings
                )
            } finally {
                screenCaptureProvider.clearTransientPreview()
                stopIndicatorService()
            }
        }
    }

    fun pause() {
        if (!_state.value.isRunning) return
        pauseGate.value = true
        _state.update {
            it.copy(
                isPaused = true,
                status = TaskStatus.PAUSED,
                currentExplanation = "Paused. Tap Resume to continue or Stop to cancel."
            )
        }
    }

    fun resume() {
        if (!_state.value.isRunning) return
        pauseGate.value = false
        _state.update {
            it.copy(
                isPaused = false,
                status = TaskStatus.RUNNING,
                orbState = OrbState.THINKING
            )
        }
    }

    fun stop() {
        ttsEngine.stop()
        pendingConfirmDeferred?.complete(false)
        pendingConfirmDeferred = null
        stopTaskInternal(recordStopped = true)
        stopIndicatorService()
    }

    fun resolveConfirmation(requestId: String, approved: Boolean) {
        val pending = _state.value.pendingConfirmation
        if (pending != null && pending.id == requestId) {
            _state.update {
                it.copy(
                    pendingConfirmation = null,
                    status = TaskStatus.RUNNING,
                    orbState = if (approved) OrbState.EXECUTING else OrbState.THINKING
                )
            }
            pendingConfirmDeferred?.complete(approved)
            pendingConfirmDeferred = null
        }
    }

    private fun stopTaskInternal(recordStopped: Boolean) {
        val wasRunning = activeJob?.isActive == true
        activeJob?.cancel()
        activeJob = null
        pauseGate.value = false
        pendingConfirmDeferred?.complete(false)
        pendingConfirmDeferred = null
        if (recordStopped && !wasRunning && _state.value.isRunning) {
            _state.update {
                it.copy(
                    isRunning = false,
                    isPaused = false,
                    status = TaskStatus.STOPPED,
                    orbState = OrbState.IDLE,
                    pendingConfirmation = null,
                    currentExplanation = "Task stopped."
                )
            }
        }
    }

    private suspend fun runLoop(
        taskId: String,
        command: String,
        startedAt: Long,
        settings: UserSettings,
        provider: LlmProvider,
        apiKey: String?
    ): Boolean {
        val history = mutableListOf<AgentConversationMessage>()
        val memorySummary = if (settings.memoryEnabled) {
            taskHistoryRepository.getMemorySummary(maxItems = 4)
        } else {
            ""
        }
        val systemInstruction = AgentPromptBuilder.buildSystemInstruction(settings.voiceLanguage, memorySummary)
        val stepsList = mutableListOf<StepLogEntry>()
        val taskTitle = _state.value.taskTitle
        var transientRetries = 0

        // Require connectivity only for cloud LLM providers
        if (provider.providerType != LlmProviderType.LOCAL_BASIC && !networkStatusProvider.isOnline()) {
            finishTask(
                taskId = taskId,
                taskTitle = taskTitle,
                command = command,
                providerName = provider.providerType.displayName,
                startedAt = startedAt,
                status = TaskStatus.FAILED,
                summary = "No internet connection. Connect to Wi-Fi/mobile data or switch to Local Basic mode.",
                errorMessage = "Network unavailable.",
                spoken = "No internet connection. Please check your network.",
                settings = settings
            )
            return true
        }

        for (stepNum in 1..settings.maxStepsPerTask) {
            // Honor pause state without busy waiting
            if (pauseGate.value) {
                pauseGate.first { !it }
            }

            _state.update {
                it.copy(
                    currentStep = stepNum,
                    orbState = OrbState.THINKING,
                    status = TaskStatus.RUNNING,
                    currentActionLabel = "Observing screen"
                )
            }

            val beforeSnap = screenController.captureSnapshot()
            val screenshotBytes = if (settings.allowScreenshotSharing &&
                screenCaptureProvider.isCaptureActive.value &&
                beforeSnap?.isSensitiveApp != true
            ) {
                screenCaptureProvider.captureInMemoryJpeg(maxDimensionPx = 1024, quality = 70)
            } else {
                null
            }

            _state.update {
                it.copy(
                    latestScreenSummary = beforeSnap?.let { s ->
                        "${s.appLabel} (${s.nodes.size} elements)"
                    } ?: "Accessibility service off"
                )
            }

            val llmResult = provider.planNextStep(
                AgentLlmRequest(
                    goal = command,
                    systemInstruction = systemInstruction,
                    screenSnapshot = beforeSnap,
                    screenshotJpeg = screenshotBytes,
                    history = history.toList(),
                    stepNumber = stepNum,
                    maxSteps = settings.maxStepsPerTask,
                    memorySummary = memorySummary,
                    settings = settings,
                    apiKey = apiKey
                )
            )

            when (llmResult) {
                is AgentLlmResult.Failure -> {
                    if (llmResult.error.isRetryable && transientRetries < settings.maxRetriesPerStep) {
                        transientRetries++
                        val backoffMs = 900L * transientRetries
                        _state.update {
                            it.copy(currentExplanation = "${llmResult.error.userMessage} Retrying ($transientRetries)...")
                        }
                        delay(backoffMs)
                        continue
                    }
                    finishTask(
                        taskId = taskId,
                        taskTitle = taskTitle,
                        command = command,
                        providerName = provider.providerType.displayName,
                        startedAt = startedAt,
                        status = TaskStatus.FAILED,
                        summary = llmResult.error.userMessage,
                        errorMessage = llmResult.error.userMessage,
                        spoken = llmResult.error.userMessage,
                        settings = settings
                    )
                    return true
                }

                is AgentLlmResult.FinalMessage -> {
                    finishTask(
                        taskId = taskId,
                        taskTitle = taskTitle,
                        command = command,
                        providerName = provider.providerType.displayName,
                        startedAt = startedAt,
                        status = TaskStatus.COMPLETED,
                        summary = llmResult.message,
                        errorMessage = null,
                        spoken = llmResult.spokenResponse ?: llmResult.message,
                        settings = settings
                    )
                    return true
                }

                is AgentLlmResult.ToolCall -> {
                    transientRetries = 0
                    val action = llmResult.action

                    if (action.type == ActionType.REPORT_RESULT) {
                        finishTask(
                            taskId = taskId,
                            taskTitle = taskTitle,
                            command = command,
                            providerName = provider.providerType.displayName,
                            startedAt = startedAt,
                            status = action.resultStatus,
                            summary = action.explanation,
                            errorMessage = if (action.resultStatus == TaskStatus.FAILED) action.explanation else null,
                            spoken = action.spokenResponse ?: action.explanation,
                            settings = settings
                        )
                        return true
                    }

                    val screenHash = beforeSnap?.screenHash ?: "no_screen"
                    val loopResult = loopGuard.checkAllowed(action, screenHash)
                    if (loopResult is LoopCheckResult.Blocked) {
                        finishTask(
                            taskId = taskId,
                            taskTitle = taskTitle,
                            command = command,
                            providerName = provider.providerType.displayName,
                            startedAt = startedAt,
                            status = TaskStatus.FAILED,
                            summary = loopResult.reason,
                            errorMessage = loopResult.reason,
                            spoken = "I stopped to avoid repeating an action that wasn't working.",
                            settings = settings
                        )
                        return true
                    }

                    // Deterministic safety & permission validation
                    val decision = safetyPolicyEngine.evaluate(action, beforeSnap, settings)
                    val safeToExecute = when (decision) {
                        SafetyDecision.Allow -> true
                        is SafetyDecision.Block -> {
                            appendToolExchange(history, llmResult.callId, action, false, decision.reason)
                            recordStep(taskId, settings, stepsList, stepNum, action, false, false, decision.reason)
                            continue
                        }
                        is SafetyDecision.RequireConfirmation -> {
                            val approved = awaitUserConfirmation(
                                title = decision.title,
                                summary = decision.summary,
                                reason = decision.reason,
                                targetApp = beforeSnap?.appLabel,
                                riskLevel = decision.riskLevel,
                                settings = settings
                            )
                            if (action.type == ActionType.ASK_CONFIRMATION) {
                                appendToolExchange(
                                    history,
                                    llmResult.callId,
                                    action,
                                    approved,
                                    if (approved) "User approved." else "User denied this action."
                                )
                                recordStep(
                                    taskId,
                                    settings,
                                    stepsList,
                                    stepNum,
                                    action,
                                    approved,
                                    true,
                                    if (approved) "Approved by user" else "Denied by user"
                                )
                                if (!approved) {
                                    finishTask(
                                        taskId = taskId,
                                        taskTitle = taskTitle,
                                        command = command,
                                        providerName = provider.providerType.displayName,
                                        startedAt = startedAt,
                                        status = TaskStatus.STOPPED,
                                        summary = "Cancelled because you denied confirmation.",
                                        errorMessage = null,
                                        spoken = "Okay, I cancelled that action.",
                                        settings = settings
                                    )
                                    return true
                                }
                                continue
                            }
                            if (!approved) {
                                finishTask(
                                    taskId = taskId,
                                    taskTitle = taskTitle,
                                    command = command,
                                    providerName = provider.providerType.displayName,
                                    startedAt = startedAt,
                                    status = TaskStatus.STOPPED,
                                    summary = "Action cancelled: confirmation declined.",
                                    errorMessage = null,
                                    spoken = "Okay, I did not perform that action.",
                                    settings = settings
                                )
                                return true
                            }
                            true
                        }
                    }

                    if (!safeToExecute) continue

                    // Pause gate again right before touching the UI
                    if (pauseGate.value) {
                        pauseGate.first { !it }
                    }

                    _state.update {
                        it.copy(
                            orbState = OrbState.EXECUTING,
                            status = TaskStatus.RUNNING,
                            currentActionLabel = action.type.name.replace('_', ' ').lowercase()
                                .replaceFirstChar { c -> c.uppercaseChar() },
                            currentExplanation = SensitiveContentRedactor.redact(action.explanation)
                        )
                    }

                    val execResult = executeSingleAction(action, beforeSnap)
                    val changed = if (execResult.success && action.type !in NON_MUTATING_ACTIONS) {
                        screenController.waitForUiChange(
                            previousHash = screenHash,
                            expectedText = action.expectedText,
                            timeoutMs = if (action.type == ActionType.OPEN_APP) 3500L else action.timeoutMs
                        )
                    } else {
                        false
                    }

                    val verified = execResult.success && (changed || action.type in NON_MUTATING_ACTIONS)
                    loopGuard.recordOutcome(action, screenHash, execResult.success, changed)

                    val observationMsg = buildString {
                        append(execResult.message)
                        if (action.type !in NON_MUTATING_ACTIONS && execResult.success) {
                            append(if (changed) " Screen state updated." else " Screen did not visibly change.")
                        }
                    }
                    appendToolExchange(history, llmResult.callId, action, execResult.success, observationMsg)
                    recordStep(taskId, settings, stepsList, stepNum, action, execResult.success, verified, observationMsg)
                }
            }
        }

        finishTask(
            taskId = taskId,
            taskTitle = taskTitle,
            command = command,
            providerName = provider.providerType.displayName,
            startedAt = startedAt,
            status = TaskStatus.FAILED,
            summary = "Reached maximum step limit (${settings.maxStepsPerTask}).",
            errorMessage = "Step limit reached.",
            spoken = "I reached the maximum number of steps before completing that.",
            settings = settings
        )
        return true
    }

    private suspend fun executeSingleAction(
        action: AgentAction,
        beforeSnap: ScreenSnapshot?
    ): ActionExecutionResult {
        return when (action.type) {
            ActionType.OPEN_APP -> appLauncher.openApp(
                packageName = action.packageName,
                appName = action.appName,
                settingsSection = action.settingsSection
            )
            ActionType.WAIT_FOR_UI -> {
                val changed = screenController.waitForUiChange(
                    previousHash = beforeSnap?.screenHash ?: "none",
                    expectedText = action.expectedText,
                    timeoutMs = action.timeoutMs
                )
                ActionExecutionResult(
                    success = true,
                    message = if (changed) "Screen updated." else "Wait completed.",
                    observedScreenChanged = changed
                )
            }
            else -> screenController.executeAction(action, beforeSnap)
        }
    }

    private suspend fun awaitUserConfirmation(
        title: String,
        summary: String,
        reason: String,
        targetApp: String?,
        riskLevel: RiskLevel,
        settings: UserSettings
    ): Boolean {
        val requestId = UUID.randomUUID().toString()
        val deferred = CompletableDeferred<Boolean>()
        pendingConfirmDeferred = deferred

        _state.update {
            it.copy(
                status = TaskStatus.AWAITING_CONFIRMATION,
                orbState = OrbState.IDLE,
                currentActionLabel = "Awaiting confirmation",
                currentExplanation = summary,
                pendingConfirmation = ConfirmationRequest(
                    id = requestId,
                    title = title,
                    summary = SensitiveContentRedactor.redact(summary),
                    reason = reason,
                    targetApp = targetApp,
                    riskLevel = riskLevel,
                    expiresAtMs = System.currentTimeMillis() + 60_000L
                )
            )
        }

        if (settings.speakResponses) {
            ttsEngine.speak("Please confirm: $summary", settings.voiceLanguage, settings.speechRate)
        }

        val decision = withTimeoutOrNull(60_000L) { deferred.await() } ?: false
        pendingConfirmDeferred = null
        _state.update { it.copy(pendingConfirmation = null) }
        return decision
    }

    private fun appendToolExchange(
        history: MutableList<AgentConversationMessage>,
        callId: String,
        action: AgentAction,
        succeeded: Boolean,
        message: String
    ) {
        val argsJson = buildJsonObject {
            put("explanation", action.explanation)
            action.targetText?.let { put("targetText", it) }
            action.nodeId?.let { put("nodeId", it) }
            action.appName?.let { put("appName", it) }
        }.toString()

        val resultJson = buildJsonObject {
            put("success", succeeded)
            put("message", SensitiveContentRedactor.redact(message))
        }.toString()

        history.add(
            AgentConversationMessage(
                role = MessageRole.MODEL_TOOL_CALL,
                toolCallId = callId,
                toolName = action.type.name,
                toolArgsJson = argsJson
            )
        )
        history.add(
            AgentConversationMessage(
                role = MessageRole.TOOL_RESPONSE,
                text = SensitiveContentRedactor.redact(message),
                toolCallId = callId,
                toolName = action.type.name,
                toolResultJson = resultJson
            )
        )
        // Cap conversation context length to protect tokens & memory
        while (history.size > 20) {
            history.removeAt(0)
        }
    }

    private suspend fun recordStep(
        taskId: String,
        settings: UserSettings,
        stepsList: MutableList<StepLogEntry>,
        stepIndex: Int,
        action: AgentAction,
        succeeded: Boolean,
        verified: Boolean,
        targetSummary: String
    ) {
        val entry = StepLogEntry(
            stepIndex = stepIndex,
            actionType = action.type,
            explanation = SensitiveContentRedactor.redact(action.explanation),
            targetSummary = SensitiveContentRedactor.redact(targetSummary),
            succeeded = succeeded,
            verified = verified,
            timestampMs = System.currentTimeMillis()
        )
        stepsList.add(entry)
        _state.update { it.copy(steps = stepsList.toList()) }
        if (settings.saveTaskHistory) {
            taskHistoryRepository.addStep(taskId, entry)
        }
    }

    private suspend fun finishTask(
        taskId: String,
        taskTitle: String,
        command: String,
        providerName: String,
        startedAt: Long,
        status: TaskStatus,
        summary: String,
        errorMessage: String?,
        spoken: String?,
        settings: UserSettings
    ) {
        val endedAt = System.currentTimeMillis()
        val durationMs = (endedAt - startedAt).coerceAtLeast(0L)
        val cleanSummary = SensitiveContentRedactor.redact(summary)
        val orb = when (status) {
            TaskStatus.COMPLETED -> OrbState.COMPLETED
            TaskStatus.FAILED -> OrbState.ERROR
            else -> OrbState.IDLE
        }

        _state.update {
            it.copy(
                isRunning = false,
                isPaused = false,
                status = status,
                orbState = orb,
                currentActionLabel = status.name.lowercase().replaceFirstChar { c -> c.uppercaseChar() },
                currentExplanation = cleanSummary,
                spokenResponse = spoken.orEmpty(),
                errorMessage = errorMessage,
                pendingConfirmation = null
            )
        }

        if (settings.saveTaskHistory) {
            taskHistoryRepository.upsertTask(
                TaskRecord(
                    id = taskId,
                    title = taskTitle,
                    originalCommand = command,
                    status = status,
                    providerUsed = providerName,
                    startedAtMs = startedAt,
                    endedAtMs = endedAt,
                    durationMs = durationMs,
                    summary = cleanSummary,
                    stepCount = _state.value.steps.size,
                    errorMessage = errorMessage
                )
            )
        }

        if (settings.speakResponses && !spoken.isNullOrBlank()) {
            ttsEngine.speak(spoken, settings.voiceLanguage, settings.speechRate)
        }
    }

    private fun selectProvider(type: LlmProviderType): LlmProvider = when (type) {
        LlmProviderType.GEMINI -> geminiProvider
        LlmProviderType.OPENAI_COMPATIBLE -> openAiProvider
        LlmProviderType.LOCAL_BASIC -> localProvider
    }

    private suspend fun resolveApiKey(type: LlmProviderType): String? = when (type) {
        LlmProviderType.GEMINI -> secretStore.getSecret(SecretKey.GEMINI_API_KEY)
        LlmProviderType.OPENAI_COMPATIBLE -> secretStore.getSecret(SecretKey.OPENAI_API_KEY)
        LlmProviderType.LOCAL_BASIC -> null
    }

    private fun startIndicatorService(title: String) {
        try {
            val intent = AgentSessionForegroundService.createStartIntent(context, title)
            ContextCompat.startForegroundService(context, intent)
        } catch (t: Throwable) {
            // Android 12+ background start limits or missing notification permission must not crash tasks
            SafeLog.w("Orchestrator", "Indicator service skipped: ${t.javaClass.simpleName}")
        }
    }

    private fun stopIndicatorService() {
        try {
            context.stopService(Intent(context, AgentSessionForegroundService::class.java))
        } catch (_: Throwable) {
        }
    }

    companion object {
        private val NON_MUTATING_ACTIONS = setOf(
            ActionType.READ_SCREEN,
            ActionType.WAIT_FOR_UI,
            ActionType.ASK_CONFIRMATION,
            ActionType.REPORT_RESULT
        )
    }
}
