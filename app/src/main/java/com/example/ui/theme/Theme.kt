package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

val LilithShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun LilithOsTheme(
    accentColor: Color = NeonGreenDefault,
    content: @Composable () -> Unit
) {
    val colorScheme = darkColorScheme(
        primary = accentColor,
        onPrimary = OledBlack,
        primaryContainer = accentColor.copy(alpha = 0.18f),
        onPrimaryContainer = accentColor,
        secondary = CyberCyan,
        onSecondary = OledBlack,
        secondaryContainer = CyberSurfaceElevated,
        onSecondaryContainer = CrispWhite,
        tertiary = CyberWarning,
        onTertiary = OledBlack,
        background = OledBlack,
        onBackground = CrispWhite,
        surface = CyberSurface,
        onSurface = CrispWhite,
        surfaceVariant = CyberSurfaceCard,
        onSurfaceVariant = CyberTextSecondary,
        outline = CyberOutline,
        outlineVariant = accentColor.copy(alpha = 0.35f),
        error = CyberDanger,
        onError = CrispWhite
    )

    MaterialTheme(
        colorScheme = colorScheme,
        typography = LilithTypography,
        shapes = LilithShapes,
        content = content
    )
}
