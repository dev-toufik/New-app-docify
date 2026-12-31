package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.MailOutline
import androidx.compose.material.icons.outlined.Policy
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.rememberReducedMotion
import com.example.util.AboutActions
import com.example.util.AboutConfig
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val reducedMotion = rememberReducedMotion()
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f || (
        MaterialTheme.colorScheme.surface.luminance() < 0.3f && isSystemInDarkTheme()
    )

    val versionInfo = remember(context) { AboutActions.getAppVersionInfo(context) }

    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showLicensesDialog by remember { mutableStateOf(false) }

    // Staggered entrance animation flags (instant when reduced motion is enabled)
    var revealHero by remember { mutableStateOf(reducedMotion) }
    var revealDeveloper by remember { mutableStateOf(reducedMotion) }
    var revealNote by remember { mutableStateOf(reducedMotion) }
    var revealActions by remember { mutableStateOf(reducedMotion) }

    LaunchedEffect(reducedMotion) {
        if (reducedMotion) {
            revealHero = true
            revealDeveloper = true
            revealNote = true
            revealActions = true
        } else {
            revealHero = true
            delay(75)
            revealDeveloper = true
            delay(75)
            revealNote = true
            delay(75)
            revealActions = true
        }
    }

    val openInstagram: () -> Unit = {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        val opened = AboutActions.openInstagramProfile(context)
        if (!opened) {
            onShowMessage("Could not open Instagram profile. Visit ${AboutConfig.INSTAGRAM_URL}")
        }
    }

    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val baseBg = MaterialTheme.colorScheme.background

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(baseBg)
            .drawBehind {
                // Lightweight static Liquid Glass atmospheric glow — zero continuous animation cost
                val topOrbAlpha = if (isDark) 0.22f else 0.13f
                val sideOrbAlpha = if (isDark) 0.18f else 0.11f
                val lowOrbAlpha = if (isDark) 0.12f else 0.08f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(primaryColor.copy(alpha = topOrbAlpha), Color.Transparent),
                        center = Offset(size.width * 0.22f, size.height * 0.10f),
                        radius = size.width * 0.72f
                    ),
                    radius = size.width * 0.72f,
                    center = Offset(size.width * 0.22f, size.height * 0.10f)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(secondaryColor.copy(alpha = sideOrbAlpha), Color.Transparent),
                        center = Offset(size.width * 0.88f, size.height * 0.34f),
                        radius = size.width * 0.65f
                    ),
                    radius = size.width * 0.65f,
                    center = Offset(size.width * 0.88f, size.height * 0.34f)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(primaryColor.copy(alpha = lowOrbAlpha), Color.Transparent),
                        center = Offset(size.width * 0.45f, size.height * 0.86f),
                        radius = size.width * 0.68f
                    ),
                    radius = size.width * 0.68f,
                    center = Offset(size.width * 0.45f, size.height * 0.86f)
                )
            }
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                CenterAlignedTopAppBar(
                    title = {
                        Text(
                            text = stringResource(R.string.about_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("about_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.cd_back)
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        scrolledContainerColor = MaterialTheme.colorScheme.surface.copy(
                            alpha = if (isDark) 0.78f else 0.82f
                        )
                    )
                )
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.TopCenter
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 8.dp,
                        bottom = 36.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // 1. Hero Header Glass Card
                    item {
                        AboutAnimatedSection(visible = revealHero, reducedMotion = reducedMotion) {
                            AboutGlassCard(
                                isDark = isDark,
                                shape = RoundedCornerShape(28.dp),
                                elevation = 10.dp
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 24.dp, vertical = 28.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    // Subtle glowing logo pedestal
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(104.dp)
                                            .background(
                                                brush = Brush.radialGradient(
                                                    colors = listOf(
                                                        primaryColor.copy(alpha = if (isDark) 0.34f else 0.16f),
                                                        Color.Transparent
                                                    )
                                                ),
                                                shape = CircleShape
                                            )
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(22.dp),
                                            shadowElevation = 8.dp,
                                            color = Color.Transparent,
                                            modifier = Modifier.size(84.dp)
                                        ) {
                                            Image(
                                                painter = painterResource(id = R.drawable.ic_docify_logo),
                                                contentDescription = stringResource(R.string.about_cd_logo),
                                                contentScale = ContentScale.Fit,
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .clip(RoundedCornerShape(22.dp))
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(16.dp))

                                    Text(
                                        text = AboutConfig.APP_NAME,
                                        style = MaterialTheme.typography.headlineMedium,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = (-0.5).sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )

                                    Spacer(modifier = Modifier.height(4.dp))

                                    Text(
                                        text = AboutConfig.APP_TAGLINE,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Medium,
                                        color = primaryColor
                                    )

                                    Spacer(modifier = Modifier.height(12.dp))

                                    // Dynamic version pill
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = primaryColor.copy(alpha = if (isDark) 0.20f else 0.10f),
                                        border = androidx.compose.foundation.BorderStroke(
                                            width = 0.75.dp,
                                            color = primaryColor.copy(alpha = if (isDark) 0.38f else 0.22f)
                                        )
                                    ) {
                                        Text(
                                            text = versionInfo.displayLabel,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier
                                                .padding(horizontal = 14.dp, vertical = 6.dp)
                                                .testTag("about_version_label")
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(16.dp))

                                    Text(
                                        text = AboutConfig.APP_INTRO,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                        lineHeight = 21.sp
                                    )

                                    Spacer(modifier = Modifier.height(12.dp))

                                    Text(
                                        text = AboutConfig.COPYRIGHT_TEXT,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }

                    // 2. Interactive Developer Credit Card (Instagram Integration)
                    item {
                        AboutAnimatedSection(visible = revealDeveloper, reducedMotion = reducedMotion) {
                            DeveloperCreditGlassCard(
                                isDark = isDark,
                                reducedMotion = reducedMotion,
                                onOpenInstagram = openInstagram
                            )
                        }
                    }

                    // 3. Personal Developer Message Glass Card
                    item {
                        AboutAnimatedSection(visible = revealNote, reducedMotion = reducedMotion) {
                            AboutGlassCard(
                                isDark = isDark,
                                shape = RoundedCornerShape(24.dp),
                                elevation = 6.dp
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp, vertical = 18.dp),
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(36.dp)
                                            .background(
                                                color = secondaryColor.copy(alpha = if (isDark) 0.22f else 0.12f),
                                                shape = RoundedCornerShape(12.dp)
                                            )
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.FormatQuote,
                                            contentDescription = null,
                                            tint = secondaryColor,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(
                                            text = "\"${AboutConfig.DEVELOPER_NOTE}\"",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontStyle = FontStyle.Italic,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            lineHeight = 22.sp
                                        )
                                        Text(
                                            text = "— ${AboutConfig.DEVELOPER_NAME}",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 4. Functional Actions Glass Card
                    item {
                        AboutAnimatedSection(visible = revealActions, reducedMotion = reducedMotion) {
                            AboutGlassCard(
                                isDark = isDark,
                                shape = RoundedCornerShape(24.dp),
                                elevation = 6.dp
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        text = "APP & SUPPORT",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        letterSpacing = 0.8.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(
                                            start = 20.dp,
                                            end = 20.dp,
                                            top = 18.dp,
                                            bottom = 6.dp
                                        )
                                    )

                                    AboutActionRow(
                                        icon = Icons.Outlined.Share,
                                        title = stringResource(R.string.about_action_share),
                                        subtitle = "Tell friends and colleagues about Docify",
                                        accent = primaryColor,
                                        isDark = isDark,
                                        testTag = "about_share_button",
                                        onClick = {
                                            if (!AboutActions.shareDocifyApp(context)) {
                                                onShowMessage("No compatible app found to share right now.")
                                            }
                                        }
                                    )

                                    GlassRowDivider(isDark = isDark)

                                    AboutActionRow(
                                        icon = Icons.Outlined.StarOutline,
                                        title = stringResource(R.string.about_action_rate),
                                        subtitle = "Support Docify on Google Play",
                                        accent = if (isDark) Color(0xFFFBBF24) else Color(0xFFB45309),
                                        isDark = isDark,
                                        testTag = "about_rate_button",
                                        onClick = {
                                            if (!AboutActions.openPlayStoreListing(context)) {
                                                onShowMessage("Google Play listing is not available on this device yet.")
                                            }
                                        }
                                    )

                                    GlassRowDivider(isDark = isDark)

                                    AboutActionRow(
                                        icon = Icons.Outlined.Policy,
                                        title = stringResource(R.string.about_action_privacy),
                                        subtitle = "How your scans and data stay private",
                                        accent = secondaryColor,
                                        isDark = isDark,
                                        testTag = "about_privacy_button",
                                        onClick = {
                                            val url = AboutConfig.PRIVACY_POLICY_URL
                                            if (AboutActions.isValidHttpUrl(url)) {
                                                if (!AboutActions.openExternalUrl(context, url)) {
                                                    showPrivacyDialog = true
                                                }
                                            } else {
                                                showPrivacyDialog = true
                                            }
                                        }
                                    )

                                    GlassRowDivider(isDark = isDark)

                                    AboutActionRow(
                                        icon = Icons.Outlined.MailOutline,
                                        title = stringResource(R.string.about_action_contact),
                                        subtitle = if (AboutConfig.DEVELOPER_EMAIL.isNotBlank()) {
                                            AboutConfig.DEVELOPER_EMAIL
                                        } else {
                                            "Reach out on Instagram ${AboutConfig.INSTAGRAM_USERNAME}"
                                        },
                                        accent = if (isDark) Color(0xFFF472B6) else Color(0xFFBE185D),
                                        isDark = isDark,
                                        testTag = "about_contact_button",
                                        onClick = {
                                            if (AboutConfig.DEVELOPER_EMAIL.isBlank()) {
                                                onShowMessage(
                                                    "Email contact isn't configured yet. Connect with ${AboutConfig.DEVELOPER_NAME} on Instagram ${AboutConfig.INSTAGRAM_USERNAME}."
                                                )
                                            } else if (!AboutActions.openEmailFeedback(context)) {
                                                onShowMessage(
                                                    "No email app found. You can also reach ${AboutConfig.INSTAGRAM_USERNAME} on Instagram."
                                                )
                                            }
                                        }
                                    )

                                    GlassRowDivider(isDark = isDark)

                                    AboutActionRow(
                                        icon = Icons.Outlined.Description,
                                        title = stringResource(R.string.about_action_licenses),
                                        subtitle = "Libraries and technologies powering Docify",
                                        accent = if (isDark) Color(0xFF818CF8) else Color(0xFF4338CA),
                                        isDark = isDark,
                                        testTag = "about_licenses_button",
                                        onClick = { showLicensesDialog = true }
                                    )

                                    Spacer(modifier = Modifier.height(8.dp))
                                }
                            }
                        }
                    }

                    // 5. Footer
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp, bottom = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.FavoriteBorder,
                                    contentDescription = null,
                                    tint = primaryColor,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = AboutConfig.FOOTER_TEXT,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }
                            Text(
                                text = "${AboutConfig.APP_NAME} · ${AboutConfig.APP_TAGLINE}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            title = { Text("Privacy Policy") },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    Text(
                        "Docify is built with an on-device-first privacy model. All document scanning, edge detection, perspective correction, filters, OCR text recognition, signatures, watermarks, audio edits, and PDF exports run directly on your device.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        "Your files never leave your phone unless you explicitly share them, export them, or opt into Google Sign-In cloud backup. Sensitive ID card scans are excluded from automatic cloud backup by default.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        "No online privacy policy link is configured in this build.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showPrivacyDialog = false }) { Text("Close") }
            }
        )
    }

    if (showLicensesDialog) {
        AlertDialog(
            onDismissRequest = { showLicensesDialog = false },
            title = { Text("Open Source & Third-Party Licenses") },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    LicenseEntry(
                        name = "Android Jetpack Compose & Material 3",
                        license = "Apache License 2.0"
                    )
                    LicenseEntry(
                        name = "AndroidX CameraX (Core, Camera2, Lifecycle, View)",
                        license = "Apache License 2.0"
                    )
                    LicenseEntry(
                        name = "AndroidX Room, Lifecycle & Core KTX",
                        license = "Apache License 2.0"
                    )
                    LicenseEntry(
                        name = "AndroidX Credential Manager & Biometric",
                        license = "Apache License 2.0"
                    )
                    LicenseEntry(
                        name = "Coil Compose Image Loader",
                        license = "Apache License 2.0"
                    )
                    LicenseEntry(
                        name = "Kotlin Coroutines",
                        license = "Apache License 2.0"
                    )
                    LicenseEntry(
                        name = "Google ML Kit Document Scanner & Text Recognition",
                        license = "Google APIs Terms of Service (On-Device)"
                    )
                    LicenseEntry(
                        name = "Firebase Authentication & Cloud Firestore",
                        license = "Apache License 2.0 / Google Terms (Optional Backup)"
                    )
                    LicenseEntry(
                        name = "Google Identity Services (Google Sign-In)",
                        license = "Google APIs Terms of Service"
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showLicensesDialog = false }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun DeveloperCreditGlassCard(
    isDark: Boolean,
    reducedMotion: Boolean,
    onOpenInstagram: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && !reducedMotion) 0.985f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "developerCardScale"
    )

    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary

    AboutGlassCard(
        isDark = isDark,
        shape = RoundedCornerShape(26.dp),
        elevation = 8.dp,
        modifier = Modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .testTag("about_developer_card")
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true),
                role = Role.Button,
                onClickLabel = "Open Instagram profile ${AboutConfig.INSTAGRAM_USERNAME}",
                onClick = onOpenInstagram
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = AboutConfig.CREDIT_HEADING.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.9.sp,
                    color = primaryColor
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier.size(16.dp)
                )
            }

            // Clickable developer name + subtle Instagram badge
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .semantics {
                        contentDescription =
                            "${AboutConfig.DEVELOPER_NAME}, ${AboutConfig.DEVELOPER_ROLE}. ${AboutConfig.INSTAGRAM_HINT}"
                    },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Monogram avatar circle
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(48.dp)
                        .background(
                            brush = Brush.linearGradient(
                                colors = listOf(primaryColor, secondaryColor)
                            ),
                            shape = CircleShape
                        )
                        .border(
                            width = 1.5.dp,
                            color = Color.White.copy(alpha = if (isDark) 0.28f else 0.72f),
                            shape = CircleShape
                        )
                ) {
                    Text(
                        text = "AR",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (isDark) MaterialTheme.colorScheme.onPrimary else Color.White
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = AboutConfig.DEVELOPER_NAME,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.testTag("about_developer_name")
                        )
                        InstagramGlyphBadge(
                            modifier = Modifier
                                .size(22.dp)
                                .semantics {
                                    contentDescription = "Instagram profile"
                                }
                        )
                    }
                    Text(
                        text = AboutConfig.DEVELOPER_ROLE,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Instagram handle chip + hint
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (isDark) Color(0xFF2B1C28) else Color(0xFFFDF2F8),
                    border = androidx.compose.foundation.BorderStroke(
                        width = 0.75.dp,
                        color = if (isDark) Color(0x66F472B6) else Color(0x40DB2777)
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        InstagramGlyphBadge(modifier = Modifier.size(14.dp))
                        Text(
                            text = AboutConfig.INSTAGRAM_USERNAME,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isDark) Color(0xFFF9A8D4) else Color(0xFFBE185D)
                        )
                    }
                }
                Text(
                    text = AboutConfig.INSTAGRAM_HINT,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
            }

            GlassRowDivider(isDark = isDark, horizontalPadding = 0.dp)

            Text(
                text = AboutConfig.DEVELOPER_CREDIT_MESSAGE,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 21.sp
            )

            Text(
                text = AboutConfig.COPYRIGHT_TEXT,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
            )
        }
    }
}

/**
 * Lightweight Apple Liquid Glass surface card with multi-stop translucent fill,
 * subtle specular edge highlight, and soft elevation shadow.
 */
@Composable
private fun AboutGlassCard(
    isDark: Boolean,
    shape: Shape = RoundedCornerShape(24.dp),
    elevation: Dp = 8.dp,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val fillBrush = remember(isDark) {
        if (isDark) {
            Brush.verticalGradient(
                colors = listOf(
                    Color(0xFF203038),
                    Color(0xFF1B2930)
                )
            )
        } else {
            Brush.verticalGradient(
                colors = listOf(
                    Color(0xFFFFFFFF),
                    Color(0xFFF8FAFC)
                )
            )
        }
    }
    val borderBrush = remember(isDark) {
        if (isDark) {
            Brush.linearGradient(
                colors = listOf(
                    Color(0xFF3E5360),
                    Color(0xFF344650),
                    Color(0xFF265C52)
                )
            )
        } else {
            Brush.linearGradient(
                colors = listOf(
                    Color(0xFFE2E8F0),
                    Color(0xFFE2E8F0),
                    Color(0xFFB6E8D8)
                )
            )
        }
    }
    val shadowColor = if (isDark) Color(0x4D000000) else Color(0x1417212B)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = elevation,
                shape = shape,
                ambientColor = shadowColor,
                spotColor = shadowColor,
                clip = false
            )
            .clip(shape)
            .background(brush = fillBrush, shape = shape)
            .border(width = 1.dp, brush = borderBrush, shape = shape)
    ) {
        Column(modifier = Modifier.fillMaxWidth(), content = content)
    }
}

@Composable
private fun AboutActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accent: Color,
    isDark: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .testTag(testTag)
            .clickable(
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(38.dp)
                .background(
                    color = accent.copy(alpha = if (isDark) 0.22f else 0.11f),
                    shape = RoundedCornerShape(12.dp)
                )
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isDark) accent.copy(alpha = 0.92f) else accent,
                modifier = Modifier.size(20.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun GlassRowDivider(
    isDark: Boolean,
    horizontalPadding: Dp = 20.dp
) {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = horizontalPadding),
        thickness = 0.75.dp,
        color = MaterialTheme.colorScheme.outline
    )
}

@Composable
private fun LicenseEntry(name: String, license: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = name,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = license,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun AboutAnimatedSection(
    visible: Boolean,
    reducedMotion: Boolean,
    content: @Composable () -> Unit
) {
    if (reducedMotion) {
        content()
    } else {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(320)) +
                slideInVertically(
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioLowBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    ),
                    initialOffsetY = { it / 10 }
                ) +
                scaleIn(
                    animationSpec = tween(320),
                    initialScale = 0.97f
                )
        ) {
            content()
        }
    }
}

/**
 * Crisp minimal Instagram camera glyph drawn directly with Compose Canvas so no
 * extra icon pack or bitmap resource is required.
 */
@Composable
private fun InstagramGlyphBadge(modifier: Modifier = Modifier) {
    val gradient = remember {
        Brush.linearGradient(
            colors = listOf(
                Color(0xFFF58529),
                Color(0xFFDD2A7B),
                Color(0xFF8134AF),
                Color(0xFF515BD4)
            )
        )
    }
    Canvas(modifier = modifier) {
        val strokeWidth = size.minDimension * 0.11f
        val inset = strokeWidth * 0.7f
        val frameSize = size.minDimension - inset * 2f
        val radius = frameSize * 0.28f

        drawRoundRect(
            brush = gradient,
            topLeft = Offset(inset, inset),
            size = Size(frameSize, frameSize),
            cornerRadius = CornerRadius(radius, radius),
            style = Stroke(width = strokeWidth)
        )
        drawCircle(
            brush = gradient,
            radius = frameSize * 0.24f,
            center = center,
            style = Stroke(width = strokeWidth)
        )
        drawCircle(
            brush = gradient,
            radius = strokeWidth * 0.65f,
            center = Offset(
                x = inset + frameSize * 0.74f,
                y = inset + frameSize * 0.26f
            )
        )
    }
}
