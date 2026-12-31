package com.example.ui.theme

import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Checks Android's system Animator Duration Scale so reduced-motion accessibility
 * preferences are respected automatically.
 */
@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            val scale = Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            )
            scale == 0f
        }.getOrDefault(false)
    }
}

@Immutable
data class LiquidGlassPalette(
    val isDark: Boolean,
    val fillTop: Color,
    val fillBottom: Color,
    val strongTop: Color,
    val strongBottom: Color,
    val rimHighlight: Color,
    val rimShadow: Color,
    val shadowTint: Color,
    val specularArc: Color,
    val lensTop: Color,
    val lensBottom: Color,
    val lensBorder: Color,
    val backdropBase: Color,
    val orbPrimary: Color,
    val orbSecondary: Color,
    val orbTertiary: Color
)

// Clean, flat, zero-neon Material 3 surface palettes
val LightLiquidGlass = LiquidGlassPalette(
    isDark = false,
    fillTop = SurfaceWhite,
    fillBottom = SurfaceWhite,
    strongTop = SurfaceWhite,
    strongBottom = SurfaceWhite,
    rimHighlight = BorderLight,
    rimShadow = BorderLight,
    shadowTint = Color(0x0F0F172A),
    specularArc = Color.Transparent,
    lensTop = DocifyBlueSoft,
    lensBottom = DocifyBlueSoft,
    lensBorder = Color.Transparent,
    backdropBase = CanvasLight,
    orbPrimary = Color.Transparent,
    orbSecondary = Color.Transparent,
    orbTertiary = Color.Transparent
)

val DarkLiquidGlass = LiquidGlassPalette(
    isDark = true,
    fillTop = SurfaceDark,
    fillBottom = SurfaceDark,
    strongTop = SurfaceDark,
    strongBottom = SurfaceDark,
    rimHighlight = BorderDark,
    rimShadow = BorderDark,
    shadowTint = Color(0x33000000),
    specularArc = Color.Transparent,
    lensTop = BlueContainerDark,
    lensBottom = BlueContainerDark,
    lensBorder = Color.Transparent,
    backdropBase = CanvasDark,
    orbPrimary = Color.Transparent,
    orbSecondary = Color.Transparent,
    orbTertiary = Color.Transparent
)

val LocalLiquidGlass = staticCompositionLocalOf { LightLiquidGlass }

/**
 * Clean flat Material 3 app backdrop with zero gradient orbs or GPU overdraw.
 */
@Composable
fun LiquidGlassBackdrop(
    modifier: Modifier = Modifier,
    animate: Boolean = false,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        content = content
    )
}

/**
 * Lightweight flat Material 3 card surface with crisp 1.dp hairline border.
 * Eliminates expensive shadows, clip layers, and gradient brush allocations.
 */
@Composable
fun Modifier.liquidGlass(
    shape: Shape = RoundedCornerShape(14.dp),
    strong: Boolean = false,
    elevation: Dp = 0.dp
): Modifier {
    val bg = MaterialTheme.colorScheme.surface
    val borderColor = MaterialTheme.colorScheme.outline
    return this
        .clip(shape)
        .background(color = bg, shape = shape)
        .border(width = 1.dp, color = borderColor, shape = shape)
}

/**
 * Lightweight no-op press modifier to avoid per-item spring animation allocations
 * while preserving snappy native Material ripples.
 */
@Composable
fun Modifier.glassPressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.98f
): Modifier = this

/**
 * Clean Material 3 card with crisp border, zero neon glow, and fast rendering.
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(14.dp),
    strong: Boolean = false,
    elevation: Dp = 0.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val surfaceColor = MaterialTheme.colorScheme.surface
    val borderColor = MaterialTheme.colorScheme.outline
    val interactionSource = if (onClick != null) remember { MutableInteractionSource() } else null

    val baseModifier = modifier
        .clip(shape)
        .background(surfaceColor, shape)
        .border(1.dp, borderColor, shape)
        .then(
            if (onClick != null && interactionSource != null) {
                Modifier.clickable(
                    interactionSource = interactionSource,
                    indication = ripple(color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                    onClick = onClick
                )
            } else Modifier
        )

    Box(modifier = baseModifier, content = content)
}

/**
 * Clean dark slate control pill used inside camera, crop, and enhance screens.
 */
@Composable
fun StudioGlassPill(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(999.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val base = modifier
        .clip(shape)
        .background(StudioGlass, shape)
        .border(0.75.dp, StudioBorder, shape)
        .then(
            if (onClick != null) {
                Modifier.clickable(
                    indication = ripple(color = Color.White.copy(alpha = 0.22f)),
                    interactionSource = remember { MutableInteractionSource() },
                    onClick = onClick
                )
            } else Modifier
        )
    Box(modifier = base, content = content)
}

data class GlassNavItem(
    val label: String,
    val selected: Boolean,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val onClick: () -> Unit
)

/**
 * Clean, fast, native Material 3 bottom NavigationBar with proper system bar insets.
 * Zero BoxWithConstraints subcomposition or floating blur overhead.
 */
@Composable
fun FloatingLiquidNavBar(
    items: List<GlassNavItem>,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Box(
            modifier = Modifier
                .fillMaxSize(0f)
        )
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
            border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline)
        ) {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
                tonalElevation = 0.dp
            ) {
                items.forEach { item ->
                    NavigationBarItem(
                        selected = item.selected,
                        onClick = item.onClick,
                        icon = {
                            Icon(
                                imageVector = if (item.selected) item.selectedIcon else item.unselectedIcon,
                                contentDescription = item.label
                            )
                        },
                        label = {
                            Text(
                                text = item.label,
                                fontWeight = if (item.selected) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1
                            )
                        },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    )
                }
            }
        }
    }
}

/**
 * Clean Material 3 Floating Action Button in professional blue with crisp white icon.
 */
@Composable
fun LiquidGlassFab(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val fabBg = if (LocalLiquidGlass.current.isDark) MaterialTheme.colorScheme.primary else BrandButtonMid
    FloatingActionButton(
        onClick = onClick,
        containerColor = fabBg,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        shape = RoundedCornerShape(16.dp),
        elevation = FloatingActionButtonDefaults.elevation(
            defaultElevation = 3.dp,
            pressedElevation = 6.dp
        ),
        modifier = modifier.size(56.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(24.dp)
        )
    }
}

/**
 * Lightweight flat processing HUD overlay with zero animations or blur overhead.
 */
@Composable
fun LiquidProcessingOverlay(
    visible: Boolean,
    label: String,
    modifier: Modifier = Modifier
) {
    if (!visible) return
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.42f)),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            shadowElevation = 4.dp
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 28.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CircularProgressIndicator(
                    color = MaterialTheme.colorScheme.primary,
                    strokeWidth = 3.dp,
                    modifier = Modifier.size(30.dp)
                )
                Text(
                    text = label.ifEmpty { "Processing..." },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

/**
 * Static lightweight placeholder block (zero infinite animation overhead).
 */
@Composable
fun GlassShimmerBox(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(12.dp)
) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
    )
}
