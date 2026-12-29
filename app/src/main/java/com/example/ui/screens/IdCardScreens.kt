package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material3.Button
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.model.IdCardLayout
import com.example.model.IdCardSession
import com.example.model.IdCardType
import com.example.ui.theme.TrustTeal
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun IdCardSetupScreen(
    session: IdCardSession,
    onSelectCardType: (IdCardType) -> Unit,
    onCaptureFront: () -> Unit,
    onCaptureBack: () -> Unit,
    onPreviewCombined: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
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
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Outlined.Security, contentDescription = null, tint = TrustTeal)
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
                    Text("1. Select Document Type", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    androidx.compose.foundation.layout.FlowRow(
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

            // Front & Back capture slots
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("2. Capture Front & Back Sides", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    IdSideSlotCard(
                        title = "Front Side",
                        imagePath = session.frontProcessedPath,
                        onCapture = onCaptureFront,
                        testTag = "capture_id_front_button"
                    )
                    IdSideSlotCard(
                        title = "Back Side",
                        subtitle = "Optional for single-sided cards",
                        imagePath = session.backProcessedPath,
                        onCapture = onCaptureBack,
                        testTag = "capture_id_back_button"
                    )
                }
            }

            item {
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = onPreviewCombined,
                    enabled = session.frontProcessedPath != null,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("id_preview_continue")
                ) {
                    Text("3. Preview & Choose Layout", fontWeight = FontWeight.SemiBold)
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
    Surface(
        onClick = onCapture,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (imagePath != null) 1.5.dp else 1.dp,
            color = if (imagePath != null) TrustTeal else MaterialTheme.colorScheme.outline
        ),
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
                if (imagePath != null && File(imagePath).exists()) {
                    AsyncImage(
                        model = File(imagePath),
                        contentDescription = title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(Icons.Outlined.Badge, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    if (imagePath != null) {
                        Icon(Icons.Outlined.CheckCircle, contentDescription = "Captured", tint = TrustTeal, modifier = Modifier.size(16.dp))
                    }
                }
                Text(
                    text = if (imagePath != null) "Tap to retake this side" else subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(Icons.Outlined.CameraAlt, contentDescription = "Capture", tint = MaterialTheme.colorScheme.primary)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IdCardPreviewScreen(
    session: IdCardSession,
    onSelectLayout: (IdCardLayout) -> Unit,
    onSave: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    var title by remember(session.cardType) { mutableStateOf(session.cardType.label) }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("ID Card Layout", fontWeight = FontWeight.SemiBold) },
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
            // Live Visual Layout Mockup on White Paper
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val isSideBySide = session.layout == IdCardLayout.CUSTOM && session.backProcessedPath != null
                    if (isSideBySide) {
                        Row(
                            modifier = Modifier.padding(18.dp).fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            IdPreviewThumb(session.frontProcessedPath, "FRONT", Modifier.weight(1f))
                            IdPreviewThumb(session.backProcessedPath, "BACK", Modifier.weight(1f))
                        }
                    } else {
                        Column(
                            modifier = Modifier.padding(22.dp).fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            IdPreviewThumb(session.frontProcessedPath, "FRONT", Modifier.fillMaxWidth(0.88f))
                            if (session.backProcessedPath != null) {
                                IdPreviewThumb(session.backProcessedPath, "BACK", Modifier.fillMaxWidth(0.88f))
                            }
                        }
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
                    Text("Page Layout", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    IdCardLayout.entries.forEach { layout ->
                        Surface(
                            onClick = { onSelectLayout(layout) },
                            shape = RoundedCornerShape(14.dp),
                            color = if (session.layout == layout) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(selected = session.layout == layout, onClick = { onSelectLayout(layout) })
                                Spacer(modifier = Modifier.width(6.dp))
                                Column {
                                    Text(layout.label, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        layout.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                Button(
                    onClick = { onSave(title) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("save_id_card_button")
                ) {
                    Text("Save ID Card to Device", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun IdPreviewThumb(path: String?, label: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .aspectRatio(1.586f)
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFFF1F5F9)),
        contentAlignment = Alignment.Center
    ) {
        if (path != null && File(path).exists()) {
            AsyncImage(
                model = File(path),
                contentDescription = label,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = Color.Black.copy(alpha = 0.55f),
            modifier = Modifier.align(Alignment.BottomStart).padding(6.dp)
        ) {
            Text(label, color = Color.White, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
        }
    }
}
