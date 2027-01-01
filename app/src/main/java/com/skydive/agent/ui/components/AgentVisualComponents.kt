package com.skydive.agent.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.skydive.agent.domain.model.OrbState
import com.skydive.agent.ui.theme.GlassTokens
import com.skydive.agent.ui.theme.LocalSkyDiveAccent
import com.skydive.agent.ui.theme.SkyDiveColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Central GPU-friendly animated AI Orb supporting all 6 required states:
 * IDLE, LISTENING (waveform reactive), THINKING (rotating orbital particles),
 * EXECUTING (animated activity ring), COMPLETED (emerald glow), ERROR (coral pulse).
 */
@Composable
fun AIOrb(
    state: OrbState,
    rmsLevel: Float = 0f,
    size: Dp = 196.dp,
    modifier: Modifier = Modifier
) {
    val accent = LocalSkyDiveAccent.current
    val transition = rememberInfiniteTransition(label = "ai_orb")

    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 5200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orb_phase"
    )
    val spinDeg by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orb_spin"
    )
    val breathe by transition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orb_breathe"
    )
    val smoothedRms by animateFloatAsState(
        targetValue = rmsLevel.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 120),
        label = "orb_rms"
    )

    val coreColor by animateColorAsState(
        targetValue = when (state) {
            OrbState.IDLE -> accent.primary
            OrbState.LISTENING -> SkyDiveColors.CyanGlow
            OrbState.THINKING -> accent.secondary
            OrbState.EXECUTING -> accent.primary
            OrbState.COMPLETED -> SkyDiveColors.Success
            OrbState.ERROR -> SkyDiveColors.Error
        },
        animationSpec = tween(350),
        label = "orb_core_color"
    )

    val secondaryColor by animateColorAsState(
        targetValue = when (state) {
            OrbState.COMPLETED -> Color(0xFF10B981)
            OrbState.ERROR -> Color(0xFFEF4444)
            else -> accent.secondary
        },
        animationSpec = tween(350),
        label = "orb_sec_color"
    )

    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(size)) {
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            val baseRadius = this.size.minDimension * 0.30f
            val dynamicScale = when (state) {
                OrbState.LISTENING -> 1f + smoothedRms * 0.18f
                OrbState.ERROR -> 0.97f + (breathe - 0.94f) * 0.7f
                else -> breathe
            }
            val r = baseRadius * dynamicScale

            // Outer soft ambient halo (no BlurMaskFilter needed for 60 FPS GPU safety)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        coreColor.copy(alpha = 0.28f),
                        secondaryColor.copy(alpha = 0.10f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = r * 1.95f
                ),
                center = center,
                radius = r * 1.95f
            )

            // Subtle glass containment ring
            drawCircle(
                color = Color(0x28FFFFFF),
                radius = r * 1.24f,
                center = center,
                style = Stroke(width = 1.2.dp.toPx())
            )

            // State-specific outer kinetic layer
            when (state) {
                OrbState.LISTENING -> {
                    val bars = 36
                    val innerR = r * 1.15f
                    for (i in 0 until bars) {
                        val angle = (i.toFloat() / bars) * (2f * PI.toFloat())
                        val wave = (sin(angle * 4f + phase * 2.5f) * 0.5f + 0.5f)
                        val barLen = (6.dp.toPx() + (18.dp.toPx() * smoothedRms * wave))
                        val start = Offset(
                            center.x + cos(angle) * innerR,
                            center.y + sin(angle) * innerR
                        )
                        val end = Offset(
                            center.x + cos(angle) * (innerR + barLen),
                            center.y + sin(angle) * (innerR + barLen)
                        )
                        drawLine(
                            color = coreColor.copy(alpha = 0.45f + 0.45f * wave),
                            start = start,
                            end = end,
                            strokeWidth = 2.6.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                }
                OrbState.THINKING -> {
                    val particleCount = 10
                    val orbitR = r * 1.32f
                    for (i in 0 until particleCount) {
                        val angle = (phase + (i.toFloat() / particleCount) * (2f * PI.toFloat()))
                        val px = center.x + cos(angle) * orbitR
                        val py = center.y + sin(angle) * orbitR * 0.90f
                        val pSize = (2.8f + (i % 3) * 1.4f).dp.toPx()
                        drawCircle(
                            color = if (i % 2 == 0) coreColor else secondaryColor,
                            radius = pSize,
                            center = Offset(px, py),
                            alpha = 0.40f + 0.55f * ((sin(angle * 2f) + 1f) / 2f)
                        )
                    }
                }
                OrbState.EXECUTING -> {
                    val ringRadius = r * 1.30f
                    drawArc(
                        brush = Brush.sweepGradient(
                            colors = listOf(Color.Transparent, coreColor, secondaryColor, coreColor),
                            center = center
                        ),
                        startAngle = spinDeg,
                        sweepAngle = 220f,
                        useCenter = false,
                        topLeft = Offset(center.x - ringRadius, center.y - ringRadius),
                        size = Size(ringRadius * 2f, ringRadius * 2f),
                        style = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
                OrbState.COMPLETED -> {
                    drawCircle(
                        color = SkyDiveColors.Success.copy(alpha = 0.45f),
                        radius = r * 1.30f,
                        center = center,
                        style = Stroke(width = 2.6.dp.toPx())
                    )
                }
                OrbState.ERROR -> {
                    drawCircle(
                        color = SkyDiveColors.Error.copy(alpha = 0.55f),
                        radius = r * (1.28f + (breathe - 0.94f) * 0.8f),
                        center = center,
                        style = Stroke(width = 2.5.dp.toPx())
                    )
                }
                OrbState.IDLE -> Unit
            }

            // Inner glass sphere body
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xF5FFFFFF).copy(alpha = 0.38f),
                        coreColor.copy(alpha = 0.78f),
                        secondaryColor.copy(alpha = 0.55f),
                        Color(0xCC0D1322)
                    ),
                    center = Offset(center.x - r * 0.28f, center.y - r * 0.28f),
                    radius = r * 1.45f
                ),
                radius = r,
                center = center
            )

            // Crisp specular top-left arc
            drawArc(
                color = Color(0x88FFFFFF),
                startAngle = 205f,
                sweepAngle = 72f,
                useCenter = false,
                topLeft = Offset(center.x - r * 0.86f, center.y - r * 0.86f),
                size = Size(r * 1.72f, r * 1.72f),
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
            )
        }
    }
}

@Composable
fun AnimatedWaveform(
    active: Boolean,
    rmsLevel: Float,
    modifier: Modifier = Modifier,
    barCount: Int = 20,
    height: Dp = 32.dp
) {
    val accent = LocalSkyDiveAccent.current
    val transition = rememberInfiniteTransition(label = "waveform")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(1500, easing = LinearEasing)),
        label = "wave_phase"
    )
    val level by animateFloatAsState(
        targetValue = if (active) rmsLevel.coerceIn(0.12f, 1f) else 0.08f,
        animationSpec = tween(100),
        label = "wave_level"
    )

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
    ) {
        val gap = size.width / (barCount * 2f)
        val barWidth = gap.coerceAtLeast(3.dp.toPx())
        val totalW = barCount * barWidth + (barCount - 1) * gap
        val startX = (size.width - totalW) / 2f
        val centerY = size.height / 2f

        for (i in 0 until barCount) {
            val norm = i.toFloat() / (barCount - 1).coerceAtLeast(1)
            val envelope = sin(norm * PI).toFloat()
            val wave = if (active) (sin(phase * 2f + i * 0.55f) * 0.45f + 0.55f) else 0.35f
            val h = (size.height * (0.14f + 0.84f * envelope * wave * level))
                .coerceIn(3.dp.toPx(), size.height)
            val x = startX + i * (barWidth + gap)
            drawRoundRect(
                brush = Brush.verticalGradient(listOf(accent.primary, accent.secondary)),
                topLeft = Offset(x, centerY - h / 2f),
                size = Size(barWidth, h),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
                alpha = if (active) 0.90f else 0.35f
            )
        }
    }
}

@Composable
fun GlassMicrophoneButton(
    isListening: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 76.dp,
    enabled: Boolean = true
) {
    val accent = LocalSkyDiveAccent.current
    val haptic = LocalHapticFeedback.current
    val ringColor by animateColorAsState(
        targetValue = if (isListening) SkyDiveColors.CyanGlow else accent.primary,
        label = "mic_ring"
    )
    val bgBrush = if (isListening) {
        Brush.linearGradient(listOf(SkyDiveColors.CyanGlow.copy(alpha = 0.88f), accent.secondary.copy(alpha = 0.88f)))
    } else {
        Brush.linearGradient(listOf(accent.primary.copy(alpha = 0.28f), accent.secondary.copy(alpha = 0.22f)))
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(bgBrush, CircleShape)
            .border(1.5.dp, ringColor.copy(alpha = if (isListening) 0.9f else 0.5f), CircleShape)
            .clickable(enabled = enabled) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onClick()
            },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = if (isListening) Icons.Rounded.Stop else Icons.Rounded.Mic,
            contentDescription = if (isListening) "Stop listening" else "Start voice command",
            tint = if (isListening) SkyDiveColors.Background else SkyDiveColors.TextPrimary,
            modifier = Modifier.size(size * 0.42f)
        )
    }
}

@Composable
fun TaskProgressIndicator(
    currentStep: Int,
    maxSteps: Int,
    label: String,
    isActive: Boolean,
    modifier: Modifier = Modifier
) {
    val accent = LocalSkyDiveAccent.current
    val safeMax = maxSteps.coerceAtLeast(1)
    val targetProgress = (currentStep.toFloat() / safeMax.toFloat()).coerceIn(0f, 1f)
    val progress by animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = tween(420),
        label = "task_progress"
    )
    val transition = rememberInfiniteTransition(label = "progress_pulse")
    val pulse by transition.animateFloat(
        initialValue = 0.4f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "pulse_alpha"
    )

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(color = SkyDiveColors.TextSecondary)
            )
            Text(
                text = "Step $currentStep / $safeMax",
                style = MaterialTheme.typography.labelSmall.copy(color = accent.primary)
            )
        }
        Spacer(Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(GlassTokens.RadiusPill))
                .background(Color(0x22FFFFFF))
        ) {
            val fillFraction = if (isActive && progress < 0.06f) 0.08f else progress
            Box(
                modifier = Modifier
                    .fillMaxWidth(fillFraction)
                    .height(6.dp)
                    .clip(RoundedCornerShape(GlassTokens.RadiusPill))
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                accent.primary.copy(alpha = if (isActive) pulse else 1f),
                                accent.secondary
                            )
                        )
                    )
            )
        }
    }
}
