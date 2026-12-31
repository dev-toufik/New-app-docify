package com.example

import android.graphics.Bitmap
import android.graphics.Color
import com.example.imaging.DocumentProcessor
import com.example.imaging.PdfOpenValidation
import com.example.imaging.PdfValidator
import com.example.model.ScanFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PdfValidatorAndFilterTest {

    @Test
    fun missingEmptyAndCorruptFilesReturnFriendlyInvalidResult() {
        val missing = File(System.getProperty("java.io.tmpdir"), "does_not_exist_docify.pdf")
        assertTrue(PdfValidator.validateFile(missing) is PdfOpenValidation.Invalid)

        val empty = File.createTempFile("docify_empty_", ".pdf").apply { deleteOnExit() }
        val emptyRes = PdfValidator.validateFile(empty)
        assertTrue(emptyRes is PdfOpenValidation.Invalid)
        assertTrue((emptyRes as PdfOpenValidation.Invalid).userMessage.contains("empty"))

        val fake = File.createTempFile("docify_fake_", ".pdf").apply {
            writeText("<html>not a pdf</html>")
            deleteOnExit()
        }
        assertFalse(PdfValidator.hasPdfHeader(fake))
        assertTrue(PdfValidator.validateFile(fake) is PdfOpenValidation.Invalid)
    }

    @Test
    fun validPdfMagicHeaderPassesValidation() {
        val valid = File.createTempFile("docify_valid_", ".pdf").apply {
            writeBytes("%PDF-1.4\n1 0 obj\n<<>>\nendobj\n%%EOF".toByteArray())
            deleteOnExit()
        }
        assertTrue(PdfValidator.hasPdfHeader(valid))
        val res = PdfValidator.validateFile(valid, "Sample.pdf")
        assertTrue(res is PdfOpenValidation.Valid)
        assertEquals("Sample.pdf", (res as PdfOpenValidation.Valid).displayName)
    }

    @Test
    fun autoHdClearAndBlackFiltersProduceValidBitmaps() {
        val src = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(64 * 64) { idx ->
            val x = idx % 64
            if (x in 16..24) Color.rgb(30, 30, 30) else Color.rgb(225, 222, 215)
        }
        src.setPixels(pixels, 0, 64, 0, 0, 64, 64)

        try {
            val autoBmp = DocumentProcessor.applyFilter(src, ScanFilter.AUTO, 0.5f)
            assertEquals(64, autoBmp.width)
            assertEquals(64, autoBmp.height)
            if (autoBmp !== src) autoBmp.recycle()

            val hdBmp = DocumentProcessor.applyFilter(src, ScanFilter.HD_CLEAR, 0.6f)
            assertEquals(64, hdBmp.width)
            assertEquals(64, hdBmp.height)
            if (hdBmp !== src) hdBmp.recycle()

            val blackBmp = DocumentProcessor.applyFilter(src, ScanFilter.BLACK, 0.5f)
            assertEquals(64, blackBmp.width)
            assertEquals(64, blackBmp.height)
            val inkPixel = blackBmp.getPixel(20, 20)
            val bgPixel = blackBmp.getPixel(50, 50)
            assertTrue(Color.red(inkPixel) == 0 || Color.red(inkPixel) == 255)
            assertTrue(Color.red(bgPixel) == 0 || Color.red(bgPixel) == 255)
            if (blackBmp !== src) blackBmp.recycle()
        } finally {
            src.recycle()
        }
    }

    @Test
    fun scanFilterFromStoredPreservesLegacyNames() {
        assertEquals(ScanFilter.ENHANCE, ScanFilter.fromStored("BW_CRISP"))
        assertEquals(ScanFilter.MAGIC_COLOR, ScanFilter.fromStored("ENHANCED_TEXT"))
        assertEquals(ScanFilter.COLOR_ENHANCEMENT, ScanFilter.fromStored("COLOR_BOOST"))
        assertEquals(ScanFilter.NO_SHADOW, ScanFilter.fromStored("BACKGROUND_CLEANUP"))
        assertEquals(ScanFilter.MAGIC_COLOR, ScanFilter.fromStored("UNKNOWN_FUTURE"))
        assertEquals(ScanFilter.HD_CLEAR, ScanFilter.fromStored("HD_CLEAR"))
        assertEquals(ScanFilter.BLACK, ScanFilter.fromStored("BLACK"))
    }
}
