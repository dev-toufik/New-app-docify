package com.example.imaging

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

data class SavedSignature(
    val id: String,
    val file: File,
    val label: String,
    val createdAt: Long
)

data class SignatureStroke(
    val points: List<Pair<Float, Float>>, // normalized 0..1 relative to pad
    val colorInt: Int,
    val strokeWidthRatio: Float
)

/**
 * Local persistent transparent-PNG signature store under filesDir/signatures/.
 * Signatures remain strictly on device unless the user stamps them onto an exported PDF.
 */
class SignatureStore(context: Context) {
    val signaturesDir: File = File(context.applicationContext.filesDir, "signatures").apply { mkdirs() }

    fun listSignatures(): List<SavedSignature> {
        return signaturesDir.listFiles()
            ?.filter { it.isFile && it.extension.equals("png", ignoreCase = true) }
            ?.sortedByDescending { it.lastModified() }
            ?.mapIndexed { idx, file ->
                SavedSignature(
                    id = file.nameWithoutExtension,
                    file = file,
                    label = file.nameWithoutExtension.replace('_', ' ').replaceFirstChar { it.uppercase() }
                        .ifBlank { "Signature ${idx + 1}" },
                    createdAt = file.lastModified()
                )
            } ?: emptyList()
    }

    suspend fun saveSignature(
        strokes: List<SignatureStroke>,
        widthPx: Int = 960,
        heightPx: Int = 360,
        label: String = ""
    ): SavedSignature? = withContext(Dispatchers.IO) {
        if (strokes.isEmpty()) return@withContext null
        val bmp = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.TRANSPARENT)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        strokes.forEach { stroke ->
            if (stroke.points.isEmpty()) return@forEach
            paint.color = stroke.colorInt
            paint.strokeWidth = (stroke.strokeWidthRatio * heightPx).coerceIn(3f, 28f)
            val path = Path()
            val first = stroke.points.first()
            path.moveTo(first.first * widthPx, first.second * heightPx)
            if (stroke.points.size == 1) {
                canvas.drawPoint(first.first * widthPx, first.second * heightPx, paint)
            } else {
                for (i in 1 until stroke.points.size) {
                    val prev = stroke.points[i - 1]
                    val curr = stroke.points[i]
                    val midX = ((prev.first + curr.first) * 0.5f) * widthPx
                    val midY = ((prev.second + curr.second) * 0.5f) * heightPx
                    path.quadTo(prev.first * widthPx, prev.second * heightPx, midX, midY)
                }
                val last = stroke.points.last()
                path.lineTo(last.first * widthPx, last.second * heightPx)
                canvas.drawPath(path, paint)
            }
        }

        // Trim transparent padding around the ink so stamping is tight & precise
        val trimmed = trimTransparentBounds(bmp)
        if (trimmed !== bmp) bmp.recycle()

        val stamp = System.currentTimeMillis()
        val safeStem = label.trim().lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifEmpty { "sig_$stamp" }
        var dest = File(signaturesDir, "$safeStem.png")
        if (dest.exists()) dest = File(signaturesDir, "${safeStem}_$stamp.png")

        val ok = runCatching {
            FileOutputStream(dest).use { out ->
                trimmed.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
        }.getOrDefault(false)
        trimmed.recycle()

        if (ok && dest.exists()) {
            SavedSignature(dest.nameWithoutExtension, dest, label.ifBlank { "Signature" }, dest.lastModified())
        } else null
    }

    fun deleteSignature(signature: SavedSignature): Boolean = runCatching {
        signature.file.delete()
    }.getOrDefault(false)

    fun totalSizeBytes(): Long = signaturesDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }

    private fun trimTransparentBounds(src: Bitmap): Bitmap {
        val w = src.width
        val h = src.height
        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)
        var minX = w
        var minY = h
        var maxX = -1
        var maxY = -1
        for (y in 0 until h) {
            val rowOffset = y * w
            for (x in 0 until w) {
                val alpha = (pixels[rowOffset + x] ushr 24) and 0xFF
                if (alpha > 12) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        if (maxX < minX || maxY < minY) return src
        val pad = 16
        val left = (minX - pad).coerceAtLeast(0)
        val top = (minY - pad).coerceAtLeast(0)
        val right = (maxX + pad).coerceAtMost(w - 1)
        val bottom = (maxY + pad).coerceAtMost(h - 1)
        return Bitmap.createBitmap(src, left, top, (right - left + 1).coerceAtLeast(1), (bottom - top + 1).coerceAtLeast(1))
    }

    companion object {
        /**
         * Flattens a positioned, scaled, rotated signature PNG onto a copy of the page image.
         * Leaves the original raw photo untouched.
         */
        suspend fun compositeSignatureOnPage(
            pageImagePath: String,
            signatureFile: File,
            centerXNorm: Float,
            centerYNorm: Float,
            widthRatio: Float,
            rotationDegrees: Float,
            opacity: Float,
            outputFile: File
        ): Boolean = withContext(Dispatchers.IO) {
            val base = DocumentProcessor.decodeBitmap(pageImagePath, maxDimension = 2000) ?: return@withContext false
            val sig = BitmapFactory.decodeFile(signatureFile.absolutePath) ?: run {
                base.recycle()
                return@withContext false
            }
            val result = Bitmap.createBitmap(base.width, base.height, Bitmap.Config.ARGB_8888)
            try {
                val canvas = Canvas(result)
                canvas.drawBitmap(base, 0f, 0f, null)

                val targetW = (base.width * widthRatio.coerceIn(0.08f, 0.9f))
                val scale = targetW / sig.width.coerceAtLeast(1)
                val targetH = sig.height * scale

                val matrix = Matrix().apply {
                    postTranslate(-sig.width * 0.5f, -sig.height * 0.5f)
                    postScale(scale, scale)
                    postRotate(rotationDegrees)
                    postTranslate(base.width * centerXNorm.coerceIn(0.05f, 0.95f), base.height * centerYNorm.coerceIn(0.05f, 0.95f))
                }
                val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                    alpha = (opacity.coerceIn(0.15f, 1f) * 255).toInt()
                }
                canvas.drawBitmap(sig, matrix, paint)
                DocumentProcessor.saveJpeg(result, outputFile, quality = 92)
                outputFile.exists() && outputFile.length() > 0L
            } finally {
                base.recycle()
                sig.recycle()
                result.recycle()
            }
        }
    }
}
