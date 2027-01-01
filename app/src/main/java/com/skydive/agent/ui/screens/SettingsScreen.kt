package com.skydive.agent.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.skydive.agent.domain.model.AccentTheme
import com.skydive.agent.domain.model.LlmProviderType
import com.skydive.agent.domain.model.UserSettings
import com.skydive.agent.domain.model.VoiceLanguage
import com.skydive.agent.domain.repository.SecretKey
import com.skydive.agent.ui.components.GlassButton
import com.skydive.agent.ui.components.GlassButtonVariant
import com.skydive.agent.ui.components.GlassCard
import com.skydive.agent.ui.components.GlassDialog
import com.skydive.agent.ui.components.GlassInput
import com.skydive.agent.ui.components.GlassStatusBadge
import com.skydive.agent.ui.theme.GlassTokens
import com.skydive.agent.ui.theme.LocalSkyDiveAccent
import com.skydive.agent.ui.theme.SkyDiveColors
import java.util.Locale

@Composable
fun SettingsScreen(
    settings: UserSettings,
    configuredSecrets: Set<SecretKey>,
    isAccessibilityConnected: Boolean,
    isCaptureActive: Boolean,
    connectionTestStatus: String?,
    onProviderChange: (LlmProviderType) -> Unit,
    onModelChange: (String) -> Unit,
    onBaseUrlChange: (String) -> Unit,
    onSaveSecret: (SecretKey, String) -> Unit,
    onTestConnection: () -> Unit,
    onVoiceLanguageChange: (VoiceLanguage) -> Unit,
    onSpeechRateChange: (Float) -> Unit,
    onSpeakResponsesChange: (Boolean) -> Unit,
    onContinuousChange: (Boolean) -> Unit,
    onWhisperEnabledChange: (Boolean) -> Unit,
    onWhisperBaseUrlChange: (String) -> Unit,
    onAccentThemeChange: (AccentTheme) -> Unit,
    onRequestAccessibility: () -> Unit,
    onToggleCaptureSession: () -> Unit,
    onScreenshotSharingChange: (Boolean) -> Unit,
    onConfirmSensitiveChange: (Boolean) -> Unit,
    onSaveHistoryChange: (Boolean) -> Unit,
    onMemoryEnabledChange: (Boolean) -> Unit,
    onMaxStepsChange: (Int) -> Unit,
    onTimeoutChange: (Int) -> Unit,
    onClearHistory: () -> Unit,
    onClearSecrets: () -> Unit,
    onClearAudioCache: () -> Unit
) {
    val accent = LocalSkyDiveAccent.current
    var geminiKeyDraft by rememberSaveable { mutableStateOf("") }
    var openAiKeyDraft by rememberSaveable { mutableStateOf("") }
    var whisperKeyDraft by rememberSaveable { mutableStateOf("") }
    var modelDraft by remember(settings.modelName) { mutableStateOf(settings.modelName) }
    var baseUrlDraft by remember(settings.openAiBaseUrl) { mutableStateOf(settings.openAiBaseUrl) }
    var whisperUrlDraft by remember(settings.whisperBaseUrl) { mutableStateOf(settings.whisperBaseUrl) }
    var showKeys by rememberSaveable { mutableStateOf(false) }
    var showWipeKeysDialog by remember { mutableStateOf(false) }
    var showWipeHistoryDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = GlassTokens.ScreenHorizontalPadding,
            end = GlassTokens.ScreenHorizontalPadding,
            top = 12.dp,
            bottom = GlassTokens.BottomNavClearance
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "Settings",
                style = MaterialTheme.typography.headlineMedium
            )
        }

        // 1. AI Provider & Model
        item {
            GlassCard {
                Text("AI Provider", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(10.dp))
                LlmProviderType.entries.forEach { provider ->
                    SelectableOptionRow(
                        title = provider.displayName,
                        subtitle = if (provider == LlmProviderType.LOCAL_BASIC) {
                            "Single-step offline commands only (no API key required)"
                        } else {
                            "Default model: ${provider.defaultModel}"
                        },
                        selected = settings.providerType == provider,
                        onClick = { onProviderChange(provider) }
                    )
                    Spacer(Modifier.height(6.dp))
                }

                if (settings.providerType != LlmProviderType.LOCAL_BASIC) {
                    Spacer(Modifier.height(6.dp))
                    Text("Model ID", style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.height(4.dp))
                    GlassInput(
                        value = modelDraft,
                        onValueChange = {
                            modelDraft = it
                            onModelChange(it)
                        },
                        placeholder = settings.providerType.defaultModel
                    )

                    if (settings.providerType == LlmProviderType.OPENAI_COMPATIBLE) {
                        Spacer(Modifier.height(10.dp))
                        Text("HTTPS Base URL", style = MaterialTheme.typography.labelMedium)
                        Spacer(Modifier.height(4.dp))
                        GlassInput(
                            value = baseUrlDraft,
                            onValueChange = {
                                baseUrlDraft = it
                                onBaseUrlChange(it)
                            },
                            placeholder = "https://api.openai.com/v1"
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))
                GlassButton(
                    text = "Test Connection",
                    variant = GlassButtonVariant.SECONDARY,
                    onClick = onTestConnection,
                    modifier = Modifier.fillMaxWidth()
                )
                if (!connectionTestStatus.isNullOrBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = connectionTestStatus,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = if (connectionTestStatus.startsWith("Error")) SkyDiveColors.Error else SkyDiveColors.Success
                        )
                    )
                }
            }
        }

        // 2. API Key Management (Android Keystore)
        item {
            GlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("API Key Vault", style = MaterialTheme.typography.titleMedium)
                    GlassStatusBadge(label = "Keystore AES-256", dotColor = SkyDiveColors.Success)
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Keys are encrypted in Android Keystore and never hardcoded or logged.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(12.dp))

                SecretKeyEditor(
                    label = "Gemini API Key",
                    isConfigured = configuredSecrets.contains(SecretKey.GEMINI_API_KEY),
                    draft = geminiKeyDraft,
                    showPlain = showKeys,
                    onDraftChange = { geminiKeyDraft = it },
                    onToggleVisibility = { showKeys = !showKeys },
                    onSave = {
                        onSaveSecret(SecretKey.GEMINI_API_KEY, geminiKeyDraft)
                        geminiKeyDraft = ""
                    }
                )
                Spacer(Modifier.height(10.dp))
                SecretKeyEditor(
                    label = "OpenAI-Compatible API Key",
                    isConfigured = configuredSecrets.contains(SecretKey.OPENAI_API_KEY),
                    draft = openAiKeyDraft,
                    showPlain = showKeys,
                    onDraftChange = { openAiKeyDraft = it },
                    onToggleVisibility = { showKeys = !showKeys },
                    onSave = {
                        onSaveSecret(SecretKey.OPENAI_API_KEY, openAiKeyDraft)
                        openAiKeyDraft = ""
                    }
                )
                Spacer(Modifier.height(10.dp))
                SecretKeyEditor(
                    label = "Whisper STT Key (Optional)",
                    isConfigured = configuredSecrets.contains(SecretKey.WHISPER_API_KEY),
                    draft = whisperKeyDraft,
                    showPlain = showKeys,
                    onDraftChange = { whisperKeyDraft = it },
                    onToggleVisibility = { showKeys = !showKeys },
                    onSave = {
                        onSaveSecret(SecretKey.WHISPER_API_KEY, whisperKeyDraft)
                        whisperKeyDraft = ""
                    }
                )
            }
        }

        // 3. Permissions & Screen Access
        item {
            GlassCard {
                Text("Permissions & Screen Access", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Accessibility Service", style = MaterialTheme.typography.labelLarge)
                        Text(
                            text = if (isAccessibilityConnected) "Connected — can read & automate when you start a task"
                            else "Disabled — tap to review disclosure & open Android Settings",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    GlassStatusBadge(
                        label = if (isAccessibilityConnected) "ON" else "OFF",
                        dotColor = if (isAccessibilityConnected) SkyDiveColors.Success else SkyDiveColors.Warning
                    )
                }
                Spacer(Modifier.height(8.dp))
                GlassButton(
                    text = if (isAccessibilityConnected) "Manage Accessibility" else "Enable Accessibility",
                    onClick = onRequestAccessibility,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(14.dp))
                SettingsToggleRow(
                    title = "Share Screen Visuals with AI",
                    subtitle = "Off by default. Sends temporary in-memory JPEG frames only when capture consent is active and app is non-sensitive.",
                    checked = settings.allowScreenshotSharing,
                    onCheckedChange = onScreenshotSharingChange
                )
                Spacer(Modifier.height(8.dp))
                GlassButton(
                    text = if (isCaptureActive) "Stop Screen Capture Session" else "Authorize Screen Capture",
                    variant = if (isCaptureActive) GlassButtonVariant.DESTRUCTIVE else GlassButtonVariant.SECONDARY,
                    enabled = settings.allowScreenshotSharing || isCaptureActive,
                    onClick = onToggleCaptureSession,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // 4. Voice & Language
        item {
            GlassCard {
                Text("Voice & Speech", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(10.dp))
                VoiceLanguage.entries.forEach { lang ->
                    SelectableOptionRow(
                        title = lang.displayName,
                        subtitle = lang.subtitle,
                        selected = settings.voiceLanguage == lang,
                        onClick = { onVoiceLanguageChange(lang) }
                    )
                    Spacer(Modifier.height(6.dp))
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Speech Speed: ${String.format(Locale.US, "%.1fx", settings.speechRate)}",
                    style = MaterialTheme.typography.labelLarge
                )
                Slider(
                    value = settings.speechRate,
                    onValueChange = onSpeechRateChange,
                    valueRange = 0.6f..1.8f,
                    colors = SliderDefaults.colors(
                        thumbColor = accent.primary,
                        activeTrackColor = accent.primary
                    )
                )
                SettingsToggleRow(
                    title = "Speak Responses (TTS)",
                    subtitle = "Read summaries aloud after task completion.",
                    checked = settings.speakResponses,
                    onCheckedChange = onSpeakResponsesChange
                )
                SettingsToggleRow(
                    title = "Continuous Active Session",
                    subtitle = "Only active while foreground app session is open; never records in background.",
                    checked = settings.continuousConversation,
                    onCheckedChange = onContinuousChange
                )
                SettingsToggleRow(
                    title = "Use Whisper REST STT",
                    subtitle = "Optional push-to-talk transcription. Audio temp file is deleted immediately.",
                    checked = settings.whisperEnabled,
                    onCheckedChange = onWhisperEnabledChange
                )
                if (settings.whisperEnabled) {
                    Spacer(Modifier.height(6.dp))
                    GlassInput(
                        value = whisperUrlDraft,
                        onValueChange = {
                            whisperUrlDraft = it
                            onWhisperBaseUrlChange(it)
                        },
                        placeholder = "https://api.openai.com/v1"
                    )
                }
            }
        }

        // 5. Theme
        item {
            GlassCard {
                Text("Glass Theme", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(10.dp))
                AccentTheme.entries.forEach { theme ->
                    SelectableOptionRow(
                        title = theme.displayName,
                        subtitle = "Dark translucent glass on #080B13 canvas",
                        selected = settings.accentTheme == theme,
                        onClick = { onAccentThemeChange(theme) }
                    )
                    Spacer(Modifier.height(6.dp))
                }
            }
        }

        // 6. Privacy, Memory & Limits
        item {
            GlassCard {
                Text("Privacy, Memory & Limits", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(10.dp))
                SettingsToggleRow(
                    title = "Confirm Sensitive Apps",
                    subtitle = "Require explicit approval before acting inside banking, UPI, wallet, or credential apps.",
                    checked = settings.requireConfirmationForSensitiveApps,
                    onCheckedChange = onConfirmSensitiveChange
                )
                SettingsToggleRow(
                    title = "Save Task History",
                    subtitle = "Store redacted task summaries locally in Room.",
                    checked = settings.saveTaskHistory,
                    onCheckedChange = onSaveHistoryChange
                )
                SettingsToggleRow(
                    title = "Task Memory Context",
                    subtitle = "Share last 4 completed task titles as context with the AI planner.",
                    checked = settings.memoryEnabled,
                    onCheckedChange = onMemoryEnabledChange
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Max Steps per Task: ${settings.maxStepsPerTask}",
                    style = MaterialTheme.typography.labelLarge
                )
                Slider(
                    value = settings.maxStepsPerTask.toFloat(),
                    onValueChange = { onMaxStepsChange(it.toInt()) },
                    valueRange = 5f..40f,
                    colors = SliderDefaults.colors(thumbColor = accent.primary, activeTrackColor = accent.primary)
                )
                Text(
                    text = "Task Timeout: ${settings.taskTimeoutSeconds}s",
                    style = MaterialTheme.typography.labelLarge
                )
                Slider(
                    value = settings.taskTimeoutSeconds.toFloat(),
                    onValueChange = { onTimeoutChange(it.toInt()) },
                    valueRange = 30f..300f,
                    colors = SliderDefaults.colors(thumbColor = accent.primary, activeTrackColor = accent.primary)
                )
            }
        }

        // 7. Data Deletion
        item {
            GlassCard(accentBorderColor = SkyDiveColors.Error.copy(alpha = 0.5f)) {
                Text("Data Deletion", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(10.dp))
                GlassButton(
                    text = "Clear Temporary Audio Cache",
                    variant = GlassButtonVariant.SECONDARY,
                    onClick = onClearAudioCache,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                GlassButton(
                    text = "Delete All Task History",
                    variant = GlassButtonVariant.DESTRUCTIVE,
                    onClick = { showWipeHistoryDialog = true },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                GlassButton(
                    text = "Clear All Stored API Keys",
                    variant = GlassButtonVariant.DESTRUCTIVE,
                    onClick = { showWipeKeysDialog = true },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

    if (showWipeHistoryDialog) {
        GlassDialog(
            title = "Delete all history?",
            onDismissRequest = { showWipeHistoryDialog = false },
            accentBorderColor = SkyDiveColors.Error,
            body = { Text("All local task summaries and step logs will be wiped.", style = MaterialTheme.typography.bodyMedium) },
            actions = {
                GlassButton("Cancel", onClick = { showWipeHistoryDialog = false })
                GlassButton(
                    "Delete",
                    variant = GlassButtonVariant.DESTRUCTIVE,
                    onClick = {
                        showWipeHistoryDialog = false
                        onClearHistory()
                    }
                )
            }
        )
    }

    if (showWipeKeysDialog) {
        GlassDialog(
            title = "Clear API keys?",
            onDismissRequest = { showWipeKeysDialog = false },
            accentBorderColor = SkyDiveColors.Error,
            body = { Text("All Keystore-encrypted API keys will be removed from this device.", style = MaterialTheme.typography.bodyMedium) },
            actions = {
                GlassButton("Cancel", onClick = { showWipeKeysDialog = false })
                GlassButton(
                    "Clear Keys",
                    variant = GlassButtonVariant.DESTRUCTIVE,
                    onClick = {
                        showWipeKeysDialog = false
                        onClearSecrets()
                    }
                )
            }
        )
    }
}

@Composable
private fun SecretKeyEditor(
    label: String,
    isConfigured: Boolean,
    draft: String,
    showPlain: Boolean,
    onDraftChange: (String) -> Unit,
    onToggleVisibility: () -> Unit,
    onSave: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, style = MaterialTheme.typography.labelLarge)
            Text(
                text = if (isConfigured) "Saved" else "Not set",
                style = MaterialTheme.typography.labelSmall.copy(
                    color = if (isConfigured) SkyDiveColors.Success else SkyDiveColors.TextMuted
                )
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GlassInput(
                value = draft,
                onValueChange = onDraftChange,
                placeholder = if (isConfigured) "•••••••••••• (replace)" else "Paste key securely",
                visualTransformation = if (showPlain) VisualTransformation.None else PasswordVisualTransformation(),
                trailingContent = {
                    IconButton(onClick = onToggleVisibility) {
                        Icon(
                            imageVector = if (showPlain) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = "Toggle key visibility",
                            tint = SkyDiveColors.TextMuted
                        )
                    }
                },
                modifier = Modifier.weight(1f)
            )
            GlassButton(
                text = "Save",
                variant = GlassButtonVariant.PRIMARY,
                minHeight = 48.dp,
                enabled = draft.isNotBlank(),
                onClick = onSave
            )
        }
    }
}

@Composable
private fun SelectableOptionRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val accent = LocalSkyDiveAccent.current
    val shape = RoundedCornerShape(GlassTokens.RadiusSm)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selected) accent.primary.copy(alpha = 0.16f) else Color(0x55101726))
            .border(
                GlassTokens.BorderWidth,
                if (selected) accent.primary.copy(alpha = 0.55f) else SkyDiveColors.GlassBorderTop.copy(alpha = 0.14f),
                shape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.labelLarge)
            Text(subtitle, style = MaterialTheme.typography.labelSmall)
        }
        if (selected) {
            Text("Active", style = MaterialTheme.typography.labelSmall.copy(color = accent.primary))
        }
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val accent = LocalSkyDiveAccent.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.labelLarge)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = SkyDiveColors.Background,
                checkedTrackColor = accent.primary
            )
        )
    }
}
