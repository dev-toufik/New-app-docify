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
    primary = DocifyBlueLight,            // #82A9D6
    onPrimary = CanvasDark,               // #121820
    primaryContainer = BlueContainerDark, // #253850
    onPrimaryContainer = OnBlueContainerDark,
    secondary = SlateDark,                // #B6C2D0
    onSecondary = CanvasDark,
    secondaryContainer = SurfaceHighDark, // #253243
    onSecondaryContainer = InkDark,
    tertiary = SuccessGreenDark,          // #73B798
    onTertiary = CanvasDark,
    tertiaryContainer = EmeraldContainerDark,
    onTertiaryContainer = OnEmeraldContainerDark,
    background = CanvasDark,              // #121820
    onBackground = InkDark,               // #F1F5F9
    surface = SurfaceDark,                // #1C2632
    onSurface = InkDark,                  // #F1F5F9
    surfaceVariant = SurfaceHighDark,     // #253243
    onSurfaceVariant = SlateDark,         // #B6C2D0
    surfaceContainerLowest = CanvasDark,
    surfaceContainerLow = SurfaceDark,
    surfaceContainer = SurfaceDark,
    surfaceContainerHigh = SurfaceHighDark,
    surfaceContainerHighest = Color(0xFF2D3C4F),
    outline = BorderDark,                 // #344254
    outlineVariant = BorderDark,          // #344254
    error = DangerRedDark,                // #E58B8B
    onError = CanvasDark,
    errorContainer = DangerContainerDark,
    onErrorContainer = OnDangerContainerDark
)

private val DocifyLightColorScheme = lightColorScheme(
    primary = DocifyBlue,                 // #315A8C
    onPrimary = SurfaceWhite,             // #FFFFFF
    primaryContainer = DocifyBlueSoft,    // #EAF0F7
    onPrimaryContainer = OnDocifyBlueSoft,
    secondary = NavyDeep,                 // #64748B
    onSecondary = SurfaceWhite,
    secondaryContainer = SurfaceMutedLight,
    onSecondaryContainer = InkPrimary,
    tertiary = SuccessGreen,              // #2E7D5B
    onTertiary = SurfaceWhite,
    tertiaryContainer = SuccessGreenSoft,
    onTertiaryContainer = OnSuccessGreenSoft,
    background = CanvasLight,             // #F7F8FA
    onBackground = InkPrimary,            // #202B3C
    surface = SurfaceWhite,               // #FFFFFF
    onSurface = InkPrimary,               // #202B3C
    surfaceVariant = SurfaceMutedLight,
    onSurfaceVariant = SlateSecondary,    // #687586
    surfaceContainerLowest = SurfaceWhite,
    surfaceContainerLow = SurfaceWhite,
    surfaceContainer = SurfaceMutedLight,
    surfaceContainerHigh = BorderLight,
    surfaceContainerHighest = BorderLight,
    outline = BorderLight,                // #E3E8EF
    outlineVariant = BorderLight,         // #E3E8EF
    error = DangerCrimson,                // #C44747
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
