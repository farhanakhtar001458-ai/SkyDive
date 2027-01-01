package com.skydive.agent.agent

import android.content.Context
import com.skydive.agent.domain.model.ActionExecutionResult
import com.skydive.agent.domain.model.ActionType
import com.skydive.agent.domain.model.AgentAction
import com.skydive.agent.domain.model.LlmProviderType
import com.skydive.agent.domain.model.ScreenSnapshot
import com.skydive.agent.domain.model.TaskStatus
import com.skydive.agent.domain.model.UiNodeSnapshot
import com.skydive.agent.domain.model.UserSettings
import com.skydive.agent.domain.repository.SecretKey
import com.skydive.agent.domain.repository.SecretStore
import com.skydive.agent.domain.repository.SettingsRepository
import com.skydive.agent.domain.repository.TaskHistoryRepository
import com.skydive.agent.domain.service.AgentLlmResult
import com.skydive.agent.domain.service.AppLauncherService
import com.skydive.agent.domain.service.LlmProvider
import com.skydive.agent.domain.service.NetworkStatusProvider
import com.skydive.agent.domain.service.ScreenCaptureProvider
import com.skydive.agent.domain.service.ScreenController
import com.skydive.agent.domain.service.TextToSpeechEngine
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentOrchestratorTest {

    private fun buildHarness(
        settings: UserSettings = UserSettings(providerType = LlmProviderType.GEMINI, saveTaskHistory = true, speakResponses = true),
        online: Boolean = true,
        apiKey: String? = "test-key"
    ): Triple<AgentOrchestrator, LlmProvider, TaskHistoryRepository> {
        val context = mockk<Context>(relaxed = true)
        val settingsRepo = mockk<SettingsRepository>()
        coEvery { settingsRepo.getSnapshot() } returns settings
        val secretStore = mockk<SecretStore>()
        coEvery { secretStore.getSecret(SecretKey.GEMINI_API_KEY) } returns apiKey
        val historyRepo = mockk<TaskHistoryRepository>(relaxed = true)
        coEvery { historyRepo.getMemorySummary(any()) } returns ""

        val screenController = mockk<ScreenController>()
        every { screenController.isServiceConnected } returns MutableStateFlow(true)
        coEvery { screenController.captureSnapshot() } returns ScreenSnapshot(
            packageName = "com.google.android.youtube",
            appLabel = "YouTube",
            windowTitle = "Home",
            nodes = listOf(
                UiNodeSnapshot(0, "android.widget.Button", "Delete Draft", "", "btn_del", 0, 0, 100, 100, true, false, false, false, false, true, false, false)
            ),
            screenHash = "hash_1",
            capturedAtMs = 1L
        )
        coEvery { screenController.executeAction(any(), any()) } returns ActionExecutionResult(true, "Action done.")
        coEvery { screenController.waitForUiChange(any(), any(), any()) } returns true

        val capture = mockk<ScreenCaptureProvider>(relaxed = true)
        every { capture.isCaptureActive } returns MutableStateFlow(false)

        val launcher = mockk<AppLauncherService>()
        coEvery { launcher.openApp(any(), any(), any()) } returns ActionExecutionResult(true, "Opened YouTube.")

        val tts = mockk<TextToSpeechEngine>(relaxed = true)
        val net = mockk<NetworkStatusProvider>()
        every { net.isOnline() } returns online

        val gemini = mockk<LlmProvider>()
        every { gemini.providerType } returns LlmProviderType.GEMINI
        val openAi = mockk<LlmProvider>(relaxed = true)
        every { openAi.providerType } returns LlmProviderType.OPENAI_COMPATIBLE
        val local = mockk<LlmProvider>(relaxed = true)
        every { local.providerType } returns LlmProviderType.LOCAL_BASIC

        val orchestrator = AgentOrchestrator(
            context = context,
            settingsRepository = settingsRepo,
            secretStore = secretStore,
            taskHistoryRepository = historyRepo,
            screenController = screenController,
            screenCaptureProvider = capture,
            appLauncher = launcher,
            ttsEngine = tts,
            networkStatusProvider = net,
            safetyPolicyEngine = SafetyPolicyEngine(),
            geminiProvider = gemini,
            openAiProvider = openAi,
            localProvider = local
        )
        return Triple(orchestrator, gemini, historyRepo)
    }

    @Test
    fun `completes multi-step task and persists summary`() = runBlocking {
        val (orchestrator, gemini, historyRepo) = buildHarness()
        var callCount = 0
        coEvery { gemini.planNextStep(any()) } answers {
            callCount++
            if (callCount == 1) {
                AgentLlmResult.ToolCall("c1", AgentAction(ActionType.OPEN_APP, "Opening YouTube", appName = "YouTube"))
            } else {
                AgentLlmResult.ToolCall("c2", AgentAction(ActionType.REPORT_RESULT, "YouTube is open.", resultStatus = TaskStatus.COMPLETED, spokenResponse = "YouTube opened"))
            }
        }

        orchestrator.startTask("Open YouTube")

        val finalState = withTimeout(5_000L) {
            orchestrator.state.first { it.taskId != null && !it.isRunning && it.status == TaskStatus.COMPLETED }
        }
        assertEquals("YouTube is open.", finalState.currentExplanation)
        assertEquals(1, finalState.steps.size)
        coVerify(atLeast = 1) { historyRepo.upsertTask(match { it.status == TaskStatus.COMPLETED }) }
    }

    @Test
    fun `fails fast when offline for cloud provider`() = runBlocking {
        val (orchestrator, gemini, _) = buildHarness(online = false)
        orchestrator.startTask("Search YouTube")

        val finalState = withTimeout(5_000L) {
            orchestrator.state.first { it.taskId != null && !it.isRunning && it.status == TaskStatus.FAILED }
        }
        assertEquals("Network unavailable.", finalState.errorMessage)
        coVerify(exactly = 0) { gemini.planNextStep(any()) }
    }

    @Test
    fun `pauses for confirmation on sensitive delete click and stops when denied`() = runBlocking {
        val (orchestrator, gemini, _) = buildHarness()
        coEvery { gemini.planNextStep(any()) } returns AgentLlmResult.ToolCall(
            "c1",
            AgentAction(ActionType.CLICK_ELEMENT, "Tap Delete Draft", nodeId = 0, targetText = "Delete Draft")
        )

        orchestrator.startTask("Delete my draft")

        val waiting = withTimeout(5_000L) {
            orchestrator.state.first { it.pendingConfirmation != null }
        }
        val reqId = waiting.pendingConfirmation?.id
        assertNotNull(reqId)
        assertEquals(TaskStatus.AWAITING_CONFIRMATION, waiting.status)

        orchestrator.resolveConfirmation(reqId!!, approved = false)

        val stopped = withTimeout(5_000L) {
            orchestrator.state.first { it.taskId != null && !it.isRunning && it.status == TaskStatus.STOPPED }
        }
        assertEquals(TaskStatus.STOPPED, stopped.status)
    }

    @Test
    fun `loop guard stops repeated failed actions`() = runBlocking {
        val (orchestrator, gemini, _) = buildHarness()
        coEvery { gemini.planNextStep(any()) } returns AgentLlmResult.ToolCall(
            "c_loop",
            AgentAction(ActionType.SCROLL_SCREEN, "Scroll down repeatedly")
        )
        val field = orchestrator.javaClass.getDeclaredField("screenController").apply { isAccessible = true }
        val ctrl = field.get(orchestrator) as ScreenController
        coEvery { ctrl.waitForUiChange(any(), any(), any()) } returns false

        orchestrator.startTask("Keep scrolling forever")

        val failed = withTimeout(5_000L) {
            orchestrator.state.first { it.taskId != null && !it.isRunning && it.status == TaskStatus.FAILED }
        }
        assertTrue(failed.errorMessage?.contains("loop", ignoreCase = true) == true)
    }
}
