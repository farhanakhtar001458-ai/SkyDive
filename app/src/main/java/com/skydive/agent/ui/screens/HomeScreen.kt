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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RemoveRedEye
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.skydive.agent.domain.model.ConnectionState
import com.skydive.agent.domain.model.LiveAgentState
import com.skydive.agent.domain.model.OrbState
import com.skydive.agent.domain.model.TaskRecord
import com.skydive.agent.domain.model.TaskStatus
import com.skydive.agent.domain.model.VoiceState
import com.skydive.agent.ui.components.AIOrb
import com.skydive.agent.ui.components.AnimatedWaveform
import com.skydive.agent.ui.components.GlassCard
import com.skydive.agent.ui.components.GlassInput
import com.skydive.agent.ui.components.GlassMicrophoneButton
import com.skydive.agent.ui.components.GlassStatusBadge
import com.skydive.agent.ui.components.SkyDiveLogo
import com.skydive.agent.ui.theme.GlassTokens
import com.skydive.agent.ui.theme.LocalSkyDiveAccent
import com.skydive.agent.ui.theme.SkyDiveColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class QuickAction(
    val label: String,
    val command: String,
    val icon: ImageVector
)

private val QUICK_ACTIONS = listOf(
    QuickAction("Open YouTube", "Open YouTube", Icons.Rounded.PlayArrow),
    QuickAction("Read Screen", "Read screen", Icons.Rounded.RemoveRedEye),
    QuickAction("Explain Screen", "Explain what is on screen right now", Icons.Rounded.AutoAwesome),
    QuickAction("Wi-Fi Settings", "Open Wi-Fi settings", Icons.Rounded.Wifi),
    QuickAction("Settings", "Open Settings", Icons.Rounded.Tune)
)

@Composable
fun HomeScreen(
    greeting: String,
    connectionState: ConnectionState,
    orbState: OrbState,
    rmsLevel: Float,
    voiceState: VoiceState,
    isWhisperRecording: Boolean,
    agentState: LiveAgentState,
    isAccessibilityConnected: Boolean,
    recentTasks: List<TaskRecord>,
    onMicClick: () -> Unit,
    onSendCommand: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenLiveAgent: () -> Unit,
    onOpenHistoryTask: (TaskRecord) -> Unit,
    onRequestAccessibilitySetup: () -> Unit
) {
    val accent = LocalSkyDiveAccent.current
    var commandText by rememberSaveable { mutableStateOf("") }

    val isListening = isWhisperRecording || voiceState is VoiceState.Listening || voiceState is VoiceState.Partial
    val (connLabel, connColor) = when (connectionState) {
        ConnectionState.READY_CLOUD -> "AI Ready" to SkyDiveColors.Success
        ConnectionState.READY_LOCAL_BASIC -> "Local Basic" to SkyDiveColors.CyanGlow
        ConnectionState.NEEDS_API_KEY -> "Add API Key" to SkyDiveColors.Warning
        ConnectionState.OFFLINE -> "Offline" to SkyDiveColors.Error
    }

    val statusText = when {
        isWhisperRecording -> "Recording for Whisper... tap to finish"
        voiceState is VoiceState.Partial -> voiceState.text
        voiceState is VoiceState.Listening -> "Listening... speak naturally in English, Hindi, or Hinglish"
        voiceState is VoiceState.Transcribing -> "Transcribing your command..."
        voiceState is VoiceState.Error -> voiceState.message
        voiceState is VoiceState.Unavailable -> "Speech recognition unavailable on this device"
        agentState.isRunning -> agentState.currentExplanation.ifBlank { "Executing task..." }
        else -> "Tap the mic or type a command"
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = GlassTokens.ScreenHorizontalPadding,
            end = GlassTokens.ScreenHorizontalPadding,
            top = 12.dp,
            bottom = GlassTokens.BottomNavClearance
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Header: Logo, app name, connection badge, settings shortcut
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SkyDiveLogo(size = 36.dp)
                    Column {
                        Text(
                            text = "SkyDive",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold)
                        )
                        Text(
                            text = "Android AI Agent",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GlassStatusBadge(
                        label = connLabel,
                        dotColor = connColor,
                        onClick = onOpenSettings
                    )
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(Color(0x8A151E30))
                            .border(GlassTokens.BorderWidth, SkyDiveColors.GlassBorderTop.copy(alpha = 0.25f), CircleShape)
                            .clickable(onClick = onOpenSettings),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Settings",
                            tint = SkyDiveColors.TextPrimary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }
        }

        // 2. Greeting
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "$greeting,",
                    style = MaterialTheme.typography.bodyLarge.copy(color = SkyDiveColors.TextSecondary)
                )
                Text(
                    text = "What should I do on your phone?",
                    style = MaterialTheme.typography.displaySmall
                )
            }
        }

        // Accessibility notice banner if not yet connected
        if (!isAccessibilityConnected) {
            item {
                GlassCard(
                    onClick = onRequestAccessibilitySetup,
                    accentBorderColor = SkyDiveColors.Warning,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "UI Assistant Permission Off",
                                style = MaterialTheme.typography.labelLarge.copy(color = SkyDiveColors.Warning)
                            )
                            Text(
                                text = "Tap to review disclosure & enable Accessibility to read or tap apps.",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Enable",
                            style = MaterialTheme.typography.labelLarge.copy(color = accent.primary)
                        )
                    }
                }
            }
        }

        // 3. Central Orb + Waveform + Large Mic + Live Status
        item {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier.clickable(enabled = agentState.isRunning, onClick = onOpenLiveAgent),
                    contentAlignment = Alignment.Center
                ) {
                    AIOrb(
                        state = orbState,
                        rmsLevel = if (isWhisperRecording) 0.55f else rmsLevel,
                        size = 188.dp
                    )
                }

                AnimatedWaveform(
                    active = isListening,
                    rmsLevel = if (isWhisperRecording) 0.6f else rmsLevel,
                    modifier = Modifier.padding(horizontal = 42.dp),
                    height = 28.dp
                )

                Spacer(Modifier.height(8.dp))

                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = if (voiceState is VoiceState.Error) SkyDiveColors.Error else SkyDiveColors.TextSecondary
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(Modifier.height(14.dp))

                GlassMicrophoneButton(
                    isListening = isListening,
                    onClick = onMicClick,
                    size = 76.dp
                )
            }
        }

        // 4. Text command bar
        item {
            GlassInput(
                value = commandText,
                onValueChange = { commandText = it },
                placeholder = "Ask SkyDive (e.g. \"YouTube kholo\")...",
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(
                    onSend = {
                        if (commandText.isNotBlank()) {
                            onSendCommand(commandText)
                            commandText = ""
                        }
                    }
                ),
                trailingContent = {
                    IconButton(
                        enabled = commandText.isNotBlank(),
                        onClick = {
                            onSendCommand(commandText)
                            commandText = ""
                        }
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "Send command",
                            tint = if (commandText.isNotBlank()) accent.primary else SkyDiveColors.TextMuted
                        )
                    }
                }
            )
        }

        // 5. Quick action shortcuts
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Quick Actions",
                    style = MaterialTheme.typography.titleMedium
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(QUICK_ACTIONS, key = { it.label }) { qa ->
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(GlassTokens.RadiusPill))
                                .background(Color(0x96141E30))
                                .border(
                                    GlassTokens.BorderWidth,
                                    SkyDiveColors.GlassBorderTop.copy(alpha = 0.22f),
                                    RoundedCornerShape(GlassTokens.RadiusPill)
                                )
                                .clickable { onSendCommand(qa.command) }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Icon(
                                imageVector = qa.icon,
                                contentDescription = null,
                                tint = accent.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = qa.label,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }
        }

        // 6. Recent task history
        item {
            Text(
                text = "Recent Tasks",
                style = MaterialTheme.typography.titleMedium
            )
        }

        if (recentTasks.isEmpty()) {
            item {
                GlassCard {
                    Text(
                        text = "No tasks yet",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Try tapping a quick action or speaking a command like \"Open Settings\" or \"Screen padho\".",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        } else {
            items(recentTasks, key = { it.id }) { task ->
                RecentTaskCard(task = task, onClick = { onOpenHistoryTask(task) })
            }
        }
    }
}

@Composable
private fun RecentTaskCard(
    task: TaskRecord,
    onClick: () -> Unit
) {
    val statusColor = when (task.status) {
        TaskStatus.COMPLETED -> SkyDiveColors.Success
        TaskStatus.FAILED -> SkyDiveColors.Error
        TaskStatus.STOPPED -> SkyDiveColors.Warning
        else -> SkyDiveColors.ElectricBlue
    }
    val icon = when (task.status) {
        TaskStatus.COMPLETED -> Icons.Rounded.CheckCircle
        TaskStatus.FAILED -> Icons.Rounded.ErrorOutline
        else -> Icons.Rounded.AutoAwesome
    }
    val formatter = SimpleDateFormat("hh:mm a", Locale.getDefault())

    GlassCard(
        onClick = onClick,
        contentPadding = PaddingValues(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .background(statusColor.copy(alpha = 0.14f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = statusColor,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = task.summary,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = formatter.format(Date(task.startedAtMs)),
                style = MaterialTheme.typography.labelSmall
            )
        }
    }
}
