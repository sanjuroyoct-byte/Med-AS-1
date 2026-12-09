package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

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
    heroAccent = Color(0xFF38BDF8), // Crisp Sky-Cyan accent on Cobalt Hero
    heroOnPrimary = Color.White,
    heroMutedInk = HeroMutedInk,
    heroPillSurface = HeroPillSurface,
    verifiedContainer = SuccessGreen90,
    onVerifiedContainer = SuccessGreen10,
    diagramCanvas = DiagramPaperSurfaceLight,
    diagramBorder = LightOutlineVariant,
    diagramConnector = DeepNavy40,
    diagramLabel = LightOnSurface,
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
    heroCardContainer = Color(0xFF101D35),
    heroGradientStart = Color(0xF20F1D35),
    heroGradientEnd = Color(0xD9162B4D),
    heroAccent = DeepNavy80, // Surgical Cyan on Midnight Slate Hero
    heroOnPrimary = Color(0xFFF8FAFC),
    heroMutedInk = Color(0xFF94A3B8),
    heroPillSurface = Color(0x1FFFFFFF),
    verifiedContainer = Color(0xFF0D332B),
    onVerifiedContainer = SuccessGreen80,
    diagramCanvas = DiagramPaperSurfaceDark,
    diagramBorder = DarkOutline,
    diagramConnector = DeepNavy80,
    diagramLabel = DarkOnSurface,
    chartTeal = MedicalTeal80,
    chartNavy = DeepNavy80,
    chartAmber = HighYieldAmber80,
    chartIndigo = ClinicalFgDark,
    chartCrimson = PathologyFgDark,
    pathology = DiagramRoleColors(PathologyFgDark, PathologyTintDark, PathologyFgDark),
    vascular = DiagramRoleColors(VascularFgDark, VascularTintDark, VascularFgDark),
    neural = DiagramRoleColors(NeuralFgDark, NeuralTintDark, NeuralFgDark),
    treatment = DiagramRoleColors(TreatmentFgDark, TreatmentTintDark, TreatmentFgDark),
    clinical = DiagramRoleColors(ClinicalFgDark, ClinicalTintDark, ClinicalFgDark),
    anatomy = DiagramRoleColors(MedicalTeal80, AnatomyTintDark, AnatomyFgDark)
)

val LocalMedAsColors = staticCompositionLocalOf { LightExtendedColors }

private val MedASLightColorScheme = lightColorScheme(
    primary = DeepNavy40,
    onPrimary = Color.White,
    primaryContainer = DeepNavy90,
    onPrimaryContainer = Color(0xFF003B7A),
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
    primary = DeepNavy80,
    onPrimary = Color(0xFF05202A),
    primaryContainer = Color(0xFF0E3240),
    onPrimaryContainer = Color(0xFFCFFAFE),
    secondary = MedicalTeal80,
    onSecondary = Color(0xFF05291E),
    secondaryContainer = Color(0xFF0D332B),
    onSecondaryContainer = Color(0xFFD1FAE5),
    tertiary = HighYieldAmber80,
    onTertiary = Color(0xFF2B1C06),
    tertiaryContainer = Color(0xFF3A2A10),
    onTertiaryContainer = Color(0xFFFEF3C7),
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
    onError = Color(0xFF3B1519),
    errorContainer = DarkErrorContainer,
    onErrorContainer = DarkError
)

val MedASShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(26.dp)
)

@Composable
fun MedASTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) MedASDarkColorScheme else MedASLightColorScheme
    val extendedColors = if (darkTheme) DarkExtendedColors else LightExtendedColors

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !darkTheme
                controller.isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    CompositionLocalProvider(LocalMedAsColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = MedASTypography,
            shapes = MedASShapes,
            content = content
        )
    }
}
