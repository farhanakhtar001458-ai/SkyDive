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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.skydive.agent.domain.model.TaskRecord
import com.skydive.agent.domain.model.TaskStatus
import com.skydive.agent.ui.components.GlassBottomSheet
import com.skydive.agent.ui.components.GlassButton
import com.skydive.agent.ui.components.GlassButtonVariant
import com.skydive.agent.ui.components.GlassCard
import com.skydive.agent.ui.components.GlassDialog
import com.skydive.agent.ui.components.GlassStatusBadge
import com.skydive.agent.ui.theme.GlassTokens
import com.skydive.agent.ui.theme.LocalSkyDiveAccent
import com.skydive.agent.ui.theme.SkyDiveColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val HISTORY_FILTERS: List<Pair<String, TaskStatus?>> = listOf(
    "All" to null,
    "Completed" to TaskStatus.COMPLETED,
    "Failed" to TaskStatus.FAILED,
    "Stopped" to TaskStatus.STOPPED
)

@Composable
fun TaskHistoryScreen(
    tasks: List<TaskRecord>,
    selectedFilter: TaskStatus?,
    selectedDetail: TaskRecord?,
    onSelectFilter: (TaskStatus?) -> Unit,
    onOpenTask: (String) -> Unit,
    onDismissDetail: () -> Unit,
    onDeleteTask: (String) -> Unit,
    onClearAll: () -> Unit
) {
    val accent = LocalSkyDiveAccent.current
    var showClearConfirm by remember { mutableStateOf(false) }

    val filtered = remember(tasks, selectedFilter) {
        if (selectedFilter == null) tasks else tasks.filter { it.status == selectedFilter }
    }
    val dateFormat = remember { SimpleDateFormat("MMM d, hh:mm a", Locale.getDefault()) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = GlassTokens.ScreenHorizontalPadding,
            end = GlassTokens.ScreenHorizontalPadding,
            top = 12.dp,
            bottom = GlassTokens.BottomNavClearance
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Task History",
                    style = MaterialTheme.typography.headlineMedium
                )
                if (tasks.isNotEmpty()) {
                    GlassButton(
                        text = "Clear All",
                        variant = GlassButtonVariant.DESTRUCTIVE,
                        minHeight = 36.dp,
                        onClick = { showClearConfirm = true }
                    )
                }
            }
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(HISTORY_FILTERS, key = { it.first }) { (label, status) ->
                    val selected = selectedFilter == status
                    val shape = RoundedCornerShape(GlassTokens.RadiusPill)
                    Box(
                        modifier = Modifier
                            .clip(shape)
                            .background(if (selected) accent.primary.copy(alpha = 0.22f) else Color(0x88141E30))
                            .border(
                                GlassTokens.BorderWidth,
                                if (selected) accent.primary.copy(alpha = 0.55f) else SkyDiveColors.GlassBorderTop.copy(alpha = 0.18f),
                                shape
                            )
                            .clickable { onSelectFilter(status) }
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge.copy(
                                color = if (selected) SkyDiveColors.TextPrimary else SkyDiveColors.TextSecondary
                            )
                        )
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                GlassCard {
                    Text(
                        text = if (selectedFilter == null) "No recorded tasks yet" else "No tasks match this filter",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Completed, failed, and stopped task summaries appear here when history saving is enabled.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        } else {
            items(filtered, key = { it.id }) { task ->
                val badgeColor = when (task.status) {
                    TaskStatus.COMPLETED -> SkyDiveColors.Success
                    TaskStatus.FAILED -> SkyDiveColors.Error
                    TaskStatus.STOPPED -> SkyDiveColors.Warning
                    else -> SkyDiveColors.ElectricBlue
                }
                GlassCard(
                    onClick = { onOpenTask(task.id) },
                    contentPadding = PaddingValues(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = task.title,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        GlassStatusBadge(label = task.status.name, dotColor = badgeColor)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = task.summary,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${dateFormat.format(Date(task.startedAtMs))} • ${formatDuration(task.durationMs)} • ${task.stepCount} steps",
                            style = MaterialTheme.typography.labelSmall
                        )
                        IconButton(
                            onClick = { onDeleteTask(task.id) },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Delete task",
                                tint = SkyDiveColors.TextMuted,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (selectedDetail != null) {
        GlassBottomSheet(title = selectedDetail.title, onDismiss = onDismissDetail) {
            Text(
                text = "Command: \"${selectedDetail.originalCommand}\"",
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Provider: ${selectedDetail.providerUsed} • Duration: ${formatDuration(selectedDetail.durationMs)}",
                style = MaterialTheme.typography.labelSmall
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = selectedDetail.summary,
                style = MaterialTheme.typography.bodyLarge
            )
            if (selectedDetail.steps.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "Action Summary",
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(Modifier.height(8.dp))
                selectedDetail.steps.take(12).forEach { step ->
                    Text(
                        text = "${step.stepIndex}. ${step.actionType.name}: ${step.explanation}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(4.dp))
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GlassButton(
                    text = "Delete",
                    variant = GlassButtonVariant.DESTRUCTIVE,
                    onClick = { onDeleteTask(selectedDetail.id) },
                    modifier = Modifier.weight(1f)
                )
                GlassButton(
                    text = "Close",
                    variant = GlassButtonVariant.SECONDARY,
                    onClick = onDismissDetail,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    if (showClearConfirm) {
        GlassDialog(
            title = "Delete all task history?",
            onDismissRequest = { showClearConfirm = false },
            accentBorderColor = SkyDiveColors.Error,
            body = {
                Text(
                    text = "This permanently removes every saved task summary and step log from this device.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            actions = {
                GlassButton(
                    text = "Cancel",
                    variant = GlassButtonVariant.SECONDARY,
                    onClick = { showClearConfirm = false }
                )
                GlassButton(
                    text = "Delete All",
                    variant = GlassButtonVariant.DESTRUCTIVE,
                    onClick = {
                        showClearConfirm = false
                        onClearAll()
                    }
                )
            }
        )
    }
}

private fun formatDuration(ms: Long): String {
    if (ms <= 0L) return "0s"
    val secs = ms / 1000L
    return if (secs < 60L) "${secs}s" else "${secs / 60L}m ${secs % 60L}s"
}
