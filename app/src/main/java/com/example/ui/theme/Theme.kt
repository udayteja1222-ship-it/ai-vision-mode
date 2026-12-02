package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val VisionDarkColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = DeepSpaceNavy,
    primaryContainer = DeepCobalt,
    onPrimaryContainer = TextPrimary,
    secondary = ElectricBlue,
    onSecondary = TextPrimary,
    secondaryContainer = ElevatedGlassNavy,
    onSecondaryContainer = ElectricCyan,
    tertiary = NeonPurple,
    onTertiary = TextPrimary,
    tertiaryContainer = SurfaceCardNavy,
    onTertiaryContainer = SoftLavender,
    background = DeepSpaceNavy,
    onBackground = TextPrimary,
    surface = MidnightNavy,
    onSurface = TextPrimary,
    surfaceVariant = ElevatedGlassNavy,
    onSurfaceVariant = TextSecondary,
    outline = BorderGlowBlue,
    outlineVariant = SurfaceCardNavy,
    error = CoralError,
    onError = DeepSpaceNavy
)

private val VisionShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun LifeOSVisionTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = VisionDarkColorScheme,
        typography = VisionTypography,
        shapes = VisionShapes,
        content = content
    )
}
