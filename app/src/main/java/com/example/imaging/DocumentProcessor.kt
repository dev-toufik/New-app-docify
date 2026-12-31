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
import android.os.Build
import android.util.Log
import com.example.model.CropQuad
import com.example.model.IdCardLayout
import com.example.model.ImageAdjustments
import com.example.model.ScanFilter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Full on-device document processing pipeline:
 * - Projective homography straightening
 * - 9 real scanner filters (Original, Magic Color, Grayscale, Black & White, Lighten, Enhance, Document, No Shadow, Color+)
 * - 12 real manual adjustments (Brightness, Contrast, Saturation, Sharpness, Exposure, Highlights,
 *   Shadows, Temperature, Tint, White Balance, Details, Noise Reduction) + adjustable B&W threshold
 * - Two-sided ID card page composer (A4, A5, Horizontal, Vertical, Custom with spacing/margins/scale/borders)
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

        val decoded = decodeUriWithOomRetry(context, uri, bounds.outWidth, bounds.outHeight, maxDimension)
            ?: return@withContext null

        val oriented = try {
            applyExifOrientation(decoded, orientation)
        } catch (oom: OutOfMemoryError) {
            Log.e("DocifyImaging", "OOM rotating imported image", oom)
            decoded
        }
        val finalBitmap = scaleDownIfNeeded(oriented, maxDimension)
        saveJpeg(finalBitmap, destFile, quality = 92)
        val dims = finalBitmap.width to finalBitmap.height
        if (finalBitmap !== decoded && finalBitmap !== oriented) finalBitmap.recycle()
        if (oriented !== decoded) oriented.recycle()
        decoded.recycle()
        if (!destFile.exists() || destFile.length() == 0L) null else dims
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

        val decoded = decodeBitmap(file.absolutePath, maxDimension = maxDimension)
            ?: return@withContext null

        val oriented = try {
            applyExifOrientation(decoded, orientation)
        } catch (oom: OutOfMemoryError) {
            Log.e("DocifyImaging", "OOM rotating captured image", oom)
            decoded
        }
        val finalBitmap = scaleDownIfNeeded(oriented, maxDimension)
        if (orientation != ExifInterface.ORIENTATION_NORMAL || finalBitmap !== decoded) {
            saveJpeg(finalBitmap, file, quality = 92)
        }
        val dims = finalBitmap.width to finalBitmap.height
        if (finalBitmap !== decoded && finalBitmap !== oriented) finalBitmap.recycle()
        if (oriented !== decoded) oriented.recycle()
        decoded.recycle()
        if (!file.exists() || file.length() == 0L) null else dims
    }

    fun decodeBitmap(path: String, maxDimension: Int = 1800): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = computeInSampleSize(bounds.outWidth, bounds.outHeight, maxDimension)
        repeat(3) { attempt ->
            try {
                val opts = BitmapFactory.Options().apply {
                    inSampleSize = sample
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                return BitmapFactory.decodeFile(path, opts)
            } catch (oom: OutOfMemoryError) {
                Log.e("DocifyImaging", "OOM decoding $path at sample=$sample (attempt $attempt)", oom)
                sample *= 2
                System.gc()
            }
        }
        return null
    }

    private fun decodeUriWithOomRetry(
        context: Context,
        uri: Uri,
        srcW: Int,
        srcH: Int,
        maxDimension: Int
    ): Bitmap? {
        var sample = computeInSampleSize(srcW, srcH, maxDimension)
        repeat(3) { attempt ->
            try {
                val opts = BitmapFactory.Options().apply {
                    inSampleSize = sample
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                return context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, opts)
                }
            } catch (oom: OutOfMemoryError) {
                Log.e("DocifyImaging", "OOM decoding URI $uri at sample=$sample (attempt $attempt)", oom)
                sample *= 2
                System.gc()
            }
        }
        return null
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
        sharpness: Float = 0.15f,
        maxDimension: Int = 1750,
        adjustments: ImageAdjustments? = null
    ): Boolean = withContext(Dispatchers.Default) {
        val source = decodeBitmap(rawImagePath, maxDimension = maxDimension + 350)
            ?: return@withContext false
        try {
            val adj = adjustments ?: ImageAdjustments(
                brightness = brightness,
                contrast = contrast,
                sharpness = sharpness
            )
            val warped = warpPerspective(source, quad, maxDimension)
            val rotated = rotateBitmap(warped, rotationDegrees)
            if (rotated !== warped) warped.recycle()

            // Optional noise reduction before sharpening/binarizing
            val denoised = if (adj.noiseReduction > 0.04f) {
                applyNoiseReduction(rotated, adj.noiseReduction).also {
                    if (it !== rotated) rotated.recycle()
                }
            } else rotated

            val filtered = applyFilter(denoised, filter, clarity, adj.bwThreshold)
            if (filtered !== denoised) denoised.recycle()

            val adjusted = applyManualAdjustments(filtered, adj)
            if (adjusted !== filtered) filtered.recycle()

            saveJpeg(adjusted, outputFile, quality = 90)
            adjusted.recycle()
            outputFile.exists() && outputFile.length() > 0L
        } catch (t: Throwable) {
            Log.e("DocifyImaging", "processPage failed for $rawImagePath", t)
            false
        } finally {
            source.recycle()
        }
    }

    fun applyFilter(
        src: Bitmap,
        filter: ScanFilter,
        clarity: Float,
        bwThreshold: Float = 0.5f
    ): Bitmap = when (filter) {
        ScanFilter.ORIGINAL -> src
        ScanFilter.LIGHTEN -> applyLighten(src, clarity)
        ScanFilter.AUTO -> applyAuto(src, clarity)
        ScanFilter.HD_CLEAR -> applyHdClear(src, clarity)
        ScanFilter.BLACK_AND_WHITE -> applyHardBlackAndWhite(src, bwThreshold)
        ScanFilter.BLACK -> applyPureBlack(src, clarity)
        ScanFilter.MAGIC_COLOR -> applyMagicColor(src, clarity)
        ScanFilter.GRAYSCALE -> applyCleanGrayscale(src, clarity)
        ScanFilter.ENHANCE -> applyEnhance(src, clarity)
        ScanFilter.DOCUMENT -> applyDocumentLook(src, clarity)
        ScanFilter.NO_SHADOW -> applyNoShadow(src, clarity)
        ScanFilter.COLOR_ENHANCEMENT -> applyColorBoost(src, clarity)
    }

    /** Applies all manual color, tonal, detail, and sharpening sliders safely without destroying legibility. */
    fun applyManualAdjustments(src: Bitmap, adj: ImageAdjustments): Bitmap {
        if (adj.isNeutral()) return src
        var current = src

        val needsToneColor = abs(adj.brightness) > 0.01f ||
            abs(adj.contrast - 1f) > 0.02f ||
            abs(adj.saturation - 1f) > 0.02f ||
            abs(adj.exposure) > 0.01f ||
            abs(adj.highlights) > 0.01f ||
            abs(adj.shadows) > 0.01f ||
            abs(adj.temperature) > 0.01f ||
            abs(adj.tint) > 0.01f ||
            adj.whiteBalance > 0.02f

        if (needsToneColor) {
            val next = applyToneAndColor(current, adj)
            if (current !== src) current.recycle()
            current = next
        }

        if (adj.details > 0.04f) {
            val next = applyDetails(current, adj.details)
            if (current !== src) current.recycle()
            current = next
        }

        if (adj.sharpness > 0.04f) {
            val next = applySharpness(current, adj.sharpness)
            if (current !== src) current.recycle()
            current = next
        }
        return current
    }

    /**
     * Composes front and back ID card scans onto a crisp white sheet with full layout customization.
     */
    suspend fun composeIdCardSheet(
        frontPath: String,
        backPath: String?,
        layout: IdCardLayout,
        marginPx: Int = 72,
        spacingPx: Int = 48,
        cardScale: Float = 0.92f,
        showBorder: Boolean = true,
        customWidthPx: Int = 1240,
        customHeightPx: Int = 1754,
        outputFile: File,
        saveAsPng: Boolean = false
    ): Boolean = withContext(Dispatchers.Default) {
        val front = decodeBitmap(frontPath, maxDimension = 1600) ?: return@withContext false
        val back = backPath?.let { decodeBitmap(it, maxDimension = 1600) }
        try {
            val canvasW: Int
            val canvasH: Int
            when (layout) {
                // Mode B: True A4 Portrait (595 x 842 pt ratio)
                IdCardLayout.SINGLE_A4 -> { canvasW = 1240; canvasH = 1754 }
                // Mode A: True A4 Landscape (842 x 595 pt ratio) — front left, back right centered
                IdCardLayout.HORIZONTAL -> { canvasW = 1754; canvasH = 1240 }
                IdCardLayout.SINGLE_A5 -> { canvasW = 874; canvasH = 1240 }
                IdCardLayout.VERTICAL_STACK -> { canvasW = 1040; canvasH = 1480 }
                IdCardLayout.CUSTOM -> {
                    canvasW = customWidthPx.coerceIn(600, 2400)
                    canvasH = customHeightPx.coerceIn(600, 2600)
                }
                IdCardLayout.SEPARATE_PAGES -> {
                    if (saveAsPng) savePng(front, outputFile) else saveJpeg(front, outputFile, quality = 94)
                    return@withContext outputFile.exists() && outputFile.length() > 0L
                }
            }

            val sheet = Bitmap.createBitmap(canvasW, canvasH, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(sheet)
            canvas.drawColor(Color.WHITE)

            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            val borderPaint = if (showBorder) Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(203, 213, 225)
                style = Paint.Style.STROKE
                strokeWidth = 3f
            } else null

            val pad = marginPx.coerceIn(24, 200).toFloat()
            val gap = spacingPx.coerceIn(16, 180).toFloat()
            val scaleFactor = cardScale.coerceIn(0.45f, 1.0f)

            if (layout == IdCardLayout.HORIZONTAL && back != null) {
                val availW = (canvasW - pad * 2f - gap) * 0.5f
                val availH = canvasH - pad * 2f
                // Compute a unified proportional height so Front and Back look aligned & balanced
                val targetH = min(availH, min(availW * (front.height.toFloat() / front.width), availW * (back.height.toFloat() / back.width))) * scaleFactor
                val topY = (canvasH - targetH) * 0.5f
                val leftSlot = RectF(pad, topY, pad + availW, topY + targetH)
                val rightSlot = RectF(pad + availW + gap, topY, canvasW - pad, topY + targetH)
                drawFitCentered(canvas, front, leftSlot, 1.0f, paint, borderPaint)
                drawFitCentered(canvas, back, rightSlot, 1.0f, paint, borderPaint)
            } else if (back != null) {
                val availW = canvasW - pad * 2f
                val slotH = (canvasH - pad * 2f - gap) * 0.5f
                val topRect = RectF(pad, pad, pad + availW, pad + slotH)
                val botRect = RectF(pad, pad + slotH + gap, pad + availW, pad + slotH * 2f + gap)
                // Fit both inside their slots while vertically centering the pair on A4 paper
                val fScale = min(availW / front.width, slotH / front.height) * scaleFactor
                val bScale = min(availW / back.width, slotH / back.height) * scaleFactor
                val fh = front.height * fScale
                val bh = back.height * bScale
                val totalH = fh + gap + bh
                val startY = (canvasH - totalH) * 0.5f
                val topCentered = RectF(pad, startY, pad + availW, startY + fh)
                val botCentered = RectF(pad, startY + fh + gap, pad + availW, startY + fh + gap + bh)
                if (startY >= pad * 0.5f) {
                    drawFitCentered(canvas, front, topCentered, 1.0f, paint, borderPaint)
                    drawFitCentered(canvas, back, botCentered, 1.0f, paint, borderPaint)
                } else {
                    drawFitCentered(canvas, front, topRect, scaleFactor, paint, borderPaint)
                    drawFitCentered(canvas, back, botRect, scaleFactor, paint, borderPaint)
                }
            } else {
                drawFitCentered(canvas, front, RectF(pad, pad, canvasW - pad, canvasH - pad), scaleFactor, paint, borderPaint)
            }

            if (saveAsPng) savePng(sheet, outputFile) else saveJpeg(sheet, outputFile, quality = 94)
            sheet.recycle()
            outputFile.exists() && outputFile.length() > 0L
        } catch (t: Throwable) {
            Log.e("DocifyImaging", "composeIdCardSheet failed", t)
            false
        } finally {
            front.recycle()
            back?.recycle()
        }
    }

    private fun drawFitCentered(
        canvas: Canvas,
        bmp: Bitmap,
        bounds: RectF,
        scaleFactor: Float,
        paint: Paint,
        borderPaint: Paint?
    ) {
        val fitScale = min(bounds.width() / bmp.width, bounds.height() / bmp.height) * scaleFactor
        val w = bmp.width * fitScale
        val h = bmp.height * fitScale
        val left = bounds.left + (bounds.width() - w) * 0.5f
        val top = bounds.top + (bounds.height() - h) * 0.5f
        val dst = RectF(left, top, left + w, top + h)
        canvas.drawBitmap(bmp, null, dst, paint)
        borderPaint?.let { canvas.drawRoundRect(dst, 10f, 10f, it) }
    }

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
        try {
            val rotated = rotateBitmap(bmp, degrees)
            saveJpeg(rotated, outputFile, quality = 92)
            if (rotated !== bmp) rotated.recycle()
            outputFile.exists() && outputFile.length() > 0L
        } catch (t: Throwable) {
            Log.e("DocifyImaging", "rotateSavedImage failed for $inputPath", t)
            false
        } finally {
            bmp.recycle()
        }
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

    // =========================================================================
    // 9 PROFESSIONAL SCANNER FILTERS
    // =========================================================================

    /**
     * Magic Color: flattens paper lighting, removes yellow/warm color casts,
     * pushes paper background crisp white while boosting dark text and vivid stamps.
     */
    fun applyMagicColor(src: Bitmap, clarity: Float): Bitmap {
        val w = src.width; val h = src.height
        val pixels = IntArray(w * h); src.getPixels(pixels, 0, w, 0, 0, w, h)
        val stride = w + 1
        val intR = LongArray(stride * (h + 1))
        val intG = LongArray(stride * (h + 1))
        val intB = LongArray(stride * (h + 1))
        for (y in 0 until h) {
            var sr = 0L; var sg = 0L; var sb = 0L
            val ro = y * w; val pr = y * stride; val cr = (y + 1) * stride
            for (x in 0 until w) {
                val p = pixels[ro + x]
                sr += (p shr 16) and 0xFF
                sg += (p shr 8) and 0xFF
                sb += p and 0xFF
                intR[cr + x + 1] = intR[pr + x + 1] + sr
                intG[cr + x + 1] = intG[pr + x + 1] + sg
                intB[cr + x + 1] = intB[pr + x + 1] + sb
            }
        }
        val radius = (min(w, h) / 20).coerceIn(14, 48)
        val strength = 0.72f + clarity.coerceIn(0f, 1f) * 0.28f
        val contrast = 1.24f + clarity.coerceIn(0f, 1f) * 0.35f
        val satBoost = 1.18f + clarity.coerceIn(0f, 1f) * 0.16f
        val out = IntArray(w * h)

        for (y in 0 until h) {
            val y0 = (y - radius).coerceAtLeast(0); val y1 = (y + radius).coerceAtMost(h - 1)
            val r0 = y0 * stride; val r1 = (y1 + 1) * stride; val ro = y * w
            for (x in 0 until w) {
                val x0 = (x - radius).coerceAtLeast(0); val x1 = (x + radius).coerceAtMost(w - 1)
                val cnt = ((x1 - x0 + 1) * (y1 - y0 + 1)).toFloat()
                // Per-channel local illumination eliminates shadows AND color casts simultaneously
                val mR = ((intR[r1 + x1 + 1] - intR[r0 + x1 + 1] - intR[r1 + x0] + intR[r0 + x0]) / cnt).coerceAtLeast(42f)
                val mG = ((intG[r1 + x1 + 1] - intG[r0 + x1 + 1] - intG[r1 + x0] + intG[r0 + x0]) / cnt).coerceAtLeast(42f)
                val mB = ((intB[r1 + x1 + 1] - intB[r0 + x1 + 1] - intB[r1 + x0] + intB[r0 + x0]) / cnt).coerceAtLeast(42f)

                val p = pixels[ro + x]
                val pr = ((p shr 16) and 0xFF).toFloat()
                val pg = ((p shr 8) and 0xFF).toFloat()
                val pb = (p and 0xFF).toFloat()

                var nr = (pr / mR) * 246f
                var ng = (pg / mG) * 246f
                var nb = (pb / mB) * 246f

                nr = pr + (nr - pr) * strength
                ng = pg + (ng - pg) * strength
                nb = pb + (nb - pb) * strength

                // Gentle white-point lift & ink deepening
                nr = ((nr - 140f) * contrast + 148f).coerceIn(0f, 255f)
                ng = ((ng - 140f) * contrast + 148f).coerceIn(0f, 255f)
                nb = ((nb - 140f) * contrast + 148f).coerceIn(0f, 255f)

                // Soft paper snap (near-white background becomes crisp pure white)
                val lum = nr * 0.299f + ng * 0.587f + nb * 0.114f
                val maxDiff = max(abs(nr - ng), max(abs(ng - nb), abs(nr - nb)))
                if (lum > 224f && maxDiff < 26f) {
                    nr = 255f; ng = 255f; nb = 255f
                } else {
                    nr = (lum + (nr - lum) * satBoost).coerceIn(0f, 255f)
                    ng = (lum + (ng - lum) * satBoost).coerceIn(0f, 255f)
                    nb = (lum + (nb - lum) * satBoost).coerceIn(0f, 255f)
                }
                out[ro + x] = (0xFF shl 24) or (nr.roundToInt() shl 16) or (ng.roundToInt() shl 8) or nb.roundToInt()
            }
        }
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }

    /** Clean illumination-normalized Grayscale. */
    fun applyCleanGrayscale(src: Bitmap, clarity: Float): Bitmap {
        val w = src.width; val h = src.height
        val pixels = IntArray(w * h); src.getPixels(pixels, 0, w, 0, 0, w, h)
        val lum = computeLuminance(pixels)
        val integral = computeIntegral(lum, w, h)
        val stride = w + 1
        val radius = (min(w, h) / 22).coerceIn(14, 48)
        val whiteLift = 1.0f + clarity.coerceIn(0f, 1f) * 0.22f
        val contrast = 1.15f + clarity.coerceIn(0f, 1f) * 0.55f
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

    /** High-contrast monochrome Black & White with adjustable threshold [0.1f..0.9f]. */
    fun applyHardBlackAndWhite(src: Bitmap, threshold: Float = 0.5f): Bitmap {
        val t = threshold.coerceIn(0.1f, 0.9f)
        val w = src.width; val h = src.height
        val pixels = IntArray(w * h); src.getPixels(pixels, 0, w, 0, 0, w, h)
        val lum = computeLuminance(pixels)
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
        val radius = (min(w, h) / 36).coerceIn(10, 34)
        // Lower threshold = darker text (more black); higher threshold = cleaner white paper
        val k = 0.04 + t * 0.28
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
                val v = lum[ro + x].toDouble()
                out[ro + x] = if (std < 7.0 && v > mean - 10.0) Color.WHITE
                else if (v >= thr) Color.WHITE else Color.rgb(12, 16, 15)
            }
        }
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }

    /** Lighten: lifts dark scans cleanly with shadow-friendly gamma curve. */
    fun applyLighten(src: Bitmap, clarity: Float): Bitmap {
        val w = src.width; val h = src.height
        val pixels = IntArray(w * h); src.getPixels(pixels, 0, w, 0, 0, w, h)
        val gamma = (0.76f - clarity.coerceIn(0f, 1f) * 0.20f).coerceIn(0.45f, 0.9f)
        val lut = IntArray(256) { i ->
            ((i / 255f).pow(gamma) * 255f * 1.06f).roundToInt().coerceIn(0, 255)
        }
        for (i in pixels.indices) {
            val p = pixels[i]
            pixels[i] = (0xFF shl 24) or (lut[(p shr 16) and 0xFF] shl 16) or (lut[(p shr 8) and 0xFF] shl 8) or lut[p and 0xFF]
        }
        return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    }

    /** Auto: balanced shadow removal + gentle color/ink enhancement for everyday documents. */
    fun applyAuto(src: Bitmap, clarity: Float): Bitmap {
        val flattened = applyNoShadow(src, clarity)
        val sharpened = applySharpness(flattened, 0.18f + clarity.coerceIn(0f, 1f) * 0.2f)
        if (sharpened !== flattened) flattened.recycle()
        return sharpened
    }

    /** HD Clear: crisp white background with sharp dark ink while preserving natural readability. */
    fun applyHdClear(src: Bitmap, clarity: Float): Bitmap {
        val doc = applyDocumentLook(src, (clarity + 0.25f).coerceIn(0f, 1f))
        val sharp = applySharpness(doc, 0.36f + clarity.coerceIn(0f, 1f) * 0.24f)
        if (sharp !== doc) doc.recycle()
        return sharp
    }

    /** Black: deep high-contrast monochrome ink for sharp receipts, forms, and printouts. */
    fun applyPureBlack(src: Bitmap, clarity: Float): Bitmap {
        val adaptive = applyCrispBlackAndWhite(src, (clarity + 0.2f).coerceIn(0f, 1f))
        val w = adaptive.width
        val h = adaptive.height
        val pixels = IntArray(w * h)
        adaptive.getPixels(pixels, 0, w, 0, 0, w, h)
        for (i in pixels.indices) {
            val v = pixels[i] and 0xFF
            val out = if (v >= 176) 255 else 0
            pixels[i] = (0xFF shl 24) or (out shl 16) or (out shl 8) or out
        }
        adaptive.recycle()
        return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    }

    /** Enhance: adaptive Sauvola soft anti-aliased crisp text + contrast boost. */
    fun applyEnhance(src: Bitmap, clarity: Float): Bitmap {
        val soft = applyCrispBlackAndWhite(src, clarity)
        val sharp = applySharpness(soft, 0.28f + clarity.coerceIn(0f, 1f) * 0.22f)
        if (sharp !== soft) soft.recycle()
        return sharp
    }

    /** Document: balanced pure-paper white with crisp readable dark ink and mild gray midtones. */
    fun applyDocumentLook(src: Bitmap, clarity: Float): Bitmap {
        val w = src.width; val h = src.height
        val pixels = IntArray(w * h); src.getPixels(pixels, 0, w, 0, 0, w, h)
        val lum = computeLuminance(pixels)
        val integral = computeIntegral(lum, w, h)
        val stride = w + 1
        val radius = (min(w, h) / 26).coerceIn(12, 42)
        val contrast = 1.45f + clarity.coerceIn(0f, 1f) * 0.55f
        val out = IntArray(w * h)
        for (y in 0 until h) {
            val y0 = (y - radius).coerceAtLeast(0); val y1 = (y + radius).coerceAtMost(h - 1)
            val r0 = y0 * stride; val r1 = (y1 + 1) * stride; val ro = y * w
            for (x in 0 until w) {
                val x0 = (x - radius).coerceAtLeast(0); val x1 = (x + radius).coerceAtMost(w - 1)
                val cnt = ((x1 - x0 + 1) * (y1 - y0 + 1)).toFloat()
                val localMean = ((integral[r1 + x1 + 1] - integral[r0 + x1 + 1] - integral[r1 + x0] + integral[r0 + x0]) / cnt).coerceAtLeast(40f)
                val ratio = lum[ro + x] / localMean
                val v = ((ratio * 245f - 190f) * contrast + 198f).roundToInt().coerceIn(0, 255)
                val finalV = if (v > 232) 255 else v
                out[ro + x] = (0xFF shl 24) or (finalV shl 16) or (finalV shl 8) or finalV
            }
        }
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }

    /** Enhanced Text (Sauvola adaptive binarization with soft anti-aliased edges). */
    fun applyCrispBlackAndWhite(src: Bitmap, clarity: Float): Bitmap {
        val w = src.width; val h = src.height
        val pixels = IntArray(w * h); src.getPixels(pixels, 0, w, 0, 0, w, h)
        val lum = computeLuminance(pixels)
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

    /** No Shadow: wide-radius shadow division preserving natural document/card colors. */
    fun applyNoShadow(src: Bitmap, clarity: Float): Bitmap {
        val w = src.width; val h = src.height
        val pixels = IntArray(w * h); src.getPixels(pixels, 0, w, 0, 0, w, h)
        val lum = computeLuminance(pixels)
        val integral = computeIntegral(lum, w, h)
        val stride = w + 1
        val radius = (min(w, h) / 14).coerceIn(22, 64)
        val strength = 0.60f + clarity.coerceIn(0f, 1f) * 0.35f
        val out = IntArray(w * h)
        for (y in 0 until h) {
            val y0 = (y - radius).coerceAtLeast(0); val y1 = (y + radius).coerceAtMost(h - 1)
            val r0 = y0 * stride; val r1 = (y1 + 1) * stride; val ro = y * w
            for (x in 0 until w) {
                val x0 = (x - radius).coerceAtLeast(0); val x1 = (x + radius).coerceAtMost(w - 1)
                val count = (x1 - x0 + 1) * (y1 - y0 + 1)
                val localMean = ((integral[r1 + x1 + 1] - integral[r0 + x1 + 1] - integral[r1 + x0] + integral[r0 + x0]) / count).coerceAtLeast(45L).toFloat()
                val rawScale = (242f / localMean).coerceIn(0.92f, 1.72f)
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

    /** Color Enhancement: flattens shadows, whitens paper, keeps stamps/photos vivid. */
    fun applyColorBoost(src: Bitmap, clarity: Float): Bitmap {
        val w = src.width; val h = src.height
        val pixels = IntArray(w * h); src.getPixels(pixels, 0, w, 0, 0, w, h)
        val lum = computeLuminance(pixels)
        val integral = computeIntegral(lum, w, h)
        val stride = w + 1
        val radius = (min(w, h) / 24).coerceIn(14, 46)
        val gainBoost = 1.0f + clarity.coerceIn(0f, 1f) * 0.20f
        val sat = 1.24f + clarity.coerceIn(0f, 1f) * 0.22f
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

    // =========================================================================
    // 12 REAL MANUAL IMAGE ADJUSTMENTS
    // =========================================================================

    fun applyToneAndColor(src: Bitmap, adj: ImageAdjustments): Bitmap {
        val w = src.width; val h = src.height
        val pixels = IntArray(w * h); src.getPixels(pixels, 0, w, 0, 0, w, h)

        // Optional gray-world white balance computation
        var wbR = 1f; var wbG = 1f; var wbB = 1f
        if (adj.whiteBalance > 0.02f) {
            var sumR = 0.0; var sumG = 0.0; var sumB = 0.0
            var samples = 0
            val step = max(1, pixels.size / 12_000)
            var idx = 0
            while (idx < pixels.size) {
                val p = pixels[idx]
                sumR += (p shr 16) and 0xFF
                sumG += (p shr 8) and 0xFF
                sumB += p and 0xFF
                samples++
                idx += step
            }
            if (samples > 0) {
                val avgR = (sumR / samples).toFloat().coerceAtLeast(1f)
                val avgG = (sumG / samples).toFloat().coerceAtLeast(1f)
                val avgB = (sumB / samples).toFloat().coerceAtLeast(1f)
                val mean = (avgR + avgG + avgB) / 3f
                val t = adj.whiteBalance.coerceIn(0f, 1f)
                wbR = 1f + ((mean / avgR).coerceIn(0.75f, 1.35f) - 1f) * t
                wbG = 1f + ((mean / avgG).coerceIn(0.75f, 1.35f) - 1f) * t
                wbB = 1f + ((mean / avgB).coerceIn(0.75f, 1.35f) - 1f) * t
            }
        }

        val exposureGain = 2f.pow(adj.exposure.coerceIn(-1f, 1f))
        val brightShift = adj.brightness.coerceIn(-1f, 1f) * 78f
        val contrastVal = adj.contrast.coerceIn(0.5f, 2.0f)
        val satVal = adj.saturation.coerceIn(0f, 2.0f)
        val highlightsVal = adj.highlights.coerceIn(-1f, 1f) * 58f
        val shadowsVal = adj.shadows.coerceIn(-1f, 1f) * 64f
        val tempVal = adj.temperature.coerceIn(-1f, 1f) * 34f
        val tintVal = adj.tint.coerceIn(-1f, 1f) * 28f

        for (i in pixels.indices) {
            val p = pixels[i]
            var r = ((p shr 16) and 0xFF) * wbR * exposureGain
            var g = ((p shr 8) and 0xFF) * wbG * exposureGain
            var b = (p and 0xFF) * wbB * exposureGain

            // Temperature (warm/cool) & Tint (green/magenta)
            r += tempVal + tintVal * 0.45f
            g -= tintVal * 0.65f
            b -= tempVal - tintVal * 0.45f

            // Highlights & Shadows selective lift/recovery
            val l0 = ((r * 0.299f + g * 0.587f + b * 0.114f) / 255f).coerceIn(0f, 1f)
            val shadowMask = (1f - l0) * (1f - l0)
            val highlightMask = l0 * l0
            val toneDelta = shadowsVal * shadowMask + highlightsVal * highlightMask
            r += toneDelta; g += toneDelta; b += toneDelta

            // Contrast & Brightness
            r = (r - 128f) * contrastVal + 128f + brightShift
            g = (g - 128f) * contrastVal + 128f + brightShift
            b = (b - 128f) * contrastVal + 128f + brightShift

            // Saturation
            if (abs(satVal - 1f) > 0.02f) {
                val l1 = r * 0.299f + g * 0.587f + b * 0.114f
                r = l1 + (r - l1) * satVal
                g = l1 + (g - l1) * satVal
                b = l1 + (b - l1) * satVal
            }

            pixels[i] = (0xFF shl 24) or
                (r.roundToInt().coerceIn(0, 255) shl 16) or
                (g.roundToInt().coerceIn(0, 255) shl 8) or
                b.roundToInt().coerceIn(0, 255)
        }
        return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    }

    /** Details: local mid-frequency clarity enhancement via box blur difference. */
    fun applyDetails(src: Bitmap, amount: Float): Bitmap {
        val w = src.width; val h = src.height
        if (w < 6 || h < 6) return src
        val pixels = IntArray(w * h); src.getPixels(pixels, 0, w, 0, 0, w, h)
        val lum = computeLuminance(pixels)
        val integral = computeIntegral(lum, w, h)
        val stride = w + 1
        val radius = 5
        val k = amount.coerceIn(0f, 1f) * 0.72f
        val out = IntArray(w * h)
        for (y in 0 until h) {
            val y0 = (y - radius).coerceAtLeast(0); val y1 = (y + radius).coerceAtMost(h - 1)
            val r0 = y0 * stride; val r1 = (y1 + 1) * stride; val ro = y * w
            for (x in 0 until w) {
                val x0 = (x - radius).coerceAtLeast(0); val x1 = (x + radius).coerceAtMost(w - 1)
                val cnt = (x1 - x0 + 1) * (y1 - y0 + 1)
                val blurLum = ((integral[r1 + x1 + 1] - integral[r0 + x1 + 1] - integral[r1 + x0] + integral[r0 + x0]) / cnt).toFloat()
                val detail = (lum[ro + x] - blurLum) * k
                val p = pixels[ro + x]
                val r = (((p shr 16) and 0xFF) + detail).roundToInt().coerceIn(0, 255)
                val g = (((p shr 8) and 0xFF) + detail).roundToInt().coerceIn(0, 255)
                val b = ((p and 0xFF) + detail).roundToInt().coerceIn(0, 255)
                out[ro + x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }

    /** Edge-preserving Noise Reduction (light bilateral-inspired 3x3 average that keeps crisp text edges). */
    fun applyNoiseReduction(src: Bitmap, amount: Float): Bitmap {
        val w = src.width; val h = src.height
        if (w < 4 || h < 4) return src
        val pixels = IntArray(w * h); src.getPixels(pixels, 0, w, 0, 0, w, h)
        val out = pixels.copyOf()
        val strength = amount.coerceIn(0f, 1f)
        val threshold = (18f + strength * 42f)
        for (y in 1 until h - 1) {
            val ro = y * w
            for (x in 1 until w - 1) {
                val c = pixels[ro + x]
                val cr = (c shr 16) and 0xFF; val cg = (c shr 8) and 0xFF; val cb = c and 0xFF
                var sr = cr.toFloat(); var sg = cg.toFloat(); var sb = cb.toFloat(); var wt = 1f
                for (dy in -1..1) {
                    val nrRow = (y + dy) * w
                    for (dx in -1..1) {
                        if (dx == 0 && dy == 0) continue
                        val n = pixels[nrRow + x + dx]
                        val nr = (n shr 16) and 0xFF; val ng = (n shr 8) and 0xFF; val nb = n and 0xFF
                        val diff = abs(nr - cr) + abs(ng - cg) + abs(nb - cb)
                        if (diff < threshold * 3f) {
                            val wgt = (1f - diff / (threshold * 3f)) * strength
                            sr += nr * wgt; sg += ng * wgt; sb += nb * wgt; wt += wgt
                        }
                    }
                }
                val r = (sr / wt).roundToInt().coerceIn(0, 255)
                val g = (sg / wt).roundToInt().coerceIn(0, 255)
                val b = (sb / wt).roundToInt().coerceIn(0, 255)
                out[ro + x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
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
                val t = pixels[ro - w + x]; val b = pixels[ro + w + x]
                val l = pixels[ro + x - 1]; val r = pixels[ro + x + 1]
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

    private fun computeLuminance(pixels: IntArray): IntArray = IntArray(pixels.size) { i ->
        val p = pixels[i]
        (((p shr 16) and 0xFF) * 77 + ((p shr 8) and 0xFF) * 150 + (p and 0xFF) * 29) shr 8
    }

    private fun computeIntegral(lum: IntArray, w: Int, h: Int): LongArray {
        val stride = w + 1
        val integral = LongArray(stride * (h + 1))
        for (y in 0 until h) {
            var rs = 0L; val lr = y * w; val pr = y * stride; val cr = (y + 1) * stride
            for (x in 0 until w) {
                rs += lum[lr + x]
                integral[cr + x + 1] = integral[pr + x + 1] + rs
            }
        }
        return integral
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

    fun webpFormat(): Bitmap.CompressFormat =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Bitmap.CompressFormat.WEBP_LOSSY
        else @Suppress("DEPRECATION") Bitmap.CompressFormat.WEBP

    fun saveJpeg(bitmap: Bitmap, destFile: File, quality: Int) {
        runCatching {
            destFile.parentFile?.mkdirs()
            FileOutputStream(destFile).use {
                val ok = bitmap.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(25, 100), it)
                it.flush()
                if (!ok) Log.e("DocifyImaging", "JPEG compress returned false for ${destFile.name}")
            }
        }.onFailure { Log.e("DocifyImaging", "Failed writing JPEG ${destFile.name}", it) }
    }

    fun savePng(bitmap: Bitmap, destFile: File) {
        runCatching {
            destFile.parentFile?.mkdirs()
            FileOutputStream(destFile).use {
                val ok = bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
                it.flush()
                if (!ok) Log.e("DocifyImaging", "PNG compress returned false for ${destFile.name}")
            }
        }.onFailure { Log.e("DocifyImaging", "Failed writing PNG ${destFile.name}", it) }
    }

    fun saveWebp(bitmap: Bitmap, destFile: File, quality: Int) {
        runCatching {
            destFile.parentFile?.mkdirs()
            FileOutputStream(destFile).use {
                val ok = bitmap.compress(webpFormat(), quality.coerceIn(25, 100), it)
                it.flush()
                if (!ok) Log.e("DocifyImaging", "WEBP compress returned false for ${destFile.name}")
            }
        }.onFailure { Log.e("DocifyImaging", "Failed writing WEBP ${destFile.name}", it) }
    }
}
