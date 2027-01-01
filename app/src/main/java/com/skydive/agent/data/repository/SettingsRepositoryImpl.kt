package com.skydive.agent.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.skydive.agent.domain.model.AccentTheme
import com.skydive.agent.domain.model.LlmProviderType
import com.skydive.agent.domain.model.UserSettings
import com.skydive.agent.domain.model.VoiceLanguage
import com.skydive.agent.domain.repository.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "skydive_settings")

@Singleton
class SettingsRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context
) : SettingsRepository {

    override val settings: Flow<UserSettings> = context.settingsDataStore.data
        .catch { e ->
            if (e is IOException) emit(emptyPreferences()) else throw e
        }
        .map { prefs -> prefs.toUserSettings() }

    override suspend fun getSnapshot(): UserSettings = settings.first()

    override suspend fun update(transform: (UserSettings) -> UserSettings) {
        context.settingsDataStore.edit { prefs ->
            val updated = transform(prefs.toUserSettings())
            prefs[KEY_PROVIDER] = updated.providerType.name
            prefs[KEY_MODEL] = updated.modelName.trim()
            prefs[KEY_OPENAI_BASE_URL] = updated.openAiBaseUrl.trim()
            prefs[KEY_VOICE_LANG] = updated.voiceLanguage.name
            prefs[KEY_SPEECH_RATE] = updated.speechRate.coerceIn(0.6f, 1.8f)
            prefs[KEY_SPEAK_RESPONSES] = updated.speakResponses
            prefs[KEY_CONTINUOUS] = updated.continuousConversation
            prefs[KEY_WHISPER_ENABLED] = updated.whisperEnabled
            prefs[KEY_WHISPER_BASE_URL] = updated.whisperBaseUrl.trim()
            prefs[KEY_ACCENT_THEME] = updated.accentTheme.name
            prefs[KEY_SCREENSHOT_SHARING] = updated.allowScreenshotSharing
            prefs[KEY_CONFIRM_SENSITIVE] = updated.requireConfirmationForSensitiveApps
            prefs[KEY_SAVE_HISTORY] = updated.saveTaskHistory
            prefs[KEY_MEMORY_ENABLED] = updated.memoryEnabled
            prefs[KEY_MAX_STEPS] = updated.maxStepsPerTask.coerceIn(5, 40)
            prefs[KEY_TIMEOUT_SEC] = updated.taskTimeoutSeconds.coerceIn(30, 300)
            prefs[KEY_MAX_RETRIES] = updated.maxRetriesPerStep.coerceIn(0, 5)
            prefs[KEY_ONBOARDING_DONE] = updated.onboardingCompleted
            prefs[KEY_A11Y_DISCLOSED] = updated.accessibilityDisclosureAccepted
        }
    }

    override suspend fun resetAll() {
        context.settingsDataStore.edit { it.clear() }
    }

    private fun Preferences.toUserSettings(): UserSettings {
        val provider = this[KEY_PROVIDER]?.let { name ->
            LlmProviderType.entries.firstOrNull { it.name == name }
        } ?: LlmProviderType.GEMINI
        val voiceLang = this[KEY_VOICE_LANG]?.let { name ->
            VoiceLanguage.entries.firstOrNull { it.name == name }
        } ?: VoiceLanguage.HINGLISH
        val accent = this[KEY_ACCENT_THEME]?.let { name ->
            AccentTheme.entries.firstOrNull { it.name == name }
        } ?: AccentTheme.MIDNIGHT_BLUE
        return UserSettings(
            providerType = provider,
            modelName = this[KEY_MODEL] ?: provider.defaultModel,
            openAiBaseUrl = this[KEY_OPENAI_BASE_URL] ?: LlmProviderType.OPENAI_COMPATIBLE.defaultBaseUrl,
            voiceLanguage = voiceLang,
            speechRate = (this[KEY_SPEECH_RATE] ?: 1.0f).coerceIn(0.6f, 1.8f),
            speakResponses = this[KEY_SPEAK_RESPONSES] ?: true,
            continuousConversation = this[KEY_CONTINUOUS] ?: false,
            whisperEnabled = this[KEY_WHISPER_ENABLED] ?: false,
            whisperBaseUrl = this[KEY_WHISPER_BASE_URL] ?: "https://api.openai.com/v1",
            accentTheme = accent,
            allowScreenshotSharing = this[KEY_SCREENSHOT_SHARING] ?: false,
            requireConfirmationForSensitiveApps = this[KEY_CONFIRM_SENSITIVE] ?: true,
            saveTaskHistory = this[KEY_SAVE_HISTORY] ?: true,
            memoryEnabled = this[KEY_MEMORY_ENABLED] ?: true,
            maxStepsPerTask = (this[KEY_MAX_STEPS] ?: 20).coerceIn(5, 40),
            taskTimeoutSeconds = (this[KEY_TIMEOUT_SEC] ?: 120).coerceIn(30, 300),
            maxRetriesPerStep = (this[KEY_MAX_RETRIES] ?: 2).coerceIn(0, 5),
            onboardingCompleted = this[KEY_ONBOARDING_DONE] ?: false,
            accessibilityDisclosureAccepted = this[KEY_A11Y_DISCLOSED] ?: false
        )
    }

    companion object {
        private val KEY_PROVIDER = stringPreferencesKey("provider_type")
        private val KEY_MODEL = stringPreferencesKey("model_name")
        private val KEY_OPENAI_BASE_URL = stringPreferencesKey("openai_base_url")
        private val KEY_VOICE_LANG = stringPreferencesKey("voice_language")
        private val KEY_SPEECH_RATE = floatPreferencesKey("speech_rate")
        private val KEY_SPEAK_RESPONSES = booleanPreferencesKey("speak_responses")
        private val KEY_CONTINUOUS = booleanPreferencesKey("continuous_conversation")
        private val KEY_WHISPER_ENABLED = booleanPreferencesKey("whisper_enabled")
        private val KEY_WHISPER_BASE_URL = stringPreferencesKey("whisper_base_url")
        private val KEY_ACCENT_THEME = stringPreferencesKey("accent_theme")
        private val KEY_SCREENSHOT_SHARING = booleanPreferencesKey("allow_screenshot_sharing")
        private val KEY_CONFIRM_SENSITIVE = booleanPreferencesKey("confirm_sensitive_apps")
        private val KEY_SAVE_HISTORY = booleanPreferencesKey("save_task_history")
        private val KEY_MEMORY_ENABLED = booleanPreferencesKey("memory_enabled")
        private val KEY_MAX_STEPS = intPreferencesKey("max_steps")
        private val KEY_TIMEOUT_SEC = intPreferencesKey("task_timeout_seconds")
        private val KEY_MAX_RETRIES = intPreferencesKey("max_retries")
        private val KEY_ONBOARDING_DONE = booleanPreferencesKey("onboarding_completed")
        private val KEY_A11Y_DISCLOSED = booleanPreferencesKey("accessibility_disclosure_accepted")
    }
}
