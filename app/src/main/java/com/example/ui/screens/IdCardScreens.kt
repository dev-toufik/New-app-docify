package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.model.ExportFormat
import com.example.model.IdCardLayout
import com.example.model.IdCardSession
import com.example.model.IdCardType
import com.example.ui.components.rememberImageRequest
import com.example.ui.theme.GlassButton
import com.example.ui.theme.GlassButtonStyle
import com.example.ui.theme.GlassCard
import com.example.ui.theme.docifySwitchColors
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun IdCardSetupScreen(
    session: IdCardSession,
    onSelectCardType: (IdCardType) -> Unit,
    onCaptureFront: () -> Unit,
    onCaptureBack: () -> Unit,
    onCropFront: () -> Unit = {},
    onCropBack: () -> Unit = {},
    onRotateFront: () -> Unit = {},
    onRotateBack: () -> Unit = {},
    onImportFromGallery: () -> Unit = {},
    onPreviewCombined: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val frontPath = session.frontProcessedPath
    val backPath = session.backProcessedPath
    val hasFront = remember(frontPath) { frontPath != null && File(frontPath).exists() }
    val hasBack = remember(backPath) { backPath != null && File(backPath).exists() }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            CenterAlignedTopAppBar(
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = Color.Transparent),
                title = { Text("ID Card Scanner", fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("id_setup_back")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        },
        modifier = modifier
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Privacy Banner
            item {
                GlassCard(
                    shape = RoundedCornerShape(18.dp),
                    elevation = 4.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.48f))
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Outlined.Security,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "ID cards stay on-device only and are excluded from automatic cloud backup for your privacy.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }

            // Document Type Picker
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "1. Select Document Type",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        IdCardType.entries.forEach { type ->
                            FilterChip(
                                selected = session.cardType == type,
                                onClick = { onSelectCardType(type) },
                                label = { Text(type.label) },
                                modifier = Modifier.testTag("id_type_${type.name.lowercase()}")
                            )
                        }
                    }
                }
            }

            // Guided Front -> Back flow
            if (hasFront && !hasBack) {
                // Immediately show a large crisp Front Side preview + prominent "Capture Back Side" CTA
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Outlined.CheckCircle,
                                contentDescription = "Front captured",
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                "Front Side Captured",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        CapturedIdSideCard(
                            label = "FRONT SIDE",
                            imagePath = session.frontProcessedPath,
                            onRetake = onCaptureFront,
                            onCrop = onCropFront,
                            onRotate = onRotateFront,
                            testTagPrefix = "id_front"
                        )

                        Spacer(modifier = Modifier.height(2.dp))

                        GlassButton(
                            text = "Capture Back Side",
                            icon = Icons.Outlined.CameraAlt,
                            style = GlassButtonStyle.PRIMARY,
                            onClick = onCaptureBack,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("capture_id_back_button")
                        )

                        OutlinedButton(
                            onClick = onPreviewCombined,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("id_continue_front_only")
                        ) {
                            Text("Continue (Front Side Only)", fontWeight = FontWeight.Medium)
                        }
                    }
                }
            } else {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            "2. Capture Front & Back Sides",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (hasFront) {
                            CapturedIdSideCard(
                                label = "FRONT SIDE",
                                imagePath = session.frontProcessedPath,
                                onRetake = onCaptureFront,
                                onCrop = onCropFront,
                                onRotate = onRotateFront,
                                testTagPrefix = "id_front"
                            )
                        } else {
                            IdSideSlotCard(
                                title = "Front Side",
                                subtitle = "Align all 4 corners clearly in frame",
                                imagePath = null,
                                onCapture = onCaptureFront,
                                testTag = "capture_id_front_button"
                            )
                        }

                        if (hasBack) {
                            CapturedIdSideCard(
                                label = "BACK SIDE",
                                imagePath = session.backProcessedPath,
                                onRetake = onCaptureBack,
                                onCrop = onCropBack,
                                onRotate = onRotateBack,
                                testTagPrefix = "id_back"
                            )
                        } else {
                            IdSideSlotCard(
                                title = "Back Side",
                                subtitle = "Optional for single-sided cards",
                                imagePath = null,
                                onCapture = onCaptureBack,
                                testTag = "capture_id_back_button"
                            )
                        }
                    }
                }

                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (!hasFront) {
                            GlassButton(
                                text = "Capture Front Side",
                                icon = Icons.Outlined.CameraAlt,
                                style = GlassButtonStyle.PRIMARY,
                                onClick = onCaptureFront,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("id_primary_capture_front")
                            )
                        } else {
                            GlassButton(
                                text = "Preview & Choose Layout (Modes A–E)",
                                icon = Icons.Outlined.PictureAsPdf,
                                style = GlassButtonStyle.PRIMARY,
                                onClick = onPreviewCombined,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("id_preview_continue")
                            )
                        }
                        OutlinedButton(
                            onClick = onImportFromGallery,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("id_import_gallery_button")
                        ) {
                            Icon(Icons.Outlined.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Import Front & Back from Gallery", fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CapturedIdSideCard(
    label: String,
    imagePath: String?,
    onRetake: () -> Unit,
    onCrop: () -> Unit,
    onRotate: () -> Unit,
    testTagPrefix: String
) {
    GlassCard(
        shape = RoundedCornerShape(20.dp),
        strong = true,
        elevation = 6.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            IdPreviewThumb(
                path = imagePath,
                label = label,
                showBorder = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onRetake,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("${testTagPrefix}_retake")
                ) {
                    Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Retake", maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium)
                }
                OutlinedButton(
                    onClick = onCrop,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("${testTagPrefix}_crop")
                ) {
                    Icon(Icons.Outlined.Crop, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Crop", maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium)
                }
                OutlinedButton(
                    onClick = onRotate,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("${testTagPrefix}_rotate")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.RotateRight, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Rotate", maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
private fun IdSideSlotCard(
    title: String,
    subtitle: String = "Clear photo with all 4 card corners visible",
    imagePath: String?,
    onCapture: () -> Unit,
    testTag: String
) {
    GlassCard(
        onClick = onCapture,
        shape = RoundedCornerShape(20.dp),
        strong = imagePath != null,
        elevation = 5.dp,
        modifier = Modifier.fillMaxWidth().testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(96.dp)
                    .aspectRatio(1.586f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                val hasImage = remember(imagePath) { imagePath != null && File(imagePath).exists() }
                if (hasImage && imagePath != null) {
                    val req = rememberImageRequest(imagePath, widthDp = 96.dp, heightDp = 64.dp)
                    AsyncImage(
                        model = req,
                        contentDescription = title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        Icons.Outlined.Badge,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    if (imagePath != null) {
                        Icon(
                            Icons.Outlined.CheckCircle,
                            contentDescription = "Captured",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                Text(
                    text = if (imagePath != null) "Tap to retake this side" else subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                Icons.Outlined.CameraAlt,
                contentDescription = "Capture",
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun IdCardPreviewScreen(
    session: IdCardSession,
    onSelectLayout: (IdCardLayout) -> Unit,
    onMarginChange: (Int) -> Unit = {},
    onSpacingChange: (Int) -> Unit = {},
    onScaleChange: (Float) -> Unit = {},
    onBorderToggle: (Boolean) -> Unit = {},
    onExportFormatChange: (ExportFormat) -> Unit = {},
    onRetakeFront: () -> Unit = {},
    onRetakeBack: () -> Unit = {},
    onCropFront: () -> Unit = {},
    onCropBack: () -> Unit = {},
    onRotateFront: () -> Unit = {},
    onRotateBack: () -> Unit = {},
    onPreviewPdf: (String) -> Unit = {},
    onSave: (String) -> Unit,
    onSaveCombinedImage: (title: String, asPng: Boolean) -> Unit = { _, _ -> },
    onSaveSeparately: (String) -> Unit = {},
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    var title by remember(session.cardType) { mutableStateOf(session.cardType.label) }
    val backPath = session.backProcessedPath
    val hasBack = remember(backPath) { backPath != null && File(backPath).exists() }
    val exportChoices = listOf(ExportFormat.PDF, ExportFormat.JPG, ExportFormat.PNG)
    val separateExt = if (session.exportFormat == ExportFormat.PNG) "PNG" else "JPG"

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            CenterAlignedTopAppBar(
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = Color.Transparent),
                title = { Text("ID Card Preview & Export", fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("id_preview_back")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        },
        modifier = modifier
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Live Combined Preview on True A4 Sheet (Landscape for Mode A, Portrait for Mode B)
            item {
                val isSideBySide = session.layout == IdCardLayout.HORIZONTAL && hasBack
                val sheetAspect = when {
                    isSideBySide -> 1.414f
                    session.layout == IdCardLayout.SEPARATE_PAGES -> 1.15f
                    else -> 0.707f
                }
                val padDp = (session.marginDp / 2).coerceIn(8, 28).dp
                val gapDp = (session.spacingDp / 2).coerceIn(4, 24).dp
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = when {
                                session.layout == IdCardLayout.SEPARATE_PAGES && hasBack -> "2 Separate Pages (Front p.1, Back p.2)"
                                isSideBySide -> "Mode A · 1 A4 Landscape Page"
                                session.layout == IdCardLayout.SINGLE_A4 -> "Mode B · 1 A4 Portrait Page"
                                else -> session.layout.label
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (session.layout == IdCardLayout.SEPARATE_PAGES && hasBack) "2 PDF pages" else "1 PDF page",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color.White,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(sheetAspect)
                            .shadow(6.dp, RoundedCornerShape(16.dp))
                    ) {
                        if (isSideBySide) {
                            Row(
                                modifier = Modifier.fillMaxSize().padding(padDp),
                                horizontalArrangement = Arrangement.spacedBy(gapDp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IdPreviewThumb(session.frontProcessedPath, "FRONT", session.showBorder, Modifier.weight(1f))
                                IdPreviewThumb(session.backProcessedPath, "BACK", session.showBorder, Modifier.weight(1f))
                            }
                        } else {
                            Column(
                                modifier = Modifier.fillMaxSize().padding(padDp),
                                verticalArrangement = Arrangement.spacedBy(gapDp, Alignment.CenterVertically),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                IdPreviewThumb(
                                    session.frontProcessedPath,
                                    "FRONT",
                                    session.showBorder,
                                    Modifier.fillMaxWidth(session.cardScale.coerceIn(0.65f, 0.96f))
                                )
                                if (hasBack) {
                                    IdPreviewThumb(
                                        session.backProcessedPath,
                                        "BACK",
                                        session.showBorder,
                                        Modifier.fillMaxWidth(session.cardScale.coerceIn(0.65f, 0.96f))
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Independent Side Actions (Front & Back never overwrite each other)
            item {
                GlassCard(
                    shape = RoundedCornerShape(18.dp),
                    elevation = 4.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            "Adjust Individual Sides",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        SideActionBar(
                            sideName = "Front",
                            captured = session.frontProcessedPath != null,
                            onRetake = onRetakeFront,
                            onCrop = onCropFront,
                            onRotate = onRotateFront,
                            testTagPrefix = "preview_front"
                        )
                        SideActionBar(
                            sideName = "Back",
                            captured = hasBack,
                            onRetake = onRetakeBack,
                            onCrop = onCropBack,
                            onRotate = onRotateBack,
                            testTagPrefix = "preview_back"
                        )
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Document name") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("id_title_input")
                )
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Page Layout",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    IdCardLayout.entries.forEach { layout ->
                        val selected = session.layout == layout
                        Surface(
                            onClick = { onSelectLayout(layout) },
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(
                                if (selected) 1.5.dp else 1.dp,
                                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(selected = selected, onClick = { onSelectLayout(layout) })
                                Spacer(modifier = Modifier.width(6.dp))
                                Column {
                                    Text(
                                        layout.label,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        layout.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (session.layout != IdCardLayout.SEPARATE_PAGES) {
                item {
                    GlassCard(
                        shape = RoundedCornerShape(20.dp),
                        elevation = 5.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                "Spacing & Appearance",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Margins", style = MaterialTheme.typography.bodySmall)
                                Text(
                                    "${session.marginDp} dp",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Slider(
                                value = session.marginDp.toFloat(),
                                valueRange = 8f..72f,
                                onValueChange = { onMarginChange(it.toInt()) }
                            )
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Card Spacing", style = MaterialTheme.typography.bodySmall)
                                Text(
                                    "${session.spacingDp} dp",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Slider(
                                value = session.spacingDp.toFloat(),
                                valueRange = 4f..64f,
                                onValueChange = { onSpacingChange(it.toInt()) }
                            )
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Card Scale", style = MaterialTheme.typography.bodySmall)
                                Text(
                                    "${(session.cardScale * 100).toInt()}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Slider(
                                value = session.cardScale,
                                valueRange = 0.65f..1.0f,
                                onValueChange = onScaleChange
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Show card border", style = MaterialTheme.typography.bodyMedium)
                                Switch(
                                    checked = session.showBorder,
                                    onCheckedChange = onBorderToggle,
                                    colors = docifySwitchColors()
                                )
                            }
                        }
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Save & Export Format",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        exportChoices.forEach { fmt ->
                            FilterChip(
                                selected = session.exportFormat == fmt,
                                onClick = { onExportFormatChange(fmt) },
                                label = { Text(fmt.name) }
                            )
                        }
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassButton(
                        text = "Preview Final PDF",
                        icon = Icons.Outlined.Visibility,
                        style = GlassButtonStyle.PRIMARY,
                        onClick = { onPreviewPdf(title) },
                        modifier = Modifier.fillMaxWidth().testTag("id_preview_pdf_button")
                    )

                    OutlinedButton(
                        onClick = { onSave(title) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("save_id_card_button")
                    ) {
                        Icon(Icons.Outlined.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            if (session.layout == IdCardLayout.SEPARATE_PAGES && hasBack) {
                                "Save 2-Page PDF (Mode C)"
                            } else {
                                "Save 1-Page PDF (${if (session.layout == IdCardLayout.HORIZONTAL) "Mode A" else "Mode B"})"
                            },
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onSaveCombinedImage(title, false) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("id_save_combined_jpg")
                        ) {
                            Icon(Icons.Outlined.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Combined JPG", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = { onSaveCombinedImage(title, true) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("id_save_combined_png")
                        ) {
                            Icon(Icons.Outlined.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Combined PNG", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }

                    GlassButton(
                        text = if (hasBack) "Mode E · Save Both Originals ($separateExt)"
                        else "Save Original Image ($separateExt)",
                        icon = Icons.Outlined.Collections,
                        style = GlassButtonStyle.SECONDARY,
                        onClick = { onSaveSeparately(title) },
                        modifier = Modifier.fillMaxWidth().testTag("save_id_card_separate_button")
                    )
                }
            }
        }
    }
}

@Composable
private fun SideActionBar(
    sideName: String,
    captured: Boolean,
    onRetake: () -> Unit,
    onCrop: () -> Unit,
    onRotate: () -> Unit,
    testTagPrefix: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = sideName,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.width(52.dp)
        )
        if (!captured) {
            OutlinedButton(
                onClick = onRetake,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("${testTagPrefix}_capture")
            ) {
                Icon(Icons.Outlined.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Capture $sideName Side")
            }
        } else {
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onRetake,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("${testTagPrefix}_retake")
                ) {
                    Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Retake", maxLines = 1)
                }
                TextButton(
                    onClick = onCrop,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("${testTagPrefix}_crop")
                ) {
                    Icon(Icons.Outlined.Crop, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Crop", maxLines = 1)
                }
                TextButton(
                    onClick = onRotate,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("${testTagPrefix}_rotate")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.RotateRight, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Rotate", maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun IdPreviewThumb(
    path: String?,
    label: String,
    showBorder: Boolean = true,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = if (showBorder) BorderStroke(1.dp, MaterialTheme.colorScheme.outline) else null,
        modifier = modifier.aspectRatio(1.586f)
    ) {
        Box(contentAlignment = Alignment.Center) {
            val hasImage = remember(path) { path != null && File(path).exists() }
            if (hasImage && path != null) {
                val req = rememberImageRequest(path, widthDp = 360.dp, heightDp = 228.dp)
                AsyncImage(
                    model = req,
                    contentDescription = label,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = Color.Black.copy(alpha = 0.65f),
                modifier = Modifier.align(Alignment.BottomStart).padding(8.dp)
            ) {
                Text(
                    label,
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
    }
}
