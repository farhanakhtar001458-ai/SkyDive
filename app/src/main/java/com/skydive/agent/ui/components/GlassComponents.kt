package com.skydive.agent.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.skydive.agent.ui.theme.GlassTokens
import com.skydive.agent.ui.theme.LocalSkyDiveAccent
import com.skydive.agent.ui.theme.SkyDiveColors

/**
 * Core translucent glass card with crisp hairline specular border and zero per-card blur cost.
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(GlassTokens.RadiusMd),
    contentPadding: PaddingValues = PaddingValues(GlassTokens.CardPadding),
    strongSurface: Boolean = false,
    accentBorderColor: Color? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val bgBrush = Brush.verticalGradient(
        colors = if (strongSurface) {
            listOf(Color(0xD6121A2B), Color(0xCC0D1320))
        } else {
            listOf(Color(0xA6151E30), Color(0x8E0D1320))
        }
    )
    val borderBrush = if (accentBorderColor != null) {
        Brush.verticalGradient(
            colors = listOf(accentBorderColor.copy(alpha = 0.55f), accentBorderColor.copy(alpha = 0.16f))
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(SkyDiveColors.GlassBorderTop, SkyDiveColors.GlassBorderBottom)
        )
    }

    val clickableMod = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier

    Surface(
        modifier = modifier
            .clip(shape)
            .background(bgBrush, shape)
            .border(GlassTokens.BorderWidth, borderBrush, shape)
            .then(clickableMod),
        shape = shape,
        color = Color.Transparent,
        tonalElevation = 0.dp,
        shadowElevation = if (strongSurface) 10.dp else 4.dp
    ) {
        Column(
            modifier = Modifier.padding(contentPadding),
            content = content
        )
    }
}

enum class GlassButtonVariant {
    PRIMARY,
    SECONDARY,
    DESTRUCTIVE,
    GHOST
}

@Composable
fun GlassButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: GlassButtonVariant = GlassButtonVariant.SECONDARY,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    minHeight: Dp = 48.dp
) {
    val accent = LocalSkyDiveAccent.current
    val shape = RoundedCornerShape(GlassTokens.RadiusPill)

    val bgBrush = when {
        !enabled -> Brush.horizontalGradient(listOf(Color(0x401E293B), Color(0x401E293B)))
        variant == GlassButtonVariant.PRIMARY -> Brush.horizontalGradient(
            listOf(accent.primary.copy(alpha = 0.90f), accent.secondary.copy(alpha = 0.90f))
        )
        variant == GlassButtonVariant.DESTRUCTIVE -> Brush.horizontalGradient(
            listOf(SkyDiveColors.Error.copy(alpha = 0.25f), SkyDiveColors.Error.copy(alpha = 0.16f))
        )
        variant == GlassButtonVariant.GHOST -> Brush.horizontalGradient(
            listOf(Color.Transparent, Color.Transparent)
        )
        else -> Brush.verticalGradient(
            listOf(Color(0x24FFFFFF), Color(0x10FFFFFF))
        )
    }

    val borderColor = when {
        !enabled -> SkyDiveColors.GlassBorderBottom
        variant == GlassButtonVariant.PRIMARY -> Color(0x66FFFFFF)
        variant == GlassButtonVariant.DESTRUCTIVE -> SkyDiveColors.Error.copy(alpha = 0.55f)
        variant == GlassButtonVariant.GHOST -> Color.Transparent
        else -> SkyDiveColors.GlassBorderTop
    }

    val contentColor = when {
        !enabled -> SkyDiveColors.TextMuted
        variant == GlassButtonVariant.PRIMARY -> SkyDiveColors.Background
        variant == GlassButtonVariant.DESTRUCTIVE -> SkyDiveColors.Error
        else -> SkyDiveColors.TextPrimary
    }

    Row(
        modifier = modifier
            .heightIn(min = minHeight)
            .clip(shape)
            .background(bgBrush, shape)
            .border(GlassTokens.BorderWidth, borderColor, shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge.copy(
                color = contentColor,
                fontWeight = if (variant == GlassButtonVariant.PRIMARY) FontWeight.SemiBold else FontWeight.Medium
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun GlassInput(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    trailingContent: @Composable (() -> Unit)? = null,
    singleLine: Boolean = true,
    maxLines: Int = if (singleLine) 1 else 4,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    enabled: Boolean = true
) {
    val accent = LocalSkyDiveAccent.current
    val shape = RoundedCornerShape(GlassTokens.RadiusLg)
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        enabled = enabled,
        singleLine = singleLine,
        maxLines = maxLines,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = SkyDiveColors.TextPrimary),
        placeholder = {
            Text(
                text = placeholder,
                style = MaterialTheme.typography.bodyLarge.copy(color = SkyDiveColors.TextMuted),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        leadingIcon = leadingIcon?.let { icon ->
            {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = SkyDiveColors.TextMuted,
                    modifier = Modifier.size(20.dp)
                )
            }
        },
        trailingIcon = trailingContent,
        visualTransformation = visualTransformation,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        shape = shape,
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = Color(0x9E141C2C),
            unfocusedContainerColor = Color(0x80101726),
            disabledContainerColor = Color(0x50101726),
            focusedBorderColor = accent.primary.copy(alpha = 0.65f),
            unfocusedBorderColor = SkyDiveColors.GlassBorderTop.copy(alpha = 0.18f),
            disabledBorderColor = SkyDiveColors.GlassBorderBottom,
            cursorColor = accent.primary
        )
    )
}

@Composable
fun GlassStatusBadge(
    label: String,
    dotColor: Color,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val animatedDot by animateColorAsState(targetValue = dotColor, label = "badge_dot")
    val shape = RoundedCornerShape(GlassTokens.RadiusPill)
    val clickMod = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier

    Row(
        modifier = modifier
            .clip(shape)
            .background(Color(0x99121A2A), shape)
            .border(GlassTokens.BorderWidth, SkyDiveColors.GlassBorderTop.copy(alpha = 0.2f), shape)
            .then(clickMod)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .background(animatedDot, CircleShape)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(color = SkyDiveColors.TextPrimary),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

data class GlassNavItem(
    val route: String,
    val label: String,
    val icon: ImageVector
)

@Composable
fun GlassNavigationBar(
    items: List<GlassNavItem>,
    selectedRoute: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = LocalSkyDiveAccent.current
    val shape = RoundedCornerShape(GlassTokens.RadiusPill)

    Row(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.verticalGradient(listOf(Color(0xD9151E31), Color(0xCC0C111E))),
                shape
            )
            .border(
                GlassTokens.BorderWidth,
                Brush.verticalGradient(listOf(SkyDiveColors.GlassBorderTop, SkyDiveColors.GlassBorderBottom)),
                shape
            )
            .padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEach { item ->
            val selected = item.route == selectedRoute
            val pillColor by animateColorAsState(
                targetValue = if (selected) accent.primary.copy(alpha = 0.20f) else Color.Transparent,
                label = "nav_pill"
            )
            val iconColor by animateColorAsState(
                targetValue = if (selected) accent.primary else SkyDiveColors.TextMuted,
                label = "nav_icon"
            )
            Row(
                modifier = Modifier
                    .clip(shape)
                    .background(pillColor, shape)
                    .clickable { onSelect(item.route) }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = item.icon,
                    contentDescription = item.label,
                    tint = iconColor,
                    modifier = Modifier.size(20.dp)
                )
                if (selected) {
                    Text(
                        text = item.label,
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = SkyDiveColors.TextPrimary,
                            fontWeight = FontWeight.SemiBold
                        ),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
fun GlassDialog(
    title: String,
    onDismissRequest: () -> Unit,
    accentBorderColor: Color? = null,
    badge: (@Composable () -> Unit)? = null,
    body: @Composable ColumnScope.() -> Unit,
    actions: @Composable RowScope.() -> Unit
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            shape = RoundedCornerShape(GlassTokens.RadiusLg),
            contentPadding = PaddingValues(22.dp),
            strongSurface = true,
            accentBorderColor = accentBorderColor
        ) {
            if (badge != null) {
                badge()
                Spacer(Modifier.height(10.dp))
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge
            )
            Spacer(Modifier.height(10.dp))
            body()
            Spacer(Modifier.height(20.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
                content = actions
            )
        }
    }
}

@Composable
fun GlassBottomSheet(
    title: String,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xF00D1322),
        contentColor = SkyDiveColors.TextPrimary,
        shape = RoundedCornerShape(topStart = GlassTokens.RadiusLg, topEnd = GlassTokens.RadiusLg),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 6.dp)
                    .size(width = 38.dp, height = 4.dp)
                    .background(Color(0x40FFFFFF), CircleShape)
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge
            )
            Spacer(Modifier.height(14.dp))
            content()
        }
    }
}
