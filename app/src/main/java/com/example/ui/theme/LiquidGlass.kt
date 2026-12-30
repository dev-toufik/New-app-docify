package com.example.ui.theme

import android.os.Build
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.sin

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

val LightLiquidGlass = LiquidGlassPalette(
    isDark = false,
    fillTop = Color(0xD8FFFFFF),
    fillBottom = Color(0xB8F0F8F6),
    strongTop = Color(0xEBFFFFFF),
    strongBottom = Color(0xD1E7F3F0),
    rimHighlight = Color(0xF5FFFFFF),
    rimShadow = Color(0x380D7C72),
    shadowTint = Color(0x220A5D55),
    specularArc = Color(0x88FFFFFF),
    lensTop = Color(0xE8D8F3EE),
    lensBottom = Color(0xCCE8F7F4),
    lensBorder = Color(0x99FFFFFF),
    backdropBase = Color(0xFFF3F8F7),
    orbPrimary = Color(0x472DD4BF),   // Soft aqua-teal glow
    orbSecondary = Color(0x4010B981), // Fresh emerald mist
    orbTertiary = Color(0x3667E8F9)   // Subtle sky-cyan refraction
)

val DarkLiquidGlass = LiquidGlassPalette(
    isDark = true,
    fillTop = Color(0xA61A2B28),
    fillBottom = Color(0x850F1A18),
    strongTop = Color(0xD11E322F),
    strongBottom = Color(0xB5101D1B),
    rimHighlight = Color(0x4DFFFFFF),
    rimShadow = Color(0x284FD1C5),
    shadowTint = Color(0x66000000),
    specularArc = Color(0x33FFFFFF),
    lensTop = Color(0x524FD1C5),
    lensBottom = Color(0x2E0F9D7A),
    lensBorder = Color(0x47FFFFFF),
    backdropBase = Color(0xFF080F0E),
    orbPrimary = Color(0x380D9488),   // Deep luminous teal aurora
    orbSecondary = Color(0x2E059669), // Rich emerald depth
    orbTertiary = Color(0x2606B6D4)   // Subtle cool cyan glow
)

val LocalLiquidGlass = staticCompositionLocalOf { LightLiquidGlass }

/**
 * Ambient atmospheric Liquid Glass backdrop with slow breathing emerald/teal aurora orbs.
 * Renders cleanly at 60fps on mid-range Android devices without expensive real-time blur shaders.
 */
@Composable
fun LiquidGlassBackdrop(
    modifier: Modifier = Modifier,
    animate: Boolean = true,
    content: @Composable BoxScope.() -> Unit
) {
    val glass = LocalLiquidGlass.current
    val reducedMotion = rememberReducedMotion()
    val shouldAnimate = animate && !reducedMotion

    val phase = if (shouldAnimate) {
        val transition = rememberInfiniteTransition(label = "liquid_aurora")
        val t by transition.animateFloat(
            initialValue = 0f,
            targetValue = (Math.PI * 2.0).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 18_000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "aurora_phase"
        )
        t
    } else 0.7f

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(glass.backdropBase)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            val orb1Center = Offset(
                x = w * (0.18f + 0.08f * sin(phase)),
                y = h * (0.11f + 0.04f * cos(phase * 0.8f))
            )
            val orb2Center = Offset(
                x = w * (0.86f + 0.07f * cos(phase * 0.9f)),
                y = h * (0.28f + 0.06f * sin(phase * 1.1f))
            )
            val orb3Center = Offset(
                x = w * (0.35f + 0.1f * sin(phase * 0.7f + 1.2f)),
                y = h * (0.82f + 0.05f * cos(phase))
            )

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(glass.orbPrimary, Color.Transparent),
                    center = orb1Center,
                    radius = w * 0.85f
                ),
                radius = w * 0.85f,
                center = orb1Center
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(glass.orbSecondary, Color.Transparent),
                    center = orb2Center,
                    radius = w * 0.78f
                ),
                radius = w * 0.78f,
                center = orb2Center
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(glass.orbTertiary, Color.Transparent),
                    center = orb3Center,
                    radius = w * 0.9f
                ),
                radius = w * 0.9f,
                center = orb3Center
            )
        }
        content()
    }
}

/**
 * Optical Liquid Glass surface modifier with translucent vertical fill,
 * diagonal specular hairline rim, and subtle tinted elevation shadow.
 */
@Composable
fun Modifier.liquidGlass(
    shape: Shape = RoundedCornerShape(20.dp),
    strong: Boolean = false,
    elevation: Dp = 6.dp
): Modifier {
    val glass = LocalLiquidGlass.current
    val fillBrush = Brush.verticalGradient(
        colors = if (strong) listOf(glass.strongTop, glass.strongBottom)
        else listOf(glass.fillTop, glass.fillBottom)
    )
    val rimBrush = Brush.linearGradient(
        colors = listOf(
            glass.rimHighlight,
            glass.rimHighlight.copy(alpha = if (glass.isDark) 0.14f else 0.45f),
            glass.rimShadow
        )
    )
    return this
        .shadow(
            elevation = elevation,
            shape = shape,
            clip = false,
            ambientColor = glass.shadowTint,
            spotColor = glass.shadowTint
        )
        .clip(shape)
        .background(brush = fillBrush, shape = shape)
        .border(width = 1.dp, brush = rimBrush, shape = shape)
}

/**
 * Tactile spring press scale feedback inspired by iOS Liquid Glass controls.
 */
@Composable
fun Modifier.glassPressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.965f
): Modifier {
    val reducedMotion = rememberReducedMotion()
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && !reducedMotion) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "glass_press_scale"
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Reusable Liquid Glass Card with optional press bounce, ripple, and specular sheen.
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(20.dp),
    strong: Boolean = false,
    elevation: Dp = 5.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val baseModifier = if (onClick != null) {
        modifier
            .glassPressScale(interactionSource)
            .liquidGlass(shape = shape, strong = strong, elevation = elevation)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)),
                onClick = onClick
            )
    } else {
        modifier.liquidGlass(shape = shape, strong = strong, elevation = elevation)
    }

    Box(modifier = baseModifier, content = content)
}

/**
 * Subtle dark translucent glass capsule used inside camera/crop/enhance studios.
 */
@Composable
fun StudioGlassPill(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(999.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val rim = Brush.linearGradient(
        listOf(Color.White.copy(alpha = 0.34f), Color.White.copy(alpha = 0.08f))
    )
    val base = modifier
        .then(if (onClick != null) Modifier.glassPressScale(interactionSource, 0.94f) else Modifier)
        .clip(shape)
        .background(
            Brush.verticalGradient(listOf(Color(0xB8182624), Color(0x990D1615))),
            shape
        )
        .border(0.9.dp, rim, shape)
        .then(
            if (onClick != null) {
                Modifier.clickable(
                    interactionSource = interactionSource,
                    indication = ripple(color = Color.White.copy(alpha = 0.25f)),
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
 * Floating iOS-inspired Liquid Glass bottom navigation capsule with a smooth
 * spring-animated sliding glass lens indicator and proper navigationBars safe insets.
 */
@Composable
fun FloatingLiquidNavBar(
    items: List<GlassNavItem>,
    modifier: Modifier = Modifier
) {
    val glass = LocalLiquidGlass.current
    val reducedMotion = rememberReducedMotion()
    val selectedIndex = items.indexOfFirst { it.selected }.coerceAtLeast(0)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 18.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(66.dp)
                .liquidGlass(
                    shape = RoundedCornerShape(33.dp),
                    strong = true,
                    elevation = 14.dp
                )
                .padding(horizontal = 6.dp, vertical = 6.dp)
        ) {
            val itemWidth = maxWidth / items.size.coerceAtLeast(1)
            val lensOffset by animateDpAsState(
                targetValue = itemWidth * selectedIndex,
                animationSpec = if (reducedMotion) tween(0)
                else spring(dampingRatio = 0.76f, stiffness = Spring.StiffnessMediumLow),
                label = "nav_lens_offset"
            )

            // Sliding translucent glass lens behind active tab
            Box(
                modifier = Modifier
                    .offset(x = lensOffset)
                    .width(itemWidth)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(27.dp))
                    .background(
                        Brush.verticalGradient(listOf(glass.lensTop, glass.lensBottom))
                    )
                    .border(
                        width = 1.dp,
                        brush = Brush.verticalGradient(
                            listOf(glass.lensBorder, glass.lensBorder.copy(alpha = 0.15f))
                        ),
                        shape = RoundedCornerShape(27.dp)
                    )
            )

            Row(modifier = Modifier.fillMaxSize()) {
                items.forEach { item ->
                    val interactionSource = remember { MutableInteractionSource() }
                    val iconScale by animateFloatAsState(
                        targetValue = if (item.selected && !reducedMotion) 1.12f else 1f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMedium
                        ),
                        label = "nav_icon_scale"
                    )
                    val contentColor = if (item.selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(27.dp))
                            .clickable(
                                interactionSource = interactionSource,
                                indication = null,
                                onClick = item.onClick
                            ),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = if (item.selected) item.selectedIcon else item.unselectedIcon,
                            contentDescription = item.label,
                            tint = contentColor,
                            modifier = Modifier
                                .size(22.dp)
                                .graphicsLayer {
                                    scaleX = iconScale
                                    scaleY = iconScale
                                }
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = item.label,
                            fontSize = 10.5.sp,
                            fontWeight = if (item.selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = contentColor,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

/**
 * Luminous emerald-teal Liquid Glass Floating Action Button with specular top reflection
 * and tactile spring press scale.
 */
@Composable
fun LiquidGlassFab(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary

    Box(
        modifier = modifier
            .size(62.dp)
            .glassPressScale(interactionSource, pressedScale = 0.91f)
            .shadow(
                elevation = 14.dp,
                shape = CircleShape,
                ambientColor = primary.copy(alpha = 0.5f),
                spotColor = primary.copy(alpha = 0.5f)
            )
            .clip(CircleShape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF14B8A6),
                        primary,
                        secondary
                    )
                )
            )
            .border(
                width = 1.25.dp,
                brush = Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.72f), Color.White.copy(alpha = 0.12f))
                ),
                shape = CircleShape
            )
            .drawBehind {
                // Soft inner specular arc highlight at top
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color.White.copy(alpha = 0.36f), Color.Transparent),
                        center = Offset(size.width * 0.34f, size.height * 0.22f),
                        radius = size.width * 0.55f
                    ),
                    radius = size.width * 0.55f,
                    center = Offset(size.width * 0.34f, size.height * 0.22f)
                )
            }
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = Color.White.copy(alpha = 0.32f)),
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = Color.White,
            modifier = Modifier.size(27.dp)
        )
    }
}

/**
 * Translucent Liquid Glass processing HUD overlay with smooth spring entrance.
 */
@Composable
fun LiquidProcessingOverlay(
    visible: Boolean,
    label: String,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.92f, animationSpec = spring(dampingRatio = 0.8f)),
        exit = fadeOut(tween(150)) + scaleOut(targetScale = 0.95f),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) 0.28f else 0.38f)),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .liquidGlass(shape = RoundedCornerShape(24.dp), strong = true, elevation = 18.dp)
                    .padding(horizontal = 28.dp, vertical = 22.dp)
            ) {
                Column(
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
}

/**
 * Lightweight animated shimmer skeleton block for smooth loading states.
 */
@Composable
fun GlassShimmerBox(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(14.dp)
) {
    val glass = LocalLiquidGlass.current
    val reducedMotion = rememberReducedMotion()
    val shift = if (!reducedMotion) {
        val transition = rememberInfiniteTransition(label = "glass_shimmer")
        val v by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(1250, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "shimmer_shift"
        )
        v
    } else 0.5f

    val base = if (glass.isDark) Color(0x33283D3A) else Color(0x66DCE9E6)
    val glow = if (glass.isDark) Color(0x554FD1C5) else Color(0xBBFFFFFF)
    Box(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(base, glow, base),
                    start = Offset(shift * 600f - 250f, 0f),
                    end = Offset(shift * 600f + 120f, 180f)
                )
            )
    )
}
