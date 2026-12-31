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

private val DangerContainerDark = Color(0xFF422325)
private val OnDangerContainerDark = Color(0xFFF6DADA)

private val DocifyDarkColorScheme = darkColorScheme(
    primary = DocifyBlueLight,            // #00C78A
    onPrimary = OnPrimaryDark,            // #0A1A14
    primaryContainer = BlueContainerDark, // #103D31
    onPrimaryContainer = OnBlueContainerDark,
    secondary = SlateDark,                // #AAB7C2
    onSecondary = OnPrimaryDark,
    secondaryContainer = EmeraldContainerDark, // #133D32
    onSecondaryContainer = OnEmeraldContainerDark,
    tertiary = SuccessGreenDark,          // #34D399
    onTertiary = OnPrimaryDark,
    tertiaryContainer = EmeraldContainerDark,
    onTertiaryContainer = OnEmeraldContainerDark,
    background = CanvasDark,              // #101820
    onBackground = InkDark,               // #F1F5F9
    surface = SurfaceDark,                // #1B2930
    onSurface = InkDark,                  // #F1F5F9
    surfaceVariant = SurfaceHighDark,     // #24343D
    onSurfaceVariant = SlateDark,         // #AAB7C2
    surfaceContainerLowest = CanvasDark,  // #101820
    surfaceContainerLow = SurfaceDark,    // #1B2930
    surfaceContainer = SurfaceDark,       // #1B2930
    surfaceContainerHigh = SurfaceHighDark,     // #24343D
    surfaceContainerHighest = SurfaceHighDark,  // #24343D
    outline = BorderDark,                 // #344650
    outlineVariant = BorderDark,          // #344650
    error = DangerRedDark,                // #F87171
    onError = Color(0xFF2B0B0E),
    errorContainer = DangerContainerDark,
    onErrorContainer = OnDangerContainerDark
)

private val DocifyLightColorScheme = lightColorScheme(
    primary = DocifyBlue,                 // #009B70
    onPrimary = SurfaceWhite,             // #FFFFFF
    primaryContainer = DocifyBlueSoft,    // #DFF5EC
    onPrimaryContainer = OnDocifyBlueSoft,
    secondary = SlateSecondary,           // #64748B
    onSecondary = SurfaceWhite,
    secondaryContainer = SuccessGreenSoft, // #E2F6EF
    onSecondaryContainer = OnSuccessGreenSoft,
    tertiary = SuccessGreen,              // #008F67
    onTertiary = SurfaceWhite,
    tertiaryContainer = SuccessGreenSoft,
    onTertiaryContainer = OnSuccessGreenSoft,
    background = CanvasLight,             // #F5F7FA
    onBackground = InkPrimary,            // #17212B
    surface = SurfaceWhite,               // #FFFFFF
    onSurface = InkPrimary,               // #17212B
    surfaceVariant = SurfaceMutedLight,   // #EDF2F7
    onSurfaceVariant = SlateSecondary,    // #64748B
    surfaceContainerLowest = CanvasLight, // #F5F7FA
    surfaceContainerLow = SurfaceWhite,   // #FFFFFF
    surfaceContainer = SurfaceMutedLight, // #EDF2F7
    surfaceContainerHigh = BorderLight,   // #E2E8F0
    surfaceContainerHighest = BorderLight,// #E2E8F0
    outline = BorderLight,                // #E2E8F0
    outlineVariant = BorderLight,         // #E2E8F0
    error = DangerCrimson,                // #C83A3A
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
