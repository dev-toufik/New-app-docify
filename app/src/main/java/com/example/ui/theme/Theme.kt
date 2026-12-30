package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val DangerContainerDark = Color(0xFF450A0A)
private val OnDangerContainerDark = Color(0xFFFECACA)

private val DocifyDarkColorScheme = darkColorScheme(
    primary = DocifyBlueLight,            // #60A5FA
    onPrimary = Color(0xFF0F172A),        // High contrast on #60A5FA
    primaryContainer = BlueContainerDark,
    onPrimaryContainer = OnBlueContainerDark,
    secondary = DocifyBlueLight,
    onSecondary = Color(0xFF0F172A),
    secondaryContainer = SurfaceHighDark,
    onSecondaryContainer = InkDark,
    tertiary = SuccessGreenDark,
    onTertiary = Color(0xFF052E16),
    tertiaryContainer = Color(0xFF14532D),
    onTertiaryContainer = Color(0xFFDCFCE7),
    background = CanvasDark,              // #0F172A
    onBackground = InkDark,               // #F8FAFC
    surface = SurfaceDark,                // #1E293B
    onSurface = InkDark,                  // #F8FAFC
    surfaceVariant = SurfaceHighDark,
    onSurfaceVariant = SlateDark,         // #CBD5E1
    surfaceContainerLowest = CanvasDark,
    surfaceContainerLow = SurfaceDark,
    surfaceContainer = SurfaceDark,
    surfaceContainerHigh = SurfaceHighDark,
    surfaceContainerHighest = Color(0xFF334155),
    outline = BorderDark,                 // #334155
    outlineVariant = BorderDark,          // #334155
    error = DangerRedDark,
    onError = Color(0xFF450A0A),
    errorContainer = DangerContainerDark,
    onErrorContainer = OnDangerContainerDark
)

private val DocifyLightColorScheme = lightColorScheme(
    primary = DocifyBlue,                 // #2563EB
    onPrimary = SurfaceWhite,             // #FFFFFF
    primaryContainer = DocifyBlueSoft,    // #EFF6FF
    onPrimaryContainer = OnDocifyBlueSoft,
    secondary = NavyDeep,                 // #1E293B
    onSecondary = SurfaceWhite,
    secondaryContainer = SurfaceMutedLight,
    onSecondaryContainer = InkPrimary,
    tertiary = SuccessGreen,              // #16A34A
    onTertiary = SurfaceWhite,
    tertiaryContainer = SuccessGreenSoft,
    onTertiaryContainer = OnSuccessGreenSoft,
    background = CanvasLight,             // #F8FAFC
    onBackground = InkPrimary,            // #0F172A
    surface = SurfaceWhite,               // #FFFFFF
    onSurface = InkPrimary,               // #0F172A
    surfaceVariant = SurfaceMutedLight,
    onSurfaceVariant = SlateSecondary,    // #64748B
    surfaceContainerLowest = SurfaceWhite,
    surfaceContainerLow = SurfaceWhite,
    surfaceContainer = SurfaceMutedLight,
    surfaceContainerHigh = BorderLight,
    surfaceContainerHighest = Color(0xFFE2E8F0),
    outline = BorderLight,                // #E2E8F0
    outlineVariant = BorderLight,         // #E2E8F0
    error = DangerCrimson,                // #DC2626
    onError = SurfaceWhite,
    errorContainer = DangerCrimsonSoft,
    onErrorContainer = OnDangerCrimsonSoft
)

val FolioShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(20.dp)
)

@Composable
fun FolioTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DocifyDarkColorScheme else DocifyLightColorScheme
    val palette = if (darkTheme) DarkLiquidGlass else LightLiquidGlass

    CompositionLocalProvider(LocalLiquidGlass provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = FolioTypography,
            shapes = FolioShapes,
            content = content
        )
    }
}
