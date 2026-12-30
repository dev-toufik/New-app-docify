package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FileOpen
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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.audio.AudioEditorEngine
import com.example.imaging.ImageToolsEngine
import com.example.imaging.PdfExporter
import com.example.model.AudioOutputFormat
import com.example.model.CompressionPreset
import com.example.model.ExportFormat
import com.example.model.ExportOptions
import com.example.model.ExportResolution
import com.example.model.ImageToolFormat
import com.example.model.ScanDocument
import com.example.model.ScanPage
import com.example.model.CropQuad
import com.example.model.ScanFilter
import com.example.model.formatByteSize
import com.example.ui.theme.GlassCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

private data class ConversionResult(
    val file: File,
    val mimeType: String,
    val originalBytes: Long,
    val outputBytes: Long,
    val summary: String
) {
    val savedPercent: Int
        get() = if (originalBytes <= 0L) 0
        else (((originalBytes - outputBytes) * 100.0) / originalBytes).toInt()
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FileConverterScreen(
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

    var pickedUri by remember { mutableStateOf<Uri?>(null) }
    var pickedName by remember { mutableStateOf("") }
    var pickedBytes by remember { mutableStateOf(0L) }
    var pickedExt by remember { mutableStateOf("") }
    var supportedTargets by remember { mutableStateOf<List<String>>(emptyList()) }
    var chosenTarget by remember { mutableStateOf<String?>(null) }
    var isWorking by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<ConversionResult?>(null) }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val (name, size) = AudioEditorEngine.queryDisplayNameAndSize(context, uri)
            val ext = name.substringAfterLast('.', "").lowercase()
            val targets = ImageToolsEngine.supportedConversionsForExtension(ext)
            pickedUri = uri
            pickedName = name
            pickedBytes = size
            pickedExt = ext
            supportedTargets = targets
            chosenTarget = targets.firstOrNull()
            result = null
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            CenterAlignedTopAppBar(
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = Color.Transparent),
                title = { Text("File Converter", fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("converter_back")) {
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
            item {
                GlassCard(
                    shape = RoundedCornerShape(20.dp),
                    elevation = 6.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            "Auto-detects images (JPG, PNG, WEBP, BMP), PDFs, and audio (MP3, WAV, AAC, M4A, FLAC, OGG). Shows only genuinely supported offline conversions.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = { filePicker.launch(arrayOf("image/*", "application/pdf", "audio/*")) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("converter_pick_file")
                        ) {
                            Icon(Icons.Outlined.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if (pickedUri == null) "Choose File" else "Change File")
                        }
                        if (pickedUri != null) {
                            Text(
                                "$pickedName · ${formatByteSize(pickedBytes)}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }

            if (pickedUri != null && supportedTargets.isNotEmpty()) {
                item {
                    GlassCard(
                        shape = RoundedCornerShape(20.dp),
                        elevation = 6.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Convert ${pickedExt.uppercase()} to:", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                supportedTargets.forEach { target ->
                                    FilterChip(
                                        selected = chosenTarget == target,
                                        onClick = { chosenTarget = target },
                                        label = { Text(target) }
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    Button(
                        onClick = {
                            val uri = pickedUri ?: return@Button
                            val target = chosenTarget ?: return@Button
                            scope.launch {
                                isWorking = true
                                result = runRealConversion(context, uri, pickedExt, pickedBytes, target, outputDir)
                                isWorking = false
                                if (result == null) onShowMessage("Conversion failed or format is unsupported on this device")
                            }
                        },
                        enabled = !isWorking && chosenTarget != null,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("converter_run_button")
                    ) {
                        if (isWorking) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.5.dp, color = MaterialTheme.colorScheme.onPrimary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Converting...")
                        } else {
                            Text("Convert to $chosenTarget", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            } else if (pickedUri != null) {
                item {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            "No supported offline conversion for .$pickedExt files.",
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }

            result?.let { res ->
                item {
                    ResultActionCard(
                        title = "Converted (${res.summary})",
                        sizeLine = "${formatByteSize(res.originalBytes)} → ${formatByteSize(res.outputBytes)}" +
                            if (res.savedPercent > 0) " (${res.savedPercent}% smaller)" else "",
                        onShare = { onShareFile(res.file, res.mimeType, res.file.name) },
                        onSave = { onSaveFile(res.file, res.file.name, res.mimeType) }
                    )
                }
            }
        }
    }
}

private enum class CompressMode(val label: String) {
    IMAGE("Image"),
    PDF("PDF Document"),
    AUDIO("Audio")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FileCompressorScreen(
    documents: List<ScanDocument>,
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

    var mode by remember { mutableStateOf(CompressMode.IMAGE) }
    var preset by remember { mutableStateOf(CompressionPreset.MEDIUM) }
    var qualitySlider by remember { mutableFloatStateOf(preset.quality.toFloat()) }
    var pickedUri by remember { mutableStateOf<Uri?>(null) }
    var pickedName by remember { mutableStateOf("") }
    var pickedBytes by remember { mutableStateOf(0L) }
    var selectedDoc by remember { mutableStateOf(documents.firstOrNull()) }
    var isWorking by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<ConversionResult?>(null) }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            val (name, size) = AudioEditorEngine.queryDisplayNameAndSize(context, uri)
            pickedUri = uri; pickedName = name; pickedBytes = size; result = null
        }
    }
    val pdfPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val (name, size) = AudioEditorEngine.queryDisplayNameAndSize(context, uri)
            pickedUri = uri; pickedName = name; pickedBytes = size; result = null
        }
    }
    val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val (name, size) = AudioEditorEngine.queryDisplayNameAndSize(context, uri)
            pickedUri = uri; pickedName = name; pickedBytes = size; result = null
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            CenterAlignedTopAppBar(
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = Color.Transparent),
                title = { Text("File Compressor", fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("compressor_back")) {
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
            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CompressMode.entries.forEach { m ->
                        FilterChip(
                            selected = mode == m,
                            onClick = {
                                mode = m; pickedUri = null; pickedName = ""; pickedBytes = 0L; result = null
                            },
                            label = { Text(m.label) }
                        )
                    }
                }
            }

            item {
                GlassCard(
                    shape = RoundedCornerShape(20.dp),
                    elevation = 6.dp,
                    modifier = Modifier.fillMaxWidth().animateContentSize()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = {
                                when (mode) {
                                    CompressMode.IMAGE -> imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                    CompressMode.PDF -> pdfPicker.launch(arrayOf("application/pdf"))
                                    CompressMode.AUDIO -> audioPicker.launch(arrayOf("audio/*"))
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("compressor_pick_file")
                        ) {
                            Icon(Icons.Outlined.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Pick ${mode.label} from Device")
                        }
                        if (pickedName.isNotEmpty()) {
                            Text("$pickedName · ${formatByteSize(pickedBytes)}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        }
                        if (mode == CompressMode.PDF && pickedUri == null && documents.isNotEmpty()) {
                            Text("Or pick a saved Docify document:", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                documents.take(6).forEach { doc ->
                                    FilterChip(
                                        selected = selectedDoc?.id == doc.id,
                                        onClick = { selectedDoc = doc; result = null },
                                        label = { Text("${doc.title.take(18)} (${doc.pageCount}p)") }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                GlassCard(
                    shape = RoundedCornerShape(20.dp),
                    elevation = 6.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Compression Level", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CompressionPreset.entries.forEach { p ->
                                FilterChip(
                                    selected = preset == p,
                                    onClick = { preset = p; qualitySlider = p.quality.toFloat() },
                                    label = { Text(if (mode == CompressMode.AUDIO) "${p.label} (${p.bitrateBps / 1000}k)" else "${p.label} (${p.quality}%)") }
                                )
                            }
                        }
                        if (mode != CompressMode.AUDIO) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Custom Quality", style = MaterialTheme.typography.bodySmall)
                                Text("${qualitySlider.toInt()}%", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                            Slider(value = qualitySlider, onValueChange = { qualitySlider = it }, valueRange = 30f..92f)
                        }
                    }
                }
            }

            item {
                Button(
                    onClick = {
                        scope.launch {
                            isWorking = true
                            result = when (mode) {
                                CompressMode.IMAGE -> {
                                    val uri = pickedUri
                                    if (uri == null) {
                                        onShowMessage("Pick an image first")
                                        null as ConversionResult?
                                    } else {
                                        val out = File(outputDir, "compressed_${System.currentTimeMillis()}.jpg")
                                        val res = ImageToolsEngine.processImage(
                                            context = context,
                                            uri = uri,
                                            outputFormat = ImageToolFormat.JPG,
                                            quality = qualitySlider.toInt(),
                                            scalePercent = if (preset == CompressionPreset.HIGH) 72f else if (preset == CompressionPreset.MEDIUM) 86f else 100f,
                                            outFile = out
                                        )
                                        res?.let { ConversionResult(it.outputFile, "image/jpeg", it.originalBytes, it.outputBytes, "JPG") }
                                    }
                                }
                                CompressMode.PDF -> {
                                    val uri = pickedUri
                                    val out = File(outputDir, "compressed_${System.currentTimeMillis()}.pdf")
                                    val resEnum = if (preset == CompressionPreset.HIGH) ExportResolution.STANDARD else ExportResolution.HIGH
                                    if (uri != null) {
                                        val tmpDir = File(outputDir, "pdf_comp_tmp_${System.currentTimeMillis()}")
                                        val rendered = PdfExporter.renderPdfUriToImages(context, uri, tmpDir, maxDimension = resEnum.maxDim)
                                        val pages = rendered.mapIndexed { i, f ->
                                            ScanPage(i.toLong(), 0L, i, f.absolutePath, f.absolutePath, CropQuad.full(), ScanFilter.ORIGINAL, 0.5f)
                                        }
                                        val ok = PdfExporter.exportToFile(pages, out, ExportOptions(ExportFormat.PDF, resolution = resEnum, quality = qualitySlider.toInt()))
                                        runCatching { tmpDir.deleteRecursively() }
                                        ok?.let { ConversionResult(it, "application/pdf", pickedBytes, it.length(), "PDF") }
                                    } else {
                                        val doc = selectedDoc
                                        if (doc == null) { onShowMessage("Pick a PDF or document first"); null }
                                        else {
                                            val orig = doc.totalByteSize
                                            val ok = PdfExporter.exportToFile(doc.pages, out, ExportOptions(ExportFormat.PDF, resolution = resEnum, quality = qualitySlider.toInt()))
                                            ok?.let { ConversionResult(it, "application/pdf", orig, it.length(), "PDF") }
                                        }
                                    }
                                }
                                CompressMode.AUDIO -> {
                                    val uri = pickedUri
                                    if (uri == null) { onShowMessage("Pick an audio file first"); null }
                                    else {
                                        val track = AudioEditorEngine.loadAudioTrack(context, uri)
                                        if (track == null) null
                                        else {
                                            val out = File(outputDir, "compressed_${System.currentTimeMillis()}.m4a")
                                            val res = AudioEditorEngine.processAndExportAudio(
                                                clips = listOf(track.pcm),
                                                originalBytes = track.sizeBytes,
                                                trimStartMs = 0L,
                                                trimEndMs = track.durationMs,
                                                volume = 1f,
                                                fadeInMs = 0L,
                                                fadeOutMs = 0L,
                                                outputFormat = AudioOutputFormat.M4A,
                                                bitrateBps = preset.bitrateBps,
                                                outFile = out
                                            )
                                            res?.let { ConversionResult(it.outputFile, it.format.mimeType, it.originalBytes, it.outputBytes, "M4A ${preset.bitrateBps / 1000}k") }
                                        }
                                    }
                                }
                            }
                            isWorking = false
                            if (result == null) onShowMessage("Compression could not finish")
                        }
                    },
                    enabled = !isWorking,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("compressor_run_button")
                ) {
                    if (isWorking) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.5.dp, color = MaterialTheme.colorScheme.onPrimary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Compressing...")
                    } else {
                        Text("Compress ${mode.label}", fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            result?.let { res ->
                item {
                    ResultActionCard(
                        title = "Compressed (${res.summary})",
                        sizeLine = "${formatByteSize(res.originalBytes)} → ${formatByteSize(res.outputBytes)}" +
                            if (res.savedPercent > 0) " (${res.savedPercent}% saved)" else "",
                        onShare = { onShareFile(res.file, res.mimeType, res.file.name) },
                        onSave = { onSaveFile(res.file, res.file.name, res.mimeType) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ResultActionCard(
    title: String,
    sizeLine: String,
    onShare: () -> Unit,
    onSave: () -> Unit
) {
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
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(sizeLine, style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = onShare, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                    Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Share")
                }
                Button(onClick = onSave, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                    Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Save")
                }
            }
        }
    }
}

private suspend fun runRealConversion(
    context: android.content.Context,
    uri: Uri,
    srcExt: String,
    origBytes: Long,
    target: String,
    outputDir: File
): ConversionResult? = withContext(Dispatchers.IO) {
    when {
        srcExt in setOf("jpg", "jpeg", "png", "webp", "bmp") && target in setOf("JPG", "PNG", "WEBP", "BMP") -> {
            val fmt = ImageToolFormat.valueOf(target)
            val out = File(outputDir, "converted_${System.currentTimeMillis()}.${fmt.extension}")
            val res = ImageToolsEngine.processImage(context, uri, fmt, quality = 90, outFile = out)
            res?.let { ConversionResult(it.outputFile, fmt.mimeType, it.originalBytes, it.outputBytes, target) }
        }
        srcExt in setOf("jpg", "jpeg", "png", "webp", "bmp") && target == "PDF" -> {
            val tmpImg = File(outputDir, "conv_tmp_${System.currentTimeMillis()}.jpg")
            val r = ImageToolsEngine.processImage(context, uri, ImageToolFormat.JPG, quality = 92, outFile = tmpImg) ?: return@withContext null
            val outPdf = File(outputDir, "converted_${System.currentTimeMillis()}.pdf")
            val page = ScanPage(1L, 0L, 0, tmpImg.absolutePath, tmpImg.absolutePath, CropQuad.full(), ScanFilter.ORIGINAL, 0.5f)
            val ok = PdfExporter.exportToFile(listOf(page), outPdf, ExportOptions(format = ExportFormat.PDF))
            runCatching { tmpImg.delete() }
            ok?.let { ConversionResult(it, "application/pdf", origBytes, it.length(), "PDF") }
        }
        srcExt == "pdf" && (target == "JPG ZIP" || target == "PNG ZIP") -> {
            val asPng = target == "PNG ZIP"
            val tmpDir = File(outputDir, "pdf_conv_${System.currentTimeMillis()}")
            val rendered = PdfExporter.renderPdfUriToImages(context, uri, tmpDir, maxDimension = 1800)
            if (rendered.isEmpty()) return@withContext null
            val pages = rendered.mapIndexed { i, f ->
                ScanPage(i.toLong(), 0L, i, f.absolutePath, f.absolutePath, CropQuad.full(), ScanFilter.ORIGINAL, 0.5f)
            }
            val outZip = File(outputDir, "pdf_pages_${System.currentTimeMillis()}.zip")
            val ok = FileOutputStream(outZip).use { PdfExporter.writeImagesZipToStream(pages, it, asPng = asPng) }
            runCatching { tmpDir.deleteRecursively() }
            if (ok && outZip.exists()) ConversionResult(outZip, "application/zip", origBytes, outZip.length(), target) else null
        }
        srcExt in setOf("mp3", "wav", "aac", "m4a", "flac", "ogg") && target in setOf("M4A", "AAC", "WAV") -> {
            val fmt = AudioOutputFormat.valueOf(target)
            val track = AudioEditorEngine.loadAudioTrack(context, uri) ?: return@withContext null
            val out = File(outputDir, "converted_${System.currentTimeMillis()}.${fmt.extension}")
            val res = AudioEditorEngine.processAndExportAudio(
                clips = listOf(track.pcm),
                originalBytes = track.sizeBytes,
                trimStartMs = 0L,
                trimEndMs = track.durationMs,
                volume = 1f,
                fadeInMs = 0L,
                fadeOutMs = 0L,
                outputFormat = fmt,
                bitrateBps = 128_000,
                outFile = out
            )
            res?.let { ConversionResult(it.outputFile, fmt.mimeType, it.originalBytes, it.outputBytes, fmt.label) }
        }
        else -> null as ConversionResult?
    }
}
