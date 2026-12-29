package com.example.imaging

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.media.ExifInterface
import android.net.Uri
import com.example.model.CropQuad
import com.example.model.IdCardLayout
import com.example.model.ScanFilter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Full on-device document processing pipeline:
 * - Projective homography straightening
 * - 6 professional filters (Original, Grayscale, Black & White, Enhanced Text, Color Document, Background Cleanup)
 * - Adjustable Brightness, Contrast, and Sharpness (3x3 unsharp mask)
 * - Two-sided ID card page composer (A4 / original / custom)
 * - Book spread left/right splitter
 */
object DocumentProcessor {

    suspend fun copyUriToNormalizedJpeg(
        context: Context,
        uri: Uri,
        destFile: File,
        maxDimension: Int = 2200
    ): Pair<Int, Int>? = withContext(Dispatchers.IO) {
        val orientation = runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null

        val opts = BitmapFactory.Options().apply {
            inSampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, maxDimension)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        } ?: return@withContext null

        val oriented = applyExifOrientation(decoded, orientation)
        val finalBitmap = scaleDownIfNeeded(oriented, maxDimension)
        saveJpeg(finalBitmap, destFile, quality = 92)
        val dims = finalBitmap.width to finalBitmap.height
        if (finalBitmap !== decoded && finalBitmap !== oriented) finalBitmap.recycle()
        if (oriented !== decoded) oriented.recycle()
        decoded.recycle()
        dims
    }

    suspend fun normalizeCapturedFile(
        file: File,
        maxDimension: Int = 2200
    ): Pair<Int, Int>? = withContext(Dispatchers.IO) {
        if (!file.exists()) return@withContext null
        val orientation = runCatching {
            ExifInterface(file.absolutePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null

        val decoded = BitmapFactory.decodeFile(
            file.absolutePath,
            BitmapFactory.Options().apply {
                inSampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, maxDimension)
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
        ) ?: return@withContext null

        val oriented = applyExifOrientation(decoded, orientation)
        val finalBitmap = scaleDownIfNeeded(oriented, maxDimension)
        if (orientation != ExifInterface.ORIENTATION_NORMAL || finalBitmap !== decoded) {
            saveJpeg(finalBitmap, file, quality = 92)
        }
        val dims = finalBitmap.width to finalBitmap.height
        if (finalBitmap !== decoded && finalBitmap !== oriented) finalBitmap.recycle()
        if (oriented !== decoded) oriented.recycle()
        decoded.recycle()
        dims
    }

    fun decodeBitmap(path: String, maxDimension: Int = 1800): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val opts = BitmapFactory.Options().apply {
            inSampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, maxDimension)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeFile(path, opts)
    }

    suspend fun processPage(
        rawImagePath: String,
        quad: CropQuad,
        filter: ScanFilter,
        clarity: Float,
        rotationDegrees: Int,
        outputFile: File,
        brightness: Float = 0f,
        contrast: Float = 1f,
        sharpness: Float = 0.2f,
        maxDimension: Int = 1750
    ): Boolean = withContext(Dispatchers.Default) {
        val source = decodeBitmap(rawImagePath, maxDimension = maxDimension + 350)
            ?: return@withContext false
        try {
            val warped = warpPerspective(source, quad, maxDimension)
            val rotated = rotateBitmap(warped, rotationDegrees)
            if (rotated !== warped) warped.recycle()

            val filtered = when (filter) {
                ScanFilter.ORIGINAL -> rotated
                ScanFilter.GRAYSCALE -> applyCleanGrayscale(rotated, clarity)
                ScanFilter.BLACK_AND_WHITE -> applyHardBlackAndWhite(rotated, clarity)
                ScanFilter.ENHANCED_TEXT -> applyCrispBlackAndWhite(rotated, clarity)
                ScanFilter.COLOR_DOCUMENT -> applyColorBoost(rotated, clarity)
                ScanFilter.BACKGROUND_CLEANUP -> applyBackgroundCleanup(rotated, clarity)
            }
            if (filtered !== rotated) rotated.recycle()

            val toned = if (abs(brightness) > 0.01f || abs(contrast - 1f) > 0.02f) {
                applyBrightnessContrast(filtered, brightness, contrast).also {
                    if (it !== filtered) filtered.recycle()
                }
            } else {
                filtered
            }

            val sharpened = if (sharpness > 0.05f) {
                applySharpness(toned, sharpness).also {
                    if (it !== toned) toned.recycle()
                }
            } else {
                toned
            }

            saveJpeg(sharpened, outputFile, quality = 90)
            sharpened.recycle()
            true
        } finally {
            source.recycle()
        }
    }

    /**
     * Composes front and back ID card scans onto a crisp white sheet for single-page A4 or custom export.
     */
    suspend fun composeIdCardSheet(
        frontPath: String,
        backPath: String?,
        layout: IdCardLayout,
        marginPx: Int = 72,
        outputFile: File
    ): Boolean = withContext(Dispatchers.Default) {
        val front = decodeBitmap(frontPath, maxDimension = 1400) ?: return@withContext false
        val back = backPath?.let { decodeBitmap(it, maxDimension = 1400) }
        try {
            val canvasW: Int
            val canvasH: Int
            when (layout) {
                IdCardLayout.SINGLE_A4 -> {
                    canvasW = 1240; canvasH = 1754 // 150 DPI A4
                }
                IdCardLayout.ORIGINAL_SIZE -> {
                    canvasW = 1012; canvasH = 1280 // Card width with border + vertical stack
                }
                IdCardLayout.CUSTOM -> {
                    canvasW = 1650; canvasH = 1100 // Side-by-side landscape sheet
                }
                IdCardLayout.SEPARATE_PAGES -> {
                    saveJpeg(front, outputFile, quality = 92)
                    return@withContext true
                }
            }

            val sheet = Bitmap.createBitmap(canvasW, canvasH, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(sheet)
            canvas.drawColor(Color.WHITE)

            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(214, 224, 238)
                style = Paint.Style.STROKE
                strokeWidth = 3f
            }

            val pad = marginPx.coerceIn(24, 180).toFloat()
            if (layout == IdCardLayout.CUSTOM && back != null) {
                val slotW = (canvasW - pad * 3f) * 0.5f
                val slotH = canvasH - pad * 2f
                drawFitCentered(canvas, front, RectF(pad, pad, pad + slotW, pad + slotH), paint, borderPaint)
                drawFitCentered(canvas, back, RectF(pad * 2f + slotW, pad, canvasW - pad, pad + slotH), paint, borderPaint)
            } else {
                val gap = pad * 0.7f
                val availW = canvasW - pad * 2f
                val maxCardH = if (back != null) (canvasH - pad * 2f - gap) * 0.44f else (canvasH - pad * 2f) * 0.6f
                val frontRect = RectF(pad, pad + 32f, pad + availW, pad + 32f + maxCardH)
                drawFitCentered(canvas, front, frontRect, paint, borderPaint)
                if (back != null) {
                    val top2 = frontRect.bottom + gap
                    val backRect = RectF(pad, top2, pad + availW, top2 + maxCardH)
                    drawFitCentered(canvas, back, backRect, paint, borderPaint)
                }
            }

            saveJpeg(sheet, outputFile, quality = 92)
            sheet.recycle()
            true
        } finally {
            front.recycle()
            back?.recycle()
        }
    }

    private fun drawFitCentered(
        canvas: Canvas,
        bmp: Bitmap,
        bounds: RectF,
        paint: Paint,
        borderPaint: Paint
    ) {
        val scale = min(bounds.width() / bmp.width, bounds.height() / bmp.height)
        val w = bmp.width * scale
        val h = bmp.height * scale
        val left = bounds.left + (bounds.width() - w) * 0.5f
        val top = bounds.top + (bounds.height() - h) * 0.5f
        val dst = RectF(left, top, left + w, top + h)
        canvas.drawBitmap(bmp, null, dst, paint)
        canvas.drawRoundRect(dst, 12f, 12f, borderPaint)
    }

    /**
     * Splits a landscape book-spread photo cleanly into left and right pages along the center spine.
     */
    suspend fun splitBookSpread(
        rawFile: File,
        leftOut: File,
        rightOut: File
    ): Boolean = withContext(Dispatchers.IO) {
        val bmp = decodeBitmap(rawFile.absolutePath, maxDimension = 2200) ?: return@withContext false
        try {
            val halfW = bmp.width / 2
            if (halfW < 80) return@withContext false
            val left = Bitmap.createBitmap(bmp, 0, 0, halfW, bmp.height)
            val right = Bitmap.createBitmap(bmp, halfW, 0, bmp.width - halfW, bmp.height)
            saveJpeg(left, leftOut, quality = 92)
            saveJpeg(right, rightOut, quality = 92)
            left.recycle()
            right.recycle()
            true
        } finally {
            bmp.recycle()
        }
    }

    suspend fun rotateSavedImage(
        inputPath: String,
        degrees: Int,
        outputFile: File
    ): Boolean = withContext(Dispatchers.Default) {
        val bmp = decodeBitmap(inputPath, maxDimension = 1800) ?: return@withContext false
        val rotated = rotateBitmap(bmp, degrees)
        saveJpeg(rotated, outputFile, quality = 92)
        if (rotated !== bmp) rotated.recycle()
        bmp.recycle()
        true
    }

    fun warpPerspective(src: Bitmap, quad: CropQuad, maxDimension: Int = 1750): Bitmap {
        val srcW = src.width
        val srcH = src.height
        val (outW, outH) = quad.computeOutputSize(srcW, srcH, maxDimension)

        val sx0 = quad.topLeft.x * (srcW - 1); val sy0 = quad.topLeft.y * (srcH - 1)
        val sx1 = quad.topRight.x * (srcW - 1); val sy1 = quad.topRight.y * (srcH - 1)
        val sx2 = quad.bottomRight.x * (srcW - 1); val sy2 = quad.bottomRight.y * (srcH - 1)
        val sx3 = quad.bottomLeft.x * (srcW - 1); val sy3 = quad.bottomLeft.y * (srcH - 1)

        val h = solveHomography(
            dst = floatArrayOf(0f, 0f, (outW - 1).toFloat(), 0f, (outW - 1).toFloat(), (outH - 1).toFloat(), 0f, (outH - 1).toFloat()),
            src = floatArrayOf(sx0, sy0, sx1, sy1, sx2, sy2, sx3, sy3)
        ) ?: return Bitmap.createScaledBitmap(src, outW, outH, true)

        val srcPixels = IntArray(srcW * srcH)
        src.getPixels(srcPixels, 0, srcW, 0, 0, srcW, srcH)
        val dstPixels = IntArray(outW * outH)

        val h0 = h[0]; val h1 = h[1]; val h2 = h[2]
        val h3 = h[3]; val h4 = h[4]; val h5 = h[5]
        val h6 = h[6]; val h7 = h[7]
        val maxX = srcW - 1; val maxY = srcH - 1

        for (dy in 0 until outH) {
            val rowOffset = dy * outW
            val nyBase = h1 * dy + h2
            val myBase = h4 * dy + h5
            val wyBase = h7 * dy + 1.0
            for (dx in 0 until outW) {
                val w = h6 * dx + wyBase
                val invW = if (abs(w) < 1e-8) 1.0 else 1.0 / w
                val fx = (h0 * dx + nyBase) * invW
                val fy = (h3 * dx + myBase) * invW

                val x0 = fx.toInt().coerceIn(0, maxX)
                val y0 = fy.toInt().coerceIn(0, maxY)
                val x1 = (x0 + 1).coerceAtMost(maxX)
                val y1 = (y0 + 1).coerceAtMost(maxY)
                val wx = (fx - x0).toFloat().coerceIn(0f, 1f)
                val wy = (fy - y0).toFloat().coerceIn(0f, 1f)

                val p00 = srcPixels[y0 * srcW + x0]
                val p10 = srcPixels[y0 * srcW + x1]
                val p01 = srcPixels[y1 * srcW + x0]
                val p11 = srcPixels[y1 * srcW + x1]

                val r = bilerp((p00 shr 16) and 0xFF, (p10 shr 16) and 0xFF, (p01 shr 16) and 0xFF, (p11 shr 16) and 0xFF, wx, wy)
                val g = bilerp((p00 shr 8) and 0xFF, (p10 shr 8) and 0xFF, (p01 shr 8) and 0xFF, (p11 shr 8) and 0xFF, wx, wy)
                val b = bilerp(p00 and 0xFF, p10 and 0xFF, p01 and 0xFF, p11 and 0xFF, wx, wy)
                dstPixels[rowOffset + dx] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        return Bitmap.createBitmap(dstPixels, outW, outH, Bitmap.Config.ARGB_8888)
    }

    private fun bilerp(c00: Int, c10: Int, c01: Int, c11: Int, wx: Float, wy: Float): Int {
        val top = c00 + (c10 - c00) * wx
        val bot = c01 + (c11 - c01) * wx
        return (top + (bot - top) * wy).roundToInt().coerceIn(0, 255)
    }

    fun solveHomography(dst: FloatArray, src: FloatArray): DoubleArray? {
        val a = Array(8) { DoubleArray(9) }
        for (i in 0 until 4) {
            val x = dst[i * 2].toDouble(); val y = dst[i * 2 + 1].toDouble()
            val u = src[i * 2].toDouble(); val v = src[i * 2 + 1].toDouble()
            val r0 = i * 2
            a[r0][0] = x; a[r0][1] = y; a[r0][2] = 1.0; a[r0][6] = -u * x; a[r0][7] = -u * y; a[r0][8] = u
            val r1 = r0 + 1
            a[r1][3] = x; a[r1][4] = y; a[r1][5] = 1.0; a[r1][6] = -v * x; a[r1][7] = -v * y; a[r1][8] = v
        }
        for (col in 0 until 8) {
            var pivotRow = col; var maxVal = abs(a[col][col])
            for (r in col + 1 until 8) {
                val v = abs(a[r][col])
                if (v > maxVal) { maxVal = v; pivotRow = r }
            }
            if (maxVal < 1e-10) return null
            if (pivotRow != col) { val tmp = a[col]; a[col] = a[pivotRow]; a[pivotRow] = tmp }
            val pivot = a[col][col]
            for (c in col..8) a[col][c] /= pivot
            for (r in 0 until 8) {
                if (r == col) continue
                val f = a[r][col]
                for (c in col..8) a[r][c] -= f * a[col][c]
            }
        }
        return DoubleArray(8) { i -> a[i][8] }
    }

    /** Enhanced Text (Sauvola adaptive binarization with soft anti-aliased edges). */
    fun applyCrispBlackAndWhite(src: Bitmap, clarity: Float): Bitmap {
        val w = src.width; val h = src.height
        val pixels = IntArray(w * h); src.getPixels(pixels, 0, w, 0, 0, w, h)
        val lum = IntArray(w * h) { i ->
            val p = pixels[i]
            (((p shr 16) and 0xFF) * 77 + ((p shr 8) and 0xFF) * 150 + (p and 0xFF) * 29) shr 8
        }
        val stride = w + 1
        val integral = LongArray(stride * (h + 1))
        val integralSq = LongArray(stride * (h + 1))
        for (y in 0 until h) {
            var rs = 0L; var rsq = 0L
            val lr = y * w; val pr = y * stride; val cr = (y + 1) * stride
            for (x in 0 until w) {
                val v = lum[lr + x].toLong()
                rs += v; rsq += v * v
                integral[cr + x + 1] = integral[pr + x + 1] + rs
                integralSq[cr + x + 1] = integralSq[pr + x + 1] + rsq
            }
        }
        val radius = (min(w, h) / 38).coerceIn(10, 32)
        val k = 0.08 + (1f - clarity.coerceIn(0f, 1f)) * 0.22
        val softBand = 24f - clarity.coerceIn(0f, 1f) * 14f
        val out = IntArray(w * h)
        for (y in 0 until h) {
            val y0 = (y - radius).coerceAtLeast(0); val y1 = (y + radius).coerceAtMost(h - 1)
            val r0 = y0 * stride; val r1 = (y1 + 1) * stride; val ro = y * w
            for (x in 0 until w) {
                val x0 = (x - radius).coerceAtLeast(0); val x1 = (x + radius).coerceAtMost(w - 1)
                val count = ((x1 - x0 + 1) * (y1 - y0 + 1)).toDouble()
                val sum = (integral[r1 + x1 + 1] - integral[r0 + x1 + 1] - integral[r1 + x0] + integral[r0 + x0]).toDouble()
                val sumSq = (integralSq[r1 + x1 + 1] - integralSq[r0 + x1 + 1] - integralSq[r1 + x0] + integralSq[r0 + x0]).toDouble()
                val mean = sum / count
                val std = sqrt((sumSq / count - mean * mean).coerceAtLeast(0.0))
                val thr = mean * (1.0 + k * (std / 128.0 - 1.0))
                val v = lum[ro + x].toFloat()
                val outVal = if (std < 7.5 && v > mean - 12.0) 255 else {
                    val m = (((v - thr.toFloat()) / softBand) * 127.5f + 127.5f).roundToInt().coerceIn(0, 255)
                    when { m >= 220 -> 255; m <= 32 -> 12; else -> m }
                }
                out[ro + x] = (0xFF shl 24) or (outVal shl 16) or (outVal shl 8) or outVal
            }
        }
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }

    /** Hard binary Black & White mode (pure monochrome photocopy look). */
    fun applyHardBlackAndWhite(src: Bitmap, clarity: Float): Bitmap {
        val soft = applyCrispBlackAndWhite(src, clarity.coerceAtLeast(0.65f))
        val w = soft.width; val h = soft.height
        val pixels = IntArray(w * h); soft.getPixels(pixels, 0, w, 0, 0, w, h)
        val cutoff = (160f - clarity.coerceIn(0f, 1f) * 55f).toInt()
        for (i in pixels.indices) {
            val l = pixels[i] and 0xFF
            pixels[i] = if (l >= cutoff) Color.WHITE else Color.rgb(12, 14, 18)
        }
        soft.setPixels(pixels, 0, w, 0, 0, w, h)
        return soft
    }

    /** Clean illumination-normalized grayscale. */
    fun applyCleanGrayscale(src: Bitmap, clarity: Float): Bitmap {
        val w = src.width; val h = src.height
        val pixels = IntArray(w * h); src.getPixels(pixels, 0, w, 0, 0, w, h)
        val lum = IntArray(w * h) { i ->
            val p = pixels[i]
            (((p shr 16) and 0xFF) * 77 + ((p shr 8) and 0xFF) * 150 + (p and 0xFF) * 29) shr 8
        }
        val stride = w + 1
        val integral = LongArray(stride * (h + 1))
        for (y in 0 until h) {
            var rs = 0L; val lr = y * w; val pr = y * stride; val cr = (y + 1) * stride
            for (x in 0 until w) { rs += lum[lr + x]; integral[cr + x + 1] = integral[pr + x + 1] + rs }
        }
        val radius = (min(w, h) / 22).coerceIn(14, 48)
        val whiteLift = 1.0f + clarity.coerceIn(0f, 1f) * 0.25f
        val contrast = 1.15f + clarity.coerceIn(0f, 1f) * 0.65f
        val out = IntArray(w * h)
        for (y in 0 until h) {
            val y0 = (y - radius).coerceAtLeast(0); val y1 = (y + radius).coerceAtMost(h - 1)
            val r0 = y0 * stride; val r1 = (y1 + 1) * stride; val ro = y * w
            for (x in 0 until w) {
                val x0 = (x - radius).coerceAtLeast(0); val x1 = (x + radius).coerceAtMost(w - 1)
                val count = (x1 - x0 + 1) * (y1 - y0 + 1)
                val localMean = ((integral[r1 + x1 + 1] - integral[r0 + x1 + 1] - integral[r1 + x0] + integral[r0 + x0]) / count).coerceAtLeast(35L).toFloat()
                val normalized = (lum[ro + x] / localMean) * 238f * whiteLift
                val s = ((normalized - 155f) * contrast + 170f).roundToInt().coerceIn(0, 255)
                out[ro + x] = (0xFF shl 24) or (s shl 16) or (s shl 8) or s
            }
        }
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }

    /** Color Document mode: flattens shadows, whitens paper, keeps stamps/highlights vivid. */
    fun applyColorBoost(src: Bitmap, clarity: Float): Bitmap {
        val w = src.width; val h = src.height
        val pixels = IntArray(w * h); src.getPixels(pixels, 0, w, 0, 0, w, h)
        val lum = IntArray(w * h) { i ->
            val p = pixels[i]
            (((p shr 16) and 0xFF) * 77 + ((p shr 8) and 0xFF) * 150 + (p and 0xFF) * 29) shr 8
        }
        val stride = w + 1
        val integral = LongArray(stride * (h + 1))
        for (y in 0 until h) {
            var rs = 0L; val lr = y * w; val pr = y * stride; val cr = (y + 1) * stride
            for (x in 0 until w) { rs += lum[lr + x]; integral[cr + x + 1] = integral[pr + x + 1] + rs }
        }
        val radius = (min(w, h) / 24).coerceIn(14, 46)
        val gainBoost = 1.0f + clarity.coerceIn(0f, 1f) * 0.22f
        val sat = 1.18f + clarity.coerceIn(0f, 1f) * 0.20f
        val out = IntArray(w * h)
        for (y in 0 until h) {
            val y0 = (y - radius).coerceAtLeast(0); val y1 = (y + radius).coerceAtMost(h - 1)
            val r0 = y0 * stride; val r1 = (y1 + 1) * stride; val ro = y * w
            for (x in 0 until w) {
                val x0 = (x - radius).coerceAtLeast(0); val x1 = (x + radius).coerceAtMost(w - 1)
                val count = (x1 - x0 + 1) * (y1 - y0 + 1)
                val localMean = ((integral[r1 + x1 + 1] - integral[r0 + x1 + 1] - integral[r1 + x0] + integral[r0 + x0]) / count).coerceAtLeast(45L).toFloat()
                val p = pixels[ro + x]
                val scale = ((246f * gainBoost) / localMean).coerceIn(0.85f, 1.85f)
                var r = ((p shr 16) and 0xFF) * scale
                var g = ((p shr 8) and 0xFF) * scale
                var b = (p and 0xFF) * scale
                val l = r * 0.299f + g * 0.587f + b * 0.114f
                r = l + (r - l) * sat; g = l + (g - l) * sat; b = l + (b - l) * sat
                out[ro + x] = Color.rgb(r.roundToInt().coerceIn(0, 255), g.roundToInt().coerceIn(0, 255), b.roundToInt().coerceIn(0, 255))
            }
        }
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }

    /** Background Cleanup: gently removes uneven lighting/shadows while preserving natural card/photo tones. */
    fun applyBackgroundCleanup(src: Bitmap, clarity: Float): Bitmap {
        val w = src.width; val h = src.height
        val pixels = IntArray(w * h); src.getPixels(pixels, 0, w, 0, 0, w, h)
        val lum = IntArray(w * h) { i ->
            val p = pixels[i]
            (((p shr 16) and 0xFF) * 77 + ((p shr 8) and 0xFF) * 150 + (p and 0xFF) * 29) shr 8
        }
        val stride = w + 1
        val integral = LongArray(stride * (h + 1))
        for (y in 0 until h) {
            var rs = 0L; val lr = y * w; val pr = y * stride; val cr = (y + 1) * stride
            for (x in 0 until w) { rs += lum[lr + x]; integral[cr + x + 1] = integral[pr + x + 1] + rs }
        }
        val radius = (min(w, h) / 18).coerceIn(18, 56)
        val strength = 0.45f + clarity.coerceIn(0f, 1f) * 0.45f
        val out = IntArray(w * h)
        for (y in 0 until h) {
            val y0 = (y - radius).coerceAtLeast(0); val y1 = (y + radius).coerceAtMost(h - 1)
            val r0 = y0 * stride; val r1 = (y1 + 1) * stride; val ro = y * w
            for (x in 0 until w) {
                val x0 = (x - radius).coerceAtLeast(0); val x1 = (x + radius).coerceAtMost(w - 1)
                val count = (x1 - x0 + 1) * (y1 - y0 + 1)
                val localMean = ((integral[r1 + x1 + 1] - integral[r0 + x1 + 1] - integral[r1 + x0] + integral[r0 + x0]) / count).coerceAtLeast(45L).toFloat()
                val rawScale = (242f / localMean).coerceIn(0.92f, 1.55f)
                val blendScale = 1f + (rawScale - 1f) * strength
                val p = pixels[ro + x]
                val r = (((p shr 16) and 0xFF) * blendScale).roundToInt().coerceIn(0, 255)
                val g = (((p shr 8) and 0xFF) * blendScale).roundToInt().coerceIn(0, 255)
                val b = ((p and 0xFF) * blendScale).roundToInt().coerceIn(0, 255)
                out[ro + x] = Color.rgb(r, g, b)
            }
        }
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }

    fun applyBrightnessContrast(src: Bitmap, brightness: Float, contrast: Float): Bitmap {
        val w = src.width; val h = src.height
        val pixels = IntArray(w * h); src.getPixels(pixels, 0, w, 0, 0, w, h)
        val bShift = brightness.coerceIn(-1f, 1f) * 90f
        val c = contrast.coerceIn(0.5f, 2.0f)
        for (i in pixels.indices) {
            val p = pixels[i]
            val r = ((((p shr 16) and 0xFF) - 128f) * c + 128f + bShift).roundToInt().coerceIn(0, 255)
            val g = ((((p shr 8) and 0xFF) - 128f) * c + 128f + bShift).roundToInt().coerceIn(0, 255)
            val b = (((p and 0xFF) - 128f) * c + 128f + bShift).roundToInt().coerceIn(0, 255)
            pixels[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
        return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    }

    fun applySharpness(src: Bitmap, amount: Float): Bitmap {
        val w = src.width; val h = src.height
        if (w < 3 || h < 3) return src
        val pixels = IntArray(w * h); src.getPixels(pixels, 0, w, 0, 0, w, h)
        val out = pixels.copyOf()
        val k = amount.coerceIn(0f, 1f) * 0.9f
        for (y in 1 until h - 1) {
            val ro = y * w
            for (x in 1 until w - 1) {
                val c = pixels[ro + x]
                val t = pixels[ro - w + x]
                val b = pixels[ro + w + x]
                val l = pixels[ro + x - 1]
                val r = pixels[ro + x + 1]
                val cr = (c shr 16) and 0xFF; val cg = (c shr 8) and 0xFF; val cb = c and 0xFF
                val avgR = (((t shr 16) and 0xFF) + ((b shr 16) and 0xFF) + ((l shr 16) and 0xFF) + ((r shr 16) and 0xFF)) * 0.25f
                val avgG = (((t shr 8) and 0xFF) + ((b shr 8) and 0xFF) + ((l shr 8) and 0xFF) + ((r shr 8) and 0xFF)) * 0.25f
                val avgB = ((t and 0xFF) + (b and 0xFF) + (l and 0xFF) + (r and 0xFF)) * 0.25f
                val nr = (cr + (cr - avgR) * k).roundToInt().coerceIn(0, 255)
                val ng = (cg + (cg - avgG) * k).roundToInt().coerceIn(0, 255)
                val nb = (cb + (cb - avgB) * k).roundToInt().coerceIn(0, 255)
                out[ro + x] = (0xFF shl 24) or (nr shl 16) or (ng shl 8) or nb
            }
        }
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }

    fun rotateBitmap(src: Bitmap, degrees: Int): Bitmap {
        val norm = ((degrees % 360) + 360) % 360
        if (norm == 0) return src
        val matrix = Matrix().apply { postRotate(norm.toFloat()) }
        return Bitmap.createBitmap(src, 0, 0, src.width, src.height, matrix, true)
    }

    private fun applyExifOrientation(src: Bitmap, orientation: Int): Bitmap {
        val m = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { m.postRotate(90f); m.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_TRANSVERSE -> { m.postRotate(270f); m.postScale(-1f, 1f) }
            else -> return src
        }
        return Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
    }

    private fun scaleDownIfNeeded(src: Bitmap, maxDimension: Int): Bitmap {
        val longest = max(src.width, src.height)
        if (longest <= maxDimension) return src
        val s = maxDimension.toFloat() / longest
        return Bitmap.createScaledBitmap(src, (src.width * s).toInt().coerceAtLeast(1), (src.height * s).toInt().coerceAtLeast(1), true)
    }

    private fun computeInSampleSize(srcW: Int, srcH: Int, maxDim: Int): Int {
        var sample = 1
        while (max(srcW / sample, srcH / sample) > maxDim * 1.5f) sample *= 2
        return sample
    }

    fun saveJpeg(bitmap: Bitmap, destFile: File, quality: Int) {
        destFile.parentFile?.mkdirs()
        FileOutputStream(destFile).use { bitmap.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(25, 100), it) }
    }

    fun savePng(bitmap: Bitmap, destFile: File) {
        destFile.parentFile?.mkdirs()
        FileOutputStream(destFile).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
