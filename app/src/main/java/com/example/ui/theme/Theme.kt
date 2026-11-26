package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val LinkStreamDarkScheme = darkColorScheme(
    primary = CoralCrimson,
    onPrimary = TextPrimary,
    primaryContainer = CoralSoftContainer,
    onPrimaryContainer = CoralCrimson,
    secondary = ElectricAmber,
    onSecondary = ObsidianBg,
    secondaryContainer = ElectricAmberContainer,
    onSecondaryContainer = ElectricAmber,
    tertiary = CyanStream,
    onTertiary = ObsidianBg,
    tertiaryContainer = CyanStreamContainer,
    onTertiaryContainer = CyanStream,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = ObsidianSurface,
    onSurface = TextPrimary,
    surfaceVariant = ObsidianSurfaceHigh,
    onSurfaceVariant = TextSecondary,
    surfaceContainerHigh = ObsidianSurfaceHigh,
    surfaceContainerHighest = ObsidianSurfaceHighest,
    outline = OutlineSubtle,
    error = ErrorCoral,
    onError = ObsidianBg
)

private val LinkStreamShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun LinkStreamTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = LinkStreamDarkScheme,
        typography = LinkStreamTypography,
        shapes = LinkStreamShapes,
        content = content
    )
}
