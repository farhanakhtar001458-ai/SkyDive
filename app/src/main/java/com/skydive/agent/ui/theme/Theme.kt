package com.skydive.agent.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import com.skydive.agent.domain.model.AccentTheme

val LocalSkyDiveAccent = staticCompositionLocalOf {
    SkyDiveAccentPalette.forTheme(AccentTheme.MIDNIGHT_BLUE)
}

@Composable
fun SkyDiveTheme(
    accentTheme: AccentTheme = AccentTheme.MIDNIGHT_BLUE,
    content: @Composable () -> Unit
) {
    val accent = SkyDiveAccentPalette.forTheme(accentTheme)
    val colorScheme = darkColorScheme(
        primary = accent.primary,
        onPrimary = SkyDiveColors.Background,
        secondary = accent.secondary,
        onSecondary = SkyDiveColors.Background,
        tertiary = SkyDiveColors.CyanGlow,
        background = SkyDiveColors.Background,
        onBackground = SkyDiveColors.TextPrimary,
        surface = SkyDiveColors.BackgroundElevated,
        onSurface = SkyDiveColors.TextPrimary,
        surfaceVariant = SkyDiveColors.GlassSurface,
        onSurfaceVariant = SkyDiveColors.TextSecondary,
        error = SkyDiveColors.Error,
        onError = SkyDiveColors.Background,
        outline = SkyDiveColors.GlassBorderTop
    )

    CompositionLocalProvider(LocalSkyDiveAccent provides accent) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = SkyDiveTypography,
            content = content
        )
    }
}
