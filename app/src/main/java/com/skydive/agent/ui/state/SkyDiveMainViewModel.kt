package com.skydive.agent.ui.state

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.skydive.agent.agent.AgentOrchestrator
import com.skydive.agent.data.remote.GeminiLlmProvider
import com.skydive.agent.data.remote.OpenAiCompatibleLlmProvider
import com.skydive.agent.data.remote.WhisperTranscriptionClient
import com.skydive.agent.data.repository.LocalBasicCommandProvider
import com.skydive.agent.domain.model.AccentTheme
import com.skydive.agent.domain.model.ConnectionState
import com.skydive.agent.domain.model.LiveAgentState
import com.skydive.agent.domain.model.LlmProviderType
import com.skydive.agent.domain.model.OrbState
import com.skydive.agent.domain.model.TaskRecord
import com.skydive.agent.domain.model.TaskStatus
import com.skydive.agent.domain.model.UserSettings
import com.skydive.agent.domain.model.VoiceLanguage
import com.skydive.agent.domain.model.VoiceState
import com.skydive.agent.domain.repository.SecretKey
import com.skydive.agent.domain.repository.SecretStore
import com.skydive.agent.domain.repository.SettingsRepository
import com.skydive.agent.domain.repository.TaskHistoryRepository
import com.skydive.agent.domain.service.NetworkStatusProvider
import com.skydive.agent.domain.service.ScreenCaptureProvider
import com.skydive.agent.domain.service.ScreenController
import com.skydive.agent.domain.service.SpeechRecognizerEngine
import com.skydive.agent.domain.service.TextToSpeechEngine
import com.skydive.agent.platform.capture.ScreenCaptureForegroundService
import com.skydive.agent.platform.voice.AudioTempRecorder
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Calendar
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class SkyDiveMainViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val settingsRepository: SettingsRepository,
    private val secretStore: SecretStore,
    private val taskHistoryRepository: TaskHistoryRepository,
    private val orchestrator: AgentOrchestrator,
    private val speechEngine: SpeechRecognizerEngine,
    private val ttsEngine: TextToSpeechEngine,
    private val audioTempRecorder: AudioTempRecorder,
    private val whisperClient: WhisperTranscriptionClient,
    private val screenController: ScreenController,
    private val screenCaptureProvider: ScreenCaptureProvider,
    private val networkStatusProvider: NetworkStatusProvider,
    private val geminiProvider: GeminiLlmProvider,
    private val openAiProvider: OpenAiCompatibleLlmProvider,
    private val localProvider: LocalBasicCommandProvider
) : ViewModel() {

    val settings: StateFlow<UserSettings> = settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserSettings())

    val configuredSecrets: StateFlow<Set<SecretKey>> = secretStore.configuredKeys
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    val agentState: StateFlow<LiveAgentState> = orchestrator.state
    val voiceState: StateFlow<VoiceState> = speechEngine.state
    val rmsLevel: StateFlow<Float> = speechEngine.rmsLevel
    val isSpeaking: StateFlow<Boolean> = ttsEngine.isSpeaking
    val isWhisperRecording: StateFlow<Boolean> = audioTempRecorder.isRecording
    val isAccessibilityConnected: StateFlow<Boolean> = screenController.isServiceConnected
    val isCaptureActive: StateFlow<Boolean> = screenCaptureProvider.isCaptureActive
    val latestPreviewJpeg: StateFlow<ByteArray?> = screenCaptureProvider.latestPreviewJpeg

    val recentTasks: StateFlow<List<TaskRecord>> = taskHistoryRepository.observeRecentTasks(5)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allTasks: StateFlow<List<TaskRecord>> = taskHistoryRepository.observeTasks(100)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _selectedHistoryDetail = MutableStateFlow<TaskRecord?>(null)
    val selectedHistoryDetail: StateFlow<TaskRecord?> = _selectedHistoryDetail.asStateFlow()

    private val _connectionTestStatus = MutableStateFlow<String?>(null)
    val connectionTestStatus: StateFlow<String?> = _connectionTestStatus.asStateFlow()

    private val _uiNotice = MutableStateFlow<String?>(null)
    val uiNotice: StateFlow<String?> = _uiNotice.asStateFlow()

    private val _whisperBusy = MutableStateFlow(false)
    val whisperBusy: StateFlow<Boolean> = _whisperBusy.asStateFlow()

    private val _historyFilter = MutableStateFlow<TaskStatus?>(null)
    val historyFilter: StateFlow<TaskStatus?> = _historyFilter.asStateFlow()

    val connectionState: StateFlow<ConnectionState> = combine(
        settings,
        configuredSecrets
    ) { s, keys ->
        when (s.providerType) {
            LlmProviderType.LOCAL_BASIC -> ConnectionState.READY_LOCAL_BASIC
            LlmProviderType.GEMINI -> when {
                !keys.contains(SecretKey.GEMINI_API_KEY) -> ConnectionState.NEEDS_API_KEY
                !networkStatusProvider.isOnline() -> ConnectionState.OFFLINE
                else -> ConnectionState.READY_CLOUD
            }
            LlmProviderType.OPENAI_COMPATIBLE -> when {
                !keys.contains(SecretKey.OPENAI_API_KEY) -> ConnectionState.NEEDS_API_KEY
                !networkStatusProvider.isOnline() -> ConnectionState.OFFLINE
                else -> ConnectionState.READY_CLOUD
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ConnectionState.NEEDS_API_KEY)

    private val _isInForeground = MutableStateFlow(true)
    private var lastWasSpeaking = false

    val homeOrbState: StateFlow<OrbState> = combine(
        agentState,
        voiceState,
        isWhisperRecording,
        whisperBusy
    ) { agent, voice, rec, busy ->
        when {
            rec || voice is VoiceState.Listening || voice is VoiceState.Partial -> OrbState.LISTENING
            busy || voice is VoiceState.Transcribing -> OrbState.THINKING
            agent.isRunning -> agent.orbState
            voice is VoiceState.Error -> OrbState.ERROR
            else -> agent.orbState
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), OrbState.IDLE)

    init {
        // Auto-submit final voice transcripts directly into the agent pipeline
        viewModelScope.launch {
            voiceState.collect { vs ->
                if (vs is VoiceState.Final && vs.text.isNotBlank()) {
                    speechEngine.resetState()
                    submitCommand(vs.text)
                }
            }
        }
        // Strictly foreground-gated continuous conversation (never listens in background)
        viewModelScope.launch {
            isSpeaking.collect { speaking ->
                if (lastWasSpeaking && !speaking) {
                    val s = settings.value
                    val agent = agentState.value
                    if (s.continuousConversation &&
                        _isInForeground.value &&
                        !agent.isRunning &&
                        agent.status == TaskStatus.COMPLETED &&
                        !s.whisperEnabled
                    ) {
                        speechEngine.startListening(s.voiceLanguage)
                    }
                }
                lastWasSpeaking = speaking
            }
        }
    }

    fun setForeground(inForeground: Boolean) {
        _isInForeground.value = inForeground
        if (!inForeground) {
            speechEngine.cancel()
        }
    }

    fun greetingText(): String {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return when (hour) {
            in 4..11 -> "Good morning"
            in 12..16 -> "Good afternoon"
            in 17..21 -> "Good evening"
            else -> "Good night"
        }
    }

    fun submitCommand(command: String) {
        val trimmed = command.trim()
        if (trimmed.isEmpty()) return
        ttsEngine.stop()
        orchestrator.startTask(trimmed)
    }

    fun toggleVoiceInput() {
        // Interrupt TTS immediately if speaking (barge-in)
        if (isSpeaking.value) {
            ttsEngine.stop()
        }

        val currentSettings = settings.value
        if (currentSettings.whisperEnabled && configuredSecrets.value.contains(SecretKey.WHISPER_API_KEY)) {
            if (isWhisperRecording.value) {
                finishWhisperRecording(currentSettings)
            } else {
                val started = audioTempRecorder.startRecording()
                if (started == null) {
                    _uiNotice.value = "Could not start microphone recording."
                }
            }
            return
        }

        val vs = voiceState.value
        if (vs is VoiceState.Listening || vs is VoiceState.Partial) {
            speechEngine.stopListening()
        } else {
            speechEngine.startListening(currentSettings.voiceLanguage)
        }
    }

    private fun finishWhisperRecording(currentSettings: UserSettings) {
        val file = audioTempRecorder.stopAndGetFile() ?: run {
            _uiNotice.value = "No audio captured."
            return
        }
        viewModelScope.launch {
            _whisperBusy.value = true
            val key = secretStore.getSecret(SecretKey.WHISPER_API_KEY).orEmpty()
            val result = whisperClient.transcribeAndDelete(
                audioFile = file,
                baseUrl = currentSettings.whisperBaseUrl,
                apiKey = key,
                language = currentSettings.voiceLanguage
            )
            _whisperBusy.value = false
            result.onSuccess { text ->
                if (text.isNotBlank()) submitCommand(text)
                else _uiNotice.value = "Whisper returned an empty transcript."
            }.onFailure { err ->
                _uiNotice.value = err.message ?: "Whisper transcription failed."
            }
        }
    }

    fun pauseAgent() = orchestrator.pause()
    fun resumeAgent() = orchestrator.resume()
    fun stopAgent() {
        speechEngine.cancel()
        audioTempRecorder.stopAndDiscard()
        orchestrator.stop()
    }

    fun resolveConfirmation(requestId: String, approved: Boolean) {
        orchestrator.resolveConfirmation(requestId, approved)
    }

    fun setHistoryFilter(filter: TaskStatus?) {
        _historyFilter.value = filter
    }

    fun openTaskDetail(taskId: String) {
        viewModelScope.launch {
            _selectedHistoryDetail.value = taskHistoryRepository.getTaskWithSteps(taskId)
        }
    }

    fun dismissTaskDetail() {
        _selectedHistoryDetail.value = null
    }

    fun deleteTask(taskId: String) {
        viewModelScope.launch {
            taskHistoryRepository.deleteTask(taskId)
            if (_selectedHistoryDetail.value?.id == taskId) {
                _selectedHistoryDetail.value = null
            }
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            taskHistoryRepository.clearAll()
            _selectedHistoryDetail.value = null
            _uiNotice.value = "All task history deleted."
        }
    }

    fun updateProvider(provider: LlmProviderType) {
        viewModelScope.launch {
            settingsRepository.update {
                it.copy(
                    providerType = provider,
                    modelName = provider.defaultModel
                )
            }
            _connectionTestStatus.value = null
        }
    }

    fun updateModelName(model: String) {
        viewModelScope.launch { settingsRepository.update { it.copy(modelName = model) } }
    }

    fun updateOpenAiBaseUrl(url: String) {
        viewModelScope.launch { settingsRepository.update { it.copy(openAiBaseUrl = url) } }
    }

    fun updateVoiceLanguage(language: VoiceLanguage) {
        viewModelScope.launch { settingsRepository.update { it.copy(voiceLanguage = language) } }
    }

    fun updateSpeechRate(rate: Float) {
        viewModelScope.launch { settingsRepository.update { it.copy(speechRate = rate) } }
    }

    fun updateSpeakResponses(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.update { it.copy(speakResponses = enabled) } }
    }

    fun updateContinuousConversation(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.update { it.copy(continuousConversation = enabled) } }
    }

    fun updateWhisperEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.update { it.copy(whisperEnabled = enabled) } }
    }

    fun updateWhisperBaseUrl(url: String) {
        viewModelScope.launch { settingsRepository.update { it.copy(whisperBaseUrl = url) } }
    }

    fun updateAccentTheme(theme: AccentTheme) {
        viewModelScope.launch { settingsRepository.update { it.copy(accentTheme = theme) } }
    }

    fun updateAllowScreenshotSharing(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.update { it.copy(allowScreenshotSharing = enabled) }
            if (!enabled) stopScreenCapture()
        }
    }

    fun updateConfirmSensitiveApps(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.update { it.copy(requireConfirmationForSensitiveApps = enabled) } }
    }

    fun updateSaveHistory(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.update { it.copy(saveTaskHistory = enabled) } }
    }

    fun updateMemoryEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.update { it.copy(memoryEnabled = enabled) } }
    }

    fun updateMaxSteps(steps: Int) {
        viewModelScope.launch { settingsRepository.update { it.copy(maxStepsPerTask = steps) } }
    }

    fun updateTaskTimeout(seconds: Int) {
        viewModelScope.launch { settingsRepository.update { it.copy(taskTimeoutSeconds = seconds) } }
    }

    fun acceptAccessibilityDisclosure() {
        viewModelScope.launch {
            settingsRepository.update { it.copy(accessibilityDisclosureAccepted = true, onboardingCompleted = true) }
        }
    }

    fun completeOnboarding() {
        viewModelScope.launch {
            settingsRepository.update { it.copy(onboardingCompleted = true) }
        }
    }

    fun saveApiKey(key: SecretKey, value: String) {
        viewModelScope.launch {
            secretStore.saveSecret(key, value)
            _uiNotice.value = if (value.isBlank()) "Key removed." else "Key encrypted in Android Keystore."
            _connectionTestStatus.value = null
        }
    }

    fun clearAllSecrets() {
        viewModelScope.launch {
            secretStore.clearAllSecrets()
            _connectionTestStatus.value = null
            _uiNotice.value = "All stored API keys cleared."
        }
    }

    fun clearAudioCache() {
        audioTempRecorder.clearCacheDirectory()
        _uiNotice.value = "Temporary audio cache cleared."
    }

    fun stopScreenCapture() {
        screenCaptureProvider.stopCapture()
        try {
            appContext.stopService(ScreenCaptureForegroundService.createStopIntent(appContext))
        } catch (_: Throwable) {
        }
    }

    fun testProviderConnection() {
        viewModelScope.launch {
            val s = settings.value
            _connectionTestStatus.value = "Testing connection..."
            val result = when (s.providerType) {
                LlmProviderType.GEMINI -> geminiProvider.testConnection(s, secretStore.getSecret(SecretKey.GEMINI_API_KEY))
                LlmProviderType.OPENAI_COMPATIBLE -> openAiProvider.testConnection(s, secretStore.getSecret(SecretKey.OPENAI_API_KEY))
                LlmProviderType.LOCAL_BASIC -> localProvider.testConnection(s, null)
            }
            _connectionTestStatus.value = result.fold(
                onSuccess = { it },
                onFailure = { "Error: ${it.message ?: "Connection failed"}" }
            )
        }
    }

    fun consumeNotice() {
        _uiNotice.value = null
    }

    fun notifyMessage(msg: String) {
        _uiNotice.value = msg
    }

    override fun onCleared() {
        speechEngine.cancel()
        audioTempRecorder.stopAndDiscard()
        super.onCleared()
    }
}
