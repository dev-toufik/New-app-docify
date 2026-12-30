package com.example.imaging

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.example.model.ExportFormat
import com.example.model.ExportOptions
import com.example.model.PageOrientation
import com.example.model.PdfPageSize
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

/**
 * Full-featured on-device PDF, JPG, PNG, ZIP exporter plus native PdfRenderer importer
 * and standard PDF 1.4 128-bit RC4 password protection (ISO 32000-1 Algorithms 2, 3, 5, 6, 7).
 */
object PdfExporter {

    private const val PAGE_MARGIN_PT = 18f

    /**
     * Generates a PDF (optionally compressed and password-protected with standard RC4-128 encryption)
     * directly from page image files so quality, page size, orientation, and encryption are exact.
     */
    suspend fun writePdfToStream(
        pages: List<ScanPage>,
        outputStream: OutputStream,
        options: ExportOptions = ExportOptions()
    ): Boolean = withContext(Dispatchers.IO) {
        if (pages.isEmpty()) return@withContext false
        val ordered = pages.sortedBy { it.orderIndex }
        val encodedPages = mutableListOf<Triple<ByteArray, Int, Int>>() // jpegBytes, imgW, imgH

        for (page in ordered) {
            val bmp = DocumentProcessor.decodeBitmap(page.processedImagePath, maxDimension = options.resolution.maxDim)
                ?: continue
            try {
                val baos = ByteArrayOutputStream()
                bmp.compress(Bitmap.CompressFormat.JPEG, options.quality.coerceIn(35, 96), baos)
                encodedPages.add(Triple(baos.toByteArray(), bmp.width, bmp.height))
            } finally {
                bmp.recycle()
            }
        }
        if (encodedPages.isEmpty()) return@withContext false

        val bytes = buildPdfBytes(encodedPages, options)
        outputStream.write(bytes)
        outputStream.flush()
        true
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
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(tempPdf).use { output -> input.copyTo(output) }
        } ?: return@withContext emptyList()

        val resultFiles = mutableListOf<File>()
        try {
            ParcelFileDescriptor.open(tempPdf, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    for (i in 0 until renderer.pageCount.coerceAtMost(80)) {
                        renderer.openPage(i).use { pdfPage ->
                            val scale = maxDimension.toFloat() / maxOf(pdfPage.width, pdfPage.height).coerceAtLeast(1)
                            val w = (pdfPage.width * scale).toInt().coerceAtLeast(120)
                            val h = (pdfPage.height * scale).toInt().coerceAtLeast(120)
                            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                            bmp.eraseColor(Color.WHITE)
                            pdfPage.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            val outFile = File(outputDir, "pdf_p${i}_${System.currentTimeMillis()}.jpg")
                            DocumentProcessor.saveJpeg(bmp, outFile, quality = 90)
                            bmp.recycle()
                            resultFiles.add(outFile)
                        }
                    }
                }
            }
        } catch (_: Exception) {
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
        pages: List<Triple<ByteArray, Int, Int>>,
        options: ExportOptions
    ): ByteArray {
        val password = options.password.trim()
        val useEncryption = password.isNotEmpty()
        val fileId = md5("Docify-${System.currentTimeMillis()}-${pages.size}".toByteArray(Charsets.ISO_8859_1))

        val encInfo = if (useEncryption) createRc4128Security(password, fileId) else null

        // Object layout:
        // 1: Catalog
        // 2: Pages
        // Per page i (0..n-1): imgObj = 3 + i*3, contentObj = 4 + i*3, pageObj = 5 + i*3
        // If encrypted: encryptObj = 3 + n*3
        val pageKids = (0 until pages.size).map { 5 + it * 3 }
        val objects = mutableListOf<Pair<Int, ByteArray>>()

        fun addObj(id: Int, body: ByteArray) {
            objects.add(id to body)
        }

        addObj(1, "<< /Type /Catalog /Pages 2 0 R >>".toByteArray(Charsets.ISO_8859_1))
        val kidsStr = pageKids.joinToString(" ") { "$it 0 R" }
        addObj(2, "<< /Type /Pages /Kids [ $kidsStr ] /Count ${pages.size} >>".toByteArray(Charsets.ISO_8859_1))

        pages.forEachIndexed { i, (jpegBytes, imgW, imgH) ->
            val imgId = 3 + i * 3
            val contentId = 4 + i * 3
            val pageId = 5 + i * 3

            val (pageW, pageH) = resolvePageDimensions(imgW, imgH, options.pageSize, options.orientation)
            val availW = pageW - PAGE_MARGIN_PT * 2f
            val availH = pageH - PAGE_MARGIN_PT * 2f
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

            val rawContent = String.format(
                java.util.Locale.US,
                "q %.2f 0 0 %.2f %.2f %.2f cm /Im%d Do Q",
                drawW, drawH, tx, ty, i
            ).toByteArray(Charsets.ISO_8859_1)
            val encContent = if (encInfo != null) rc4Crypt(objectKey(encInfo.encKey, contentId), rawContent) else rawContent
            val contentOut = ByteArrayOutputStream().apply {
                write("<< /Length ${encContent.size} >>\nstream\n".toByteArray(Charsets.ISO_8859_1))
                write(encContent)
                write("\nendstream".toByteArray(Charsets.ISO_8859_1))
            }.toByteArray()
            addObj(contentId, contentOut)

            val pageDict = "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 $pageW $pageH] /Resources << /XObject << /Im$i $imgId 0 R >> >> /Contents $contentId 0 R >>"
            addObj(pageId, pageDict.toByteArray(Charsets.ISO_8859_1))
        }

        val encryptObjId = if (encInfo != null) {
            val id = 3 + pages.size * 3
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
        orientation: PageOrientation
    ): Pair<Int, Int> {
        if (size == PdfPageSize.ORIGINAL) {
            val baseW = 595
            val aspect = imgH.toFloat() / imgW.coerceAtLeast(1)
            return baseW to (baseW * aspect).toInt().coerceIn(320, 1200)
        }
        val (w, h) = size.widthPt to size.heightPt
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
}
