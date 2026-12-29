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
    primary = DocifyBlueLight,
    onPrimary = Color(0xFF0A1224),
    primaryContainer = BlueContainerDark,
    onPrimaryContainer = OnBlueContainerDark,
    secondary = TrustTealLight,
    onSecondary = Color(0xFF08201E),
    secondaryContainer = TealContainerDark,
    onSecondaryContainer = OnTealContainerDark,
    tertiary = LaserCyanLight,
    onTertiary = Color(0xFF0A1829),
    tertiaryContainer = CyanContainerDark,
    onTertiaryContainer = OnCyanContainerDark,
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
    primary = DocifyBlue,
    onPrimary = SurfaceWhite,
    primaryContainer = DocifyBlueSoft,
    onPrimaryContainer = OnDocifyBlueSoft,
    secondary = TrustTeal,
    onSecondary = SurfaceWhite,
    secondaryContainer = TrustTealSoft,
    onSecondaryContainer = OnTrustTealSoft,
    tertiary = NavyDeep,
    onTertiary = SurfaceWhite,
    tertiaryContainer = LaserCyanSoft,
    onTertiaryContainer = OnLaserCyanSoft,
    background = CanvasLight,
    onBackground = NavyText,
    surface = SurfaceWhite,
    onSurface = NavyText,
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

    MaterialTheme(
        colorScheme = colorScheme,
        typography = FolioTypography,
        shapes = FolioShapes,
        content = content
    )
}
