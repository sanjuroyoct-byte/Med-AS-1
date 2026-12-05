package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class DiagramRoleColors(
    val accent: Color,
    val container: Color,
    val onContainer: Color
)

@Immutable
data class MedAsExtendedColors(
    val heroCardContainer: Color,
    val heroGradientStart: Color,
    val heroGradientEnd: Color,
    val heroAccent: Color,
    val heroOnPrimary: Color,
    val heroMutedInk: Color,
    val heroPillSurface: Color,
    val verifiedContainer: Color,
    val onVerifiedContainer: Color,
    val diagramCanvas: Color,
    val diagramBorder: Color,
    val diagramConnector: Color,
    val diagramLabel: Color,
    val chartTeal: Color,
    val chartNavy: Color,
    val chartAmber: Color,
    val chartIndigo: Color,
    val chartCrimson: Color,
    val pathology: DiagramRoleColors,
    val vascular: DiagramRoleColors,
    val neural: DiagramRoleColors,
    val treatment: DiagramRoleColors,
    val clinical: DiagramRoleColors,
    val anatomy: DiagramRoleColors
) {
    fun roleColorsFor(role: String): DiagramRoleColors = when (role.uppercase()) {
        "PATHOLOGY" -> pathology
        "VASCULAR" -> vascular
        "NEURAL" -> neural
        "TREATMENT" -> treatment
        "CLINICAL", "INVESTIGATION" -> clinical
        else -> anatomy
    }
}

private val LightExtendedColors = MedAsExtendedColors(
    heroCardContainer = DeepNavy30,
    heroGradientStart = HeroOverlayStrong,
    heroGradientEnd = HeroOverlaySoft,
    heroAccent = MedicalTeal80,
    heroOnPrimary = Color.White,
    heroMutedInk = HeroMutedInk,
    heroPillSurface = HeroPillSurface,
    verifiedContainer = SuccessGreen90,
    onVerifiedContainer = SuccessGreen10,
    diagramCanvas = DiagramPaperSurfaceLight,
    diagramBorder = LightOutline,
    diagramConnector = MedicalTeal40,
    diagramLabel = DeepNavy30,
    chartTeal = MedicalTeal40,
    chartNavy = DeepNavy40,
    chartAmber = HighYieldAmber40,
    chartIndigo = ClinicalIndigo,
    chartCrimson = PathologyCrimson,
    pathology = DiagramRoleColors(PathologyCrimson, PathologyTintLight, PathologyFgLight),
    vascular = DiagramRoleColors(VascularBlue, VascularTintLight, VascularFgLight),
    neural = DiagramRoleColors(NeuralAmber, NeuralTintLight, NeuralFgLight),
    treatment = DiagramRoleColors(TreatmentViolet, TreatmentTintLight, TreatmentFgLight),
    clinical = DiagramRoleColors(ClinicalIndigo, ClinicalTintLight, ClinicalFgLight),
    anatomy = DiagramRoleColors(AnatomyTeal, AnatomyTintLight, AnatomyFgLight)
)

private val DarkExtendedColors = MedAsExtendedColors(
    heroCardContainer = DarkSurfaceContainer,
    heroGradientStart = HeroOverlayStrong,
    heroGradientEnd = DeepNavy20.copy(alpha = 0.85f),
    heroAccent = MedicalTeal80,
    heroOnPrimary = Color.White,
    heroMutedInk = HeroMutedInk,
    heroPillSurface = HeroPillSurface,
    verifiedContainer = SuccessGreen10,
    onVerifiedContainer = SuccessGreen80,
    diagramCanvas = DiagramPaperSurfaceDark,
    diagramBorder = DarkOutline,
    diagramConnector = MedicalTeal80,
    diagramLabel = DarkOnSurface,
    chartTeal = MedicalTeal80,
    chartNavy = DeepNavy80,
    chartAmber = HighYieldAmber80,
    chartIndigo = ClinicalFgDark,
    chartCrimson = PathologyFgDark,
    pathology = DiagramRoleColors(PathologyCrimson, PathologyTintDark, PathologyFgDark),
    vascular = DiagramRoleColors(VascularBlue, VascularTintDark, VascularFgDark),
    neural = DiagramRoleColors(NeuralAmber, NeuralTintDark, NeuralFgDark),
    treatment = DiagramRoleColors(TreatmentViolet, TreatmentTintDark, TreatmentFgDark),
    clinical = DiagramRoleColors(ClinicalIndigo, ClinicalTintDark, ClinicalFgDark),
    anatomy = DiagramRoleColors(MedicalTeal80, AnatomyTintDark, AnatomyFgDark)
)

val LocalMedAsColors = staticCompositionLocalOf { LightExtendedColors }

private val MedASLightColorScheme = lightColorScheme(
    primary = DeepNavy40,
    onPrimary = Color.White,
    primaryContainer = DeepNavy90,
    onPrimaryContainer = DeepNavy10,
    secondary = MedicalTeal40,
    onSecondary = Color.White,
    secondaryContainer = MedicalTeal90,
    onSecondaryContainer = MedicalTeal10,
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
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(14.dp),
    extraLarge = RoundedCornerShape(16.dp)
)

@Composable
fun MedASTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) MedASDarkColorScheme else MedASLightColorScheme
    val extendedColors = if (darkTheme) DarkExtendedColors else LightExtendedColors

    CompositionLocalProvider(LocalMedAsColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = MedASTypography,
            shapes = MedASShapes,
            content = content
        )
    }
}
