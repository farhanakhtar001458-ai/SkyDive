package com.skydive.agent.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.skydive.agent.domain.model.AccentTheme

object SkyDiveColors {
    // Base dark canvas
    val Background = Color(0xFF080B13)
    val BackgroundElevated = Color(0xFF0E1320)

    // Translucent glass fills (layered over dark canvas)
    val GlassSurface = Color(0x9E111827)      // ~62% deep slate
    val GlassSurfaceStrong = Color(0xCC0F1624) // ~80% for dialogs/sheets
    val GlassHighlight = Color(0x18FFFFFF)    // ~9% top specular sheen
    val GlassSubtle = Color(0x0DFFFFFF)       // ~5% subtle hover/fill
    val GlassBorderTop = Color(0x38FFFFFF)    // ~22% crisp hairline top
    val GlassBorderBottom = Color(0x0FFFFFFF) // ~6% fading hairline bottom

    // Primary illumination accents (restrained Apple-inspired dark glass)
    val ElectricBlue = Color(0xFF60A5FA)
    val DeepBlue = Color(0xFF2563EB)
    val AmbientBlue = Color(0xFF1D4ED8)
    val SoftViolet = Color(0xFFA78BFA)
    val AmbientViolet = Color(0xFF6D28D9)

    // Semantic status colors (high legibility on #080B13)
    val Success = Color(0xFF34D399)
    val Warning = Color(0xFFFBBF24)
    val Error = Color(0xFFF87171)
    val CyanGlow = Color(0xFF38BDF8)

    // Accessible typography colors
    val TextPrimary = Color(0xFFF8FAFC)
    val TextSecondary = Color(0xFFCBD5E1)
    val TextMuted = Color(0xFF94A3B8)
    val Divider = Color(0x1AFFFFFF)
}

@Immutable
data class SkyDiveAccentPalette(
    val primary: Color,
    val secondary: Color,
    val ambientTopLeft: Color,
    val ambientBottomRight: Color
) {
    companion object {
        fun forTheme(theme: AccentTheme): SkyDiveAccentPalette = when (theme) {
            AccentTheme.MIDNIGHT_BLUE -> SkyDiveAccentPalette(
                primary = SkyDiveColors.ElectricBlue,
                secondary = SkyDiveColors.SoftViolet,
                ambientTopLeft = SkyDiveColors.AmbientBlue.copy(alpha = 0.22f),
                ambientBottomRight = SkyDiveColors.AmbientViolet.copy(alpha = 0.16f)
            )
            AccentTheme.DEEP_VIOLET -> SkyDiveAccentPalette(
                primary = SkyDiveColors.SoftViolet,
                secondary = SkyDiveColors.ElectricBlue,
                ambientTopLeft = SkyDiveColors.AmbientViolet.copy(alpha = 0.24f),
                ambientBottomRight = SkyDiveColors.AmbientBlue.copy(alpha = 0.14f)
            )
            AccentTheme.OBSIDIAN_NEUTRAL -> SkyDiveAccentPalette(
                primary = Color(0xFFD1D5DB),
                secondary = SkyDiveColors.ElectricBlue.copy(alpha = 0.85f),
                ambientTopLeft = Color(0xFF334155).copy(alpha = 0.20f),
                ambientBottomRight = SkyDiveColors.AmbientBlue.copy(alpha = 0.09f)
            )
        }
    }
}
