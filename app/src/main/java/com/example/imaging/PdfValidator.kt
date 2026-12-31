package com.example.imaging

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

sealed class PdfOpenValidation {
    data class Valid(val file: File, val displayName: String) : PdfOpenValidation()
    data class Invalid(val userMessage: String) : PdfOpenValidation()
}

/**
 * Validates and safely stages local or content:// PDF files before passing them to PdfRenderer
 * so missing, empty, non-PDF, corrupted, or unreadable files never crash the app.
 */
object PdfValidator {

    private val PDF_MAGIC = byteArrayOf('%'.code.toByte(), 'P'.code.toByte(), 'D'.code.toByte(), 'F'.code.toByte(), '-'.code.toByte())
    private const val HEADER_SCAN_LIMIT = 1024

    fun hasPdfHeader(file: File): Boolean {
        if (!file.exists() || !file.isFile || file.length() < PDF_MAGIC.size) return false
        return try {
            FileInputStream(file).use { input ->
                val buf = ByteArray(HEADER_SCAN_LIMIT)
                val read = input.read(buf)
                if (read < PDF_MAGIC.size) return false
                containsMagic(buf, read)
            }
        } catch (_: Exception) {
            false
        }
    }

    internal fun containsMagic(bytes: ByteArray, length: Int = bytes.size): Boolean {
        val limit = (length - PDF_MAGIC.size).coerceAtLeast(-1)
        for (i in 0..limit) {
            var match = true
            for (j in PDF_MAGIC.indices) {
                if (bytes[i + j] != PDF_MAGIC[j]) {
                    match = false
                    break
                }
            }
            if (match) return true
        }
        return false
    }

    fun validateFile(file: File, displayName: String = file.name): PdfOpenValidation {
        if (!file.exists()) {
            return PdfOpenValidation.Invalid("This PDF file could not be found. It may have been moved or deleted.")
        }
        if (!file.isFile || !file.canRead()) {
            return PdfOpenValidation.Invalid("Docify does not have permission to read this PDF file.")
        }
        if (file.length() == 0L) {
            return PdfOpenValidation.Invalid("This PDF file is empty (0 bytes) and cannot be opened.")
        }
        if (!hasPdfHeader(file)) {
            return PdfOpenValidation.Invalid("This file does not appear to be a valid PDF document.")
        }
        return PdfOpenValidation.Valid(file, displayName)
    }

    /**
     * Safely copies a content:// PDF URI (Downloads, File Manager, Gallery, Drive) into a local
     * staging file so PdfRenderer receives a seekable ParcelFileDescriptor reliably on all devices.
     */
    fun stagePdfUri(context: Context, uri: Uri, stagingDir: File): PdfOpenValidation {
        stagingDir.mkdirs()
        val displayName = queryDisplayName(context, uri)
            ?.takeIf { it.isNotBlank() }
            ?: "Document.pdf"
        val safeStem = "viewer_${System.currentTimeMillis()}.pdf"
        val outFile = File(stagingDir, safeStem)

        return try {
            val stream = context.contentResolver.openInputStream(uri)
                ?: return PdfOpenValidation.Invalid("Could not open this PDF from the selected source.")
            stream.use { input ->
                FileOutputStream(outFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    var total = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        total += read
                    }
                    if (total == 0L) {
                        runCatching { outFile.delete() }
                        return PdfOpenValidation.Invalid("The selected PDF file is empty (0 bytes).")
                    }
                }
            }
            val result = validateFile(outFile, displayName)
            if (result is PdfOpenValidation.Invalid) {
                runCatching { outFile.delete() }
            }
            result
        } catch (_: SecurityException) {
            runCatching { outFile.delete() }
            PdfOpenValidation.Invalid("Permission denied while opening this PDF. Please pick the file again from Files or Downloads.")
        } catch (_: Exception) {
            runCatching { outFile.delete() }
            PdfOpenValidation.Invalid("Could not read this PDF file. It may be corrupted or stored offline.")
        }
    }

    fun queryDisplayName(context: Context, uri: Uri): String? {
        if (uri.scheme == "file") return uri.lastPathSegment
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()
    }
}
