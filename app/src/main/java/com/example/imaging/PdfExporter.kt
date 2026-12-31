package com.example.imaging

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.example.model.ExportFormat
import com.example.model.ExportOptions
import com.example.model.PageOrientation
import com.example.model.PdfPageLayout
import com.example.model.PdfPageSize
import com.example.model.PdfTextAlign
import com.example.model.ScanPage
import com.example.model.sanitizeFileStem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Full-featured on-device PDF, JPG, PNG, WEBP, ZIP exporter plus native PdfRenderer importer,
 * rich page formatting (margins, borders, page numbers, watermark, styled heading/note text),
 * and standard PDF 1.4 128-bit RC4 password protection (ISO 32000-1 Algorithms 2, 3, 5, 6, 7).
 */
object PdfExporter {

    private fun hasPageDecorations(options: ExportOptions): Boolean =
        options.borderEnabled ||
            options.pageNumbersEnabled ||
            options.watermarkText.isNotBlank() ||
            options.headingText.isNotBlank() ||
            options.noteText.isNotBlank() ||
            options.pageLayout != PdfPageLayout.ONE_PER_PAGE

    /**
     * Groups pages according to the user's selected [PdfPageLayout]:
     * - ONE_PER_PAGE: N images -> N PDF pages
     * - TWO_SIDE_BY_SIDE: 2 images -> 1 PDF page (Front LEFT, Back RIGHT)
     * - TWO_VERTICAL: 2 images -> 1 PDF page (Front TOP, Back BOTTOM)
     * - GRID_FOUR: up to 4 images -> 1 PDF page (2x2 grid)
     */
    fun groupPagesForLayout(pages: List<ScanPage>, layout: PdfPageLayout): List<List<ScanPage>> {
        val ordered = pages.sortedBy { it.orderIndex }
        return when (layout) {
            PdfPageLayout.ONE_PER_PAGE -> ordered.map { listOf(it) }
            PdfPageLayout.TWO_SIDE_BY_SIDE, PdfPageLayout.TWO_VERTICAL -> ordered.chunked(2)
            PdfPageLayout.GRID_FOUR -> ordered.chunked(4)
        }
    }

    /**
     * Writes a multi-image composed PDF straight from image file paths (used by Gallery Composer
     * and ID Card Preview to guarantee the preview PDF matches the saved PDF identically).
     */
    suspend fun writeComposedPdfFromPaths(
        imagePaths: List<String>,
        outputFile: File,
        options: ExportOptions = ExportOptions()
    ): File? = withContext(Dispatchers.IO) {
        if (imagePaths.isEmpty()) return@withContext null
        val synthPages = imagePaths.mapIndexed { idx, path ->
            ScanPage(
                id = idx.toLong(),
                documentId = 0L,
                orderIndex = idx,
                rawImagePath = path,
                processedImagePath = path,
                quad = com.example.model.CropQuad.full(),
                filter = com.example.model.ScanFilter.ORIGINAL,
                clarity = 0.5f
            )
        }
        outputFile.parentFile?.mkdirs()
        val ok = FileOutputStream(outputFile).use { writePdfToStream(synthPages, it, options) }
        if (ok && outputFile.exists() && outputFile.length() > 0L) outputFile else null
    }

    /**
     * Generates a PDF (supporting multi-image page layouts, formatting, compression, and
     * RC4-128 password protection) directly from page image files.
     */
    suspend fun writePdfToStream(
        pages: List<ScanPage>,
        outputStream: OutputStream,
        options: ExportOptions = ExportOptions()
    ): Boolean = withContext(Dispatchers.IO) {
        if (pages.isEmpty()) return@withContext false
        val groups = groupPagesForLayout(pages, options.pageLayout)
        val encodedPages = mutableListOf<EncodedPdfPage>()
        val decorate = hasPageDecorations(options)

        val effectiveOrientation = if (
            options.pageLayout == PdfPageLayout.TWO_SIDE_BY_SIDE &&
            options.pageSize != PdfPageSize.ORIGINAL &&
            options.pageSize != PdfPageSize.CUSTOM
        ) {
            PageOrientation.LANDSCAPE
        } else {
            options.orientation
        }
        val effectiveOptions = options.copy(orientation = effectiveOrientation)

        for ((sheetIndex, group) in groups.withIndex()) {
            val bitmaps = group.mapNotNull { page ->
                DocumentProcessor.decodeBitmap(page.processedImagePath, maxDimension = options.resolution.maxDim)
            }
            if (bitmaps.isEmpty()) continue
            val finalBmp = try {
                if (decorate || bitmaps.size > 1) {
                    composeFormattedSheet(bitmaps, sheetIndex, groups.size, effectiveOptions)
                } else {
                    bitmaps.first()
                }
            } finally {
                if (decorate || bitmaps.size > 1) {
                    bitmaps.forEach { it.recycle() }
                }
            }
            try {
                val baos = ByteArrayOutputStream()
                finalBmp.compress(Bitmap.CompressFormat.JPEG, options.quality.coerceIn(35, 96), baos)
                val ocrLayer = if (options.searchableOcr) {
                    group.mapNotNull { it.ocrText.takeIf(String::isNotBlank) }.joinToString("\n")
                } else ""
                encodedPages.add(EncodedPdfPage(baos.toByteArray(), finalBmp.width, finalBmp.height, ocrLayer))
            } finally {
                finalBmp.recycle()
            }
        }
        if (encodedPages.isEmpty()) return@withContext false

        val bytes = buildPdfBytes(encodedPages, effectiveOptions, fullBleed = decorate || groups.any { it.size > 1 })
        outputStream.write(bytes)
        outputStream.flush()
        true
    }

    private data class EncodedPdfPage(
        val jpegBytes: ByteArray,
        val imgW: Int,
        val imgH: Int,
        val ocrText: String
    )

    private fun composeFormattedSheet(
        sources: List<Bitmap>,
        pageIndex: Int,
        totalPages: Int,
        options: ExportOptions
    ): Bitmap {
        val lead = sources.first()
        val (pageWpt, pageHpt) = resolvePageDimensions(
            lead.width,
            lead.height,
            options.pageSize,
            options.orientation,
            options.customWidthPt,
            options.customHeightPt
        )
        val scale = options.resolution.maxDim.toFloat() / maxOf(pageWpt, pageHpt).coerceAtLeast(1)
        val canvasW = (pageWpt * scale).roundToInt().coerceIn(420, 2600)
        val canvasH = (pageHpt * scale).roundToInt().coerceIn(420, 2600)
        val ptToPx = canvasW.toFloat() / pageWpt.coerceAtLeast(1)

        val out = Bitmap.createBitmap(canvasW, canvasH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.WHITE)

        val marginPx = (options.marginPt.coerceIn(0f, 72f) * ptToPx)
        val gapPx = (options.itemSpacingPt.coerceIn(6f, 64f) * ptToPx)
        val contentLeft = marginPx
        val contentRight = canvasW - marginPx
        val contentWidth = (contentRight - contentLeft).coerceAtLeast(100f)

        val textColor = options.textColorHex.toInt()
        val typeface = if (options.fontBold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        val align = when (options.textAlign) {
            PdfTextAlign.LEFT -> Layout.Alignment.ALIGN_NORMAL
            PdfTextAlign.CENTER -> Layout.Alignment.ALIGN_CENTER
            PdfTextAlign.RIGHT -> Layout.Alignment.ALIGN_OPPOSITE
        }

        var cursorTop = marginPx
        var cursorBottom = canvasH - marginPx

        val cardBorderPaint = if (options.borderEnabled && sources.size > 1) {
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#CBD5E1")
                style = Paint.Style.STROKE
                strokeWidth = (1.25f * ptToPx).coerceAtLeast(1.5f)
            }
        } else null

        if (options.borderEnabled && sources.size == 1) {
            val strokeW = (1.25f * ptToPx).coerceAtLeast(2f)
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#CBD5E1")
                style = Paint.Style.STROKE
                strokeWidth = strokeW
            }
            val inset = (marginPx * 0.5f).coerceAtLeast(strokeW * 2f)
            canvas.drawRect(inset, inset, canvasW - inset, canvasH - inset, borderPaint)
        }

        val heading = options.headingText.trim()
        if (heading.isNotEmpty() && pageIndex == 0) {
            val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = textColor
                textSize = (options.fontSizePt.coerceIn(10f, 36f) * 1.25f) * ptToPx
                this.typeface = Typeface.create(typeface, Typeface.BOLD)
            }
            val layout = StaticLayout.Builder
                .obtain(heading, 0, heading.length, tp, contentWidth.roundToInt())
                .setAlignment(align)
                .setLineSpacing(0f, options.lineSpacing.coerceIn(1.0f, 2.0f))
                .build()
            canvas.save()
            canvas.translate(contentLeft, cursorTop)
            layout.draw(canvas)
            canvas.restore()
            cursorTop += layout.height + 10f * ptToPx
        }

        if (options.pageNumbersEnabled) {
            val numPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#687586")
                textSize = (10f * ptToPx).coerceAtLeast(14f)
                textAlign = Paint.Align.CENTER
            }
            val numText = "Page ${pageIndex + 1} of $totalPages"
            val baseline = cursorBottom - (4f * ptToPx)
            canvas.drawText(numText, canvasW * 0.5f, baseline, numPaint)
            cursorBottom -= (18f * ptToPx)
        }

        val note = options.noteText.trim()
        val noteLayout = if (note.isNotEmpty() && pageIndex == 0) {
            val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = textColor
                textSize = options.fontSizePt.coerceIn(8f, 28f) * ptToPx
                this.typeface = typeface
            }
            StaticLayout.Builder
                .obtain(note, 0, note.length, tp, contentWidth.roundToInt())
                .setAlignment(align)
                .setLineSpacing(0f, options.lineSpacing.coerceIn(1.0f, 2.0f))
                .build()
        } else null
        if (noteLayout != null) {
            cursorBottom -= (noteLayout.height + 10f * ptToPx)
        }

        val availH = (cursorBottom - cursorTop).coerceAtLeast(64f)
        val drawPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        fun drawAspectFit(bmp: Bitmap, slot: RectF) {
            val fitScale = min(slot.width() / bmp.width, slot.height() / bmp.height)
            val drawW = bmp.width * fitScale
            val drawH = bmp.height * fitScale
            val left = slot.left + (slot.width() - drawW) * 0.5f
            val top = slot.top + (slot.height() - drawH) * 0.5f
            val dst = RectF(left, top, left + drawW, top + drawH)
            canvas.drawBitmap(bmp, null, dst, drawPaint)
            cardBorderPaint?.let { canvas.drawRoundRect(dst, 6f, 6f, it) }
        }

        when {
            sources.size == 1 -> {
                drawAspectFit(sources[0], RectF(contentLeft, cursorTop, contentRight, cursorTop + availH))
            }
            options.pageLayout == PdfPageLayout.TWO_SIDE_BY_SIDE && sources.size == 2 -> {
                val cellW = (contentWidth - gapPx) * 0.5f
                // Keep both images balanced & horizontally aligned on the page centerline
                val maxH = min(
                    availH,
                    min(
                        cellW * (sources[0].height.toFloat() / sources[0].width.coerceAtLeast(1)),
                        cellW * (sources[1].height.toFloat() / sources[1].width.coerceAtLeast(1))
                    )
                )
                val bandTop = cursorTop + (availH - maxH) * 0.5f
                drawAspectFit(sources[0], RectF(contentLeft, bandTop, contentLeft + cellW, bandTop + maxH))
                drawAspectFit(sources[1], RectF(contentLeft + cellW + gapPx, bandTop, contentRight, bandTop + maxH))
            }
            options.pageLayout == PdfPageLayout.TWO_VERTICAL && sources.size == 2 -> {
                val cellH = (availH - gapPx) * 0.5f
                val s0 = min(contentWidth / sources[0].width, cellH / sources[0].height)
                val s1 = min(contentWidth / sources[1].width, cellH / sources[1].height)
                val h0 = sources[0].height * s0
                val h1 = sources[1].height * s1
                val pairH = h0 + gapPx + h1
                val startY = cursorTop + (availH - pairH) * 0.5f
                drawAspectFit(sources[0], RectF(contentLeft, startY, contentRight, startY + h0))
                drawAspectFit(sources[1], RectF(contentLeft, startY + h0 + gapPx, contentRight, startY + h0 + gapPx + h1))
            }
            else -> {
                // 2x2 Grid (also handles 3 images cleanly)
                val cols = 2
                val rows = 2
                val cellW = (contentWidth - gapPx) / cols
                val cellH = (availH - gapPx) / rows
                sources.take(4).forEachIndexed { idx, bmp ->
                    val col = idx % cols
                    val row = idx / cols
                    val l = contentLeft + col * (cellW + gapPx)
                    val t = cursorTop + row * (cellH + gapPx)
                    drawAspectFit(bmp, RectF(l, t, l + cellW, t + cellH))
                }
            }
        }

        if (noteLayout != null) {
            canvas.save()
            canvas.translate(contentLeft, cursorBottom + 8f * ptToPx)
            noteLayout.draw(canvas)
            canvas.restore()
        }

        val watermark = options.watermarkText.trim()
        if (watermark.isNotEmpty()) {
            val wmPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(46, 49, 90, 140)
                textSize = (canvasW * 0.085f).coerceAtLeast(28f)
                this.typeface = Typeface.DEFAULT_BOLD
                textAlign = Paint.Align.CENTER
            }
            canvas.save()
            canvas.rotate(-34f, canvasW * 0.5f, canvasH * 0.5f)
            canvas.drawText(watermark, canvasW * 0.5f, canvasH * 0.5f, wmPaint)
            canvas.restore()
        }

        return out
    }

    suspend fun exportToFile(
        pages: List<ScanPage>,
        destFile: File,
        options: ExportOptions = ExportOptions()
    ): File? = withContext(Dispatchers.IO) {
        if (pages.isEmpty()) return@withContext null
        destFile.parentFile?.mkdirs()
        val ok = when (options.format) {
            ExportFormat.PDF -> FileOutputStream(destFile).use { writePdfToStream(pages, it, options) }
            ExportFormat.ZIP -> FileOutputStream(destFile).use { writeImagesZipToStream(pages, it, options) }
            ExportFormat.JPG -> exportSingleImage(pages.first(), destFile, Bitmap.CompressFormat.JPEG, options)
            ExportFormat.PNG -> exportSingleImage(pages.first(), destFile, Bitmap.CompressFormat.PNG, options)
            ExportFormat.WEBP -> exportSingleImage(pages.first(), destFile, DocumentProcessor.webpFormat(), options)
        }
        if (ok && destFile.exists()) destFile else null
    }

    suspend fun exportToUri(
        context: Context,
        pages: List<ScanPage>,
        targetUri: Uri,
        options: ExportOptions = ExportOptions()
    ): Boolean = withContext(Dispatchers.IO) {
        if (pages.isEmpty()) return@withContext false
        runCatching {
            context.contentResolver.openOutputStream(targetUri)?.use { stream ->
                when (options.format) {
                    ExportFormat.PDF -> writePdfToStream(pages, stream, options)
                    ExportFormat.ZIP -> writeImagesZipToStream(pages, stream, options)
                    ExportFormat.JPG -> writeSingleImageStream(pages.first(), stream, Bitmap.CompressFormat.JPEG, options)
                    ExportFormat.PNG -> writeSingleImageStream(pages.first(), stream, Bitmap.CompressFormat.PNG, options)
                    ExportFormat.WEBP -> writeSingleImageStream(pages.first(), stream, DocumentProcessor.webpFormat(), options)
                }
            } ?: false
        }.getOrDefault(false)
    }

    private fun exportSingleImage(
        page: ScanPage,
        destFile: File,
        format: Bitmap.CompressFormat,
        options: ExportOptions
    ): Boolean = FileOutputStream(destFile).use { writeSingleImageStream(page, it, format, options) }

    private fun writeSingleImageStream(
        page: ScanPage,
        stream: OutputStream,
        format: Bitmap.CompressFormat,
        options: ExportOptions
    ): Boolean {
        val bmp = DocumentProcessor.decodeBitmap(page.processedImagePath, maxDimension = options.resolution.maxDim)
            ?: return false
        return try {
            bmp.compress(format, if (format == Bitmap.CompressFormat.PNG) 100 else options.quality.coerceIn(40, 100), stream)
        } finally {
            bmp.recycle()
        }
    }

    suspend fun writeImagesZipToStream(
        pages: List<ScanPage>,
        outputStream: OutputStream,
        options: ExportOptions = ExportOptions(),
        asPng: Boolean = false
    ): Boolean = withContext(Dispatchers.IO) {
        if (pages.isEmpty()) return@withContext false
        val stem = sanitizeFileStem(options.fileName)
        val ext = if (asPng) "png" else "jpg"
        val fmt = if (asPng) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
        ZipOutputStream(outputStream).use { zip ->
            pages.sortedBy { it.orderIndex }.forEachIndexed { idx, page ->
                val bmp = DocumentProcessor.decodeBitmap(page.processedImagePath, maxDimension = options.resolution.maxDim)
                    ?: return@forEachIndexed
                try {
                    val baos = ByteArrayOutputStream()
                    bmp.compress(fmt, if (asPng) 100 else options.quality.coerceIn(40, 100), baos)
                    zip.putNextEntry(ZipEntry("${stem}_page_${idx + 1}.$ext"))
                    zip.write(baos.toByteArray())
                    zip.closeEntry()
                } finally {
                    bmp.recycle()
                }
            }
        }
        true
    }

    /**
     * Stitches multiple pages vertically into one crisp long JPEG image with strict height/width
     * caps so Android never hits OutOfMemoryError or GPU texture limits.
     */
    suspend fun exportLongImage(
        pages: List<ScanPage>,
        outputFile: File,
        targetWidth: Int = 1080,
        quality: Int = 88
    ): File? = withContext(Dispatchers.IO) {
        val ordered = pages.sortedBy { it.orderIndex }
        if (ordered.isEmpty()) return@withContext null

        val maxTotalHeight = 14_000
        val gapPx = 20
        val safeWidth = targetWidth.coerceIn(480, 1440)

        // First pass: measure aspect ratios without decoding full bitmaps
        val dims = ordered.mapNotNull { page ->
            val opts = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            android.graphics.BitmapFactory.decodeFile(page.processedImagePath, opts)
            if (opts.outWidth > 0 && opts.outHeight > 0) {
                page.processedImagePath to (opts.outWidth to opts.outHeight)
            } else null
        }
        if (dims.isEmpty()) return@withContext null

        val rawScaledHeights = dims.map { (_, wh) ->
            ((wh.second.toFloat() / wh.first.coerceAtLeast(1)) * safeWidth).toInt().coerceAtLeast(120)
        }
        val totalGap = gapPx * (dims.size - 1).coerceAtLeast(0)
        val rawTotalHeight = rawScaledHeights.sum() + totalGap
        val heightScale = if (rawTotalHeight > maxTotalHeight) {
            (maxTotalHeight - totalGap).coerceAtLeast(240).toFloat() / rawScaledHeights.sum().coerceAtLeast(1)
        } else 1f

        val finalWidth = (safeWidth * heightScale).toInt().coerceAtLeast(360)
        val scaledHeights = rawScaledHeights.map { (it * heightScale).toInt().coerceAtLeast(80) }
        val finalHeight = (scaledHeights.sum() + totalGap).coerceAtMost(maxTotalHeight)

        val canvasBitmap = try {
            Bitmap.createBitmap(finalWidth, finalHeight, Bitmap.Config.RGB_565)
        } catch (_: OutOfMemoryError) {
            return@withContext null
        }

        try {
            val canvas = android.graphics.Canvas(canvasBitmap)
            canvas.drawColor(Color.WHITE)
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG)
            var y = 0
            dims.forEachIndexed { idx, (path, _) ->
                val bmp = DocumentProcessor.decodeBitmap(path, maxDimension = maxOf(finalWidth, scaledHeights[idx]).coerceAtLeast(480))
                if (bmp != null) {
                    try {
                        val dest = android.graphics.Rect(0, y, finalWidth, y + scaledHeights[idx])
                        canvas.drawBitmap(bmp, null, dest, paint)
                    } finally {
                        bmp.recycle()
                    }
                }
                y += scaledHeights[idx] + gapPx
            }
            outputFile.parentFile?.mkdirs()
            DocumentProcessor.saveJpeg(canvasBitmap, outputFile, quality.coerceIn(50, 95))
            if (outputFile.exists() && outputFile.length() > 0L) outputFile else null
        } catch (_: Throwable) {
            null
        } finally {
            canvasBitmap.recycle()
        }
    }

    /**
     * Uses Android's built-in PdfRenderer to convert any user-picked PDF into crisp JPEG page files.
     */
    suspend fun renderPdfUriToImages(
        context: Context,
        uri: Uri,
        outputDir: File,
        maxDimension: Int = 1800
    ): List<File> = withContext(Dispatchers.IO) {
        outputDir.mkdirs()
        val tempPdf = File(outputDir, "import_${System.currentTimeMillis()}.pdf")
        val copied = try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tempPdf).use { output -> input.copyTo(output) }
                tempPdf.exists() && tempPdf.length() > 0L
            } ?: false
        } catch (_: Throwable) {
            runCatching { tempPdf.delete() }
            false
        }
        if (!copied) {
            runCatching { tempPdf.delete() }
            return@withContext emptyList()
        }

        val resultFiles = mutableListOf<File>()
        try {
            ParcelFileDescriptor.open(tempPdf, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    val pageLimit = renderer.pageCount.coerceAtMost(80)
                    for (i in 0 until pageLimit) {
                        var rendered = false
                        var targetDim = maxDimension.coerceIn(480, 2000)
                        repeat(2) {
                            if (rendered) return@repeat
                            try {
                                renderer.openPage(i).use { pdfPage ->
                                    val pw = pdfPage.width.coerceAtLeast(1)
                                    val ph = pdfPage.height.coerceAtLeast(1)
                                    val scale = targetDim.toFloat() / maxOf(pw, ph)
                                    val w = (pw * scale).toInt().coerceIn(120, 2000)
                                    val h = (ph * scale).toInt().coerceIn(120, 2400)
                                    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                                    try {
                                        bmp.eraseColor(Color.WHITE)
                                        pdfPage.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                        val outFile = File(outputDir, "pdf_p${i}_${System.currentTimeMillis()}.jpg")
                                        DocumentProcessor.saveJpeg(bmp, outFile, quality = 90)
                                        resultFiles.add(outFile)
                                        rendered = true
                                    } finally {
                                        bmp.recycle()
                                    }
                                }
                            } catch (_: OutOfMemoryError) {
                                targetDim = (targetDim * 0.6f).toInt().coerceAtLeast(480)
                            }
                        }
                    }
                }
            }
        } catch (_: Throwable) {
            resultFiles.forEach { runCatching { it.delete() } }
            return@withContext emptyList()
        } finally {
            runCatching { tempPdf.delete() }
        }
        resultFiles
    }

    /**
     * Pure-Kotlin PDF 1.4 writer with optional 128-bit RC4 standard password encryption.
     */
    private fun buildPdfBytes(
        pages: List<EncodedPdfPage>,
        options: ExportOptions,
        fullBleed: Boolean = false
    ): ByteArray {
        val password = options.password.trim()
        val useEncryption = password.isNotEmpty()
        val fileId = md5("Docify-${System.currentTimeMillis()}-${pages.size}".toByteArray(Charsets.ISO_8859_1))

        val encInfo = if (useEncryption) createRc4128Security(password, fileId) else null
        val includeFont = pages.any { it.ocrText.isNotBlank() }

        // Object layout:
        // 1: Catalog
        // 2: Pages
        // Per page i (0..n-1): imgObj = 3 + i*3, contentObj = 4 + i*3, pageObj = 5 + i*3
        // Optional fontObj (Helvetica for invisible searchable OCR text layer): 3 + n*3
        // Optional encryptObj: next sequential id
        val pageKids = (0 until pages.size).map { 5 + it * 3 }
        val objects = mutableListOf<Pair<Int, ByteArray>>()
        val fontObjId = if (includeFont) 3 + pages.size * 3 else null

        fun addObj(id: Int, body: ByteArray) {
            objects.add(id to body)
        }

        addObj(1, "<< /Type /Catalog /Pages 2 0 R >>".toByteArray(Charsets.ISO_8859_1))
        val kidsStr = pageKids.joinToString(" ") { "$it 0 R" }
        addObj(2, "<< /Type /Pages /Kids [ $kidsStr ] /Count ${pages.size} >>".toByteArray(Charsets.ISO_8859_1))

        val margin = if (fullBleed) 0f else options.marginPt.coerceIn(0f, 72f)
        pages.forEachIndexed { i, page ->
            val jpegBytes = page.jpegBytes
            val imgW = page.imgW
            val imgH = page.imgH
            val imgId = 3 + i * 3
            val contentId = 4 + i * 3
            val pageId = 5 + i * 3

            val (pageW, pageH) = resolvePageDimensions(
                imgW, imgH, options.pageSize, options.orientation,
                options.customWidthPt, options.customHeightPt
            )
            val availW = (pageW - margin * 2f).coerceAtLeast(100f)
            val availH = (pageH - margin * 2f).coerceAtLeast(100f)
            val scale = min(availW / imgW, availH / imgH)
            val drawW = imgW * scale
            val drawH = imgH * scale
            val tx = (pageW - drawW) * 0.5f
            val ty = (pageH - drawH) * 0.5f

            val encImgBytes = if (encInfo != null) rc4Crypt(objectKey(encInfo.encKey, imgId), jpegBytes) else jpegBytes
            val imgHeader = "<< /Type /XObject /Subtype /Image /Width $imgW /Height $imgH /ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode /Length ${encImgBytes.size} >>\nstream\n"
            val imgOut = ByteArrayOutputStream().apply {
                write(imgHeader.toByteArray(Charsets.ISO_8859_1))
                write(encImgBytes)
                write("\nendstream".toByteArray(Charsets.ISO_8859_1))
            }.toByteArray()
            addObj(imgId, imgOut)

            val contentBuilder = StringBuilder()
            contentBuilder.append(
                String.format(
                    java.util.Locale.US,
                    "q %.2f 0 0 %.2f %.2f %.2f cm /Im%d Do Q",
                    drawW, drawH, tx, ty, i
                )
            )
            // Embed genuine invisible OCR text layer (3 Tr = invisible selectable/searchable text)
            if (fontObjId != null && page.ocrText.isNotBlank()) {
                val lines = page.ocrText
                    .replace("\r\n", "\n")
                    .replace("\r", "\n")
                    .split('\n')
                    .filter { it.isNotBlank() }
                    .take(120)
                if (lines.isNotEmpty()) {
                    val lineStep = ((drawH * 0.92f) / lines.size.coerceAtLeast(1)).coerceIn(8f, 18f)
                    val fontSize = (lineStep * 0.8f).coerceIn(6f, 14f)
                    contentBuilder.append("\nBT /F1 ").append(String.format(java.util.Locale.US, "%.1f", fontSize)).append(" Tf 3 Tr ")
                    lines.forEachIndexed { lineIdx, rawLine ->
                        val pdfSafe = sanitizePdfText(rawLine.take(180))
                        val ly = (ty + drawH - 18f - lineIdx * lineStep).coerceAtLeast(8f)
                        val lx = (tx + 12f).coerceAtLeast(8f)
                        contentBuilder.append(
                            String.format(java.util.Locale.US, "1 0 0 1 %.1f %.1f Tm (%s) Tj ", lx, ly, pdfSafe)
                        )
                    }
                    contentBuilder.append("ET")
                }
            }
            val rawContent = contentBuilder.toString().toByteArray(Charsets.ISO_8859_1)
            val encContent = if (encInfo != null) rc4Crypt(objectKey(encInfo.encKey, contentId), rawContent) else rawContent
            val contentOut = ByteArrayOutputStream().apply {
                write("<< /Length ${encContent.size} >>\nstream\n".toByteArray(Charsets.ISO_8859_1))
                write(encContent)
                write("\nendstream".toByteArray(Charsets.ISO_8859_1))
            }.toByteArray()
            addObj(contentId, contentOut)

            val fontRes = if (fontObjId != null) " /Font << /F1 $fontObjId 0 R >>" else ""
            val pageDict = "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 $pageW $pageH] /Resources << /XObject << /Im$i $imgId 0 R >>$fontRes >> /Contents $contentId 0 R >>"
            addObj(pageId, pageDict.toByteArray(Charsets.ISO_8859_1))
        }

        if (fontObjId != null) {
            addObj(fontObjId, "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>".toByteArray(Charsets.ISO_8859_1))
        }

        val encryptObjId = if (encInfo != null) {
            val id = 3 + pages.size * 3 + (if (fontObjId != null) 1 else 0)
            val oHex = encInfo.ownerHash.toHex()
            val uHex = encInfo.userHash.toHex()
            val encDict = "<< /Filter /Standard /V 2 /R 3 /Length 128 /P ${encInfo.permissions} /O <$oHex> /U <$uHex> >>"
            addObj(id, encDict.toByteArray(Charsets.ISO_8859_1))
            id
        } else null

        val out = ByteArrayOutputStream()
        out.write("%PDF-1.4\n%\u00E2\u00E3\u00CF\u00D3\n".toByteArray(Charsets.ISO_8859_1))

        val totalObjs = objects.size
        val offsets = IntArray(totalObjs + 1)
        objects.forEach { (id, body) ->
            offsets[id] = out.size()
            out.write("$id 0 obj\n".toByteArray(Charsets.ISO_8859_1))
            out.write(body)
            out.write("\nendobj\n".toByteArray(Charsets.ISO_8859_1))
        }

        val xrefOffset = out.size()
        out.write("xref\n0 ${totalObjs + 1}\n".toByteArray(Charsets.ISO_8859_1))
        out.write("0000000000 65535 f \n".toByteArray(Charsets.ISO_8859_1))
        for (id in 1..totalObjs) {
            out.write(String.format(java.util.Locale.US, "%010d 00000 n \n", offsets[id]).toByteArray(Charsets.ISO_8859_1))
        }

        val idHex = fileId.toHex()
        val encRef = if (encryptObjId != null) " /Encrypt $encryptObjId 0 R" else ""
        val trailer = "trailer\n<< /Size ${totalObjs + 1} /Root 1 0 R$encRef /ID [<$idHex> <$idHex>] >>\nstartxref\n$xrefOffset\n%%EOF"
        out.write(trailer.toByteArray(Charsets.ISO_8859_1))
        return out.toByteArray()
    }

    private fun resolvePageDimensions(
        imgW: Int,
        imgH: Int,
        size: PdfPageSize,
        orientation: PageOrientation,
        customWidthPt: Int = 595,
        customHeightPt: Int = 760
    ): Pair<Int, Int> {
        if (size == PdfPageSize.ORIGINAL) {
            val baseW = 595
            val aspect = imgH.toFloat() / imgW.coerceAtLeast(1)
            return baseW to (baseW * aspect).toInt().coerceIn(320, 1200)
        }
        val (w, h) = if (size == PdfPageSize.CUSTOM) {
            customWidthPt.coerceIn(250, 1400) to customHeightPt.coerceIn(250, 1800)
        } else {
            size.widthPt to size.heightPt
        }
        return if (orientation == PageOrientation.LANDSCAPE) h to w else w to h
    }

    // --- PDF 1.4 RC4-128 Standard Security Handler ---
    private val PDF_PADDING = byteArrayOf(
        0x28, 0xBF.toByte(), 0x4E, 0x5E, 0x4E, 0x75, 0x8A.toByte(), 0x41,
        0x64, 0x00, 0x4E, 0x56, 0xFF.toByte(), 0xFA.toByte(), 0x01, 0x08,
        0x2E, 0x2E, 0x00, 0xB6.toByte(), 0xD0.toByte(), 0x68, 0x3E, 0x80.toByte(),
        0x2F, 0x0C, 0xA9.toByte(), 0xFE.toByte(), 0x64, 0x53, 0x69, 0x7A
    )

    private data class SecurityInfo(
        val encKey: ByteArray,
        val ownerHash: ByteArray,
        val userHash: ByteArray,
        val permissions: Int
    )

    private fun padPassword(pwd: String): ByteArray {
        val raw = pwd.toByteArray(Charsets.ISO_8859_1)
        val out = ByteArray(32)
        val copyLen = raw.size.coerceAtMost(32)
        System.arraycopy(raw, 0, out, 0, copyLen)
        if (copyLen < 32) System.arraycopy(PDF_PADDING, 0, out, copyLen, 32 - copyLen)
        return out
    }

    private fun createRc4128Security(userPassword: String, fileId: ByteArray): SecurityInfo {
        val perms = -4 // Allow printing & copying, full revision 3 mask
        val uPad = padPassword(userPassword)
        val oPad = padPassword(userPassword)

        // Algorithm 3: Compute /O
        var ownerDigest = md5(oPad)
        repeat(50) { ownerDigest = md5(ownerDigest) }
        val ownerKey = ownerDigest.copyOf(16)
        var ownerVal = rc4Crypt(ownerKey, uPad)
        for (i in 1..19) {
            val k = ByteArray(16) { idx -> (ownerKey[idx].toInt() xor i).toByte() }
            ownerVal = rc4Crypt(k, ownerVal)
        }

        // Algorithm 2: Compute encryption key
        val permBytes = byteArrayOf(
            (perms and 0xFF).toByte(),
            ((perms shr 8) and 0xFF).toByte(),
            ((perms shr 16) and 0xFF).toByte(),
            ((perms shr 24) and 0xFF).toByte()
        )
        val keyInput = ByteArrayOutputStream().apply {
            write(uPad); write(ownerVal); write(permBytes); write(fileId)
        }.toByteArray()
        var keyDigest = md5(keyInput)
        repeat(50) { keyDigest = md5(keyDigest.copyOf(16)) }
        val encKey = keyDigest.copyOf(16)

        // Algorithm 5: Compute /U
        val userHashInput = ByteArrayOutputStream().apply {
            write(PDF_PADDING); write(fileId)
        }.toByteArray()
        var uVal = rc4Crypt(encKey, md5(userHashInput))
        for (i in 1..19) {
            val k = ByteArray(16) { idx -> (encKey[idx].toInt() xor i).toByte() }
            uVal = rc4Crypt(k, uVal)
        }
        val finalU = ByteArray(32)
        System.arraycopy(uVal, 0, finalU, 0, 16)
        return SecurityInfo(encKey, ownerVal, finalU, perms)
    }

    private fun objectKey(fileKey: ByteArray, objId: Int): ByteArray {
        val md5Input = ByteArray(fileKey.size + 5)
        System.arraycopy(fileKey, 0, md5Input, 0, fileKey.size)
        md5Input[fileKey.size] = (objId and 0xFF).toByte()
        md5Input[fileKey.size + 1] = ((objId shr 8) and 0xFF).toByte()
        md5Input[fileKey.size + 2] = ((objId shr 16) and 0xFF).toByte()
        md5Input[fileKey.size + 3] = 0
        md5Input[fileKey.size + 4] = 0
        return md5(md5Input).copyOf(min(fileKey.size + 5, 16))
    }

    private fun rc4Crypt(key: ByteArray, data: ByteArray): ByteArray {
        val s = IntArray(256) { it }
        var j = 0
        for (i in 0 until 256) {
            j = (j + s[i] + (key[i % key.size].toInt() and 0xFF)) and 0xFF
            val tmp = s[i]; s[i] = s[j]; s[j] = tmp
        }
        val out = ByteArray(data.size)
        var i = 0; j = 0
        for (k in data.indices) {
            i = (i + 1) and 0xFF
            j = (j + s[i]) and 0xFF
            val tmp = s[i]; s[i] = s[j]; s[j] = tmp
            out[k] = (data[k].toInt() xor s[(s[i] + s[j]) and 0xFF]).toByte()
        }
        return out
    }

    private fun md5(data: ByteArray): ByteArray = MessageDigest.getInstance("MD5").digest(data)

    private fun ByteArray.toHex(): String = joinToString("") { "%02X".format(it) }

    private fun sanitizePdfText(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                '\\' -> sb.append("\\\\")
                '(' -> sb.append("\\(")
                ')' -> sb.append("\\)")
                in ' '..'~' -> sb.append(ch)
                else -> if (ch.code in 0xA0..0xFF) sb.append(ch) else sb.append(' ')
            }
        }
        return sb.toString()
    }
}
