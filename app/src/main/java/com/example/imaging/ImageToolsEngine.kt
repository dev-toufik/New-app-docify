package com.example.imaging

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import com.example.model.CollageLayout
import com.example.model.ImageAdjustments
import com.example.model.ImageToolFormat
import com.example.model.ScanFilter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

data class ImageProcessResult(
    val outputFile: File,
    val originalBytes: Long,
    val outputBytes: Long,
    val width: Int,
    val height: Int,
    val format: ImageToolFormat
) {
    val reductionPercent: Int
        get() = if (originalBytes <= 0L) 0
        else (((originalBytes - outputBytes) * 100.0) / originalBytes).toInt()
}

/**
 * Real on-device image editor, resizer, converter (JPG/PNG/WEBP/BMP),
 * compressor, collage builder, and batch processor.
 */
object ImageToolsEngine {

    suspend fun processSingleImage(
        inputFile: File,
        outputFile: File,
        targetFormat: ImageToolFormat,
        quality: Int = 85,
        resizePercent: Int? = null,
        targetWidth: Int? = null,
        targetHeight: Int? = null,
        keepAspectRatio: Boolean = true,
        rotationDegrees: Int = 0,
        filter: ScanFilter = ScanFilter.ORIGINAL,
        adjustments: ImageAdjustments = ImageAdjustments()
    ): ImageProcessResult? = withContext(Dispatchers.Default) {
        val originalBytes = inputFile.length()
        val src = DocumentProcessor.decodeBitmap(inputFile.absolutePath, maxDimension = 3000)
            ?: return@withContext null
        try {
            var current = src

            if (rotationDegrees % 360 != 0) {
                val next = DocumentProcessor.rotateBitmap(current, rotationDegrees)
                if (current !== src) current.recycle()
                current = next
            }

            if (filter != ScanFilter.ORIGINAL) {
                val next = DocumentProcessor.applyFilter(current, filter, clarity = 0.56f, bwThreshold = adjustments.bwThreshold)
                if (current !== src) current.recycle()
                current = next
            }

            if (!adjustments.isNeutral()) {
                val next = DocumentProcessor.applyManualAdjustments(current, adjustments)
                if (current !== src) current.recycle()
                current = next
            }

            val (outW, outH) = computeTargetSize(
                srcW = current.width,
                srcH = current.height,
                resizePercent = resizePercent,
                targetWidth = targetWidth,
                targetHeight = targetHeight,
                keepAspectRatio = keepAspectRatio
            )
            if (outW != current.width || outH != current.height) {
                val scaled = Bitmap.createScaledBitmap(current, outW, outH, true)
                if (current !== src) current.recycle()
                current = scaled
            }

            outputFile.parentFile?.mkdirs()
            val ok = writeBitmapAsFormat(current, outputFile, targetFormat, quality)
            val finalW = current.width
            val finalH = current.height
            if (current !== src) current.recycle()
            if (!ok) return@withContext null

            ImageProcessResult(
                outputFile = outputFile,
                originalBytes = originalBytes,
                outputBytes = outputFile.length(),
                width = finalW,
                height = finalH,
                format = targetFormat
            )
        } finally {
            src.recycle()
        }
    }

    suspend fun copyUriToTempFile(context: Context, uri: Uri, destFile: File): File? = withContext(Dispatchers.IO) {
        runCatching {
            destFile.parentFile?.mkdirs()
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(destFile).use { output -> input.copyTo(output) }
            } ?: return@withContext null
            if (destFile.exists() && destFile.length() > 0L) destFile else null
        }.getOrNull()
    }

    suspend fun processImage(
        context: Context,
        uri: Uri,
        outputFormat: ImageToolFormat,
        quality: Int = 85,
        targetWidth: Int? = null,
        targetHeight: Int? = null,
        scalePercent: Float? = null,
        lockAspect: Boolean = true,
        rotationDegrees: Int = 0,
        outFile: File
    ): ImageProcessResult? = withContext(Dispatchers.IO) {
        val tmp = File(outFile.parentFile ?: context.cacheDir, "tmp_in_${System.currentTimeMillis()}.img")
        try {
            val copied = copyUriToTempFile(context, uri, tmp) ?: return@withContext null
            processSingleImage(
                inputFile = copied,
                outputFile = outFile,
                targetFormat = outputFormat,
                quality = quality,
                resizePercent = scalePercent?.toInt(),
                targetWidth = targetWidth,
                targetHeight = targetHeight,
                keepAspectRatio = lockAspect,
                rotationDegrees = rotationDegrees
            )
        } finally {
            runCatching { tmp.delete() }
        }
    }

    suspend fun buildCollage(
        context: Context,
        uris: List<Uri>,
        layout: CollageLayout,
        outputFile: File,
        targetFormat: ImageToolFormat = ImageToolFormat.JPG,
        quality: Int = 88
    ): ImageProcessResult? = withContext(Dispatchers.IO) {
        val tempFiles = mutableListOf<File>()
        try {
            uris.take(9).forEachIndexed { idx, uri ->
                val f = File(outputFile.parentFile ?: context.cacheDir, "tmp_col_${idx}_${System.currentTimeMillis()}.img")
                copyUriToTempFile(context, uri, f)?.let { tempFiles.add(it) }
            }
            if (tempFiles.isEmpty()) return@withContext null
            buildCollage(tempFiles, outputFile, layout, targetFormat, quality)
        } finally {
            tempFiles.forEach { runCatching { it.delete() } }
        }
    }

    suspend fun buildCollage(
        imageFiles: List<File>,
        outputFile: File,
        layout: CollageLayout,
        targetFormat: ImageToolFormat = ImageToolFormat.JPG,
        quality: Int = 88,
        spacingPx: Int = 20
    ): ImageProcessResult? = withContext(Dispatchers.Default) {
        if (imageFiles.isEmpty()) return@withContext null
        val bitmaps = imageFiles.take(9).mapNotNull {
            DocumentProcessor.decodeBitmap(it.absolutePath, maxDimension = 1200)
        }
        if (bitmaps.isEmpty()) return@withContext null
        val origTotal = imageFiles.take(9).sumOf { it.length() }
        try {
            val cols: Int
            val rows: Int
            when (layout) {
                CollageLayout.VERTICAL -> { cols = 1; rows = bitmaps.size }
                CollageLayout.HORIZONTAL -> { cols = bitmaps.size; rows = 1 }
                CollageLayout.GRID_2 -> { cols = if (bitmaps.size == 1) 1 else 2; rows = ceil(bitmaps.size / cols.toFloat()).toInt() }
            }

            val cellW = (1800 / cols).coerceIn(360, 1200)
            val cellH = when (layout) {
                CollageLayout.VERTICAL -> 820
                CollageLayout.HORIZONTAL -> 1080
                CollageLayout.GRID_2 -> 900
            }
            val gap = spacingPx.coerceIn(0, 60)
            val canvasW = cols * cellW + (cols + 1) * gap
            val canvasH = rows * cellH + (rows + 1) * gap

            val canvasBmp = Bitmap.createBitmap(canvasW, canvasH, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(canvasBmp)
            canvas.drawColor(Color.WHITE)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

            bitmaps.forEachIndexed { idx, bmp ->
                val c = idx % cols
                val r = idx / cols
                val left = gap + c * (cellW + gap).toFloat()
                val top = gap + r * (cellH + gap).toFloat()
                val scale = min(cellW.toFloat() / bmp.width, cellH.toFloat() / bmp.height)
                val dw = bmp.width * scale
                val dh = bmp.height * scale
                val dx = left + (cellW - dw) * 0.5f
                val dy = top + (cellH - dh) * 0.5f
                canvas.drawBitmap(bmp, null, RectF(dx, dy, dx + dw, dy + dh), paint)
            }

            writeBitmapAsFormat(canvasBmp, outputFile, targetFormat, quality)
            val res = ImageProcessResult(
                outputFile = outputFile,
                originalBytes = origTotal,
                outputBytes = outputFile.length(),
                width = canvasW,
                height = canvasH,
                format = targetFormat
            )
            canvasBmp.recycle()
            res
        } finally {
            bitmaps.forEach { it.recycle() }
        }
    }

    fun computeTargetSize(
        srcW: Int,
        srcH: Int,
        resizePercent: Int?,
        targetWidth: Int?,
        targetHeight: Int?,
        keepAspectRatio: Boolean
    ): Pair<Int, Int> {
        val safeW = srcW.coerceAtLeast(1)
        val safeH = srcH.coerceAtLeast(1)
        if (resizePercent != null) {
            val scale = resizePercent.coerceIn(10, 200) / 100f
            return (safeW * scale).toInt().coerceIn(32, 4096) to (safeH * scale).toInt().coerceIn(32, 4096)
        }
        val reqW = targetWidth?.coerceIn(32, 4096)
        val reqH = targetHeight?.coerceIn(32, 4096)
        if (reqW == null && reqH == null) return safeW to safeH
        if (!keepAspectRatio) return (reqW ?: safeW) to (reqH ?: safeH)

        val aspect = safeW.toFloat() / safeH.toFloat()
        return if (reqW != null && reqH == null) {
            reqW to (reqW / aspect).toInt().coerceIn(32, 4096)
        } else if (reqH != null && reqW == null) {
            (reqH * aspect).toInt().coerceIn(32, 4096) to reqH
        } else {
            val scale = min(reqW!!.toFloat() / safeW, reqH!!.toFloat() / safeH)
            (safeW * scale).toInt().coerceIn(32, 4096) to (safeH * scale).toInt().coerceIn(32, 4096)
        }
    }

    fun writeBitmapAsFormat(
        bitmap: Bitmap,
        destFile: File,
        format: ImageToolFormat,
        quality: Int
    ): Boolean = runCatching {
        FileOutputStream(destFile).use { stream ->
            writeBitmapToStream(bitmap, stream, format, quality)
        }
    }.getOrDefault(false)

    fun writeBitmapToStream(
        bitmap: Bitmap,
        stream: OutputStream,
        format: ImageToolFormat,
        quality: Int
    ): Boolean {
        val q = quality.coerceIn(25, 100)
        return when (format) {
            ImageToolFormat.JPG -> bitmap.compress(Bitmap.CompressFormat.JPEG, q, stream)
            ImageToolFormat.PNG -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
            ImageToolFormat.WEBP -> bitmap.compress(DocumentProcessor.webpFormat(), q, stream)
            ImageToolFormat.BMP -> {
                val bmpBytes = encodeBitmapAs24BitBmp(bitmap)
                stream.write(bmpBytes)
                stream.flush()
                true
            }
        }
    }

    /**
     * Pure-Kotlin uncompressed 24-bit Windows BMP encoder (zero native deps, JVM-testable).
     */
    fun encodeBitmapAs24BitBmp(bitmap: Bitmap): ByteArray {
        val w = bitmap.width
        val h = bitmap.height
        val rowStride = (w * 3 + 3) and 3.inv()
        val pixelArraySize = rowStride * h
        val fileSize = 54 + pixelArraySize
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)

        val out = ByteArrayOutputStream(fileSize)
        fun writeLe16(v: Int) {
            out.write(v and 0xFF)
            out.write((v shr 8) and 0xFF)
        }
        fun writeLe32(v: Int) {
            out.write(v and 0xFF)
            out.write((v shr 8) and 0xFF)
            out.write((v shr 16) and 0xFF)
            out.write((v shr 24) and 0xFF)
        }

        // BITMAPFILEHEADER (14 bytes)
        out.write('B'.code); out.write('M'.code)
        writeLe32(fileSize)
        writeLe16(0); writeLe16(0)
        writeLe32(54)

        // BITMAPINFOHEADER (40 bytes)
        writeLe32(40)
        writeLe32(w)
        writeLe32(h)
        writeLe16(1)
        writeLe16(24)
        writeLe32(0)
        writeLe32(pixelArraySize)
        writeLe32(2835)
        writeLe32(2835)
        writeLe32(0)
        writeLe32(0)

        val rowBytes = ByteArray(rowStride)
        for (y in h - 1 downTo 0) {
            val base = y * w
            for (x in 0 until w) {
                val c = pixels[base + x]
                val off = x * 3
                rowBytes[off] = (c and 0xFF).toByte()           // B
                rowBytes[off + 1] = ((c shr 8) and 0xFF).toByte() // G
                rowBytes[off + 2] = ((c shr 16) and 0xFF).toByte() // R
            }
            out.write(rowBytes)
        }
        return out.toByteArray()
    }

    fun detectMimeExtension(name: String): String =
        name.substringAfterLast('.', "").lowercase()

    fun supportedConversionsForExtension(ext: String): List<String> = when (ext.lowercase()) {
        "jpg", "jpeg" -> listOf("PNG", "WEBP", "BMP", "PDF")
        "png" -> listOf("JPG", "WEBP", "BMP", "PDF")
        "webp" -> listOf("JPG", "PNG", "BMP", "PDF")
        "bmp" -> listOf("JPG", "PNG", "WEBP", "PDF")
        "pdf" -> listOf("JPG ZIP", "PNG ZIP")
        "wav", "mp3", "m4a", "aac", "flac", "ogg" -> listOf("M4A", "AAC", "WAV")
        else -> emptyList()
    }

    fun estimateCompressionLabel(orig: Long, out: Long): String {
        if (orig <= 0L) return "—"
        val pct = (((orig - out) * 100.0) / orig).toInt()
        return when {
            pct > 0 -> "$pct% smaller"
            pct < 0 -> "${-pct}% larger"
            else -> "Same size"
        }
    }

    fun maxDimensionForPreset(currentMax: Int, targetMax: Int): Int = max(240, min(currentMax, targetMax))
}
