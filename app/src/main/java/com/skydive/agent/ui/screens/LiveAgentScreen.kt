package com.skydive.agent.ui.screens

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.skydive.agent.domain.model.ConfirmationRequest
import com.skydive.agent.domain.model.LiveAgentState
import com.skydive.agent.domain.model.RiskLevel
import com.skydive.agent.domain.model.StepLogEntry
import com.skydive.agent.domain.model.TaskStatus
import com.skydive.agent.ui.components.AIOrb
import com.skydive.agent.ui.components.GlassButton
import com.skydive.agent.ui.components.GlassButtonVariant
import com.skydive.agent.ui.components.GlassCard
import com.skydive.agent.ui.components.GlassDialog
import com.skydive.agent.ui.components.GlassStatusBadge
import com.skydive.agent.ui.components.TaskProgressIndicator
import com.skydive.agent.ui.theme.GlassTokens
import com.skydive.agent.ui.theme.SkyDiveColors

@Composable
fun LiveAgentScreen(
    agentState: LiveAgentState,
    isCaptureActive: Boolean,
    previewJpeg: ByteArray?,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStop: () -> Unit,
    onResolveConfirmation: (String, Boolean) -> Unit
) {
    val statusColor = when (agentState.status) {
        TaskStatus.RUNNING -> SkyDiveColors.ElectricBlue
        TaskStatus.PAUSED -> SkyDiveColors.Warning
        TaskStatus.AWAITING_CONFIRMATION -> SkyDiveColors.Warning
        TaskStatus.COMPLETED -> SkyDiveColors.Success
        TaskStatus.FAILED -> SkyDiveColors.Error
        TaskStatus.STOPPED -> SkyDiveColors.TextMuted
        null -> SkyDiveColors.TextMuted
    }

    val previewBitmap = remember(previewJpeg) {
        previewJpeg?.let { bytes ->
            runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }.getOrNull()
        }
    }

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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Live Agent",
                    style = MaterialTheme.typography.headlineMedium
                )
                GlassStatusBadge(
                    label = agentState.status?.name?.replace('_', ' ') ?: "IDLE",
                    dotColor = statusColor
                )
            }
        }

        // Current Task + Orb + Progress
        item {
            GlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    AIOrb(
                        state = agentState.orbState,
                        size = 78.dp
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = agentState.taskTitle.ifBlank { "No active task" },
                            style = MaterialTheme.typography.titleMedium
                        )
                        if (agentState.originalCommand.isNotBlank()) {
                            Text(
                                text = "Transcript: \"${agentState.originalCommand}\"",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                TaskProgressIndicator(
                    currentStep = agentState.currentStep,
                    maxSteps = agentState.maxSteps,
                    label = agentState.currentActionLabel.ifBlank { "Waiting for command" },
                    isActive = agentState.isRunning && !agentState.isPaused
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "Action summary",
                    style = MaterialTheme.typography.labelSmall
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = agentState.currentExplanation.ifBlank {
                        "Short user-facing action explanations appear here during execution."
                    },
                    style = MaterialTheme.typography.bodyLarge
                )
                if (!agentState.errorMessage.isNullOrBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = agentState.errorMessage,
                        style = MaterialTheme.typography.bodyMedium.copy(color = SkyDiveColors.Error)
                    )
                }
            }
        }

        // Controls (Pause/Resume + Stop)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (agentState.isPaused) {
                    GlassButton(
                        text = "Resume",
                        icon = Icons.Rounded.PlayArrow,
                        variant = GlassButtonVariant.PRIMARY,
                        enabled = agentState.isRunning,
                        onClick = onResume,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    GlassButton(
                        text = "Pause",
                        icon = Icons.Rounded.Pause,
                        variant = GlassButtonVariant.SECONDARY,
                        enabled = agentState.isRunning,
                        onClick = onPause,
                        modifier = Modifier.weight(1f)
                    )
                }
                GlassButton(
                    text = "Stop",
                    icon = Icons.Rounded.Stop,
                    variant = GlassButtonVariant.DESTRUCTIVE,
                    enabled = agentState.isRunning,
                    onClick = onStop,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Screen Preview Card (in-memory only when authorized)
        item {
            GlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Screen Context",
                        style = MaterialTheme.typography.titleMedium
                    )
                    GlassStatusBadge(
                        label = if (isCaptureActive) "Capture On" else "Semantics Only",
                        dotColor = if (isCaptureActive) SkyDiveColors.CyanGlow else SkyDiveColors.Success
                    )
                }
                Spacer(Modifier.height(10.dp))
                if (previewBitmap != null && isCaptureActive) {
                    Image(
                        bitmap = previewBitmap.asImageBitmap(),
                        contentDescription = "Authorized in-memory screen preview",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                            .clip(RoundedCornerShape(GlassTokens.RadiusSm)),
                        contentScale = ContentScale.Fit
                    )
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(GlassTokens.RadiusSm))
                            .background(Color(0x660B101D))
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = SkyDiveColors.TextMuted,
                            modifier = Modifier.size(20.dp)
                        )
                        Column {
                            Text(
                                text = agentState.latestScreenSummary.ifBlank { "No screenshot stored" },
                                style = MaterialTheme.typography.labelLarge
                            )
                            Text(
                                text = "SkyDive prefers Accessibility text over screenshots. Enable opt-in capture in Settings if visual context is needed.",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            }
        }

        // Action Timeline
        item {
            Text(
                text = "Execution Steps (${agentState.steps.size})",
                style = MaterialTheme.typography.titleMedium
            )
        }

        if (agentState.steps.isEmpty()) {
            item {
                GlassCard {
                    Text(
                        text = "Action steps will appear here as SkyDive executes and verifies each screen transition.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        } else {
            items(agentState.steps, key = { "${it.stepIndex}_${it.timestampMs}" }) { step ->
                StepTimelineRow(step)
            }
        }
    }

    // Confirmation dialog for sensitive actions
    val pending = agentState.pendingConfirmation
    if (pending != null) {
        SensitiveConfirmationDialog(
            request = pending,
            onApprove = { onResolveConfirmation(pending.id, true) },
            onDeny = { onResolveConfirmation(pending.id, false) }
        )
    }
}

@Composable
private fun StepTimelineRow(step: StepLogEntry) {
    val color = if (step.succeeded) SkyDiveColors.Success else SkyDiveColors.Error
    GlassCard(contentPadding = PaddingValues(14.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .background(color.copy(alpha = 0.14f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (step.succeeded) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(16.dp)
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "${step.stepIndex}. ${step.actionType.name.replace('_', ' ')}",
                    style = MaterialTheme.typography.labelLarge
                )
                Text(
                    text = step.explanation,
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = step.targetSummary + if (step.verified) " • Verified" else "",
                    style = MaterialTheme.typography.labelSmall.copy(color = SkyDiveColors.TextMuted)
                )
            }
        }
    }
}

@Composable
private fun SensitiveConfirmationDialog(
    request: ConfirmationRequest,
    onApprove: () -> Unit,
    onDeny: () -> Unit
) {
    val riskColor = when (request.riskLevel) {
        RiskLevel.HIGH -> SkyDiveColors.Error
        RiskLevel.MEDIUM -> SkyDiveColors.Warning
        RiskLevel.LOW -> SkyDiveColors.ElectricBlue
    }
    GlassDialog(
        title = request.title,
        onDismissRequest = onDeny,
        accentBorderColor = riskColor,
        badge = {
            GlassStatusBadge(
                label = "${request.riskLevel.name} RISK",
                dotColor = riskColor
            )
        },
        body = {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Security,
                    contentDescription = null,
                    tint = riskColor,
                    modifier = Modifier.size(22.dp)
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = request.summary,
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Text(
                        text = request.reason,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    if (!request.targetApp.isNullOrBlank()) {
                        Text(
                            text = "App: ${request.targetApp}",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }
        },
        actions = {
            GlassButton(
                text = "Deny",
                variant = GlassButtonVariant.DESTRUCTIVE,
                onClick = onDeny
            )
            GlassButton(
                text = "Approve",
                variant = GlassButtonVariant.PRIMARY,
                onClick = onApprove
            )
        }
    )
}
