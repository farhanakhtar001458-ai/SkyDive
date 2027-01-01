package com.skydive.agent.ui.components

import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.size
import com.skydive.agent.ui.theme.LocalSkyDiveAccent
import com.skydive.agent.ui.theme.SkyDiveColors

/**
 * Root ambient backdrop for SkyDive.
 * Performance rule: RenderEffect blur is applied ONLY to this single soft radial light layer
 * (API 31+), NEVER on individual scrolling glass cards or buttons.
 */
@Composable
fun SkyDiveAmbientBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val accent = LocalSkyDiveAccent.current
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(SkyDiveColors.Background)
    ) {
        val blurModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Modifier.graphicsLayer {
                renderEffect = RenderEffect.createBlurEffect(
                    110f,
                    110f,
                    Shader.TileMode.CLAMP
                ).asComposeRenderEffect()
            }
        } else {
            Modifier
        }

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .then(blurModifier)
        ) {
            val w = size.width
            val h = size.height

            // Restrained top-left cool blue ambient light
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(accent.ambientTopLeft, Color.Transparent),
                    center = Offset(w * 0.18f, h * 0.14f),
                    radius = w * 0.82f
                ),
                center = Offset(w * 0.18f, h * 0.14f),
                radius = w * 0.82f
            )

            // Restrained bottom-right soft violet ambient light
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(accent.ambientBottomRight, Color.Transparent),
                    center = Offset(w * 0.86f, h * 0.78f),
                    radius = w * 0.78f
                ),
                center = Offset(w * 0.86f, h * 0.78f),
                radius = w * 0.78f
            )

            // Faint center orb halo for depth
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(accent.primary.copy(alpha = 0.06f), Color.Transparent),
                    center = Offset(w * 0.5f, h * 0.36f),
                    radius = w * 0.52f
                ),
                center = Offset(w * 0.5f, h * 0.36f),
                radius = w * 0.52f
            )
        }

        content()
    }
}

@Composable
fun SkyDiveLogo(
    size: Dp = 36.dp,
    modifier: Modifier = Modifier
) {
    val accent = LocalSkyDiveAccent.current
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val grad = Brush.linearGradient(listOf(accent.primary, accent.secondary))

        // Outer glass ring
        drawCircle(
            brush = grad,
            radius = w * 0.44f,
            style = Stroke(width = w * 0.055f),
            alpha = 0.75f
        )

        // Upper wing chevron
        val wing = Path().apply {
            moveTo(w * 0.50f, h * 0.22f)
            lineTo(w * 0.78f, h * 0.47f)
            lineTo(w * 0.65f, h * 0.52f)
            lineTo(w * 0.50f, h * 0.38f)
            lineTo(w * 0.35f, h * 0.52f)
            lineTo(w * 0.22f, h * 0.47f)
            close()
        }
        drawPath(wing, brush = grad)

        // Lower prism core
        val core = Path().apply {
            moveTo(w * 0.50f, h * 0.44f)
            lineTo(w * 0.69f, h * 0.62f)
            lineTo(w * 0.50f, h * 0.82f)
            lineTo(w * 0.31f, h * 0.62f)
            close()
        }
        drawPath(core, brush = grad, alpha = 0.92f)

        // Center specular spark
        drawCircle(
            color = SkyDiveColors.TextPrimary,
            radius = w * 0.06f,
            center = Offset(w * 0.50f, h * 0.55f)
        )
    }
}
