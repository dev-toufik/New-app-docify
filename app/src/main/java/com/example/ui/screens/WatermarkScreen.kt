package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.imaging.DocumentProcessor
import com.example.model.ScanDocument
import com.example.ui.theme.GlassButton
import com.example.ui.theme.GlassButtonStyle
import com.example.ui.theme.GlassCard
import com.example.ui.theme.GlassTopBar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

data class WatermarkConfig(
    val isImage: Boolean = false,
    val text: String = "CONFIDENTIAL",
    val imagePath: String? = null,
    val colorInt: Int = android.graphics.Color.parseColor("#0F766E"),
    val opacity: Float = 0.28f,
    val sizeRatio: Float = 0.085f,
    val rotationDeg: Float = -32f,
    val tiled: Boolean = false,
    val allPages: Boolean = true
)

/**
 * Pure Android Canvas watermark renderer used for both live preview and flattened output.
 */
object WatermarkRenderer {
    fun drawOnCanvas(
        canvas: Canvas,
        width: Float,
        height: Float,
        config: WatermarkConfig,
        wmBitmap: Bitmap?
    ) {
        if (config.isImage && wmBitmap != null) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                alpha = (config.opacity.coerceIn(0.05f, 0.95f) * 255).toInt()
            }
            val targetW = (width * config.sizeRatio.coerceIn(0.08f, 0.65f))
            val aspect = wmBitmap.height.toFloat() / wmBitmap.width.coerceAtLeast(1)
            val targetH = targetW * aspect
            val positions = if (config.tiled) {
                buildTilePositions(width, height, 3, 4)
            } else listOf(width * 0.5f to height * 0.5f)
            for ((cx, cy) in positions) {
                canvas.save()
                canvas.rotate(config.rotationDeg, cx, cy)
                canvas.drawBitmap(
                    wmBitmap,
                    null,
                    android.graphics.RectF(cx - targetW * 0.5f, cy - targetH * 0.5f, cx + targetW * 0.5f, cy + targetH * 0.5f),
                    paint
                )
                canvas.restore()
            }
        } else {
            val text = config.text.trim()
            if (text.isEmpty()) return
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = config.colorInt
                alpha = (config.opacity.coerceIn(0.06f, 0.95f) * 255).toInt()
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textSize = (width * config.sizeRatio.coerceIn(0.03f, 0.18f)).coerceAtLeast(16f)
                textAlign = Paint.Align.CENTER
            }
            val positions = if (config.tiled) {
                buildTilePositions(width, height, 2, 4)
            } else listOf(width * 0.5f to height * 0.5f)
            for ((cx, cy) in positions) {
                canvas.save()
                canvas.rotate(config.rotationDeg, cx, cy)
                canvas.drawText(text, cx, cy, paint)
                canvas.restore()
            }
        }
    }

    private fun buildTilePositions(w: Float, h: Float, cols: Int, rows: Int): List<Pair<Float, Float>> {
        val list = mutableListOf<Pair<Float, Float>>()
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val x = w * ((c + 0.5f) / cols)
                val y = h * ((r + 0.5f) / rows)
                list.add(x to y)
            }
        }
        return list
    }

    suspend fun applyWatermarkToFile(
        srcImagePath: String,
        config: WatermarkConfig,
        outputFile: File
    ): Boolean = withContext(Dispatchers.IO) {
        val base = DocumentProcessor.decodeBitmap(srcImagePath, maxDimension = 1900) ?: return@withContext false
        val wmBmp = if (config.isImage && !config.imagePath.isNullOrBlank()) {
            BitmapFactory.decodeFile(config.imagePath)
        } else null
        val out = Bitmap.createBitmap(base.width, base.height, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(out)
            canvas.drawBitmap(base, 0f, 0f, null)
            drawOnCanvas(canvas, base.width.toFloat(), base.height.toFloat(), config, wmBmp)
            DocumentProcessor.saveJpeg(out, outputFile, quality = 90)
            outputFile.exists() && outputFile.length() > 0L
        } finally {
            base.recycle()
            wmBmp?.recycle()
            out.recycle()
        }
    }
}

/**
 * Full Watermark Studio with live preview, text or image watermark (Photo Picker),
 * opacity/size/angle sliders, single vs repeated tile pattern, and save-copy or export PDF actions.
 */
@Composable
fun WatermarkScreen(
    document: ScanDocument,
    onSaveWatermarkedCopy: (DocumentWatermarkRequest) -> Unit,
    onExportWatermarkedPdf: (DocumentWatermarkRequest) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current

    var isImage by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf("CONFIDENTIAL") }
    var wmImagePath by remember { mutableStateOf<String?>(null) }
    var wmBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var colorInt by remember { mutableIntStateOf(android.graphics.Color.parseColor("#0F766E")) }
    var opacity by remember { mutableFloatStateOf(0.28f) }
    var sizeRatio by remember { mutableFloatStateOf(0.085f) }
    var rotationDeg by remember { mutableFloatStateOf(-32f) }
    var tiled by remember { mutableStateOf(false) }
    var allPages by remember { mutableStateOf(true) }
    var previewIndex by remember { mutableIntStateOf(0) }

    val sortedPages = remember(document.pages) { document.pages.sortedBy { it.orderIndex } }
    val previewPage = sortedPages.getOrNull(previewIndex) ?: sortedPages.firstOrNull()

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                val outFile = File(context.cacheDir, "wm_pick_${System.currentTimeMillis()}.png")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(outFile).use { output -> input.copyTo(output) }
                }
                val decoded = BitmapFactory.decodeFile(outFile.absolutePath)
                if (decoded != null) {
                    wmImagePath = outFile.absolutePath
                    wmBitmap = decoded
                    isImage = true
                    sizeRatio = 0.28f
                }
            }
        }
    }

    val colorPalette = listOf(
        android.graphics.Color.parseColor("#0F766E"),
        android.graphics.Color.parseColor("#0F172A"),
        android.graphics.Color.parseColor("#B91C1C"),
        android.graphics.Color.parseColor("#1D4ED8"),
        android.graphics.Color.parseColor("#64748B")
    )

    val config = WatermarkConfig(
        isImage = isImage,
        text = text,
        imagePath = wmImagePath,
        colorInt = colorInt,
        opacity = opacity,
        sizeRatio = sizeRatio,
        rotationDeg = rotationDeg,
        tiled = tiled,
        allPages = allPages
    )

    val request = DocumentWatermarkRequest(
        documentId = document.id,
        selectedPageIndex = previewIndex,
        config = config
    )

    Column(modifier = Modifier.fillMaxSize()) {
        GlassTopBar(
            title = "Watermark Studio",
            subtitle = document.title,
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (previewPage != null) {
                item {
                    val aspect = remember(previewPage.processedImagePath) {
                        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeFile(previewPage.processedImagePath, opts)
                        if (opts.outWidth > 0 && opts.outHeight > 0) opts.outWidth.toFloat() / opts.outHeight.toFloat() else 0.72f
                    }
                    GlassCard(modifier = Modifier.fillMaxWidth(), strong = true) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.76f)
                                    .aspectRatio(aspect)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color.White)
                            ) {
                                AsyncImage(
                                    model = File(previewPage.processedImagePath),
                                    contentDescription = "Watermark live preview",
                                    contentScale = ContentScale.FillBounds,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    drawIntoCanvas { canvas ->
                                        WatermarkRenderer.drawOnCanvas(canvas.nativeCanvas, size.width, size.height, config, wmBitmap)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = !isImage,
                                onClick = { isImage = false; sizeRatio = 0.085f },
                                label = { Text("Text") },
                                leadingIcon = if (!isImage) { { Icon(Icons.Rounded.Check, null, modifier = Modifier.size(16.dp)) } } else null
                            )
                            FilterChip(
                                selected = isImage,
                                onClick = {
                                    imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                },
                                label = { Text(if (wmBitmap != null) "Change Image" else "Image Logo") },
                                leadingIcon = { Icon(Icons.Outlined.Image, null, modifier = Modifier.size(16.dp)) }
                            )
                        }

                        if (!isImage) {
                            OutlinedTextField(
                                value = text,
                                onValueChange = { text = it },
                                label = { Text("Watermark text") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                colorPalette.forEach { c ->
                                    val sel = colorInt == c
                                    Box(
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(CircleShape)
                                            .clickable { colorInt = c },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(if (sel) 28.dp else 22.dp)
                                                .clip(CircleShape)
                                                .background(Color(c))
                                                .border(if (sel) 2.5.dp else 1.dp, Color.White, CircleShape)
                                        )
                                    }
                                }
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Opacity", modifier = Modifier.width(64.dp), style = MaterialTheme.typography.labelMedium)
                            Slider(value = opacity, onValueChange = { opacity = it }, valueRange = 0.08f..0.85f, modifier = Modifier.weight(1f))
                            Text("${(opacity * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Size", modifier = Modifier.width(64.dp), style = MaterialTheme.typography.labelMedium)
                            Slider(
                                value = sizeRatio,
                                onValueChange = { sizeRatio = it },
                                valueRange = if (isImage) 0.12f..0.60f else 0.04f..0.16f,
                                modifier = Modifier.weight(1f)
                            )
                            Text("${(sizeRatio * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Angle", modifier = Modifier.width(64.dp), style = MaterialTheme.typography.labelMedium)
                            Slider(value = rotationDeg, onValueChange = { rotationDeg = it }, valueRange = -60f..60f, modifier = Modifier.weight(1f))
                            Text("${rotationDeg.toInt()}°", style = MaterialTheme.typography.labelSmall)
                        }

                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Repeat across page (tile)", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Switch(checked = tiled, onCheckedChange = { tiled = it })
                        }
                        if (sortedPages.size > 1) {
                            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Apply to all ${sortedPages.size} pages", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Switch(checked = allPages, onCheckedChange = { allPages = it })
                            }
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    GlassButton(
                        text = "Save Copy",
                        icon = Icons.Outlined.Save,
                        style = GlassButtonStyle.SECONDARY,
                        enabled = if (isImage) wmBitmap != null else text.isNotBlank(),
                        modifier = Modifier.weight(1f),
                        onClick = { onSaveWatermarkedCopy(request) }
                    )
                    GlassButton(
                        text = "Export PDF",
                        icon = Icons.Outlined.IosShare,
                        enabled = if (isImage) wmBitmap != null else text.isNotBlank(),
                        modifier = Modifier.weight(1f),
                        onClick = { onExportWatermarkedPdf(request) }
                    )
                }
            }
        }
    }
}

data class DocumentWatermarkRequest(
    val documentId: Long,
    val selectedPageIndex: Int,
    val config: WatermarkConfig
)
