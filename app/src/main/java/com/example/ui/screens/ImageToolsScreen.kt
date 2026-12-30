package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.imaging.ImageProcessResult
import com.example.imaging.ImageToolsEngine
import com.example.model.CollageLayout
import com.example.model.CompressionPreset
import com.example.model.ImageToolFormat
import com.example.model.formatByteSize
import com.example.ui.theme.GlassCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

private enum class ImageToolTab(val label: String) {
    RESIZE_CONVERT("Resize & Convert"),
    COMPRESS("Compress"),
    COLLAGE("Collage"),
    BATCH("Batch ZIP")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ImageToolsScreen(
    outputDir: File,
    onShareFile: (File, String, String) -> Unit,
    onSaveFile: (File, String, String) -> Unit,
    onShowMessage: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var activeTab by remember { mutableStateOf(ImageToolTab.RESIZE_CONVERT) }
    var selectedUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var isWorking by remember { mutableStateOf(false) }

    // Controls
    var outputFormat by remember { mutableStateOf(ImageToolFormat.JPG) }
    var usePercent by remember { mutableStateOf(true) }
    var scalePercent by remember { mutableFloatStateOf(75f) }
    var targetWidthText by remember { mutableStateOf("1200") }
    var targetHeightText by remember { mutableStateOf("1200") }
    var lockAspect by remember { mutableStateOf(true) }
    var rotationDegrees by remember { mutableIntStateOf(0) }
    var compressionPreset by remember { mutableStateOf(CompressionPreset.MEDIUM) }
    var customQuality by remember { mutableFloatStateOf(compressionPreset.quality.toFloat()) }
    var collageLayout by remember { mutableStateOf(CollageLayout.GRID_2) }

    var lastResult by remember { mutableStateOf<ImageProcessResult?>(null) }
    var lastZipFile by remember { mutableStateOf<File?>(null) }
    var lastZipOrigBytes by remember { mutableStateOf(0L) }

    val singlePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            selectedUris = listOf(uri)
            lastResult = null
            lastZipFile = null
        }
    }
    val multiPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(16)) { uris ->
        if (uris.isNotEmpty()) {
            selectedUris = uris
            lastResult = null
            lastZipFile = null
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            CenterAlignedTopAppBar(
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = Color.Transparent),
                title = { Text("Image Tools", fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("image_tools_back")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        },
        modifier = modifier
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).animateContentSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Mode Tabs
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ImageToolTab.entries) { tab ->
                        FilterChip(
                            selected = activeTab == tab,
                            onClick = { activeTab = tab; lastResult = null; lastZipFile = null },
                            label = { Text(tab.label) },
                            modifier = Modifier.testTag("image_tab_${tab.name.lowercase()}")
                        )
                    }
                }
            }

            // Pick Images Card
            item {
                GlassCard(
                    shape = RoundedCornerShape(20.dp),
                    elevation = 6.dp,
                    modifier = Modifier.fillMaxWidth().animateContentSize()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (selectedUris.isNotEmpty()) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(selectedUris) { uri ->
                                    AsyncImage(
                                        model = uri,
                                        contentDescription = "Selected image",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(84.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant)
                                    )
                                }
                            }
                            Text(
                                "${selectedUris.size} image(s) selected",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                val req = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                if (activeTab == ImageToolTab.COLLAGE || activeTab == ImageToolTab.BATCH) {
                                    multiPicker.launch(req)
                                } else {
                                    singlePicker.launch(req)
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("pick_images_button")
                        ) {
                            Icon(Icons.Outlined.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                if (activeTab == ImageToolTab.COLLAGE || activeTab == ImageToolTab.BATCH) "Select Multiple Photos"
                                else "Select Photo"
                            )
                        }
                    }
                }
            }

            // Tab-specific controls
            if (activeTab == ImageToolTab.RESIZE_CONVERT || activeTab == ImageToolTab.BATCH) {
                item {
                    GlassCard(
                        shape = RoundedCornerShape(20.dp),
                        elevation = 6.dp,
                        modifier = Modifier.fillMaxWidth().animateContentSize()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Output Format", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ImageToolFormat.entries.forEach { fmt ->
                                    FilterChip(
                                        selected = outputFormat == fmt,
                                        onClick = { outputFormat = fmt },
                                        label = { Text(fmt.label) }
                                    )
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(selected = usePercent, onClick = { usePercent = true }, label = { Text("By Percent") })
                                FilterChip(selected = !usePercent, onClick = { usePercent = false }, label = { Text("By Pixels") })
                            }
                            if (usePercent) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Scale", style = MaterialTheme.typography.bodySmall)
                                    Text("${scalePercent.toInt()}%", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                }
                                Slider(value = scalePercent, onValueChange = { scalePercent = it }, valueRange = 20f..100f)
                            } else {
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    OutlinedTextField(
                                        value = targetWidthText,
                                        onValueChange = { targetWidthText = it.filter { c -> c.isDigit() } },
                                        label = { Text("Width px") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = targetHeightText,
                                        onValueChange = { targetHeightText = it.filter { c -> c.isDigit() } },
                                        label = { Text("Height px") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Lock aspect ratio", style = MaterialTheme.typography.bodyMedium)
                                    Switch(checked = lockAspect, onCheckedChange = { lockAspect = it })
                                }
                            }

                            if (activeTab == ImageToolTab.RESIZE_CONVERT) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Rotation: $rotationDegrees°", style = MaterialTheme.typography.bodyMedium)
                                    OutlinedButton(onClick = { rotationDegrees = (rotationDegrees + 90) % 360 }) {
                                        Icon(Icons.AutoMirrored.Rounded.RotateRight, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Rotate 90°")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (activeTab == ImageToolTab.COMPRESS) {
                item {
                    GlassCard(
                        shape = RoundedCornerShape(20.dp),
                        elevation = 6.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Compression Preset", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CompressionPreset.entries.forEach { preset ->
                                    FilterChip(
                                        selected = compressionPreset == preset,
                                        onClick = {
                                            compressionPreset = preset
                                            customQuality = preset.quality.toFloat()
                                        },
                                        label = { Text("${preset.label} (${preset.quality}%)") }
                                    )
                                }
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Custom Quality", style = MaterialTheme.typography.bodySmall)
                                Text("${customQuality.toInt()}%", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                            Slider(value = customQuality, onValueChange = { customQuality = it }, valueRange = 25f..95f)
                        }
                    }
                }
            }

            if (activeTab == ImageToolTab.COLLAGE) {
                item {
                    GlassCard(
                        shape = RoundedCornerShape(20.dp),
                        elevation = 6.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Collage Layout", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CollageLayout.entries.forEach { layout ->
                                    FilterChip(
                                        selected = collageLayout == layout,
                                        onClick = { collageLayout = layout },
                                        label = { Text(layout.label) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Process Action Button
            item {
                Button(
                    onClick = {
                        if (selectedUris.isEmpty()) {
                            onShowMessage("Select at least one photo first")
                            return@Button
                        }
                        if (activeTab == ImageToolTab.COLLAGE && selectedUris.size < 2) {
                            onShowMessage("Select at least 2 photos to create a collage")
                            return@Button
                        }
                        scope.launch {
                            isWorking = true
                            lastResult = null
                            lastZipFile = null
                            when (activeTab) {
                                ImageToolTab.RESIZE_CONVERT -> {
                                    val out = File(outputDir, "img_${System.currentTimeMillis()}.${outputFormat.extension}")
                                    val res = ImageToolsEngine.processImage(
                                        context = context,
                                        uri = selectedUris.first(),
                                        outputFormat = outputFormat,
                                        quality = 90,
                                        targetWidth = if (usePercent) null else targetWidthText.toIntOrNull(),
                                        targetHeight = if (usePercent) null else targetHeightText.toIntOrNull(),
                                        scalePercent = if (usePercent) scalePercent else null,
                                        lockAspect = lockAspect,
                                        rotationDegrees = rotationDegrees,
                                        outFile = out
                                    )
                                    lastResult = res
                                    if (res == null) onShowMessage("Could not process image")
                                }
                                ImageToolTab.COMPRESS -> {
                                    val out = File(outputDir, "compressed_${System.currentTimeMillis()}.jpg")
                                    val res = ImageToolsEngine.processImage(
                                        context = context,
                                        uri = selectedUris.first(),
                                        outputFormat = ImageToolFormat.JPG,
                                        quality = customQuality.toInt(),
                                        scalePercent = if (compressionPreset == CompressionPreset.HIGH) 72f else if (compressionPreset == CompressionPreset.MEDIUM) 86f else 100f,
                                        outFile = out
                                    )
                                    lastResult = res
                                    if (res == null) onShowMessage("Could not compress image")
                                }
                                ImageToolTab.COLLAGE -> {
                                    val out = File(outputDir, "collage_${System.currentTimeMillis()}.jpg")
                                    val res = ImageToolsEngine.buildCollage(context, selectedUris, collageLayout, out)
                                    lastResult = res
                                    if (res == null) onShowMessage("Could not build collage")
                                }
                                ImageToolTab.BATCH -> {
                                    val zipFile = File(outputDir, "batch_images_${System.currentTimeMillis()}.zip")
                                    var totalOrig = 0L
                                    val ok = withContext(Dispatchers.IO) {
                                        runCatching {
                                            ZipOutputStream(FileOutputStream(zipFile)).use { zip ->
                                                selectedUris.forEachIndexed { idx, uri ->
                                                    val tmp = File(outputDir, "tmp_batch_${idx}_${System.currentTimeMillis()}.${outputFormat.extension}")
                                                    val r = ImageToolsEngine.processImage(
                                                        context = context,
                                                        uri = uri,
                                                        outputFormat = outputFormat,
                                                        quality = 85,
                                                        targetWidth = if (usePercent) null else targetWidthText.toIntOrNull(),
                                                        targetHeight = if (usePercent) null else targetHeightText.toIntOrNull(),
                                                        scalePercent = if (usePercent) scalePercent else null,
                                                        lockAspect = lockAspect,
                                                        outFile = tmp
                                                    )
                                                    if (r != null) {
                                                        totalOrig += r.originalBytes
                                                        zip.putNextEntry(ZipEntry("image_${idx + 1}.${outputFormat.extension}"))
                                                        tmp.inputStream().use { it.copyTo(zip) }
                                                        zip.closeEntry()
                                                    }
                                                    runCatching { tmp.delete() }
                                                }
                                            }
                                            zipFile.exists() && zipFile.length() > 0L
                                        }.getOrDefault(false)
                                    }
                                    if (ok) {
                                        lastZipFile = zipFile
                                        lastZipOrigBytes = totalOrig
                                    } else {
                                        onShowMessage("Batch export failed")
                                    }
                                }
                            }
                            isWorking = false
                        }
                    },
                    enabled = !isWorking && selectedUris.isNotEmpty(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("process_image_button")
                ) {
                    if (isWorking) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.5.dp, color = MaterialTheme.colorScheme.onPrimary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Processing...")
                    } else {
                        Text(
                            when (activeTab) {
                                ImageToolTab.RESIZE_CONVERT -> "Process & Convert"
                                ImageToolTab.COMPRESS -> "Compress Image"
                                ImageToolTab.COLLAGE -> "Build Collage"
                                ImageToolTab.BATCH -> "Export Batch ZIP"
                            },
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            // Result Preview Card
            lastResult?.let { res ->
                item {
                    GlassCard(
                        shape = RoundedCornerShape(22.dp),
                        strong = true,
                        elevation = 8.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f))
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("Ready!", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            AsyncImage(
                                model = res.outputFile,
                                contentDescription = "Processed image result",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxWidth().height(180.dp).clip(RoundedCornerShape(10.dp))
                            )
                            Text(
                                "${res.width}×${res.height} px · ${formatByteSize(res.originalBytes)} → ${formatByteSize(res.outputBytes)}" +
                                    if (res.reductionPercent > 0) " (${res.reductionPercent}% smaller)" else "",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedButton(
                                    onClick = { onShareFile(res.outputFile, res.format.mimeType, res.outputFile.name) },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Share")
                                }
                                Button(
                                    onClick = { onSaveFile(res.outputFile, res.outputFile.name, res.format.mimeType) },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Save")
                                }
                            }
                        }
                    }
                }
            }

            lastZipFile?.let { zip ->
                item {
                    GlassCard(
                        shape = RoundedCornerShape(22.dp),
                        strong = true,
                        elevation = 8.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f))
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("Batch ZIP Ready (${selectedUris.size} images)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                "${formatByteSize(lastZipOrigBytes)} → ${formatByteSize(zip.length())}",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedButton(
                                    onClick = { onShareFile(zip, "application/zip", zip.name) },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Share")
                                }
                                Button(
                                    onClick = { onSaveFile(zip, zip.name, "application/zip") },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Save ZIP")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
