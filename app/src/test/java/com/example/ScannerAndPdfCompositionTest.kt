package com.example

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.example.imaging.DocumentProcessor
import com.example.imaging.EdgeDetector
import com.example.imaging.PdfExporter
import com.example.model.CropQuad
import com.example.model.ExportFormat
import com.example.model.ExportOptions
import com.example.model.IdCardLayout
import com.example.model.PdfPageLayout
import com.example.model.PdfPageSize
import com.example.model.ScanFilter
import com.example.model.ScanPage
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ScannerAndPdfCompositionTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `edgeDetector finds bright document on dark background`() {
        val bmp = createRectBitmap(400, 300, Color.rgb(35, 38, 44), 70, 45, 330, 255, Color.rgb(248, 249, 250))

        val detection = EdgeDetector.detectFromBitmapWithConfidence(bmp, maxSide = 220)
        bmp.recycle()

        assertNotNull("Expected bright paper boundary to be detected", detection)
        val quad = detection!!.quad
        assertTrue("Expected solid confidence (${detection.confidence})", detection.confidence >= 0.50f)
        assertTrue("Expected left edge near 0.175, got ${quad.topLeft.x}", quad.topLeft.x in 0.10f..0.26f)
        assertTrue("Expected right edge near 0.825, got ${quad.topRight.x}", quad.topRight.x in 0.74f..0.90f)
    }

    @Test
    fun `edgeDetector finds dark colored ID card on bright desk`() {
        val bmp = createRectBitmap(400, 300, Color.rgb(245, 247, 250), 65, 70, 335, 235, Color.rgb(45, 78, 128))

        val detection = EdgeDetector.detectFromBitmapWithConfidence(bmp, maxSide = 220)
        bmp.recycle()

        assertNotNull("Expected colored ID card on bright desk to be detected", detection)
        assertTrue("Expected solid confidence (${detection!!.confidence})", detection.confidence >= 0.50f)
    }

    private fun createRectBitmap(
        width: Int,
        height: Int,
        bgColor: Int,
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
        fgColor: Int
    ): Bitmap {
        val pixels = IntArray(width * height) { idx ->
            val x = idx % width
            val y = idx / width
            if (x in left until right && y in top until bottom) fgColor else bgColor
        }
        return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, width, 0, 0, width, height)
        }
    }

    @Test
    fun `edgeDetector returns null for uniform empty frame`() {
        val bmp = Bitmap.createBitmap(320, 240, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.rgb(210, 214, 220))

        val detection = EdgeDetector.detectFromBitmapWithConfidence(bmp, maxSide = 220)
        bmp.recycle()

        assertNull("Uniform frame must not trigger false document capture", detection)
    }

    @Test
    fun `composeIdCardSheet produces true A4 landscape for Mode A and A4 portrait for Mode B`() = runBlocking {
        val front = createSolidImageFile("front.jpg", 800, 500, Color.rgb(49, 90, 140))
        val back = createSolidImageFile("back.jpg", 800, 500, Color.rgb(46, 125, 91))

        val outModeA = File(tempFolder.root, "mode_a.jpg")
        val okA = DocumentProcessor.composeIdCardSheet(
            frontPath = front.absolutePath,
            backPath = back.absolutePath,
            layout = IdCardLayout.HORIZONTAL,
            outputFile = outModeA
        )
        assertTrue(okA)
        val boundsA = readBounds(outModeA)
        assertEquals("Mode A width must be A4 landscape 1754px", 1754, boundsA.first)
        assertEquals("Mode A height must be A4 landscape 1240px", 1240, boundsA.second)

        val outModeB = File(tempFolder.root, "mode_b.png")
        val okB = DocumentProcessor.composeIdCardSheet(
            frontPath = front.absolutePath,
            backPath = back.absolutePath,
            layout = IdCardLayout.SINGLE_A4,
            outputFile = outModeB,
            saveAsPng = true
        )
        assertTrue(okB)
        val boundsB = readBounds(outModeB)
        assertEquals("Mode B width must be A4 portrait 1240px", 1240, boundsB.first)
        assertEquals("Mode B height must be A4 portrait 1754px", 1754, boundsB.second)
        val header = outModeB.readBytes().take(4).toByteArray()
        assertEquals("PNG signature byte 1", 0x89.toByte(), header[0])
        assertEquals("PNG signature byte 2", 'P'.code.toByte(), header[1])
    }

    @Test
    fun `pdfExporter composes exact page counts for all multi-image layouts`() = runBlocking {
        val imgs = (1..4).map { idx ->
            createSolidImageFile("p$idx.jpg", 800, 500, Color.rgb(40 + idx * 35, 90, 140))
        }
        val pages2 = imgs.take(2).mapIndexed { i, f -> synthPage(i, f) }
        val pages3 = imgs.take(3).mapIndexed { i, f -> synthPage(i, f) }
        val pages4 = imgs.mapIndexed { i, f -> synthPage(i, f) }

        val sideBySidePdf = renderPdfBytes(pages2, PdfPageLayout.TWO_SIDE_BY_SIDE)
        assertEquals("2 images side-by-side must produce 1 PDF page", 1, extractPdfPageCount(sideBySidePdf))
        assertTrue(
            "Side-by-side A4 PDF must be Landscape (842 x 595 pt)",
            sideBySidePdf.contains("/MediaBox [0 0 842 595]")
        )

        val verticalPdf = renderPdfBytes(pages2, PdfPageLayout.TWO_VERTICAL)
        assertEquals("2 images vertical must produce 1 PDF page", 1, extractPdfPageCount(verticalPdf))
        assertTrue(
            "Vertical A4 PDF must be Portrait (595 x 842 pt)",
            verticalPdf.contains("/MediaBox [0 0 595 842]")
        )

        val separatePdf = renderPdfBytes(pages2, PdfPageLayout.ONE_PER_PAGE)
        assertEquals("2 images separate must produce 2 PDF pages", 2, extractPdfPageCount(separatePdf))

        val gridFourPdf = renderPdfBytes(pages4, PdfPageLayout.GRID_FOUR)
        assertEquals("4 images 4-up grid must produce 1 PDF page", 1, extractPdfPageCount(gridFourPdf))

        val oddPairPdf = renderPdfBytes(pages3, PdfPageLayout.TWO_SIDE_BY_SIDE)
        assertEquals("3 images 2-per-page must produce 2 PDF pages", 2, extractPdfPageCount(oddPairPdf))
    }

    private suspend fun renderPdfBytes(pages: List<ScanPage>, layout: PdfPageLayout): String {
        val baos = ByteArrayOutputStream()
        val ok = PdfExporter.writePdfToStream(
            pages = pages,
            outputStream = baos,
            options = ExportOptions(
                format = ExportFormat.PDF,
                pageSize = PdfPageSize.A4,
                pageLayout = layout,
                borderEnabled = true
            )
        )
        assertTrue("Expected PDF export to succeed for $layout", ok)
        return baos.toByteArray().toString(Charsets.ISO_8859_1)
    }

    private fun extractPdfPageCount(pdfText: String): Int {
        val match = Regex("/Type\\s*/Pages[^>]*?/Count\\s+(\\d+)").find(pdfText)
        assertNotNull("PDF must contain /Pages /Count entry", match)
        return match!!.groupValues[1].toInt()
    }

    private fun synthPage(index: Int, file: File) = ScanPage(
        id = index.toLong(),
        documentId = 1L,
        orderIndex = index,
        rawImagePath = file.absolutePath,
        processedImagePath = file.absolutePath,
        quad = CropQuad.full(),
        filter = ScanFilter.ORIGINAL,
        clarity = 0.5f
    )

    private fun createSolidImageFile(name: String, width: Int, height: Int, color: Int): File {
        val file = File(tempFolder.root, name)
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(color)
        FileOutputStream(file).use { out ->
            bmp.compress(Bitmap.CompressFormat.JPEG, 90, out)
        }
        bmp.recycle()
        return file
    }

    private fun readBounds(file: File): Pair<Int, Int> {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, opts)
        return opts.outWidth to opts.outHeight
    }
}
