package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val MedASLightColorScheme = lightColorScheme(
    primary = MedicalTeal40,
    onPrimary = Color.White,
    primaryContainer = MedicalTeal90,
    onPrimaryContainer = MedicalTeal10,
    secondary = DeepNavy40,
    onSecondary = Color.White,
    secondaryContainer = DeepNavy90,
    onSecondaryContainer = DeepNavy10,
    tertiary = HighYieldAmber40,
    onTertiary = Color.White,
    tertiaryContainer = HighYieldAmber90,
    onTertiaryContainer = HighYieldAmber20,
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    surfaceContainerLow = LightSurface,
    surfaceContainer = LightSurfaceContainer,
    surfaceContainerHigh = LightSurfaceVariant,
    outline = LightOutline,
    outlineVariant = LightOutlineVariant,
    error = LightError,
    onError = Color.White,
    errorContainer = LightErrorContainer,
    onErrorContainer = LightError
)

private val MedASDarkColorScheme = darkColorScheme(
    primary = MedicalTeal80,
    onPrimary = MedicalTeal10,
    primaryContainer = MedicalTeal30,
    onPrimaryContainer = MedicalTeal90,
    secondary = DeepNavy80,
    onSecondary = DeepNavy10,
    secondaryContainer = DeepNavy40,
    onSecondaryContainer = DeepNavy90,
    tertiary = HighYieldAmber80,
    onTertiary = HighYieldAmber20,
    tertiaryContainer = HighYieldAmber20,
    onTertiaryContainer = HighYieldAmber90,
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    surfaceContainerLow = DarkSurface,
    surfaceContainer = DarkSurfaceContainer,
    surfaceContainerHigh = DarkSurfaceVariant,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
    error = DarkError,
    onError = DarkErrorContainer,
    errorContainer = DarkErrorContainer,
    onErrorContainer = DarkError
)

val MedASShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun MedASTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) MedASDarkColorScheme else MedASLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = MedASTypography,
        shapes = MedASShapes,
        content = content
    )
}
