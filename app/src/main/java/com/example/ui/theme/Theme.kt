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

private val ColorDangerDark = Color(0xFF4C1414)
private val OnDangerDark = Color(0xFFFFD6D6)

private val DocifyDarkColorScheme = darkColorScheme(
    primary = DocifyTealLight,
    onPrimary = Color(0xFF06211E),
    primaryContainer = TealContainerDark,
    onPrimaryContainer = OnTealContainerDark,
    secondary = AccentEmeraldLight,
    onSecondary = Color(0xFF05241D),
    secondaryContainer = EmeraldContainerDark,
    onSecondaryContainer = OnEmeraldContainerDark,
    tertiary = AccentEmeraldLight,
    onTertiary = Color(0xFF06211E),
    tertiaryContainer = EmeraldContainerDark,
    onTertiaryContainer = OnEmeraldContainerDark,
    background = CanvasDark,
    onBackground = InkDark,
    surface = SurfaceDark,
    onSurface = InkDark,
    surfaceVariant = SurfaceVariantDark,
    onSurfaceVariant = SlateDark,
    surfaceContainerLowest = StudioVoid,
    surfaceContainerLow = SurfaceDark,
    surfaceContainer = SurfaceVariantDark,
    surfaceContainerHigh = SurfaceHighDark,
    outline = BorderDark,
    outlineVariant = BorderDark,
    error = Color(0xFFF26B6C),
    onError = Color(0xFF2B0808),
    errorContainer = ColorDangerDark,
    onErrorContainer = OnDangerDark
)

private val DocifyLightColorScheme = lightColorScheme(
    primary = DocifyTeal,
    onPrimary = SurfaceWhite,
    primaryContainer = DocifyTealSoft,
    onPrimaryContainer = OnDocifyTealSoft,
    secondary = AccentEmerald,
    onSecondary = SurfaceWhite,
    secondaryContainer = AccentEmeraldSoft,
    onSecondaryContainer = OnAccentEmeraldSoft,
    tertiary = NavyDeep,
    onTertiary = SurfaceWhite,
    tertiaryContainer = TrustTealSoft,
    onTertiaryContainer = OnTrustTealSoft,
    background = CanvasLight,
    onBackground = InkPrimary,
    surface = SurfaceWhite,
    onSurface = InkPrimary,
    surfaceVariant = SurfaceMutedLight,
    onSurfaceVariant = SlateSecondary,
    surfaceContainerLowest = SurfaceWhite,
    surfaceContainerLow = SurfaceSubtleLight,
    surfaceContainer = SurfaceMutedLight,
    surfaceContainerHigh = BorderLight,
    outline = BorderLight,
    outlineVariant = BorderSubtleLight,
    error = DangerCrimson,
    onError = SurfaceWhite,
    errorContainer = DangerCrimsonSoft,
    onErrorContainer = OnDangerCrimsonSoft
)

val FolioShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun FolioTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DocifyDarkColorScheme else DocifyLightColorScheme
    val glassPalette = if (darkTheme) DarkLiquidGlass else LightLiquidGlass

    androidx.compose.runtime.CompositionLocalProvider(LocalLiquidGlass provides glassPalette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = FolioTypography,
            shapes = FolioShapes,
            content = content
        )
    }
}
